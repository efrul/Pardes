// Android's side of Pardes desktop's features/bookcontent/ui/components/ReaderTreeKeys.kt (a tree in a pane of the
// reader's window, a part its focus keys stop at, which takes the keyboard's focus as the pane opens), for desktop's
// TreeKeys.kt, which Android compiles as it is: Android's window has no focus keys between its panes, and its trees
// take the keyboard's focus as its views do, by a press on a folder's row or by Tab.
package io.github.kdroidfilter.seforimapp.features.bookcontent.ui.components

import androidx.compose.runtime.Composable

/** The tree of [keys] in a pane: nothing more on Android. */
@Composable
@Suppress("UNUSED_PARAMETER")
internal fun TreePaneFocus(keys: TreeKeys) = Unit
