package ru.kovalenko.dto

import kotlinx.serialization.Serializable
import kotlin.time.Instant

@Serializable
data class RecordingPageDto(
    val items: List<RecordingDto>,
    val nextCursor: String?,
    val serverTime: Instant,
)
