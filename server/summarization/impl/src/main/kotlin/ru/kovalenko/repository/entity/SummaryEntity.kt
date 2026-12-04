package ru.kovalenko.repository.entity

import ru.kovalenko.dto.SummaryDto
import ru.kovalenko.dto.SummaryStatus
import ru.kovalenko.id.SummaryId
import ru.kovalenko.id.TranscriptionId
import ru.kovalenko.summarization.jooq.enums.JobStatus
import ru.kovalenko.summarization.jooq.enums.SummaryKind
import ru.kovalenko.summarization.jooq.tables.records.SummariesRecord
import kotlin.time.Instant
import kotlin.time.toKotlinInstant
import kotlin.uuid.toKotlinUuid
import ru.kovalenko.dto.SummaryKind as ApiSummaryKind

data class SummaryEntity(
    val id: SummaryId,
    val transcriptionId: TranscriptionId,
    val kind: SummaryKind,
    val status: JobStatus,
    val model: String,
    val prompt: String?,
    val content: String?,
    val errorMessage: String?,
    val createdAt: Instant,
    val finishedAt: Instant?,
)

data class NewSummary(
    val transcriptionId: TranscriptionId,
    val kind: SummaryKind,
    val model: String,
    val prompt: String?,
)

internal fun SummariesRecord.toEntity() =
    SummaryEntity(
        id = SummaryId(id!!.toKotlinUuid()),
        transcriptionId = TranscriptionId(transcriptionId.toKotlinUuid()),
        kind = kind!!,
        status = status!!,
        model = model,
        prompt = prompt,
        content = content,
        errorMessage = errorMessage,
        createdAt = createdAt!!.toInstant().toKotlinInstant(),
        finishedAt = finishedAt?.toInstant()?.toKotlinInstant(),
    )

internal fun SummaryEntity.toDto() =
    SummaryDto(
        id = id.value,
        transcriptionId = transcriptionId.value,
        kind = kind.toDto(),
        status = status.toDto(),
        model = model,
        prompt = prompt,
        content = content,
        errorMessage = errorMessage,
        createdAt = createdAt,
        finishedAt = finishedAt,
    )

internal fun SummaryKind.toDto(): ApiSummaryKind =
    when (this) {
        SummaryKind.short -> ApiSummaryKind.SHORT
        SummaryKind.detailed -> ApiSummaryKind.DETAILED
        SummaryKind.action_items -> ApiSummaryKind.ACTION_ITEMS
        SummaryKind.custom -> ApiSummaryKind.CUSTOM
    }

internal fun JobStatus.toDto(): SummaryStatus =
    when (this) {
        JobStatus.queued -> SummaryStatus.QUEUED
        JobStatus.processing -> SummaryStatus.PROCESSING
        JobStatus.done -> SummaryStatus.DONE
        JobStatus.failed -> SummaryStatus.FAILED
    }

internal fun ApiSummaryKind.toJooq(): SummaryKind =
    when (this) {
        ApiSummaryKind.SHORT -> SummaryKind.short
        ApiSummaryKind.DETAILED -> SummaryKind.detailed
        ApiSummaryKind.ACTION_ITEMS -> SummaryKind.action_items
        ApiSummaryKind.CUSTOM -> SummaryKind.custom
    }
