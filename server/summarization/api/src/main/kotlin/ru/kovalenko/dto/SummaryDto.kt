package ru.kovalenko.dto

import kotlinx.serialization.Serializable
import kotlin.time.Instant
import kotlin.uuid.Uuid

@Serializable
data class SummaryDto(
    val id: Uuid,
    val transcriptionId: Uuid,
    val kind: SummaryKind,
    val status: SummaryStatus,
    val model: String,
    val prompt: String?,
    val content: String?,
    val errorMessage: String?,
    val createdAt: Instant,
    val finishedAt: Instant?,
)
