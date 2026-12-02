// The columns of a daf's layout that Pardes desktop declares in a file Android does not build, as they are there:
// BookDafLayout.kt (a book's own pages, laid out as a daf), with its style and settings. The files Android builds
// unchanged (DafLayout, DafSetting: syncDesktopDaf) need these names. The Gemara's column is in DafFindComments.kt, as
// desktop has it.
package io.github.kdroidfilter.seforimapp.features.bookcontent.daf

/**
 * The columns of a book's daf, as its lines name them: the commentaries' left one, the commentators' names, and the
 * targum beside the text (square letters).
 */
internal const val LEFT_COLUMN = "L"
internal const val NAME_COLUMN = "H"
internal const val TARGUM_COLUMN = "O"

/**
 * A commentator's band on a page of bands, a column of its own (its letters may be its own): named by its place among
 * the commentators, and marked when it is in the text's square letters.
 */
internal const val BAND_COLUMN = "B"
private const val SQUARE_BAND = "s"

internal val String.isBandColumn: Boolean get() = startsWith(BAND_COLUMN)
internal val String.isSquareBand: Boolean get() = isBandColumn && endsWith(SQUARE_BAND)
