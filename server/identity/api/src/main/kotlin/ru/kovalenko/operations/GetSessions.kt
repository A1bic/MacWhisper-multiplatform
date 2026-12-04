package ru.kovalenko.operations

import ru.kovalenko.dto.SessionDto
import ru.kovalenko.id.UserId

class GetSessions private constructor() {
    data class Request(
        val userId: UserId,
    )

    sealed interface Response {
        data class Success(
            val sessions: List<SessionDto>,
        ) : Response
    }
}
