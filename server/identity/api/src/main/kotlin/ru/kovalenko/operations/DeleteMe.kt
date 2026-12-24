package ru.kovalenko.operations

import kotlinx.serialization.Serializable
import ru.kovalenko.id.UserId

@Serializable
data class DeleteMeRequest(
    val password: String,
)

class DeleteMe private constructor() {
    data class Request(
        val userId: UserId,
        val password: String,
    )

    sealed interface Response {
        data object Success : Response

        data class InvalidCredentials(
            val message: String,
        ) : Response

        data class NotFound(
            val message: String,
        ) : Response
    }
}
