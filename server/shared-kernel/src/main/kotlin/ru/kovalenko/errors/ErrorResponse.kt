package ru.kovalenko.errors

import kotlinx.serialization.Serializable

@Serializable
data class ErrorResponse(
    val type: String = "about:blank",
    val title: String,
    val status: Int,
    val detail: String? = null,
    val instance: String? = null,
    val code: String? = null,
    val errors: List<FieldError> = emptyList(),
)
