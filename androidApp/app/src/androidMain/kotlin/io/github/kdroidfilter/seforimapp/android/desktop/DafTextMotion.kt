// Android's side of Pardes desktop's features/bookcontent/daf/DafTextMotion.kt, which Android compiles DafSetting.kt,
// DafPage.kt and BookDafPlaces.kt beside: the same value, in the same package.
package io.github.kdroidfilter.seforimapp.features.bookcontent.daf

import androidx.compose.ui.text.style.TextMotion

/**
 * An amud's letters measured and drawn in linear metrics: it is set at LAYOUT_SCALE and drawn at any width, and
 * Android's letters, hinted at each size, are not as wide at another (a book's daf's commentaries, drawn 1.8 times their
 * setting's size, came out some 4% wider than their boxes, every line of their run past its right edge).
 */
internal val dafTextMotion: TextMotion? = TextMotion.Animated
