package ru.kovalenko.operations

import kotlinx.serialization.Serializable

class LogoutUser private constructor() {
    @Serializable
    data class Request(
        val refreshToken: String,
    )

    sealed interface Response {
        data object Success : Response
    }
}
