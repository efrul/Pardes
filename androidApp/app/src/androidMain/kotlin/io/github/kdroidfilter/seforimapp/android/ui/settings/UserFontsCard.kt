package io.github.kdroidfilter.seforimapp.android.ui.settings

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kdroidfilter.seforimapp.android.ui.components.OutlineButton
import io.github.kdroidfilter.seforimapp.android.ui.theme.Zayit
import io.github.kdroidfilter.seforimapp.core.presentation.typography.UserFonts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

// Port of Pardes desktop's features/settings/fonts/UserFontsCard.kt (ea59ce34, d94a5bd7): the fonts the user added in
// Settings › גופנים, each with its removal, and the way to add one from a TTF or OTF file, picked with Android's
// document picker (desktop's FileKit) and copied through a file of the cache, as the picker gives a URI. Its texts are
// desktop's, but the hint, which says the device where desktop says the computer.

/** What adding a font came to: added (and whether it has Hebrew letters), or why not. */
private sealed interface FontAddResult {
    data class Added(
        val name: String,
        val hebrew: Boolean,
    ) : FontAddResult

    data class Failed(
        val reason: String,
    ) : FontAddResult
}

/**
 * Settings › גופנים: the fonts the user added ([UserFonts]), each with a link that takes it out, and a button that adds
 * one from a TTF or OTF file; it says when a font added has no Hebrew letters.
 */
@Composable
internal fun UserFontsCard() {
    val context = LocalContext.current
    val userFonts = remember(context) { UserFonts.shared(context) }
    val fonts by userFonts.fonts.collectAsState()
    val scope = rememberCoroutineScope()
    var result by remember { mutableStateOf<FontAddResult?>(null) }
    val pick =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            scope.launch {
                result = withContext(Dispatchers.IO) { addFont(context, userFonts, uri) }
            }
        }
    val c = Zayit.colors
    SettingsCard(title = USER_FONTS_TITLE) {
        Text(USER_FONTS_HINT, fontSize = 13.sp, lineHeight = 19.sp, color = c.textSecondary)
        if (fonts.isEmpty()) Text(USER_FONTS_NONE, fontSize = 14.sp, color = c.text)
        fonts.forEach { font ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(font.name, fontSize = 15.sp, color = c.text, modifier = Modifier.weight(1f, fill = false))
                LinkText(
                    USER_FONTS_REMOVE,
                    onClick = {
                        result = null
                        userFonts.remove(font.code)
                    },
                )
            }
        }
        when (val shown = result) {
            is FontAddResult.Added ->
                if (shown.hebrew) {
                    Text(USER_FONTS_ADDED.format(shown.name), fontSize = 14.sp, color = c.text)
                } else {
                    ErrorBanner(USER_FONTS_NO_HEBREW.format(shown.name), Modifier.fillMaxWidth())
                }
            is FontAddResult.Failed -> ErrorBanner(USER_FONTS_FAILED.format(shown.reason), Modifier.fillMaxWidth())
            null -> Unit
        }
        OutlineButton(USER_FONTS_ADD, { pick.launch(arrayOf("*/*")) })
    }
}

// [uri], a file the picker gave, added as a font under its own name: through a copy in the cache, as UserFonts reads files
private fun addFont(
    context: Context,
    userFonts: UserFonts,
    uri: Uri,
): FontAddResult {
    val name = displayName(context, uri) ?: uri.lastPathSegment.orEmpty()
    val copy = File(context.cacheDir, "user-font-${System.nanoTime()}")
    return try {
        context.contentResolver.openInputStream(uri)?.use { input -> copy.outputStream().use { input.copyTo(it) } }
            ?: return FontAddResult.Failed(name)
        runCatching { userFonts.add(copy, name) }
            .fold({ FontAddResult.Added(it.font.name, it.hebrew) }, { FontAddResult.Failed(it.message ?: it.toString()) })
    } finally {
        copy.delete()
    }
}

// The name a document goes by in the picker (its file's), or null when the provider tells none
private fun displayName(
    context: Context,
    uri: Uri,
): String? =
    runCatching {
        context.contentResolver
            .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    }.getOrNull()

// Desktop's strings (settings_user_fonts_*); the hint names the device
private const val USER_FONTS_TITLE = "גופנים שהוספתם"
private const val USER_FONTS_HINT =
    "גופן מקובץ TTF או OTF שבמכשיר. הוא מועתק לתיקיית הנתונים של פרדס, מופיע בכל רשימות הגופנים שלמעלה ונשמר בגיבוי."
private const val USER_FONTS_NONE = "עוד לא הוספתם גופן."
private const val USER_FONTS_ADD = "הוספת גופן…"
private const val USER_FONTS_REMOVE = "הסרה"
private const val USER_FONTS_ADDED = "הגופן %1\$s נוסף, ואפשר לבחור בו ברשימות שלמעלה."
private const val USER_FONTS_NO_HEBREW = "הגופן %1\$s נוסף, אבל אין בו אותיות עבריות: טקסט עברי יוצג בו בגופן אחר."
private const val USER_FONTS_FAILED = "הקובץ לא נטען כגופן (%1\$s)."
