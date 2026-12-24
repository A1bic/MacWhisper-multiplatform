package ru.kovalenko.whisper

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.timeout
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.forms.formData
import io.ktor.client.request.forms.submitFormWithBinaryData
import io.ktor.client.statement.bodyAsText
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import ru.kovalenko.dto.EngineDto
import ru.kovalenko.errors.ProviderException
import ru.kovalenko.whisper.models.WhisperResponse
import kotlin.coroutines.cancellation.CancellationException

class WhisperClient(
    private val http: HttpClient,
    private val requestTimeoutMs: Long = 300_000,
) {
    suspend fun transcribe(
        engine: EngineDto,
        audio: ByteArray,
        fileName: String,
        mimeType: String,
        language: String?,
    ): WhisperResponse {
        val response =
            try {
                http.submitFormWithBinaryData(
                    url = engine.baseUrl.trimEnd('/') + "/audio/transcriptions",
                    formData =
                        formData {
                            append("model", engine.model)
                            append("response_format", "verbose_json")
                            append("timestamp_granularities[]", "segment")
                            if (language != null) append("language", language)
                            append(
                                "file",
                                audio,
                                Headers.build {
                                    append(HttpHeaders.ContentType, mimeType)
                                    append(HttpHeaders.ContentDisposition, "filename=\"$fileName\"")
                                },
                            )
                        },
                ) {
                    bearerAuth(engine.apiKey)
                    timeout { requestTimeoutMillis = requestTimeoutMs }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                throw ProviderException.Retryable("Transcribe service unreachable: ${e::class.simpleName}")
            }
        if (!response.status.isSuccess()) {
            val status = response.status.value
            val message = "Transcribe service responded $status: ${response.bodyAsText().take(500)}"
            if (status == 429 || status >= 500) throw ProviderException.Retryable(message)
            throw ProviderException.Permanent(message)
        }
        return response.body()
    }
}
