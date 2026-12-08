package io.github.kdroidfilter.seforimapp.features.settings.display

import io.github.kdroidfilter.seforimapp.core.settings.SettingsGroup

// Pardes (the daily portion's upgrade, part B): the Home's background as the wallpaper or as an acrylic, the settings of
// HomeBackgroundCard.kt's card; the acrylic itself is drawn by HomeAcrylic.kt.

/**
 * What the Home's background is: the wallpaper image, none (the wallpaper's own setting, off), or, with [acrylic], no image
 * at all but a frosted translucent surface of [acrylicOpacity]. One setting, every window.
 */
object HomeBackgroundSettings : SettingsGroup("home_background") {
    val acrylic by boolean(false)
    val acrylicOpacity by float(DEFAULT_ACRYLIC_OPACITY)
}

/** The Home's background as the settings' one choice offers it: the wallpaper image, an acrylic, or none. */
internal enum class HomeBackground { IMAGE, ACRYLIC, NONE }

/** The background [acrylic] and the wallpaper's own switch ([wallpaper]) make: the acrylic wins over the switch. */
internal fun homeBackground(
    acrylic: Boolean,
    wallpaper: Boolean,
): HomeBackground =
    when {
        acrylic -> HomeBackground.ACRYLIC
        wallpaper -> HomeBackground.IMAGE
        else -> HomeBackground.NONE
    }

/** How opaque the acrylic's surface is, to choose from: never so clear that the text over it is hard to read. */
internal val ACRYLIC_OPACITIES = listOf(0.45f, 0.6f, 0.75f, 0.9f)

internal const val DEFAULT_ACRYLIC_OPACITY = 0.75f
internal const val MIN_ACRYLIC_OPACITY = 0.3f

/** [value] kept where the text stays readable (a value hand-edited, or from a later version, is brought back to it). */
internal fun readableOpacity(value: Float): Float =
    value.takeIf { it.isFinite() }?.coerceIn(MIN_ACRYLIC_OPACITY, 1f) ?: DEFAULT_ACRYLIC_OPACITY

/** The index in [choices] nearest to [value]: what a combo box shows when the setting holds a value it does not offer. */
internal fun nearestIndex(
    choices: List<Float>,
    value: Float,
): Int = choices.indices.minByOrNull { kotlin.math.abs(choices[it] - value) } ?: 0
