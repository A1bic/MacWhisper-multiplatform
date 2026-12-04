package ru.kovalenko.operations

import ru.kovalenko.dto.SummaryDto
import ru.kovalenko.id.SummaryId
import ru.kovalenko.id.UserId

class DeleteSummary private constructor() {
    data class Request(
        val userId: UserId,
        val summaryId: SummaryId,
    )

    sealed interface Response {
        data class Success(
            val dto: SummaryDto,
        ) : Response

        data class NotFound(
            val message: String,
        ) : Response
    }
}
