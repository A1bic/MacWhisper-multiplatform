package ru.kovalenko.id

import kotlin.uuid.Uuid

@JvmInline
value class RefreshTokenId(
    val value: Uuid,
)
