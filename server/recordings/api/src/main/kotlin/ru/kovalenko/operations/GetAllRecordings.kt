package ru.kovalenko.operations

import ru.kovalenko.dto.RecordingPageDto
import ru.kovalenko.id.UserId
import kotlin.time.Instant

class GetAllRecordings private constructor() {
    data class Request(
        val userId: UserId,
        val cursor: String? = null,
        val limit: Int = 20,
        val updatedSince: Instant? = null,
        val q: String? = null,
        val sort: String = "-createdAt",
    )

    sealed interface Response {
        data class Success(
            val page: RecordingPageDto,
        ) : Response

        data class Failure(
            val message: String,
        ) : Response
    }
}
