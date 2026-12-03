@file:OptIn(ExperimentalSerializationApi::class)

package io.github.kdroidfilter.seforimapp.android.data

import android.util.Log
import io.github.kdroidfilter.seforimapp.core.catalog.CatalogAccess
import io.github.kdroidfilter.seforimlibrary.core.models.CatalogCategory
import io.github.kdroidfilter.seforimlibrary.core.models.PrecomputedCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.protobuf.ProtoBuf

/**
 * The installed library's catalog, as desktop's CatalogCache holds it: its tree, from catalog.pb or, for an older
 * library without it, from the database ([readCatalog]), and desktop's [CatalogAccess] over it, the titles and books of
 * the Home catalog's dropdowns ([load]).
 */
object LibraryCatalog {
    private val mutex = Mutex()

    @Volatile
    private var cached: Pair<String, CatalogAccess>? = null

    /** Desktop's catalog access to the installed library, built once per catalog: off the main thread. */
    suspend fun load(store: LibraryStore): CatalogAccess = mutex.withLock {
        val stamp = catalogStamp(store)
        cached?.takeIf { it.first == stamp }?.let { return@withLock it.second }
        val catalog = readCatalog(store)
        val access = CatalogAccess { catalog }.also { it.warm() }
        cached = stamp to access
        access
    }

    /** What tells the installed library's catalog apart from the one before it (an update, another library). */
    fun catalogStamp(store: LibraryStore): String =
        store.catalogFile.let { "${it.path}:${it.length()}:${it.lastModified()}" }

    /** The installed library's catalog tree: catalog.pb, or the database's tree without it. Read anew each call. */
    suspend fun readCatalog(store: LibraryStore): PrecomputedCatalog = withContext(Dispatchers.IO) {
        val catalogFile = store.catalogFile
        runCatching {
            if (catalogFile.isFile) ProtoBuf.decodeFromByteArray(PrecomputedCatalog.serializer(), catalogFile.readBytes()) else null
        }.onFailure { Log.w("LibraryCatalog", "catalog.pb", it) }.getOrNull() ?: fromDatabase(store)
    }

    /** The catalog tree of the database, for a library without catalog.pb: categories, then each one's books in order. */
    private suspend fun fromDatabase(store: LibraryStore): PrecomputedCatalog {
        val repo = store.repository()
        val books = store.catalogBooks()
        suspend fun category(id: Long, title: String, level: Int, parentId: Long?): CatalogCategory {
            val children = repo.getCategoryChildren(id).map { category(it.id, it.title, it.level, it.parentId) }
            return CatalogCategory(id, title, level, parentId, books[id].orEmpty(), children)
        }
        return PrecomputedCatalog(repo.getRootCategories().map { category(it.id, it.title, it.level, it.parentId) })
    }
}
