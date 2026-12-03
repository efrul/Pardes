package io.github.kdroidfilter.seforimapp.features.settings.feedback

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long

/**
 * Pardes's feedback service (feedback-service/, a Cloudflare Worker), at [url], the build's FEEDBACK_URL, reached over
 * [http]: it takes the packages ([FeedbackPackage], in parts of at most [PART_BYTES]) and deletes what a sender sent. A
 * build without the address has none ([available] false): feedback is then only saved to files. A network failure is
 * an IOException; a refusal of the service a [FeedbackServiceProblem].
 */
class FeedbackService(
    private val http: FeedbackHttp,
    url: String?,
) {
    private val base: String? = url?.trim()?.trimEnd('/')?.takeIf { it.isNotEmpty() }

    val available: Boolean get() = base != null

    /** Sends a package's [json]; its id on the service. */
    suspend fun send(json: String): Long = answer(http.post("${address()}/v1/packages", json)).getValue("id").jsonPrimitive.long

    /** Deletes everything [sender] sent; how many packages there were. */
    suspend fun delete(sender: String): Int = answer(http.delete("${address()}/v1/senders/$sender")).getValue("deleted").jsonPrimitive.int

    private fun address(): String = checkNotNull(base) { "This build has no feedback service" }

    private fun answer(reply: FeedbackReply): JsonObject {
        val body = runCatching { Json.parseToJsonElement(reply.text).jsonObject }.getOrNull()
        if (!reply.success || body == null) {
            val reason = body?.get("error")?.jsonPrimitive?.contentOrNull ?: reply.description
            throw FeedbackServiceProblem(reply.status, reason)
        }
        return body
    }
}

/** The service's answer ([FeedbackHttp]): its HTTP [status], the status's [description] and its body's [text]. */
class FeedbackReply(
    val status: Int,
    val description: String,
    val text: String,
) {
    val success: Boolean get() = status in 200..299
}

/** The service's refusal, its HTTP [status] and its reason. Too many packages ([tooMany]) can be sent again later. */
class FeedbackServiceProblem(
    val status: Int,
    val reason: String,
) : Exception("$status $reason") {
    val tooMany: Boolean get() = status == 429
}
