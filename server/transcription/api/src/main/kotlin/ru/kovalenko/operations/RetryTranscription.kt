package ru.kovalenko.operations

import kotlinx.serialization.Serializable
import ru.kovalenko.dto.EngineDto
import ru.kovalenko.dto.TranscriptionDto
import ru.kovalenko.id.TranscriptionId
import ru.kovalenko.id.UserId

@Serializable
data class RetryTranscriptionRequest(
    val engine: EngineDto,
)

class RetryTranscription private constructor() {
    data class Request(
        val userId: UserId,
        val transcriptionId: TranscriptionId,
        val engine: EngineDto,
    )

    sealed interface Response {
        data class Success(
            val dto: TranscriptionDto,
        ) : Response

        data class NotFound(
            val message: String,
        ) : Response

        data class Conflict(
            val message: String,
        ) : Response

        data class Unavailable(
            val message: String,
        ) : Response
    }
}
