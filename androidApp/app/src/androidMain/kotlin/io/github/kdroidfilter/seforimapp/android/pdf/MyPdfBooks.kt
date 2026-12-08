// Android variant of Pardes desktop's SeforimApp/src/jvmMain/.../features/pdf/MyPdfBooks.kt (requests 28 and 44 of its
// stage 2), same package and names, word for word but for what Android has: a folder named by its document (its
// folderCategoryId by the provider's id of it) where desktop's is a File; no composable around the book tree, whose view
// model takes the books in (LibraryViewModel.withMyPdfBooks); the folder picked with the system's picker
// (OpenDocumentTree, its permission kept). Its strings are desktop's.
package io.github.kdroidfilter.seforimapp.features.pdf

import io.github.kdroidfilter.seforimapp.android.ui.onboarding.DesktopStrings
import io.github.kdroidfilter.seforimlibrary.core.models.Book
import io.github.kdroidfilter.seforimlibrary.core.models.Category

// The ids of "הספרים שלי" in the book tree: the category and the row that adds a folder negative, as no book of the
// library has them, and the folders' categories further down, by their documents; a PDF book's positive and far above
// the library's (its tens of thousands), as the reading screen opens a book of a positive id only, and below the largest
// Int, as some code takes ids as Ints
internal const val MY_BOOKS_CATEGORY = -28L
internal const val MY_BOOKS_ADD = -29L
private const val PDF_BOOK_BASE = 2_100_000_000L
private const val FOLDER_CATEGORY_BASE = 1_000_000L

/** The book id of the PDF book [pdfId] (the user DB's ids start at 1). */
fun myBookId(pdfId: Long): Long = PDF_BOOK_BASE + pdfId

/** The PDF book a book id is, or null for another book. */
fun pdfIdOf(bookId: Long): Long? = (bookId - PDF_BOOK_BASE).takeIf { bookId > PDF_BOOK_BASE }

/** The id of the book tree's category for the folder [dir] of the user's, by its document: the same at every start. */
internal fun folderCategoryId(dir: PdfDir): Long = -(FOLDER_CATEGORY_BASE + (dir.key.hashCode().toLong() and Int.MAX_VALUE.toLong()))

/** The category "הספרים שלי", [title], last among the roots. */
internal fun myBooksCategory(title: String): Category = Category(id = MY_BOOKS_CATEGORY, title = title, order = Int.MAX_VALUE)

/** The category's own rows: the row that adds a folder, [add], first, then the books of [library]. */
internal fun myBooksRows(
    library: PdfLibrary,
    add: String,
): List<Book> = listOf(Book(id = MY_BOOKS_ADD, categoryId = MY_BOOKS_CATEGORY, sourceId = 0, title = add)) + library.books

// Desktop's strings (my_pdf_books, my_pdf_books_add)
internal const val MY_PDF_BOOKS = DesktopStrings.myPdfBooks
internal const val MY_PDF_BOOKS_ADD = DesktopStrings.myPdfBooksAdd
