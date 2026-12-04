package ru.kovalenko.id

import kotlin.uuid.Uuid

@JvmInline
value class UserId(
    val value: Uuid,
)
