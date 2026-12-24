package ru.kovalenko.operations

import ru.kovalenko.dto.RecordingDto
import ru.kovalenko.id.RecordingId
import ru.kovalenko.id.UserId

class GetRecording private constructor() {
    data class Request(
        val userId: UserId,
        val recordingId: RecordingId,
    )

    sealed interface Response {
        data class Success(
            val dto: RecordingDto,
        ) : Response

        data class NotFound(
            val message: String,
        ) : Response
    }
}
