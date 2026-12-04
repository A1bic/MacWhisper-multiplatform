package ru.kovalenko.chat

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.timeout
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import ru.kovalenko.chat.models.ChatCompletionRequest
import ru.kovalenko.chat.models.ChatCompletionResponse
import ru.kovalenko.chat.models.ChatMessage
import ru.kovalenko.dto.ChatEngineDto
import ru.kovalenko.errors.ProviderException
import kotlin.coroutines.cancellation.CancellationException

class ChatClient(
    private val http: HttpClient,
    private val requestTimeoutMs: Long = 60_000,
) {
    suspend fun complete(
        engine: ChatEngineDto,
        system: String,
        user: String,
    ): String {
        val response =
            try {
                http.post(engine.baseUrl.trimEnd('/') + "/chat/completions") {
                    contentType(ContentType.Application.Json)
                    bearerAuth(engine.apiKey)
                    timeout { requestTimeoutMillis = requestTimeoutMs }
                    setBody(
                        ChatCompletionRequest(
                            model = engine.model,
                            messages =
                                listOf(
                                    ChatMessage("system", system),
                                    ChatMessage("user", user),
                                ),
                        ),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                throw ProviderException.Retryable("Chat service unreachable: ${e::class.simpleName}")
            }
        if (!response.status.isSuccess()) {
            val status = response.status.value
            val message = "Chat service responded $status: ${response.bodyAsText().take(500)}"
            if (status == 429 || status >= 500) throw ProviderException.Retryable(message)
            throw ProviderException.Permanent(message)
        }
        val body: ChatCompletionResponse = response.body()
        return body.choices
            .firstOrNull()
            ?.message
            ?.content ?: ""
    }
}
