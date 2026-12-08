// Android's side of Pardes desktop's features/settings/feedback/FeedbackHttp.kt (the feedback service's calls over the
// app's Ktor client), for its FeedbackService.kt, which Android compiles as it is: the same class, in the same package,
// over Android's own HttpURLConnection, with the app's user agent.
package io.github.kdroidfilter.seforimapp.features.settings.feedback

import io.github.kdroidfilter.seforimapp.branding.BrandInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URI

/** The feedback service's two calls ([FeedbackService]), off the UI thread. */
class FeedbackHttp {
    /** Posts [json] to [url]. */
    suspend fun post(
        url: String,
        json: String,
    ): FeedbackReply = call("POST", url, json)

    suspend fun delete(url: String): FeedbackReply = call("DELETE", url, null)

    // [method] at [url], with [body] as JSON
    private suspend fun call(
        method: String,
        url: String,
        body: String?,
    ): FeedbackReply =
        withContext(Dispatchers.IO) {
            val connection = URI(url).toURL().openConnection() as HttpURLConnection
            try {
                connection.requestMethod = method
                connection.connectTimeout = TIMEOUT_MS
                connection.readTimeout = TIMEOUT_MS
                connection.setRequestProperty("User-Agent", BrandInfo.USER_AGENT)
                if (body != null) {
                    connection.doOutput = true
                    connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                }
                val status = connection.responseCode
                val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                FeedbackReply(status, connection.responseMessage.orEmpty(), text)
            } finally {
                connection.disconnect()
            }
        }

    private companion object {
        const val TIMEOUT_MS = 30_000
    }
}
