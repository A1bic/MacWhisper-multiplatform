package ru.kovalenko.operations

import kotlinx.serialization.Serializable
import ru.kovalenko.dto.TranscriptionDto
import ru.kovalenko.id.TranscriptionId
import ru.kovalenko.id.UserId

@Serializable
data class EditTranscriptionRequest(
    val fullText: String,
)

class EditTranscription private constructor() {
    data class Request(
        val userId: UserId,
        val transcriptionId: TranscriptionId,
        val fullText: String,
    )

    sealed interface Response {
        data class Success(
            val dto: TranscriptionDto,
        ) : Response

        data class NotFound(
            val message: String,
        ) : Response

        data class NotReady(
            val message: String,
        ) : Response
    }
}
