package ru.kovalenko.dto

import kotlinx.serialization.Serializable

@Serializable
data class SegmentDto(
    val seq: Int,
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val speaker: String? = null,
    val confidence: Float? = null,
)
