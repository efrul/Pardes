// Android's side of Pardes desktop's features/settings/feedback/NetworkWatch.kt (the computer's network, read from its
// interfaces every 30 s), for its FeedbackAutoSender.kt, which Android compiles as it is: the same class, in the same
// package, told by the system (ConnectivityManager's default network).
package io.github.kdroidfilter.seforimapp.features.settings.feedback

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import io.github.kdroidfilter.seforimapp.android.ZayitApplication
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/**
 * The device's network, as the system tells: a connection is each default network it gives the app (Wi-Fi joined,
 * mobile data back), the first one, there as the watch begins, included as the start's own sending is.
 */
class NetworkWatch {
    fun connections(): Flow<Unit> =
        callbackFlow {
            val connectivity = ZayitApplication.instance.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val callback =
                object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        trySend(Unit)
                    }
                }
            runCatching { connectivity.registerDefaultNetworkCallback(callback) }
            awaitClose { runCatching { connectivity.unregisterNetworkCallback(callback) } }
        }
}
