package ru.kovalenko.client.data

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.DefaultRequest
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.patch
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.forms.formData
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.io.IOException

class ApiClient(
    private val settingsStore: SettingsStore,
    private val tokenStore: TokenStore,
) {
    private val refreshMutex = Mutex()

    private val client by lazy {
        HttpClient {
            expectSuccess = false
            install(ContentNegotiation) { json(appJson) }
            install(DefaultRequest) {
                tokenStore.accessToken?.let { header(HttpHeaders.Authorization, "Bearer $it") }
            }
            install(HttpTimeout) {
                requestTimeoutMillis = 120_000
                connectTimeoutMillis = 15_000
                socketTimeoutMillis = 120_000
            }
        }
    }

    private val baseUrl: String
        get() = settingsStore.load().serverUrl.trimEnd('/')

    // Авторизация

    suspend fun register(
        email: String,
        password: String,
        displayName: String?,
    ): AuthTokensDto = http {
        client.post("$baseUrl/api/v1/auth/register") {
            contentType(ContentType.Application.Json)
            setBody(RegisterRequestDto(email, password, displayName, platformName()))
        }
    }.let { readJson(it) }

    suspend fun login(
        email: String,
        password: String,
    ): AuthTokensDto = http {
        client.post("$baseUrl/api/v1/auth/login") {
            contentType(ContentType.Application.Json)
            setBody(LoginRequestDto(email, password, platformName()))
        }
    }.let { readJson(it) }

    suspend fun logout() {
        val refresh = tokenStore.refreshToken
        tokenStore.clear()
        if (refresh == null) return
        runCatching {
            http {
                client.post("$baseUrl/api/v1/auth/logout") {
                    contentType(ContentType.Application.Json)
                    setBody(LogoutRequestDto(refresh))
                }
            }.let { readUnit(it) }
        }
    }

    suspend fun me(): UserDto = authorized {
        http { client.get("$baseUrl/api/v1/me") }.let { readJson(it) }
    }

    // Записи

    suspend fun listRecordings(
        cursor: String? = null,
        q: String? = null,
    ): RecordingPageDto = authorized {
        http {
            client.get("$baseUrl/api/v1/recordings") {
                cursor?.let { parameter("cursor", it) }
                if (!q.isNullOrBlank()) parameter("q", q)
            }
        }.let { readJson(it) }
    }

    suspend fun uploadRecording(
        title: String,
        file: PickedFile,
    ): RecordingDto = authorized {
        http {
            client.post("$baseUrl/api/v1/recordings") {
                setBody(
                    MultiPartFormDataContent(
                        formData {
                            append("title", title)
                            append(
                                "file",
                                file.bytes,
                                Headers.build {
                                    append(HttpHeaders.ContentType, file.mimeType.ifBlank { "application/octet-stream" })
                                    append(HttpHeaders.ContentDisposition, "filename=\"${file.name}\"")
                                },
                            )
                        },
                    ),
                )
            }
        }.let { readJson(it) }
    }

    suspend fun renameRecording(
        id: String,
        title: String,
    ): RecordingDto = authorized {
        http {
            client.patch("$baseUrl/api/v1/recordings/$id") {
                contentType(ContentType.Application.Json)
                setBody(RenameRequestDto(title))
            }
        }.let { readJson(it) }
    }

    suspend fun deleteRecording(id: String) = authorized {
        http { client.delete("$baseUrl/api/v1/recordings/$id") }.let { readUnit(it) }
    }

    suspend fun downloadLink(id: String): DownloadLinkDto = authorized {
        http { client.get("$baseUrl/api/v1/recordings/$id/audio") }.let { readJson(it) }
    }

    suspend fun downloadAudio(id: String): ByteArray = authorized {
        http { client.get("$baseUrl/api/v1/recordings/$id/audio/stream") }.let { readBytes(it) }
    }

    // Расшифровки

    suspend fun listTranscriptions(recordingId: String): List<TranscriptionShortDto> = authorized {
        http { client.get("$baseUrl/api/v1/recordings/$recordingId/transcriptions") }.let { readJson(it) }
    }

    suspend fun createTranscription(
        recordingId: String,
        engine: EngineSettings,
        language: String?,
    ): TranscriptionDto = authorized {
        http {
            client.post("$baseUrl/api/v1/recordings/$recordingId/transcriptions") {
                contentType(ContentType.Application.Json)
                setBody(CreateTranscriptionRequestDto(engine.toDto(), language))
            }
        }.let { readJson(it) }
    }

    suspend fun getTranscription(id: String): TranscriptionDto = authorized {
        http { client.get("$baseUrl/api/v1/transcriptions/$id") }.let { readJson(it) }
    }

    suspend fun editTranscription(
        id: String,
        fullText: String,
    ): TranscriptionDto = authorized {
        http {
            client.patch("$baseUrl/api/v1/transcriptions/$id") {
                contentType(ContentType.Application.Json)
                setBody(EditTranscriptionRequestDto(fullText))
            }
        }.let { readJson(it) }
    }

    suspend fun deleteTranscription(id: String) = authorized {
        http { client.delete("$baseUrl/api/v1/transcriptions/$id") }.let { readUnit(it) }
    }

    suspend fun retryTranscription(
        id: String,
        engine: EngineSettings,
    ): TranscriptionDto = authorized {
        http {
            client.post("$baseUrl/api/v1/transcriptions/$id/retry") {
                contentType(ContentType.Application.Json)
                setBody(RetryTranscriptionRequestDto(engine.toDto()))
            }
        }.let { readJson(it) }
    }

    suspend fun getSegments(id: String): List<SegmentDto> = authorized {
        http { client.get("$baseUrl/api/v1/transcriptions/$id/segments") }.let { readJson(it) }
    }

    suspend fun exportTranscriptionText(id: String): String = authorized {
        val response =
            http {
                client.get("$baseUrl/api/v1/transcriptions/$id/export") {
                    parameter("format", "txt")
                }
            }
        val status = response.status.value
        if (status in 200..299) response.bodyAsText() else throw errorFrom(response, status)
    }

    // Сводки («чаты»)

    suspend fun listSummaries(transcriptionId: String): List<SummaryDto> = authorized {
        http { client.get("$baseUrl/api/v1/transcriptions/$transcriptionId/summaries") }.let { readJson(it) }
    }

    suspend fun createSummary(
        transcriptionId: String,
        kind: SummaryKind,
        engine: EngineSettings,
        prompt: String?,
    ): SummaryDto = authorized {
        http {
            client.post("$baseUrl/api/v1/transcriptions/$transcriptionId/summaries") {
                contentType(ContentType.Application.Json)
                setBody(CreateSummaryRequestDto(kind, engine.toDto(), prompt))
            }
        }.let { readJson(it) }
    }

    suspend fun getSummary(id: String): SummaryDto = authorized {
        http { client.get("$baseUrl/api/v1/summaries/$id") }.let { readJson(it) }
    }

    suspend fun deleteSummary(id: String) = authorized {
        http { client.delete("$baseUrl/api/v1/summaries/$id") }.let { readUnit(it) }
    }

    // Донаты

    suspend fun donate(request: DonateRequestDto): DonationResultDto = authorized {
        http {
            client.post("$baseUrl/api/v1/donations") {
                contentType(ContentType.Application.Json)
                setBody(request)
            }
        }.let { readJson(it) }
    }

    suspend fun refreshTokens() {
        refreshMutex.withLock {
            val refresh = tokenStore.refreshToken ?: throw ApiError.Unauthorized()
            val response =
                http {
                    client.post("$baseUrl/api/v1/auth/refresh") {
                        contentType(ContentType.Application.Json)
                        setBody(RefreshRequestDto(refresh))
                    }
                }
            if (response.status.value == 200) {
                val tokens: AuthTokensDto = response.body()
                tokenStore.save(tokens.accessToken, tokens.refreshToken)
            } else {
                tokenStore.clear()
                throw ApiError.Unauthorized()
            }
        }
    }

    private suspend inline fun <T> authorized(
        crossinline block: suspend () -> T,
    ): T {
        try {
            return block()
        } catch (e: ApiError.Unauthorized) {
            refreshTokens()
            return block()
        }
    }

    private suspend fun http(block: suspend () -> HttpResponse): HttpResponse =
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpRequestTimeoutException) {
            throw ApiError.Timeout()
        } catch (e: IOException) {
            println("[ApiClient] IOException: ${e::class.simpleName}: ${e.message}")
            throw ApiError.Network("${e::class.simpleName}: ${e.message}")
        } catch (e: Exception) {
            println("[ApiClient] Exception: ${e::class.simpleName}: ${e.message}")
            throw ApiError.Network("${e::class.simpleName}: ${e.message}")
        }

    private suspend inline fun <reified T> readJson(response: HttpResponse): T {
        val status = response.status.value
        if (status in 200..299) {
            return try {
                response.body()
            } catch (e: Exception) {
                throw ApiError.Parse()
            }
        }
        throw errorFrom(response, status)
    }

    private suspend fun readUnit(response: HttpResponse) {
        val status = response.status.value
        if (status in 200..299) return
        throw errorFrom(response, status)
    }

    private suspend fun readBytes(response: HttpResponse): ByteArray {
        val status = response.status.value
        if (status in 200..299) return response.body()
        throw errorFrom(response, status)
    }

    private suspend fun errorFrom(
        response: HttpResponse,
        status: Int,
    ): ApiError {
        val problem = runCatching { response.body<ProblemDto>() }.getOrNull()
        println("[ApiClient] HTTP $status ${response.call.request.url} detail=${problem?.detail} code=${problem?.code}")
        if (status == 401) {
            return ApiError.Unauthorized(problem?.detail ?: "Неверные данные для входа")
        }
        return ApiError.Server(status, problem?.detail, problem?.code)
    }
}
