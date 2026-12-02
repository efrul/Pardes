package io.github.kdroidfilter.seforimapp.features.search.semantic.pack

import io.github.kdroidfilter.seforimapp.features.onboarding.extract.BundleParts
import io.github.kdroidfilter.seforimapp.features.search.semantic.IndependentSemanticSearch
import io.github.kdroidfilter.seforimapp.features.search.semantic.VectorIndexBuilder
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * A pack of Pardes's semantic search: the open model (`pardes-model/`) and the vector index of one library release
 * (`pardes.vec.lucene/`), the two folders the search looks for next to the library (IndependentSemanticSearch).
 * `.github/workflows/semantic-release.yml` releases each pack in [REPOSITORY] as `semantic-<pack>-<library>`, never as
 * the Latest (docs/SEMANTIC_PLAN.md), in SeforimLibrary's bundle format ([BUNDLE_NAME], or its `.partNN` files, and
 * [MANIFEST_NAME], which also says what the pack holds: [PackInfo]) and as two zips to install by hand. The app installs
 * either ([SemanticPackInstaller]), at the next start ([PendingSemanticPack]). A pack that differs from an earlier one
 * by files of its model alone also comes as a small update from it ([PackUpdate]), which the app takes in place of the
 * bundle when that pack is the one in use.
 */
object SemanticPack {
    const val REPOSITORY = "efrul/Pardes"
    const val BUNDLE_NAME = "pardes-semantic.tar.zst"
    val MANIFEST_NAME = BundleParts.manifestNameFor(BUNDLE_NAME)
    const val MODEL_ZIP = "pardes-model.zip"
    const val INDEX_ZIP = "pardes.vec.lucene.zip"
    const val MODEL_DIR = IndependentSemanticSearch.OPEN_MODEL_DIR_NAME
    const val INDEX_DIR = VectorIndexBuilder.DIR_NAME

    /** The two folders of a pack, always put in place together: a model and an index of two packs don't work together. */
    val FOLDERS = listOf(MODEL_DIR, INDEX_DIR)

    /** What the manifest says of the installed pack ([PackInfo]), kept in its model's folder. */
    const val INFO_NAME = "pardes-pack.json"

    /** A small update's description, the first file in it: the [PackInfo] of the pack it makes, and [PackUpdate.Described]. */
    const val UPDATE_INFO_NAME = "pardes-update.json"

    // `semantic-<pack>-<library>`, and `semantic-f<format>-<pack>-<library>` for a model past format 1: an app from
    // before that format knows the first form alone, so it never downloads a pack it cannot read
    private val TAG = Regex("""^semantic-(?:f(\d+)-)?(\d+)-(.+)$""")

    /** A pack's release tag: its number, its library release, and its model's format (pardes-model.json's). */
    data class Tag(
        val pack: Int,
        val library: String,
        val format: Int = 1,
    )

    fun parseTag(tag: String): Tag? =
        TAG.matchEntire(tag)?.destructured?.let { (format, pack, library) ->
            pack.toIntOrNull()?.let { number -> format.ifEmpty { "1" }.toIntOrNull()?.let { Tag(number, library, it) } }
        }

    /**
     * A library release as packs name it (`v3-20261012193827`, SeforimLibrary's tag) and as the library does
     * (`20261012193827` in release_info.txt, which the library's delta updates leave as it is): its time, the last part.
     */
    fun libraryKey(release: String): String = release.trim().substringAfterLast('-').removePrefix("v")

    fun sameLibrary(
        a: String,
        b: String,
    ): Boolean = libraryKey(a) == libraryKey(b)

    /** A file of the bundle: the bundle itself, one of its parts or its manifest. */
    fun isBundleFile(name: String): Boolean =
        name.equals(BUNDLE_NAME, ignoreCase = true) ||
            name.equals(MANIFEST_NAME, ignoreCase = true) ||
            (BundleParts.isPart(name) && name.startsWith("$BUNDLE_NAME.part", ignoreCase = true))
}

/** What a pack holds, as its manifest says (pardes-semantic/package_pack.py), beyond BundleManifest's files. */
@Serializable
data class PackInfo(
    val pack: Int,
    val model: String,
    val dimension: Int? = null,
    val library: String,
    val lines: Long? = null,
) {
    fun toJson(): String = json.encodeToString(serializer(), this)

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        /** The pack fields of a manifest (or of [SemanticPack.INFO_NAME]), or null when it has none. */
        fun parseOrNull(text: String): PackInfo? = runCatching { json.decodeFromString(serializer(), text) }.getOrNull()
    }
}

/**
 * A small update of a pack, as the pack's manifest lists it (pardes-semantic/package_pack.py, --update-from): the file
 * that makes the pack [from], installed, the manifest's pack. It holds its own description
 * ([SemanticPack.UPDATE_INFO_NAME]), then the files of the model's folder that the pack [from] lacks or holds otherwise;
 * the index is the same in both, and stays as installed.
 */
@Serializable
data class PackUpdate(
    val from: Int,
    val file: String,
    val size: Long,
    val sha256: String,
) {
    /** What an update says of itself, beside the pack it makes: the pack it is for, and that pack's files that are gone. */
    @Serializable
    data class Described(
        val from: Int,
        val removed: List<String> = emptyList(),
    )

    @Serializable
    private data class Listed(
        val updates: List<PackUpdate> = emptyList(),
    )

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        /** The updates the manifest [text] lists: none when it lists none, or can't be read. */
        fun listed(text: String): List<PackUpdate> =
            runCatching { json.decodeFromString(Listed.serializer(), text).updates }.getOrDefault(emptyList())

        /** What an update's description [text] says ([Described]), or null when it is not one. */
        fun describedOrNull(text: String): Described? = runCatching { json.decodeFromString(Described.serializer(), text) }.getOrNull()
    }
}
