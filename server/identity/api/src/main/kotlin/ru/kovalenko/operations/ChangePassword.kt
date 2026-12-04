package ru.kovalenko.operations

import kotlinx.serialization.Serializable
import ru.kovalenko.id.UserId

@Serializable
data class ChangePasswordRequest(
    val currentPassword: String,
    val newPassword: String,
)

class ChangePassword private constructor() {
    data class Request(
        val userId: UserId,
        val currentPassword: String,
        val newPassword: String,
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
