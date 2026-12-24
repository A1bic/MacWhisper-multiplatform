package ru.kovalenko.operations

import ru.kovalenko.dto.UserDto
import ru.kovalenko.id.UserId

class GetMe private constructor() {
    data class Request(
        val userId: UserId,
    )

    sealed interface Response {
        data class Success(
            val user: UserDto,
        ) : Response

        data class NotFound(
            val message: String,
        ) : Response
    }
}
