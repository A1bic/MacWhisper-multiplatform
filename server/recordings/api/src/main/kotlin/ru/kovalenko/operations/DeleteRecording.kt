package ru.kovalenko.operations

import ru.kovalenko.id.RecordingId
import ru.kovalenko.id.UserId

class DeleteRecording private constructor() {
    data class Request(
        val userId: UserId,
        val recordingId: RecordingId,
    )

    sealed interface Response {
        data object Success : Response

        data class NotFound(
            val message: String,
        ) : Response
    }
}
