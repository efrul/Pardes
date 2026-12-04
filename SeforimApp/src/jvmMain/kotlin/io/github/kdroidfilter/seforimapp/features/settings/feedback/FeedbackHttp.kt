package io.github.kdroidfilter.seforimapp.features.settings.feedback

import io.github.kdroidfilter.seforimapp.core.coroutines.runSuspendCatching
import io.ktor.client.HttpClient
import io.ktor.client.request.delete
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.content.TextContent

/**
 * The feedback service's two calls ([FeedbackService]), over the app's Ktor [client]. Kept apart from FeedbackService,
 * which Pardes for Android compiles as it is, with a connection of its own.
 */
class FeedbackHttp(
    private val client: HttpClient,
) {
    /** Posts [json] to [url]. */
    suspend fun post(
        url: String,
        json: String,
    ): FeedbackReply = reply(client.post(url) { setBody(TextContent(json, ContentType.Application.Json)) })

    suspend fun delete(url: String): FeedbackReply = reply(client.delete(url))

    // A body that cannot be read is no answer: the service's status says why
    private suspend fun reply(response: HttpResponse): FeedbackReply =
        FeedbackReply(response.status.value, response.status.description, runSuspendCatching { response.bodyAsText() }.getOrDefault(""))
}
