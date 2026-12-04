package io.github.kdroidfilter.seforimapp.features.pdf

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.LruCache
import io.legere.pdfiumandroid.PdfDocument
import io.legere.pdfiumandroid.PdfiumCore
import io.legere.pdfiumandroid.api.Bookmark
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.withContext

// Pardes for Android: PDFium for Pardes desktop's PDF books (requests 28, 45, 48 and 52 of its stages 2 and 3), through
// PdfiumAndroidKt, where desktop has Nucleus's binding (a page drawn, its text's layout) and calls of its own (the
// bookmarks: PdfiumCalls, PdfOutlines): a PDF opened from its document, its pages' sizes read at once without loading
// them, a page drawn into a bitmap at a width, its bookmarks and a page's characters with their boxes.

/** PDFium's calls for the PDF books, on one thread at a time, as desktop's (PdfiumCalls.dispatcher). */
internal object Pdfium {
    val dispatcher: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(1)

    /** Where a book is opened for its screen and let go once the screen is gone (its calls go to [dispatcher]). */
    val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @Volatile private var core: PdfiumCore? = null

    /** The one core, made once (it loads PDFium's libraries). */
    fun core(context: Context): PdfiumCore = core ?: PdfiumCore(context.applicationContext).also { core = it }
}

/**
 * A PDF book opened by PDFium: its [pageCount], each page's size in points ([pageSize]), a page drawn [render] pixels
 * wide (kept in a cache of [CACHE_BYTES] at most, as desktop's binding keeps its drawn pages), its bookmarks
 * ([outline]) and a page's characters ([chars]). Every call on [Pdfium.dispatcher]; [close] lets the file go.
 */
internal class PdfiumReader private constructor(
    private val file: ParcelFileDescriptor,
    private val doc: PdfDocument,
    /** Each page's width and height in points. */
    private val sizes: List<Pair<Float, Float>>,
) {
    val pageCount: Int get() = sizes.size

    private val drawn =
        object : LruCache<Long, Bitmap>(CACHE_BYTES) {
            override fun sizeOf(
                key: Long,
                value: Bitmap,
            ): Int = value.byteCount
        }

    @Volatile private var closed = false

    /** The page [index]'s width and height in points; null for none. */
    fun pageSize(index: Int): Pair<Float, Float>? = sizes.getOrNull(index)?.takeIf { it.first > 0f && it.second > 0f }

    /** The page [index] drawn [width] pixels wide (and as high as its proportions); null when it cannot be. */
    suspend fun render(
        index: Int,
        width: Int,
    ): Bitmap? {
        val (pageWidth, pageHeight) = pageSize(index) ?: return null
        if (width <= 0) return null
        val key = index.toLong() shl Int.SIZE_BITS or width.toLong()
        drawn.get(key)?.let { return it }
        return withContext(Pdfium.dispatcher) {
            if (closed) return@withContext null
            drawn.get(key) ?: runCatching {
                val height = (width * pageHeight / pageWidth).toInt().coerceIn(1, width * MOST_TALL)
                val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                val page = checkNotNull(doc.openPage(index))
                page.use { it.renderPageBitmap(bitmap, 0, 0, width, height, renderAnnot = true) }
                bitmap
            }.getOrNull()?.also { drawn.put(key, it) }
        }
    }

    /** The book's own contents (its bookmarks), empty when it has none or they cannot be read. */
    suspend fun outline(): List<PdfOutlineEntry> =
        withContext(Pdfium.dispatcher) {
            if (closed) return@withContext emptyList()
            runCatching { entries(doc.getTableOfContents(), depth = 0, seen = intArrayOf(0)) }.getOrDefault(emptyList())
        }

    // A malformed file's bookmarks may be many more than any book's contents, or nested past any book's, as desktop
    private fun entries(
        bookmarks: List<Bookmark>,
        depth: Int,
        seen: IntArray,
    ): List<PdfOutlineEntry> {
        if (depth >= MAX_DEPTH) return emptyList()
        val out = ArrayList<PdfOutlineEntry>()
        for (bookmark in bookmarks) {
            if (++seen[0] > MAX_ENTRIES) break
            val page = bookmark.pageIdx.toInt().takeIf { it in 0 until pageCount }
            out += PdfOutlineEntry(bookmark.title.orEmpty().replace(SPACES, " ").trim(), page, entries(bookmark.children, depth + 1, seen))
        }
        return out
    }

    /** The page [index]'s characters and their boxes, as desktop reads them ([PageChars]); null when it cannot be read. */
    suspend fun chars(index: Int): PageChars? {
        val (width, height) = pageSize(index) ?: return null
        return withContext(Pdfium.dispatcher) {
            if (closed) return@withContext null
            runCatching {
                checkNotNull(doc.openPage(index)).use { page ->
                    page.openTextPage().use { text ->
                        val count = text.textPageCountChars().coerceAtLeast(0)
                        val codes = IntArray(count) { text.textPageGetUnicode(it).code }
                        val boxes = FloatArray(count * 4)
                        for (i in 0 until count) {
                            val box = text.textPageGetCharBox(i) ?: continue
                            boxes[i * 4] = box.left
                            boxes[i * 4 + 1] = box.bottom
                            boxes[i * 4 + 2] = box.right
                            boxes[i * 4 + 3] = box.top
                        }
                        ReadChars(count, width, height, codes, boxes)
                    }
                }
            }.getOrNull()
        }
    }

    /** Lets the file go, once the calls asked before it are done. */
    suspend fun close() {
        withContext(Pdfium.dispatcher) {
            if (closed) return@withContext
            closed = true
            drawn.evictAll()
            runCatching { doc.close() }
            runCatching { file.close() }
        }
    }

    // A page's characters as read, a box each in points from the page's bottom left
    private class ReadChars(
        override val count: Int,
        override val width: Float,
        override val height: Float,
        private val codes: IntArray,
        private val boxes: FloatArray,
    ) : PageChars {
        override fun codepoint(i: Int) = codes[i]

        override fun left(i: Int) = boxes[i * 4]

        override fun bottom(i: Int) = boxes[i * 4 + 1]

        override fun right(i: Int) = boxes[i * 4 + 2]

        override fun top(i: Int) = boxes[i * 4 + 3]
    }

    companion object {
        /** The memory drawn pages are kept in: a fifth of the app's, 96 MB at most. */
        private val CACHE_BYTES = (Runtime.getRuntime().maxMemory() / 5).coerceAtMost(96L * 1024 * 1024).toInt()

        // A page at most this many times as tall as it is wide: a malformed size draws no endless bitmap
        private const val MOST_TALL = 4

        // PDFium's sizes at 72 dots an inch are points
        private const val POINTS_DPI = 72

        private const val MAX_ENTRIES = 20_000
        private const val MAX_DEPTH = 64
        private val SPACES = Regex("\\s+")

        /** The PDF [uri] opened by PDFium; fails when it cannot be (a missing file, a damaged one, PDFium not loaded). */
        suspend fun open(
            context: Context,
            uri: Uri,
        ): PdfiumReader =
            withContext(Pdfium.dispatcher) {
                val file = checkNotNull(context.contentResolver.openFileDescriptor(uri, "r")) { "No file at $uri" }
                try {
                    val doc = Pdfium.core(context).newDocument(file)
                    val sizes = doc.getPageSizes(POINTS_DPI).map { it.width.toFloat() to it.height.toFloat() }
                    PdfiumReader(file, doc, sizes)
                } catch (e: Throwable) {
                    runCatching { file.close() }
                    throw e
                }
            }
    }
}
