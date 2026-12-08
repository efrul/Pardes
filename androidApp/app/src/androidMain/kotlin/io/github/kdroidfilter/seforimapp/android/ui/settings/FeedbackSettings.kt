package io.github.kdroidfilter.seforimapp.android.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kdroidfilter.seforimapp.android.ZayitApplication
import io.github.kdroidfilter.seforimapp.android.ui.components.AccentButton
import io.github.kdroidfilter.seforimapp.android.ui.components.OutlineButton
import io.github.kdroidfilter.seforimapp.android.ui.onboarding.DesktopStrings
import io.github.kdroidfilter.seforimapp.android.ui.theme.Zayit
import io.github.kdroidfilter.seforimapp.features.settings.feedback.FeedbackAutoSender
import io.github.kdroidfilter.seforimapp.features.settings.feedback.FeedbackChoice
import io.github.kdroidfilter.seforimapp.features.settings.feedback.FeedbackContents
import io.github.kdroidfilter.seforimapp.features.settings.feedback.FeedbackSender
import io.github.kdroidfilter.seforimapp.features.settings.feedback.FeedbackServiceProblem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.io.IOException
import java.text.SimpleDateFormat
import java.time.Instant
import java.util.Date
import java.util.Locale

// Port of Pardes desktop's Settings › משוב (features/settings/feedback: FeedbackSettingsScreen, FeedbackSendCard,
// FeedbackSendViewModel, FeedbackConsentDialog; 193ede83, 57bd7418, e59525f5): what there is to send, what the user keeps
// of it, the package sent to Pardes's service or saved to a file, the automatic sending, publishing, the search results'
// grade buttons, privacy and deleting what was sent; and the question asked once at start. Android: no other app's
// searches (a phone keeps another app's data from it), the package saved to the document the user picks, and the texts
// say the device where desktop's say the computer. The daf's marks are read and sent as desktop's, though the daf's
// review menu, where they are made, is not ported yet.

/** What the page is doing (desktop's FeedbackSendViewModel.Work). */
private sealed interface Work {
    data object Idle : Work

    data object Saving : Work

    data object Saved : Work

    data class Sending(
        val part: Int,
        val parts: Int,
    ) : Work

    data class Sent(
        val at: Long,
    ) : Work

    data object Deleting : Work

    data class Deleted(
        val packages: Int,
    ) : Work

    data class Failed(
        val problem: Throwable,
    ) : Work
}

