// Android's side of desktop's UserHighlight members that Pardes desktop's daf files read (DafAnchors), where the app's own
// highlight (data/UserDataStore.kt) names them otherwise: in the daf's package, where those files see them.
package io.github.kdroidfilter.seforimapp.features.bookcontent.daf

import androidx.compose.ui.graphics.Color
import io.github.kdroidfilter.seforimapp.core.annotations.UserHighlight

/** Where the highlight starts in its line, as desktop's names it. */
internal val UserHighlight.startOffset: Int get() = start

/** Where the highlight ends in its line, as desktop's names it. */
internal val UserHighlight.endOffset: Int get() = end

/** The highlight's color, as desktop's has it. */
internal val UserHighlight.color: Color get() = Color(colorArgb.toInt())
