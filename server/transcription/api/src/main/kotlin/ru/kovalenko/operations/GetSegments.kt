package ru.kovalenko.operations

import ru.kovalenko.dto.SegmentDto
import ru.kovalenko.id.TranscriptionId
import ru.kovalenko.id.UserId

class GetSegments private constructor() {
    data class Request(
        val userId: UserId,
        val transcriptionId: TranscriptionId,
    )

    sealed interface Response {
        data class Success(
            val segments: List<SegmentDto>,
        ) : Response

        data class NotFound(
            val message: String,
        ) : Response

        data class NotReady(
            val message: String,
        ) : Response
    }
}
