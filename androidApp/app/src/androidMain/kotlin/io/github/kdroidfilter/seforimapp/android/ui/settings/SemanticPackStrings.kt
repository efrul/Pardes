package io.github.kdroidfilter.seforimapp.android.ui.settings

import io.github.kdroidfilter.seforimapp.android.ui.onboarding.DesktopStrings

/**
 * The semantic search card's words, desktop's semantic_pack_* and semantic_problem_* strings (Pardes desktop's
 * SeforimApp/src/commonMain/composeResources/values/strings.xml): what the user reads names the semantic search's files
 * and their version, never "a pack". Android's own: the files are picked all together ([importHint],
 * [problemNotAPack], [problemMissing]), as the system's picker shows no file's folder; they are downloaded in the
 * phone's browser as often as on a computer ([offline]); the room is the library's storage, the phone's or the card's
 * ([problemNoSpace]); and the notification's lines.
 */
internal object SemanticPackStrings {
    const val title = DesktopStrings.semanticPackTitle
    const val description = DesktopStrings.semanticPackDescription
    const val installed = DesktopStrings.semanticPackInstalled
    const val installedUnnumbered = DesktopStrings.semanticPackInstalledUnnumbered
    const val inUse = DesktopStrings.semanticPackInUse
    const val inUseUnnumbered = DesktopStrings.semanticPackInUseUnnumbered
    const val notInstalled = DesktopStrings.semanticPackNotInstalled
    const val noModel = DesktopStrings.semanticPackNoModel
    const val noIndex = DesktopStrings.semanticPackNoIndex
    const val otherModel = DesktopStrings.semanticPackOtherModel
    const val unreadable = DesktopStrings.semanticPackUnreadable
    const val checking = DesktopStrings.semanticPackChecking
    const val available = DesktopStrings.semanticPackAvailable
    const val availableUpdate = DesktopStrings.semanticPackAvailableUpdate
    const val upToDate = DesktopStrings.semanticPackUpToDate
    const val noneYet = DesktopStrings.semanticPackNoneYet
    const val unreachable = DesktopStrings.semanticPackUnreachable
    const val onlineLabel = DesktopStrings.semanticPackOnlineLabel
    const val online = DesktopStrings.semanticPackOnline
    const val offlineLabel = DesktopStrings.semanticPackOfflineLabel

    // Android: in the phone's browser or on a computer (desktop: "גם במחשב אחר")
    const val offline = "מורידים מ־%1\$s, בדפדפן או במחשב, את %2\$s ואת %3\$s, ולוחצים \"ייבוא מקבצים…\"."
    const val prompt = DesktopStrings.semanticPackPrompt
    const val noLibrary = DesktopStrings.semanticPackNoLibrary
    const val download = DesktopStrings.semanticPackDownload
    const val update = DesktopStrings.semanticPackUpdate
    const val import = DesktopStrings.semanticPackImport
    const val releasesPage = DesktopStrings.semanticPackReleasesPage
    const val cancel = DesktopStrings.semanticPackCancel
    const val dismiss = DesktopStrings.semanticPackDismiss
    const val downloading = DesktopStrings.semanticPackDownloading
    const val unpacking = DesktopStrings.semanticPackUnpacking
    const val ready = DesktopStrings.semanticPackReady
    const val readyVersion = DesktopStrings.semanticPackReadyVersion
    const val readyNew = DesktopStrings.semanticPackReadyNew
    const val restart = DesktopStrings.semanticPackRestart
    const val startFailed = "בהפעלה הקודמת הקבצים לא הותקנו, ומה שהיה מותקן נשאר. אפשר לנסות שוב."
    const val problemCorrupted = DesktopStrings.semanticProblemCorrupted
    const val problemUnusable = DesktopStrings.semanticProblemUnusable
    const val problemFailed = DesktopStrings.semanticProblemFailed

    // Android: the library's storage, the phone's or the card's (desktop: "בכונן של הספרייה")
    const val problemNoSpace = "אין מספיק מקום בזיכרון שבו שמורה הספרייה: צריך %1\$s, פנויים %2\$s."

    // Android: the picker gives the files picked, not their folder
    const val importHint =
        "בייבוא בוחרים יחד את כל הקבצים שהורדו: את שני קובצי ה־zip, או את pardes-semantic.tar.zst.manifest.json עם החלקים שלו."
    const val problemNotAPack =
        "הקובץ %1\$s אינו מקובצי החיפוש לפי משמעות. בוחרים יחד את pardes-model.zip ואת pardes.vec.lucene.zip, או את " +
            "pardes-semantic.tar.zst.manifest.json עם החלקים שלו, שהורדו מדף ההורדות."
    const val problemMissing = "חסר הקובץ %1\$s. בוחרים אותו יחד עם שאר הקבצים."

    // Android: the notification of a download or an import that goes on in the background
    const val failedNotification = "התקנת הקבצים לא הושלמה. הפרטים בהגדרות › ניהול נתונים."
}
