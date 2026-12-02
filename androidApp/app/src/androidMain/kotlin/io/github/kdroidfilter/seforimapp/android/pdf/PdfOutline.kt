// Android variant of Pardes desktop's SeforimApp/src/jvmMain/.../features/pdf/PdfOutline.kt (request 52 of its stage
// 2), same package and names: its entry word for word; the bookmarks read by the book's own reader
// (PdfiumReader.outline, through PdfiumAndroidKt) where desktop's PdfOutlines calls PDFium on a document of its own.
package io.github.kdroidfilter.seforimapp.features.pdf

import androidx.compose.runtime.Immutable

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
