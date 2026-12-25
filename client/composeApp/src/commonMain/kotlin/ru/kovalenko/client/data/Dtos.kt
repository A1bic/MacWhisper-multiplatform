package ru.kovalenko.client.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class UserDto(
    val id: String,
    val email: String,
    val displayName: String? = null,
    val createdAt: String = "",
    val updatedAt: String = "",
)

@Serializable
data class AuthTokensDto(
    val accessToken: String = "",
    val refreshToken: String = "",
    val tokenType: String = "Bearer",
    val expiresIn: Long = 0,
    val user: UserDto = UserDto("", ""),
)

@Serializable
data class RegisterRequestDto(
    val email: String,
    val password: String,
    val displayName: String? = null,
    val deviceInfo: String? = null,
)

@Serializable
data class LoginRequestDto(
    val email: String,
    val password: String,
    val deviceInfo: String? = null,
)

@Serializable
data class RefreshRequestDto(val refreshToken: String)

@Serializable
data class LogoutRequestDto(val refreshToken: String)

@Serializable
data class ProblemDto(
    val type: String? = null,
    val title: String? = null,
    val status: Int? = null,
    val detail: String? = null,
    val instance: String? = null,
    val code: String? = null,
    val errors: List<FieldErrorDto> = emptyList(),
)

@Serializable
data class FieldErrorDto(val field: String? = null, val message: String? = null)

@Serializable
data class RecordingDto(
    val id: String = "",
    val title: String = "",
    val originalFileName: String? = null,
    val mimeType: String = "",
    val sizeBytes: Long = 0,
    val durationMs: Long? = null,
    val checksumSha256: String? = null,
    val latestTranscription: TranscriptionDto? = null,
    val createdAt: String = "",
    val updatedAt: String = "",
    val deletedAt: String? = null,
)

@Serializable
data class RecordingPageDto(
    val items: List<RecordingDto> = emptyList(),
    val nextCursor: String? = null,
    val serverTime: String = "",
)

@Serializable
data class RenameRequestDto(val title: String)

@Serializable
data class DownloadLinkDto(
    val url: String = "",
    val expiresAt: String = "",
    val mimeType: String = "",
    val sizeBytes: Long = 0,
)

@Serializable
enum class JobStatus {
    @SerialName("queued")
    QUEUED,

    @SerialName("processing")
    PROCESSING,

    @SerialName("done")
    DONE,

    @SerialName("failed")
    FAILED,
}

@Serializable
data class EngineDto(
    val baseUrl: String = "",
    val apiKey: String = "",
    val model: String = "",
)

@Serializable
data class TranscriptionDto(
    val id: String = "",
    val recordingId: String = "",
    val status: JobStatus = JobStatus.QUEUED,
    val model: String = "",
    val language: String? = null,
    val fullText: String? = null,
    val errorMessage: String? = null,
    val attempts: Int = 0,
    val createdAt: String = "",
    val startedAt: String? = null,
    val finishedAt: String? = null,
)

@Serializable
data class TranscriptionShortDto(
    val id: String = "",
    val recordingId: String = "",
    val status: JobStatus = JobStatus.QUEUED,
    val model: String = "",
    val language: String? = null,
    val preview: String? = null,
    val createdAt: String = "",
    val finishedAt: String? = null,
)

@Serializable
data class CreateTranscriptionRequestDto(
    val engine: EngineDto,
    val language: String? = null,
)

@Serializable
data class EditTranscriptionRequestDto(val fullText: String)

@Serializable
data class RetryTranscriptionRequestDto(val engine: EngineDto)

@Serializable
data class SegmentDto(
    val seq: Int = 0,
    val startMs: Long = 0,
    val endMs: Long = 0,
    val text: String = "",
    val speaker: String? = null,
    val confidence: Float? = null,
)

@Serializable
enum class SummaryKind {
    @SerialName("short")
    SHORT,

    @SerialName("detailed")
    DETAILED,

    @SerialName("action_items")
    ACTION_ITEMS,

    @SerialName("custom")
    CUSTOM,
}

@Serializable
data class SummaryDto(
    val id: String = "",
    val transcriptionId: String = "",
    val kind: SummaryKind = SummaryKind.SHORT,
    val status: JobStatus = JobStatus.QUEUED,
    val model: String = "",
    val prompt: String? = null,
    val content: String? = null,
    val errorMessage: String? = null,
    val createdAt: String = "",
    val finishedAt: String? = null,
)

@Serializable
data class CreateSummaryRequestDto(
    val kind: SummaryKind = SummaryKind.SHORT,
    val engine: EngineDto,
    val prompt: String? = null,
)

@Serializable
data class DonateRequestDto(
    val number: String,
    val expiryMonth: Int,
    val expiryYear: Int,
    val cvv: String,
    val amountKopecks: Long,
)

@Serializable
data class DonationResultDto(
    val status: String = "",
    val operationId: String? = null,
    val errorCode: String? = null,
    val message: String? = null,
)
