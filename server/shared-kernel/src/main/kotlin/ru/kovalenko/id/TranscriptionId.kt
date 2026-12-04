package ru.kovalenko.id

import kotlin.uuid.Uuid

@JvmInline
value class TranscriptionId(
    val value: Uuid,
)
