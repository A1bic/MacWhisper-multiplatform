package ru.kovalenko.dto

import kotlinx.serialization.Serializable

@Serializable
data class ChatEngineDto(
    val baseUrl: String,
    val apiKey: String,
    val model: String,
) {
    override fun toString(): String = "ChatEngineDto(baseUrl=$baseUrl, model=$model, apiKey=***)"
}
