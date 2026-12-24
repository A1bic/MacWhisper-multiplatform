package ru.kovalenko.id

import kotlin.uuid.Uuid

@JvmInline
value class RecordingId(
    val value: Uuid,
)
