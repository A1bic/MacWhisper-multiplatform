package ru.kovalenko.operations

import ru.kovalenko.dto.TranscriptionDto
import ru.kovalenko.id.TranscriptionId
import ru.kovalenko.id.UserId

class GetTranscription private constructor() {
    data class Request(
        val userId: UserId,
        val transcriptionId: TranscriptionId,
    )

    sealed interface Response {
        data class Success(
            val dto: TranscriptionDto,
        ) : Response

        data class NotFound(
            val message: String,
        ) : Response

        data class Failure(
            val message: String,
        ) : Response
    }
}
