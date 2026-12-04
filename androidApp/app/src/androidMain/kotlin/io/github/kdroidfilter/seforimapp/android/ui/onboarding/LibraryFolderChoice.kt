package io.github.kdroidfilter.seforimapp.android.ui.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kdroidfilter.seforimapp.android.data.DatabaseVersion
import io.github.kdroidfilter.seforimapp.android.data.LibraryFolder
import io.github.kdroidfilter.seforimapp.android.ui.settings.LinkText
import io.github.kdroidfilter.seforimapp.android.ui.theme.Zayit

/**
 * Desktop's LibraryFolderChoice (Pardes desktop 1.0.9), under the offline step's files' button: a folder that already
 * holds a library (copied from a computer, on a memory card or a USB drive) is picked with [onPick], and its library is
 * copied into the app's folder (LibraryInstaller.importFolder), where desktop uses it in place: Android opens a library
 * only in its own folders. A folder whose library cannot be used says why ([found]). Two lines, a question with its link
 * and a note, as desktop's; on a narrow screen the link goes under the question.
 */
@Composable
internal fun LibraryFolderChoice(
    found: LibraryFolder.InFolder?,
    enabled: Boolean,
    onPick: () -> Unit,
) {
    val c = Zayit.colors
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(AndroidStrings.libraryFolderQuestion, color = c.text, fontSize = 14.sp, textAlign = TextAlign.Center)
            if (enabled) {
                LinkText(DesktopStrings.onboardingLibraryFolderChoose, onPick)
            } else {
                // As the files' button while an install runs
                val disabled = Modifier.padding(vertical = 4.dp)
                Text(DesktopStrings.onboardingLibraryFolderChoose, color = c.textDisabled, fontSize = 15.sp, modifier = disabled)
            }
        }
        val problem = libraryFolderProblem(found)
        Text(
            text = problem ?: AndroidStrings.libraryFolderExplain,
            textAlign = TextAlign.Center,
            color = if (problem != null) c.text else c.textSecondary,
            fontSize = 13.sp,
            lineHeight = 19.sp,
            modifier = Modifier.fillMaxWidth(0.9f),
        )
    }
}

/** Why the folder picked is not copied, in the reader's words; null for none picked yet, and for a library. */
internal fun libraryFolderProblem(found: LibraryFolder.InFolder?): String? =
    when (found) {
        null, is LibraryFolder.InFolder.Library -> null
        LibraryFolder.InFolder.NoLibrary -> DesktopStrings.onboardingLibraryFolderNone
        LibraryFolder.InFolder.NoSearchIndex -> DesktopStrings.onboardingLibraryFolderNoIndex
        LibraryFolder.InFolder.UnknownRelease -> DesktopStrings.onboardingLibraryFolderUnknown
        is LibraryFolder.InFolder.TooOld ->
            DesktopStrings.onboardingLibraryFolderOld.format(DatabaseVersion.formatForDisplay(found.version))
        LibraryFolder.InFolder.OwnFolder -> AndroidStrings.libraryFolderOwn
    }
