package ru.kovalenko.operations

import kotlinx.serialization.Serializable
import ru.kovalenko.dto.EngineDto
import ru.kovalenko.dto.TranscriptionDto
import ru.kovalenko.id.RecordingId
import ru.kovalenko.id.UserId

@Serializable
data class CreateTranscriptionRequest(
    val engine: EngineDto,
    val language: String? = null,
)

class QueueTranscription private constructor() {
    data class Request(
        val userId: UserId,
        val recordingId: RecordingId,
        val engine: EngineDto,
        val language: String?,
    )

    sealed interface Response {
        data class Success(
            val dto: TranscriptionDto,
        ) : Response

        data class Failure(
            val message: String,
        ) : Response

        data class Unavailable(
            val message: String,
        ) : Response
    }
}
