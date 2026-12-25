package ru.kovalenko.dto

import kotlinx.serialization.Serializable

@Serializable
data class DonationResultDto(
    val status: String,
    val operationId: String? = null,
    val errorCode: String? = null,
    val message: String? = null,
)
