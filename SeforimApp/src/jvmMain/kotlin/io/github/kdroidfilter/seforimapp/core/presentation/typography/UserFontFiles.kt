package io.github.kdroidfilter.seforimapp.core.presentation.typography

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.filesDir
import io.github.vinceglb.filekit.path
import org.jetbrains.skia.FontMgr
import java.io.File

// What the fonts the user added (UserFonts) ask of the platform: their folder, and their files read by Skia. Kept apart
// from UserFonts.kt, which Pardes for Android compiles as it is, with its own of these (Android's Typeface, and the
// file's own tables for what Android has no API for).

/** The folder of the fonts the user added: the app's data folder's fonts/. */
internal fun userFontsDir(): File = File(FileKit.filesDir.path, "fonts")

/** Whether the font [file] draws [codePoint]; null when it is not a font that loads. */
internal fun fontDraws(
    file: File,
    codePoint: Int,
): Boolean? = FontMgr.default.makeFromFile(file.path)?.let { it.getUTF32Glyph(codePoint) != 0.toShort() }

/** The family's name the font [file] gives itself; null when it is not a font that loads. */
internal fun fontFamilyName(file: File): String? = FontMgr.default.makeFromFile(file.path)?.familyName

/** The font [file] as a family to draw text in. */
internal fun fontFamilyOf(file: File): FontFamily = FontFamily(Font(file, FontWeight.Normal))
