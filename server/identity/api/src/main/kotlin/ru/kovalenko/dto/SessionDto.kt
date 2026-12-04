package ru.kovalenko.dto

import kotlinx.serialization.Serializable
import kotlin.time.Instant
import kotlin.uuid.Uuid

@Serializable
data class SessionDto(
    val id: Uuid,
    val deviceInfo: String?,
    val createdAt: Instant,
    val expiresAt: Instant,
    val current: Boolean,
)
