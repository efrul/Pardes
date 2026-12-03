// Android's side of Pardes desktop's features/settings/semantic/SemanticSearchDevice.kt, for its files that Android
// compiles as they are (SemanticPackPrompt, StartOffers): the same property, in the same package, with Android's answer.
package io.github.kdroidfilter.seforimapp.features.settings.semantic

import io.github.kdroidfilter.seforimapp.android.search.SemanticSearchSupport

/** Whether this device runs the semantic search: not without the model's runtime for its ABI, or low on memory. */
internal val semanticSearchRuns: Boolean get() = SemanticSearchSupport.supported