/**
 * Settings › משוב: sending what waits (its card), then what is sent, the automatic sending and publishing (with the
 * service alone), the search results' grade buttons, and privacy.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FeedbackSettings(wide: Boolean) {
    val app = LocalContext.current.applicationContext as ZayitApplication
    val sender = app.feedbackSender
    val prefs = app.prefs
    val scope = rememberCoroutineScope()
    val online = sender.service.available
    var contents by remember { mutableStateOf<FeedbackContents?>(null) }
    var all by remember { mutableStateOf(false) }
    var choice by remember { mutableStateOf(sender.choice()) }
    var work by remember { mutableStateOf<Work>(Work.Idle) }
    var reviewing by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var senderId by remember { mutableStateOf(sender.sender()) }
    var lastSent by remember { mutableStateOf(sender.lastSent()) }
    val auto by prefs.feedbackAutoSend.collectAsState()
    val buttons by prefs.searchFeedback.collectAsState()
    val busy = work == Work.Saving || work is Work.Sending || work == Work.Deleting

    fun refresh() {
        scope.launch {
            contents = runCatching { sender.read(all) }.getOrElse { if (it is CancellationException) throw it else FeedbackContents() }
            lastSent = sender.lastSent()
        }
    }

    // Each time the page is shown, and for everything or what is new: the user may have given feedback since
    LaunchedEffect(all) { refresh() }
    // A sending, the page's or the automatic one: its progress, and what is left to send after it
    LaunchedEffect(sender) {
        sender.status.collect { status ->
            when (status) {
                is FeedbackSender.Status.Sending -> work = Work.Sending(status.part, status.parts)
                is FeedbackSender.Status.Sent -> {
                    work = Work.Sent(status.at)
                    all = false
                    refresh()
                }
                is FeedbackSender.Status.Failed -> work = Work.Failed(status.problem)
                FeedbackSender.Status.Idle -> Unit
            }
        }
    }

    fun keep(changed: FeedbackChoice) {
        choice = changed
        sender.keep(changed)
    }
    val save =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            val shown = contents ?: return@rememberLauncherForActivityResult
            if (uri == null) return@rememberLauncherForActivityResult
            work = Work.Saving
            scope.launch {
                work =
                    runCatching {
                        val out = checkNotNull(app.contentResolver.openOutputStream(uri)) { uri.toString() }
                        sender.save(shown, choice) { json, _ -> out.use { it.write(json.toByteArray(Charsets.UTF_8)) } }
                        Work.Saved
                    }.getOrElse { if (it is CancellationException) throw it else Work.Failed(it) }
                all = false
                refresh()
            }
        }
    val c = Zayit.colors
    SettingsColumn(wide) {
        // Sending what waits (desktop's FeedbackSendCard)
        SettingsCard(title = FEEDBACK_SEND_TITLE) {
            Text(FEEDBACK_SEND_DESCRIPTION, fontSize = 13.sp, lineHeight = 19.sp, color = c.textSecondary)
            val shown = contents
            val kept = shown?.kept(choice)
            when {
                shown == null -> Text(FEEDBACK_SEND_READING, fontSize = 13.sp, color = c.textSecondary)
                shown.isEmpty && lastSent == 0L -> Text(FEEDBACK_SEND_NOTHING, fontSize = 13.sp, lineHeight = 19.sp, color = c.text)
                shown.isEmpty -> Text(FEEDBACK_SEND_NOTHING_NEW.format(dateOf(lastSent)), fontSize = 13.sp, color = c.text)
                else -> {
                    if (choice.grades && shown.grades.isNotEmpty()) {
                        val searches = shown.grades.map { it.search }.distinct().size
                        Text(FEEDBACK_SEND_GRADES.format(shown.grades.size, searches), fontSize = 14.sp, color = c.text)
                    }
                    if (choice.searches && shown.searches.isNotEmpty()) {
                        Text(FEEDBACK_SEND_SEARCHES.format(shown.searches.size), fontSize = 14.sp, color = c.text)
                    }
                    if (choice.daf && shown.dafMarks > 0) {
                        Text(FEEDBACK_SEND_DAF.format(shown.dafMarks, shown.daf.size), fontSize = 14.sp, color = c.text)
                    }
                    val queries = shown.queries(choice)
                    if (queries.isNotEmpty()) {
                        val keptQueries = queries.count { it !in choice.leftOut }
                        LinkText(FEEDBACK_SEND_REVIEW.format(keptQueries, queries.size), onClick = { reviewing = !reviewing })
                        if (reviewing) {
                            Text(FEEDBACK_SEND_REVIEW_HINT, fontSize = 12.sp, color = c.textSecondary)
                            Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                                queries.forEach { query ->
                                    CheckRow(query, query !in choice.leftOut) { on ->
                                        choice = choice.copy(leftOut = if (on) choice.leftOut - query else choice.leftOut + query)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            CheckRow(FEEDBACK_SEND_ALL, all) { all = it }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val nothing = kept == null || kept.isEmpty || busy
                if (online) {
                    AccentButton(FEEDBACK_SEND_NOW, {
                        val toSend = contents ?: return@AccentButton
                        scope.launch { runCatching { sender.send(toSend, choice) }.onFailure { if (it is CancellationException) throw it } }
                    }, enabled = !nothing)
                }
                OutlineButton(FEEDBACK_SEND_SAVE, { save.launch(FeedbackSender.fileName(senderId, Instant.now())) }, enabled = !nothing)
            }
            WorkLine(work, auto)
            if (lastSent > 0) Text(FEEDBACK_SEND_LAST.format(dateOf(lastSent)), fontSize = 12.sp, color = c.textSecondary)
        }
        // What is sent: the kinds, kept for the automatic sending too
        SettingsCard(title = FEEDBACK_SEND_WHAT) {
            CheckRow(FEEDBACK_CONSENT_GRADES, choice.grades) { keep(choice.copy(grades = it)) }
            CheckRow(FEEDBACK_CONSENT_SEARCHES, choice.searches) { keep(choice.copy(searches = it)) }
            Text(FEEDBACK_SEND_SEARCHES_HINT, fontSize = 12.sp, color = c.textSecondary, modifier = Modifier.padding(start = 36.dp))
            CheckRow(FEEDBACK_CONSENT_DAF, choice.daf) { keep(choice.copy(daf = it)) }
        }
        if (online) {
            SettingCheckCard(FEEDBACK_SEND_AUTO, FEEDBACK_SEND_AUTO_HINT, auto) {
                prefs.setFeedbackAutoSend(it)
                if (it) app.feedbackAutoSender.kick()
            }
            SettingCheckCard(FEEDBACK_CONSENT_PUBLISH, FEEDBACK_CONSENT_PUBLISH_HINT, choice.publish) { keep(choice.copy(publish = it)) }
        }
        SettingCheckCard(SEARCH_FEEDBACK_SETTING, SEARCH_FEEDBACK_SETTING_HINT, buttons, prefs::setSearchFeedback)
        // Privacy and deletion
        SettingsCard(title = FEEDBACK_SEND_PRIVACY_TITLE) {
            Text(FEEDBACK_SEND_PRIVACY, fontSize = 13.sp, lineHeight = 19.sp, color = c.textSecondary)
            if (online) Text(FEEDBACK_SEND_PRIVACY_ONLINE, fontSize = 13.sp, lineHeight = 19.sp, color = c.textSecondary)
            Text(FEEDBACK_SEND_SENDER.format(senderId), fontSize = 13.sp, color = c.text)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlineButton(FEEDBACK_SEND_RENEW, { senderId = app.prefs.renewFeedbackSender() }, enabled = !busy)
                if (online) OutlineButton(FEEDBACK_SEND_DELETE, { confirmDelete = true }, enabled = !busy)
            }
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            text = { Text(FEEDBACK_SEND_DELETE_WARNING, fontSize = 14.sp, lineHeight = 20.sp) },
            confirmButton = {
                TextButton({
                    confirmDelete = false
                    work = Work.Deleting
                    scope.launch {
                        work =
                            runCatching { Work.Deleted(sender.deleteSent()) }
                                .getOrElse { if (it is CancellationException) throw it else Work.Failed(it) }
                    }
                }) { Text(FEEDBACK_SEND_DELETE_YES, color = c.error) }
            },
            dismissButton = { TextButton({ confirmDelete = false }) { Text(FEEDBACK_SEND_DELETE_NO) } },
            containerColor = c.panel,
        )
    }
}

/** What the last sending, saving or deleting came to. */
@Composable
private fun WorkLine(
    work: Work,
    auto: Boolean,
) {
    val c = Zayit.colors
    val text =
        when (work) {
            Work.Idle -> null
            Work.Saving -> FEEDBACK_SEND_SAVING
            Work.Saved -> FEEDBACK_SEND_SAVED_DEVICE
            is Work.Sending -> FEEDBACK_SEND_SENDING.format(work.part, work.parts)
            is Work.Sent -> FEEDBACK_SEND_SENT.format(dateOf(work.at))
            Work.Deleting -> FEEDBACK_SEND_SAVING
            is Work.Deleted -> FEEDBACK_SEND_DELETED.format(work.packages)
            is Work.Failed -> null
        }
    if (text != null) Text(text, fontSize = 13.sp, color = c.text)
    if (work is Work.Failed) {
        val problem = work.problem
        val message =
            when {
                problem is IOException && auto -> FEEDBACK_SEND_OFFLINE_AUTO
                problem is IOException -> FEEDBACK_SEND_OFFLINE
                problem is FeedbackServiceProblem && problem.tooMany -> FEEDBACK_SEND_TOO_MANY
                problem is FeedbackServiceProblem -> FEEDBACK_SEND_REFUSED.format(problem.reason)
                else -> FEEDBACK_SEND_FAILED.format(problem.message ?: problem.toString())
            }
        ErrorBanner(message, Modifier.fillMaxWidth())
    }
}

