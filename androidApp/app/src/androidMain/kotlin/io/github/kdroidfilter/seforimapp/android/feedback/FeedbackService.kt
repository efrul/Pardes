// Android variant of Pardes desktop's SeforimApp/src/jvmMain/.../features/settings/feedback/FeedbackService.kt
// (193ede83), same package and names, word for word but for the network: Android's own HttpURLConnection, with the app's
// user agent, where desktop has its Ktor client. The service, its address (the build's FEEDBACK_URL), its two calls and
// its answers are desktop's.
package io.github.kdroidfilter.seforimapp.features.settings.feedback

import io.github.kdroidfilter.seforimapp.android.data.USER_AGENT
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import java.net.HttpURLConnection
import java.net.URL

/**
 * Pardes's feedback service (feedback-service/, a Cloudflare Worker), at [url], the build's FEEDBACK_URL: it takes the
 * packages ([FeedbackPackage], in parts of at most [PART_BYTES]) and deletes what a sender sent. A build without the
 * address has none ([available] false): feedback is then only saved to files. A network failure is an IOException; a
 * refusal of the service a [FeedbackServiceProblem].
 */
class FeedbackService(
    url: String?,
) {
    private val base: String? = url?.trim()?.trimEnd('/')?.takeIf { it.isNotEmpty() }

    val available: Boolean get() = base != null

    /** Sends a package's [json]; its id on the service. */
    suspend fun send(json: String): Long = answer(call("POST", "${address()}/v1/packages", json)).getValue("id").jsonPrimitive.long

    /** Deletes everything [sender] sent; how many packages there were. */
    suspend fun delete(sender: String): Int =
        answer(call("DELETE", "${address()}/v1/senders/$sender", null)).getValue("deleted").jsonPrimitive.int

    private fun address(): String = checkNotNull(base) { "This build has no feedback service" }

    // The service's status, its reason and its body, for [method] at [url] with [body] as JSON
    private suspend fun call(
        method: String,
        url: String,
        body: String?,
    ): Triple<Int, String, String> =
        withContext(Dispatchers.IO) {
            val connection = URL(url).openConnection() as HttpURLConnection
            try {
                connection.requestMethod = method
                connection.connectTimeout = TIMEOUT_MS
                connection.readTimeout = TIMEOUT_MS
                connection.setRequestProperty("User-Agent", USER_AGENT)
                if (body != null) {
                    connection.doOutput = true
                    connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                }
                val status = connection.responseCode
                val stream = if (status in SUCCESS) connection.inputStream else connection.errorStream
                val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                Triple(status, connection.responseMessage.orEmpty(), text)
            } finally {
                connection.disconnect()
            }
        }

    private fun answer(response: Triple<Int, String, String>): JsonObject {
        val (status, description, text) = response
        val body = runCatching { Json.parseToJsonElement(text).jsonObject }.getOrNull()
        if (status !in SUCCESS || body == null) {
            val reason = body?.get("error")?.jsonPrimitive?.contentOrNull ?: description
            throw FeedbackServiceProblem(status, reason)
        }
        return body
    }

    private companion object {
        val SUCCESS = 200..299
        const val TIMEOUT_MS = 30_000
    }
}

/** The service's refusal, its HTTP [status] and its reason. Too many packages ([tooMany]) can be sent again later. */
class FeedbackServiceProblem(
    val status: Int,
    val reason: String,
) : Exception("$status $reason") {
    val tooMany: Boolean get() = status == 429
}
