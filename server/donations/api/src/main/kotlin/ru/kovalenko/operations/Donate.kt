package ru.kovalenko.operations

import kotlinx.serialization.Serializable

class Donate private constructor() {
    @Serializable
    data class Request(
        val number: String,
        val expiryMonth: Int,
        val expiryYear: Int,
        val cvv: String,
        val amountKopecks: Long,
    )

    sealed interface Response {
        data class Success(
            val operationId: String,
        ) : Response

        data class Declined(
            val operationId: String?,
            val errorCode: String,
        ) : Response

        data class Invalid(
            val message: String,
        ) : Response

        data class Unavailable(
            val message: String,
        ) : Response
    }
}