/**
 * The question, once at start (FeedbackAutoSender.run), whether to send feedback by itself and which kinds: the kinds,
 * checked as the auto sender offers them, the grade buttons when the user has them off, and publishing. Closed without
 * an answer, it is asked again at the next start.
 */
@Composable
internal fun FeedbackConsentDialog(autoSender: FeedbackAutoSender) {
    var choice by remember { mutableStateOf(autoSender.choice()) }
    val offerButtons = remember { autoSender.buttonsOffered() }
    var buttons by remember { mutableStateOf(offerButtons) }
    val c = Zayit.colors
    AlertDialog(
        onDismissRequest = autoSender::dismiss,
        title = { Text(FEEDBACK_CONSENT_TITLE, fontSize = 18.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(FEEDBACK_CONSENT_QUESTION, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                Text(FEEDBACK_CONSENT_EXPLAIN, fontSize = 13.sp, lineHeight = 19.sp, color = c.text)
                Kind(FEEDBACK_CONSENT_GRADES, FEEDBACK_CONSENT_GRADES_HINT, choice.grades) { choice = choice.copy(grades = it) }
                // Grades come from the buttons: offered with them, under them
                if (offerButtons) {
                    Column(Modifier.padding(start = 28.dp)) {
                        CheckRow(FEEDBACK_CONSENT_BUTTONS, buttons && choice.grades) { buttons = it }
                        Text(FEEDBACK_CONSENT_BUTTONS_HINT, fontSize = 12.sp, lineHeight = 17.sp, color = c.textSecondary)
                    }
                }
                Kind(FEEDBACK_CONSENT_SEARCHES, FEEDBACK_CONSENT_SEARCHES_HINT, choice.searches) { choice = choice.copy(searches = it) }
                Kind(FEEDBACK_CONSENT_DAF, FEEDBACK_CONSENT_DAF_HINT, choice.daf) { choice = choice.copy(daf = it) }
                Kind(FEEDBACK_CONSENT_PUBLISH, FEEDBACK_CONSENT_PUBLISH_HINT, choice.publish) { choice = choice.copy(publish = it) }
                Text(FEEDBACK_CONSENT_PRIVACY, fontSize = 12.sp, lineHeight = 17.sp, color = c.textSecondary)
            }
        },
        confirmButton = { TextButton({ autoSender.answer(true, choice, buttons) }) { Text(FEEDBACK_CONSENT_AGREE, color = c.accent) } },
        dismissButton = { TextButton({ autoSender.answer(false, choice) }) { Text(FEEDBACK_CONSENT_DECLINE) } },
        containerColor = c.panel,
    )
}

// A kind of feedback: its checkbox, and what it is under it
@Composable
private fun Kind(
    title: String,
    hint: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Column {
        CheckRow(title, checked, onChange)
        Text(hint, fontSize = 12.sp, lineHeight = 17.sp, color = Zayit.colors.textSecondary, modifier = Modifier.padding(start = 36.dp))
    }
}

// A time in epoch millis, as the page says it
private fun dateOf(at: Long): String = SimpleDateFormat("d.M.yyyy, HH:mm", Locale.getDefault()).format(Date(at))

// Desktop's strings (feedback_send_*, feedback_consent_*, search_feedback_setting*): the device where desktop says the
// computer, a document picked where desktop names a folder, and the daf's marks without their right-click
private const val FEEDBACK_SEND_TITLE = DesktopStrings.feedbackSendTitle
private const val FEEDBACK_SEND_DESCRIPTION =
    "המשוב שנתתם עוזר לשפר את החיפוש לפי משמעות ואת צורת הדף. כאן רואים מה יש לשלוח, ובוחרים מה מתוכו."
private const val FEEDBACK_SEND_READING = DesktopStrings.feedbackSendReading
private const val FEEDBACK_SEND_NOTHING =
    "עוד אין משוב לשלוח. ציונים לתוצאות החיפוש נותנים כש\"משוב על תוצאות החיפוש\" שבהמשך העמוד דלוק."
private const val FEEDBACK_SEND_NOTHING_NEW = DesktopStrings.feedbackSendNothingNew
private const val FEEDBACK_SEND_GRADES = DesktopStrings.feedbackSendGrades
private const val FEEDBACK_SEND_SEARCHES = DesktopStrings.feedbackSendSearches
private const val FEEDBACK_SEND_SEARCHES_HINT = DesktopStrings.feedbackSendSearchesHint
private const val FEEDBACK_SEND_DAF = DesktopStrings.feedbackSendDaf
private const val FEEDBACK_SEND_REVIEW = DesktopStrings.feedbackSendReview
private const val FEEDBACK_SEND_REVIEW_HINT = DesktopStrings.feedbackSendReviewHint
private const val FEEDBACK_SEND_ALL = DesktopStrings.feedbackSendAll
private const val FEEDBACK_SEND_NOW = DesktopStrings.feedbackSendNow
private const val FEEDBACK_SEND_SAVE = DesktopStrings.feedbackSendSave
private const val FEEDBACK_SEND_SAVING = DesktopStrings.feedbackSendSaving
private const val FEEDBACK_SEND_SAVED_DEVICE = "המשוב נשמר בקובץ שבחרתם, ואפשר לשלוח אותו. בפעם הבאה יישמר רק מה שחדש."
private const val FEEDBACK_SEND_SENDING = DesktopStrings.feedbackSendSending
private const val FEEDBACK_SEND_SENT = DesktopStrings.feedbackSendSent
private const val FEEDBACK_SEND_DELETED = DesktopStrings.feedbackSendDeleted
private const val FEEDBACK_SEND_OFFLINE = DesktopStrings.feedbackSendOffline
private const val FEEDBACK_SEND_OFFLINE_AUTO = DesktopStrings.feedbackSendOfflineAuto
private const val FEEDBACK_SEND_TOO_MANY = "מהמכשיר הזה נשלח היום יותר מדי משוב. אפשר לנסות שוב מחר."
private const val FEEDBACK_SEND_REFUSED = DesktopStrings.feedbackSendRefused
private const val FEEDBACK_SEND_FAILED = DesktopStrings.feedbackSendFailed
private const val FEEDBACK_SEND_LAST = DesktopStrings.feedbackSendLast
private const val FEEDBACK_SEND_WHAT = DesktopStrings.feedbackSendWhat
private const val FEEDBACK_SEND_AUTO = DesktopStrings.feedbackSendAuto
private const val FEEDBACK_SEND_AUTO_HINT = DesktopStrings.feedbackSendAutoHint
private const val FEEDBACK_SEND_PRIVACY_TITLE = DesktopStrings.feedbackSendPrivacyTitle
private const val FEEDBACK_SEND_PRIVACY =
    "מה לא נשלח: ההערות, ההדגשות, המועדפים, הספרים שפתחתם, ושום דבר שמזהה אתכם או את המכשיר. מלבד המשוב נשלחות רק הגרסאות של פרדס " +
        "ושל הספרייה, ומזהה שולח: מספר אקראי שאינו קשור אליכם, שבעזרתו אפשר לבקש למחוק את מה ששלחתם."
private const val FEEDBACK_SEND_PRIVACY_ONLINE = DesktopStrings.feedbackSendPrivacyOnline
private const val FEEDBACK_SEND_SENDER = DesktopStrings.feedbackSendSender
private const val FEEDBACK_SEND_RENEW = DesktopStrings.feedbackSendRenew
private const val FEEDBACK_SEND_DELETE = DesktopStrings.feedbackSendDelete
private const val FEEDBACK_SEND_DELETE_WARNING =
    "כל מה שנשלח עם מזהה השולח הזה יימחק מהשרת של פרדס, וגם העותקים שכבר הורדו ממנו לשיפור החיפוש יימחקו בהורדה הבאה. אי אפשר לבטל את זה."
private const val FEEDBACK_SEND_DELETE_YES = DesktopStrings.feedbackSendDeleteYes
private const val FEEDBACK_SEND_DELETE_NO = DesktopStrings.feedbackSendDeleteNo
private const val FEEDBACK_CONSENT_TITLE = DesktopStrings.feedbackConsentTitle
private const val FEEDBACK_CONSENT_QUESTION = DesktopStrings.feedbackConsentQuestion
private const val FEEDBACK_CONSENT_EXPLAIN =
    "אם תאשרו, פרדס ישלח מהסוגים שתסמנו את כל מה שנשמר עד עכשיו, ואחר כך, בכל הפעלה ובכל חיבור לרשת, את מה שחדש מאז הפעם הקודמת:"
private const val FEEDBACK_CONSENT_GRADES = DesktopStrings.feedbackConsentGrades
private const val FEEDBACK_CONSENT_GRADES_HINT = DesktopStrings.feedbackConsentGradesHint
private const val FEEDBACK_CONSENT_BUTTONS = DesktopStrings.feedbackConsentButtons
private const val FEEDBACK_CONSENT_BUTTONS_HINT =
    "בדיוק זה, רלוונטי, לא רלוונטי: הציונים עוזרים יותר מכל דבר אחר לשפר את החיפוש. אפשר לכבות אותם בהגדרות › משוב."
private const val FEEDBACK_CONSENT_SEARCHES = DesktopStrings.feedbackConsentSearches
private const val FEEDBACK_CONSENT_SEARCHES_HINT = DesktopStrings.feedbackConsentSearchesHint
private const val FEEDBACK_CONSENT_DAF = DesktopStrings.feedbackConsentDaf
private const val FEEDBACK_CONSENT_DAF_HINT = "שנותנים על שורה בצורת הדף."
private const val FEEDBACK_CONSENT_PUBLISH = DesktopStrings.feedbackConsentPublish
private const val FEEDBACK_CONSENT_PUBLISH_HINT =
    "מה שתשלחו יוצג לכולם באתר \"מאגר החיפושים הפתוח\": המילים שחיפשתם והתוצאות שדירגתם, בלי מזהה השולח ובלי שום דבר שמזהה אתכם. " +
        "בלי הסימון רואה אותם רק המתחזק של פרדס."
private const val FEEDBACK_CONSENT_PRIVACY =
    "לא נשלחים ההערות, ההדגשות, המועדפים, הספרים שפתחתם, ושום דבר שמזהה אתכם או את המכשיר, והשרת שומר את המשוב בלי כתובת ה־IP. " +
        "בהגדרות › משוב אפשר לשנות את הבחירה, לעצור את השליחה ולמחוק את מה שנשלח."
private const val FEEDBACK_CONSENT_AGREE = DesktopStrings.feedbackConsentAgree
private const val FEEDBACK_CONSENT_DECLINE = DesktopStrings.feedbackConsentDecline
private const val SEARCH_FEEDBACK_SETTING = DesktopStrings.searchFeedbackSetting
private const val SEARCH_FEEDBACK_SETTING_HINT =
    "מתחת לכל תוצאת חיפוש יופיעו שלושה כפתורים: בדיוק זה, רלוונטי, לא רלוונטי. לחיצה נוספת על הכפתור שנבחר מבטלת אותו. " +
        "הציונים נשמרים במכשיר הזה, יחד עם היסטוריית החיפושים, ויוצאים ממנו רק כששולחים אותם, מהעמוד הזה."
