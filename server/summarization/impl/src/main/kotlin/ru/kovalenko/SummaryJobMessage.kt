package ru.kovalenko

import kotlinx.serialization.Serializable
import ru.kovalenko.dto.ChatEngineDto
import ru.kovalenko.id.SummaryId
import ru.kovalenko.id.UserId
import kotlin.uuid.Uuid

@Serializable
data class SummaryJobMessage(
    val summaryId: String,
    val userId: String,
    val engine: ChatEngineDto,
)

fun SummaryJob.toMessage(): SummaryJobMessage =
    SummaryJobMessage(
        summaryId = summaryId.value.toString(),
        userId = userId.value.toString(),
        engine = engine,
    )

fun SummaryJobMessage.toJob(): SummaryJob =
    SummaryJob(
        summaryId = SummaryId(Uuid.parse(summaryId)),
        userId = UserId(Uuid.parse(userId)),
        engine = engine,
    )
