package io.github.kdroidfilter.seforimapp.features.search.semantic.pack

import io.github.kdroidfilter.seforimapp.features.search.semantic.OpenModelSpec
import kotlinx.coroutines.runBlocking
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class SemanticPackReleasesTest {
    @Test
    fun `the newest published pack is chosen, whatever library release it was built on`() {
        val releases =
            listOf(
                release("semantic-3-v3-20261012193827", draft = true),
                release("semantic-4-v3-20261012193827", prerelease = true),
                release("semantic-5-v4-20261201000000"),
                release("android-0.5.0-8"),
                release("semantic-2-v3-20261012193827"),
                release("semantic-1-v3-20261012193827"),
                // Its manifest not uploaded (yet)
                release("semantic-6-v3-20261012193827", manifest = false),
            )

        val chosen = SemanticPackReleases.select(releases, "20261012193827")

        assertEquals("semantic-5-v4-20261201000000", chosen?.tag)
        assertEquals(5, chosen?.pack)
        assertEquals(PART_BYTES * 2, chosen?.bundleBytes)
        assertEquals(chosen, SemanticPackReleases.select(releases, null))
        assertNull(SemanticPackReleases.select(releases.filter { it.tag.startsWith("android") }, "20261012193827"))
    }

    @Test
    fun `of a pack's builds, the installed library's is chosen, else the newest library's`() {
        val releases =
            listOf(
                release("semantic-5-v4-20261201000000"),
                release("semantic-5-v3-20261012193827"),
                release("semantic-5-v2-20261011223929"),
            )

        assertEquals("semantic-5-v3-20261012193827", SemanticPackReleases.select(releases, "20261012193827")?.tag)
        assertEquals("semantic-5-v4-20261201000000", SemanticPackReleases.select(releases, "20251116085948")?.tag)
        assertEquals("semantic-5-v4-20261201000000", SemanticPackReleases.select(releases, null)?.tag)
    }

    @Test
    fun `a pack whose model is of a format this app cannot read is not chosen`() {
        val newest = OpenModelSpec.NEWEST_FORMAT
        val releases =
            listOf(
                release("semantic-f${newest + 1}-7-v4-20261201000000"),
                release("semantic-f$newest-6-v4-20261201000000"),
                release("semantic-5-v4-20261201000000"),
            )

        assertEquals("semantic-f$newest-6-v4-20261201000000", SemanticPackReleases.select(releases, null)?.tag)
        assertEquals(6, SemanticPackReleases.select(releases, "20261201000000")?.pack)
        assertEquals("semantic-5-v4-20261201000000", SemanticPackReleases.select(releases - releases[1], null)?.tag)
        assertNull(SemanticPackReleases.select(releases.take(1), null))
    }

    @Test
    fun `a pack's manifest says what it holds, and one that can't be read says nothing`() {
        val pack = assertNotNull(SemanticPackReleases.select(listOf(release("semantic-3-v3-20261012193827")), null))
        val manifest = """{"formatVersion":1,"pack":3,"model":"student@test/pardes-clean-1","library":"v3-20261012193827","lines":7}"""

        val info = runBlocking { SemanticPackReleases { manifest }.infoOf(pack) }
        assertEquals(3 to 7L, info?.pack to info?.lines)
        assertNull(runBlocking { SemanticPackReleases { throw IOException("HTTP 404") }.infoOf(pack) })
    }

    @Test
    fun `a pack comes as a small update to one who holds the pack its manifest lists one from`() {
        val update = PackUpdate(6, "pardes-semantic.update-from-6.tar.zst", 15_638_201, "55ab")
        val listed = release("semantic-f2-7-v3-20261012193827", extra = listOf(update.file))
        val pack = assertNotNull(SemanticPackReleases.select(listOf(listed), null))
        val manifest =
            """{"formatVersion":1,"pack":7,"model":"joint@test","library":"v3-20261012193827","lines":7,"passageTable":true,""" +
                """"updates":[{"from":6,"file":"${update.file}","size":${update.size},"sha256":"${update.sha256}"}]}"""
        val releases = SemanticPackReleases { manifest }

        assertEquals(update, runBlocking { releases.updateOf(pack, installed = 6, model = "joint@test") })
        // Another pack in use, or the same number of another model: the pack whole
        assertNull(runBlocking { releases.updateOf(pack, installed = 5, model = "joint@test") })
        assertNull(runBlocking { releases.updateOf(pack, installed = 6, model = "student@test/pardes-clean-1") })
        // The release without the update's file, a manifest that lists none, and one that can't be read
        val without = assertNotNull(SemanticPackReleases.select(listOf(release("semantic-f2-7-v3-20261012193827")), null))
        assertNull(runBlocking { releases.updateOf(without, installed = 6, model = "joint@test") })
        val plain = """{"formatVersion":1,"pack":7,"model":"joint@test","library":"v3-20261012193827","lines":7}"""
        assertNull(runBlocking { SemanticPackReleases { plain }.updateOf(pack, installed = 6, model = "joint@test") })
        assertNull(runBlocking { SemanticPackReleases { throw IOException("HTTP 404") }.updateOf(pack, 6, "joint@test") })
        // The update is not counted in what the pack whole downloads
        assertEquals(PART_BYTES * 2, pack.bundleBytes)
    }

    @Test
    fun `the API's list is read, and the site's when the API can't be`() {
        val api =
            """[{"tag_name":"semantic-2-v3-20261012193827","draft":false,"prerelease":false,"html_url":"page",""" +
                """"author":{"login":"efrul"},"assets":[{"name":"${SemanticPack.MANIFEST_NAME}","size":900,""" +
                """"browser_download_url":"https://example/m","download_count":3}]}]"""
        val site = """{"generated_at":"2026-10-28T00:00:00Z","releases":$api}"""

        val fromApi = runBlocking { SemanticPackReleases { url -> if (url == SemanticPackReleases.API_URL) api else error(url) }.list() }
        val fromSite =
            runBlocking {
                SemanticPackReleases { url -> if (url == SemanticPackReleases.SITE_URL) site else throw IOException("HTTP 403") }.list()
            }

        assertEquals(fromApi, fromSite)
        val assets = fromApi.single().assets
        assertEquals(listOf("https://example/m"), assets.map { it.url })
        assertFailsWith<IOException> { runBlocking { SemanticPackReleases { throw IOException("offline") }.list() } }
    }

    @Test
    fun `a tag says its pack, its library release and its model's format, and a library release is the same in release_info`() {
        assertEquals(SemanticPack.Tag(2, "v3-20261012193827"), SemanticPack.parseTag("semantic-2-v3-20261012193827"))
        assertNull(SemanticPack.parseTag("desktop-1.0.0-3"))
        assertEquals(SemanticPack.Tag(6, "v3-20261012193827", format = 2), SemanticPack.parseTag("semantic-f2-6-v3-20261012193827"))
        assertNull(SemanticPack.parseTag("semantic-f-6-v3-20261012193827"))
        // The tag as the apps from before format 2 read it: a pack of that format is none to them
        assertNull(Regex("""^semantic-(\d+)-(.+)$""").matchEntire("semantic-f2-6-v3-20261012193827"))
        assertEquals(true, SemanticPack.sameLibrary("v3-20261012193827", "20261012193827\n"))
        assertEquals(false, SemanticPack.sameLibrary("v3-20261012193827", "20261111000000"))
    }

    private fun release(
        tag: String,
        draft: Boolean = false,
        prerelease: Boolean = false,
        manifest: Boolean = true,
        extra: List<String> = emptyList(),
    ) = SemanticPackReleases.Release(
        tag = tag,
        draft = draft,
        prerelease = prerelease,
        assets =
            listOfNotNull(
                SemanticPackReleases.Asset("${SemanticPack.BUNDLE_NAME}.part01", PART_BYTES, "u1"),
                SemanticPackReleases.Asset("${SemanticPack.BUNDLE_NAME}.part02", PART_BYTES, "u2"),
                SemanticPackReleases.Asset(SemanticPack.MODEL_ZIP, PART_BYTES, "u3"),
                if (manifest) SemanticPackReleases.Asset(SemanticPack.MANIFEST_NAME, 900, "u4") else null,
            ) + extra.map { SemanticPackReleases.Asset(it, PART_BYTES, "u-$it") },
    )

    private companion object {
        const val PART_BYTES = 1_000L
    }
}
