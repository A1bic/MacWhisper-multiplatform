package ru.kovalenko.operations

import ru.kovalenko.id.TranscriptionId
import ru.kovalenko.id.UserId

class DeleteTranscription private constructor() {
    data class Request(
        val transcriptionId: TranscriptionId,
        val userId: UserId,
    )

    sealed interface Response {
        data object Success : Response

        data class NotFound(
            val message: String,
        ) : Response
    }
}
