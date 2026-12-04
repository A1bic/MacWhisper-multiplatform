package ru.kovalenko.operations

import ru.kovalenko.dto.SummaryDto
import ru.kovalenko.id.TranscriptionId
import ru.kovalenko.id.UserId

class GetAllSummaries private constructor() {
    data class Request(
        val userId: UserId,
        val transcriptionId: TranscriptionId,
    )

    sealed interface Response {
        data class Success(
            val summaries: List<SummaryDto>,
        ) : Response

        data class NotFound(
            val message: String,
        ) : Response
    }
}
