package ru.kovalenko.operations

import ru.kovalenko.id.RefreshTokenId
import ru.kovalenko.id.UserId

class DeleteSession private constructor() {
    data class Request(
        val userId: UserId,
        val sessionId: RefreshTokenId,
    )

    sealed interface Response {
        data object Success : Response

        data class NotFound(
            val message: String,
        ) : Response
    }
}
