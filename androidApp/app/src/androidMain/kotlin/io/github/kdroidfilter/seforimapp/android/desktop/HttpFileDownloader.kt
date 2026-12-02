// Android's side of desktop's features/onboarding/download/HttpFileDownloader.kt (Zayit's, which reads past a resumed
// download's first bytes with Java 12's skipNBytes and writes a sha256 with Java 17's HexFormat, neither on Android 8),
// for Pardes desktop's files that Android compiles as they are (DafDownloads): the same class, in the same package, with
// Android's own downloads, which do not resume.
package io.github.kdroidfilter.seforimapp.features.onboarding.download

import io.github.kdroidfilter.seforimapp.branding.BrandInfo
import io.github.kdroidfilter.seforimapp.network.HttpsConnectionFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.security.MessageDigest

/** HTTP downloads of a release's files, checked by their size and sha256. */
internal class HttpFileDownloader {
    /** [url]'s text. */
    suspend fun downloadText(url: String): String =
        withContext(Dispatchers.IO) {
            val connection = open(url)
            try {
                connection.inputStream.use { it.readBytes().decodeToString() }
            } finally {
                connection.disconnect()
            }
        }

    /** [url] written to [dest], its bytes told to [onBytes] as they come, its [size] and [sha256] checked at its end. */
    suspend fun download(
        url: String,
        dest: File,
        size: Long,
        sha256: String?,
        onBytes: (readSoFar: Long) -> Unit = {},
    ) {
        withContext(Dispatchers.IO) {
            val connection = open(url)
            val digest = sha256?.let { MessageDigest.getInstance("SHA-256") }
            var read = 0L
            try {
                connection.inputStream.use { input ->
                    dest.outputStream().use { output ->
                        val buffer = ByteArray(BUFFER_SIZE)
                        while (true) {
                            ensureActive()
                            val n = input.read(buffer)
                            if (n < 0) break
                            output.write(buffer, 0, n)
                            digest?.update(buffer, 0, n)
                            read += n
                            onBytes(read)
                        }
                    }
                }
            } finally {
                connection.disconnect()
            }
            if (read != size) throw IOException("${dest.name}: $read bytes, the manifest says $size")
            val actual = digest?.digest()?.toHexString()
            if (actual != null && !actual.equals(sha256, ignoreCase = true)) throw IOException("${dest.name}: not the manifest's file")
        }
    }

    private fun open(url: String): HttpURLConnection {
        val connection =
            HttpsConnectionFactory.openConnection(url) {
                setRequestProperty("User-Agent", BrandInfo.USER_AGENT)
                connectTimeout = 15_000
                readTimeout = 60_000
            }
        val code = connection.responseCode
        if (code != HttpURLConnection.HTTP_OK) {
            connection.disconnect()
            throw IOException("HTTP $code")
        }
        return connection
    }

    private companion object {
        const val BUFFER_SIZE = 64 * 1024
    }
}
