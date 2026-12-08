package io.github.kdroidfilter.seforimapp.features.pdf

import androidx.compose.runtime.Immutable

// A PDF book's own contents as the reader lists them, kept apart from PdfOutlines.kt, whose PDFium calls Pardes for
// Android cannot compile, so that it compiles this file as it is.

/**
 * An entry of a PDF book's own contents: its [title], the [page] it leads to (from 0; null when none in the book), and
 * the entries under it.
 */
@Immutable
data class PdfOutlineEntry(
    val title: String,
    val page: Int?,
    val children: List<PdfOutlineEntry> = emptyList(),
)
