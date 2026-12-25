package ru.kovalenko

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import ru.kovalenko.dto.RecordingDto
import ru.kovalenko.id.RecordingId
import ru.kovalenko.id.UserId
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.util.Date

class RecordingsHttpClient(
    private val http: HttpClient,
    baseUrl: String,
    private val jwt: JwtConfig,
) : RecordingProvider {
    private val url = baseUrl.trimEnd('/')
    private val algorithm = Algorithm.HMAC256(jwt.secret)

    override suspend fun find(
        recordingId: RecordingId,
        userId: UserId,
    ): RecordingDto? {
        val response =
            http.get("$url/api/v1/recordings/${recordingId.value}") {
                bearerAuth(mintToken(userId))
            }
        return when (response.status.value) {
            200 -> response.body()
            404 -> null
            else -> error("Recordings service error: ${response.status.value}")
        }
    }

    override suspend fun openAudio(
        recordingId: RecordingId,
        userId: UserId,
    ): InputStream {
        val response =
            http.get("$url/api/v1/recordings/${recordingId.value}/audio/stream") {
                bearerAuth(mintToken(userId))
            }
        if (response.status.value != 200) error("Не удалось открыть аудио: ${response.status.value}")
        return ByteArrayInputStream(response.body<ByteArray>())
    }

    private fun mintToken(userId: UserId): String =
        JWT
            .create()
            .withIssuer(jwt.issuer)
            .withAudience(jwt.audience)
            .withSubject(userId.value.toString())
            .withExpiresAt(Date(System.currentTimeMillis() + jwt.accessTtl.inWholeMilliseconds))
            .sign(algorithm)
}
