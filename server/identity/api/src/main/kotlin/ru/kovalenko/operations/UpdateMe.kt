package ru.kovalenko.operations

import kotlinx.serialization.Serializable
import ru.kovalenko.dto.UserDto
import ru.kovalenko.id.UserId

@Serializable
data class UpdateMeRequest(
    val email: String? = null,
    val displayName: String? = null,
)

class UpdateMe private constructor() {
    data class Request(
        val userId: UserId,
        val email: String?,
        val displayName: String?,
    )

    sealed interface Response {
        data class Success(
            val user: UserDto,
        ) : Response

        data class NotFound(
            val message: String,
        ) : Response

        data class EmailTaken(
            val message: String,
        ) : Response
    }
}
