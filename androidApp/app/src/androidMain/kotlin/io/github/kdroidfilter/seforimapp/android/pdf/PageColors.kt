// Android variant of Pardes desktop's SeforimApp/src/jvmMain/.../features/pdf/PageColors.kt and PageColorSettings.kt
// (request 42 of its stage 3), same package and names: the matrix word for word; the colours the app's theme's (its text
// on its ground) where desktop's are Jewel's text on its panel, its setting on AppPrefs (desktop's key,
// page_colors.original), and the filter given to the page's image itself, which takes one here, where desktop draws its
// binding's page on a layer of its own. The button is the PDF book's bar's (PdfBookScreen). Its strings are desktop's.
package io.github.kdroidfilter.seforimapp.features.pdf

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.platform.LocalContext
import io.github.kdroidfilter.seforimapp.android.ZayitApplication
import io.github.kdroidfilter.seforimapp.android.ui.onboarding.DesktopStrings
import io.github.kdroidfilter.seforimapp.android.ui.theme.Zayit

/**
 * The matrix that draws black as [ink] and white as [paper], each gray between them in proportion, a channel each: a
 * scan's ink and paper become the theme's text and background.
 */
internal fun inkOnPaper(
    ink: Color,
    paper: Color,
): ColorMatrix =
    ColorMatrix().apply {
        // From the identity: each channel scaled from the ink's to the paper's, the alpha as it is
        listOf(ink.red to paper.red, ink.green to paper.green, ink.blue to paper.blue).forEachIndexed { channel, (from, to) ->
            this[channel, channel] = to - from
            this[channel, OFFSETS] = from * CHANNEL
        }
    }

/** The column of a matrix's offsets, which are in a channel's 0 to 255. */
private const val OFFSETS = 4
private const val CHANNEL = 255f

/**
 * The colours pages drawn as images take now: in the dark theme its text on its ground ([inkOnPaper]), unless their
 * original colours are asked; null in the light theme, or with them.
 */
@Composable
fun rememberPageColors(): ColorFilter? {
    val prefs = (LocalContext.current.applicationContext as ZayitApplication).prefs
    val original by prefs.pageColorsOriginal.collectAsState()
    val c = Zayit.colors
    if (!c.isDark || original) return null
    val ink = c.text
    val paper = c.ground
    return remember(ink, paper) { ColorFilter.colorMatrix(inkOnPaper(ink, paper)) }
}

// Desktop's strings (page_colors_original, page_colors_original_tooltip)
internal const val PAGE_COLORS_ORIGINAL = DesktopStrings.pageColorsOriginal
internal const val PAGE_COLORS_ORIGINAL_TOOLTIP = DesktopStrings.pageColorsOriginalTooltip
