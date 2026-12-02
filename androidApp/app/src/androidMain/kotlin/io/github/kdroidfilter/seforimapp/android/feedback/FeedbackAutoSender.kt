// Android variant of Pardes desktop's SeforimApp/src/jvmMain/.../features/settings/feedback/FeedbackAutoSender.kt
// (193ede83, 57bd7418, e59525f5), same package and names, word for word but for what Android has: the network coming
// back told by the system (ConnectivityManager's default network, where desktop reads its interfaces every 30 s:
// NetworkWatch), the app's preferences under desktop's keys, and no other app's searches to ask about. The question, its
// answer, the sending at every start and every connection, and the retries are desktop's.
package io.github.kdroidfilter.seforimapp.features.settings.feedback

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.util.Log
import io.github.kdroidfilter.seforimapp.android.ZayitApplication
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import java.io.IOException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

/**
 * Feedback sent by itself. Once, at a start of a build that has the service ([FeedbackService.available]), the user is
 * asked whether to send feedback and which kinds ([askVisible], FeedbackConsentDialog); then, while they agree, what is
 * new is sent at every start and again whenever the device's network comes back ([connections]). Without a network, it
 * is sent at the next connection, or tried again within [RETRY].
 */
class FeedbackAutoSender(
    private val app: ZayitApplication,
    private val sender: FeedbackSender,
) {
    private val prefs get() = app.prefs

    /** When the network comes back: each new default network the system gives the app. */
    internal var connections: Flow<Unit> = networkConnections(app)

    private val _askVisible = MutableStateFlow(false)

    /** Whether the question is shown. */
    val askVisible: StateFlow<Boolean> = _askVisible.asStateFlow()

    // A sending asked for: at start, at a connection, by the user; one waiting is enough
    private val triggers = Channel<Unit>(Channel.CONFLATED)

    /**
     * What the question offers checked: the kinds the user sends, and, until the user answered of it, publishing (checked
     * at first, as the user decided on 2026-11-11). Nothing is read or sent before the answer.
     */
    fun choice(): FeedbackChoice {
        val kept = sender.choice()
        return if (sender.isAskedOfOthers()) kept else kept.copy(publish = true)
    }

    /** Whether the question is still to be asked: a build that has the service, and no answer yet. */
    fun isQuestionOpen(): Boolean = sender.service.available && !prefs.isFeedbackAsked()

    /**
     * Runs while the app does (the main activity): asks once [ready] says nothing else is in the way, unless the user
     * answered already, then sends what is new while they agree: now, at every connection of the network, and on [kick].
     */
    suspend fun run(ready: suspend () -> Unit): Unit =
        coroutineScope {
            if (!sender.service.available) return@coroutineScope
            if (!prefs.isFeedbackAsked()) {
                ready()
                _askVisible.value = true
            }
            launch { connections.collect { kick() } }
            kick()
            while (true) {
                triggers.receive()
                if (!prefs.isFeedbackAutoSend()) continue
                val problem = runCatching { sender.sendNew() }.exceptionOrNull() ?: continue
                when {
                    problem is CancellationException -> throw problem
                    // No network: at the next connection, or in a while
                    problem is IOException -> launch { later(RETRY) }
                    problem is FeedbackServiceProblem && problem.tooMany -> launch { later(LATER) }
                    else -> Log.w(TAG, "Feedback not sent: ${problem.message}")
                }
            }
        }

    /** Sends what is new now, if the user agreed. */
    fun kick() {
        triggers.trySend(Unit)
    }

    private suspend fun later(wait: Duration) {
        delay(wait)
        kick()
    }

    /** Whether the question offers the grade buttons checked: yes, unless the user has them already. */
    fun buttonsOffered(): Boolean = !prefs.searchFeedback.value

    /**
     * The user's answer: [agree] to send [choice]'s kinds by itself, or not, and with a yes, [buttons] to show the grade
     * buttons under the search results (feedback mode) from now on. Either way, not asked again.
     */
    fun answer(
        agree: Boolean,
        choice: FeedbackChoice,
        buttons: Boolean = false,
    ) {
        if (agree) sender.keep(choice)
        if (agree && buttons && choice.grades) prefs.setSearchFeedback(true)
        prefs.setFeedbackAutoSend(agree)
        prefs.setFeedbackAsked(true)
        sender.setAskedOfOthers()
        _askVisible.value = false
        if (agree) kick()
    }

    /** The question closed without an answer: asked again at the next start. */
    fun dismiss() {
        _askVisible.value = false
    }

    companion object {
        val RETRY: Duration = 15.minutes
        val LATER: Duration = 1.hours
        private const val TAG = "Feedback"
    }
}

// Android: a connection is each default network the system gives the app (Wi-Fi joined, mobile data back), the first
// one, there as the watch begins, included as the start's own sending is
private fun networkConnections(context: Context): Flow<Unit> =
    callbackFlow {
        val connectivity = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val callback =
            object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    trySend(Unit)
                }
            }
        runCatching { connectivity.registerDefaultNetworkCallback(callback) }
        awaitClose { runCatching { connectivity.unregisterNetworkCallback(callback) } }
    }
