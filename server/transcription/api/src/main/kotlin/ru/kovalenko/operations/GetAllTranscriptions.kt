package ru.kovalenko.operations

import ru.kovalenko.dto.TranscriptionShortDto
import ru.kovalenko.id.RecordingId
import ru.kovalenko.id.UserId

class GetAllTranscriptions private constructor() {
    data class Request(
        val recordingId: RecordingId,
        val userId: UserId,
    )

    sealed interface Response {
        data class Success(
            val dtos: List<TranscriptionShortDto>,
        ) : Response

        data class Failure(
            val message: String,
        ) : Response
    }
}
