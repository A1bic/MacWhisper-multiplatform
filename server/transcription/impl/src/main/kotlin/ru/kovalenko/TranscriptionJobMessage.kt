package ru.kovalenko

import kotlinx.serialization.Serializable
import ru.kovalenko.dto.EngineDto
import ru.kovalenko.id.RecordingId
import ru.kovalenko.id.TranscriptionId
import ru.kovalenko.id.UserId
import kotlin.uuid.Uuid

@Serializable
data class TranscriptionJobMessage(
    val transcriptionId: String,
    val recordingId: String,
    val userId: String,
    val engine: EngineDto,
    val language: String? = null,
)

fun TranscriptionJob.toMessage(): TranscriptionJobMessage =
    TranscriptionJobMessage(
        transcriptionId = transcriptionId.value.toString(),
        recordingId = recordingId.value.toString(),
        userId = userId.value.toString(),
        engine = engine,
        language = language,
    )

fun TranscriptionJobMessage.toJob(): TranscriptionJob =
    TranscriptionJob(
        transcriptionId = TranscriptionId(Uuid.parse(transcriptionId)),
        recordingId = RecordingId(Uuid.parse(recordingId)),
        userId = UserId(Uuid.parse(userId)),
        engine = engine,
        language = language,
    )
