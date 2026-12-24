package ru.kovalenko.client.data

import kotlinx.serialization.json.Json

val appJson =
    Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        coerceInputValues = true
    }

sealed class ApiError(message: String) : Exception(message) {
    class Network(message: String = "Нет соединения с сервером") : ApiError(message)

    class Timeout(message: String = "Сервер долго не отвечает") : ApiError(message)

    class Server(
        val status: Int,
        val detail: String?,
        val code: String?,
    ) : ApiError(detail ?: "Ошибка сервера ($status)")

    class Unauthorized(message: String = "Сессия истекла, войдите снова") : ApiError(message)

    class Parse(message: String = "Некорректный ответ сервера") : ApiError(message)
}
