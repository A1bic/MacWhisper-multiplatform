package ru.kovalenko.id

import kotlin.uuid.Uuid

@JvmInline
value class SummaryId(
    val value: Uuid,
)
