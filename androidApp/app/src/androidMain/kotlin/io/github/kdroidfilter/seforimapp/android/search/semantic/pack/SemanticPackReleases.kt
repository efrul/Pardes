// Android variant of Pardes desktop's SeforimApp/src/jvmMain/.../features/search/semantic/pack/SemanticPackReleases.kt,
// same package and names. Changes, marked "Android:": the lists are read with Android's HttpURLConnection and the app's
// user agent (desktop's HttpsConnectionFactory and BrandInfo). Its logger is desktop's, on android.util.Log
// (logger/Logger.kt); desktop's ReleaseLists is compiled unchanged.
package io.github.kdroidfilter.seforimapp.features.search.semantic.pack

import io.github.kdroidfilter.seforimapp.android.data.USER_AGENT
import io.github.kdroidfilter.seforimapp.core.coroutines.runSuspendCatching
import io.github.kdroidfilter.seforimapp.features.search.semantic.OpenModelSpec
import io.github.kdroidfilter.seforimapp.features.settings.downloads.ReleaseLists
import io.github.kdroidfilter.seforimapp.logger.warnln
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * The semantic packs released in [SemanticPack.REPOSITORY]: the GitHub API's release list, or when it can't be reached
 * (60 calls an hour per IP, often shared behind a filtering proxy, and some filters block api.github.com) the copy the
 * site writes at every deploy (`semantic.json`, .github/workflows/android-site.yml), in the API's shape.
 */
class SemanticPackReleases(
    // The lists as read lately, shared with the daf view's layouts (ReleaseLists)
    private val fetchText: suspend (url: String) -> String = { url -> ReleaseLists.text(url, ::get) },
) {
    @Serializable
    data class Release(
        @SerialName("tag_name") val tag: String,
        val draft: Boolean = false,
        val prerelease: Boolean = false,
        @SerialName("html_url") val page: String? = null,
        val assets: List<Asset> = emptyList(),
    )

    @Serializable
    data class Asset(
        val name: String,
        val size: Long,
        @SerialName("browser_download_url") val url: String,
    )

    @Serializable
    private data class SiteList(
        val releases: List<Release> = emptyList(),
    )

    /** A pack the app can download: its release, and its files by name. */
    data class Available(
        val tag: String,
        val pack: Int,
        val library: String,
        val page: String?,
        val assets: Map<String, Asset>,
    ) {
        /** The bundle's size, the files the app downloads (the manifest's, before it is read). */
        val bundleBytes: Long
            get() = assets.values.filter { SemanticPack.isBundleFile(it.name) && it.name != SemanticPack.MANIFEST_NAME }.sumOf { it.size }
    }

    /**
     * The newest pack this app reads ([OpenModelSpec.NEWEST_FORMAT]), or null when none is out yet: the highest number,
     * and of that pack's builds, the one made on the library release [library] (release_info.txt) when there is one, else
     * the one on the newest library. A pack works on every library release: SeforimLibrary keeps a line's id from release
     * to release (its DELTA_UPDATE_WORKFLOW.md), so an index built on another release lacks only the lines changed in
     * between.
     */
    suspend fun newest(library: String?): Available? = select(list(), library)

    /** What [pack]'s manifest says it holds ([PackInfo]), or null when it can't be read or says nothing of it. */
    suspend fun infoOf(pack: Available): PackInfo? =
        pack.assets[SemanticPack.MANIFEST_NAME]?.let { manifest ->
            runSuspendCatching { PackInfo.parseOrNull(fetchText(manifest.url)) }.getOrNull()
        }

    /**
     * The small update that makes the pack [installed], of the model [model], the pack [pack]; null when its manifest
     * lists none from that pack, when [pack] is of another model, or when the release lacks the update's file.
     */
    suspend fun updateOf(
        pack: Available,
        installed: Int,
        model: String,
    ): PackUpdate? {
        val manifest = pack.assets[SemanticPack.MANIFEST_NAME] ?: return null
        val text = runSuspendCatching { fetchText(manifest.url) }.getOrNull() ?: return null
        if (PackInfo.parseOrNull(text)?.model != model) return null
        return PackUpdate.listed(text).firstOrNull { it.from == installed && it.file in pack.assets }
    }

    /**
     * The releases of the repository, newest first: the API's, else the site's copy [siteUrl] (the semantic packs' by
     * default; Sefaria's data has its own, SefariaPack); throws IOException when neither list can be read.
     */
    suspend fun list(siteUrl: String = SITE_URL): List<Release> =
        runSuspendCatching { json.decodeFromString(ListSerializer(Release.serializer()), fetchText(API_URL)) }
            .getOrElse { apiError ->
                warnln { "[SemanticPackReleases] $API_URL: ${apiError.message}; trying $siteUrl" }
                runSuspendCatching { json.decodeFromString(SiteList.serializer(), fetchText(siteUrl)).releases }
                    .getOrElse { throw IOException("Neither $API_URL nor $siteUrl could be read: ${it.message}", apiError) }
            }

    companion object {
        const val API_URL = "https://api.github.com/repos/${SemanticPack.REPOSITORY}/releases?per_page=100"
        const val SITE_URL = "https://efrul.github.io/Pardes/semantic.json"
        const val RELEASES_PAGE = "https://github.com/${SemanticPack.REPOSITORY}/releases"

        private val json = Json { ignoreUnknownKeys = true }

        /** Of [releases], the published pack with its manifest that [newest] takes for the library [library]. */
        fun select(
            releases: List<Release>,
            library: String?,
        ): Available? =
            releases
                .asSequence()
                .filter { !it.draft && !it.prerelease }
                .mapNotNull { release ->
                    SemanticPack.parseTag(release.tag)?.takeIf { it.format <= OpenModelSpec.NEWEST_FORMAT }?.let { tag ->
                        Available(release.tag, tag.pack, tag.library, release.page, release.assets.associateBy { it.name })
                    }
                }.filter { SemanticPack.MANIFEST_NAME in it.assets }
                .maxWithOrNull(
                    compareBy<Available>(
                        { it.pack },
                        { library != null && SemanticPack.sameLibrary(it.library, library) },
                        { SemanticPack.libraryKey(it.library) },
                    ),
                )

        private suspend fun get(url: String): String =
            withContext(Dispatchers.IO) {
                // Android: HttpURLConnection, with the app's user agent
                val connection = URL(url).openConnection() as HttpURLConnection
                connection.setRequestProperty("Accept", "application/vnd.github+json")
                connection.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                connection.setRequestProperty("User-Agent", USER_AGENT)
                connection.connectTimeout = 15_000
                connection.readTimeout = 30_000
                try {
                    val code = connection.responseCode
                    if (code != HttpURLConnection.HTTP_OK) throw IOException("HTTP $code")
                    connection.inputStream.use { it.readBytes().decodeToString() }
                } finally {
                    connection.disconnect()
                }
            }
    }
}
