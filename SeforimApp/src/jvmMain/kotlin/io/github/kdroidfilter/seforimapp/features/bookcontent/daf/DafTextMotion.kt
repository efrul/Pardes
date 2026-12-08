package io.github.kdroidfilter.seforimapp.features.bookcontent.daf

import androidx.compose.ui.text.style.TextMotion

/**
 * How an amud's letters are measured and drawn (DafSetting, DafPage, BookDafPlaces): on desktop as Compose has them, as
 * wide at every size. Apart, so that Pardes for Android, whose letters are hinted at each size, gives its own (linear
 * metrics): an amud is set at one scale and drawn at any width.
 */
internal val dafTextMotion: TextMotion? = null
