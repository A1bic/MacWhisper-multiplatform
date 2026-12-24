package ru.kovalenko.repository.entity

import ru.kovalenko.dto.SessionDto
import ru.kovalenko.id.RefreshTokenId
import ru.kovalenko.id.UserId
import ru.kovalenko.identity.jooq.tables.records.RefreshTokensRecord
import kotlin.time.Instant
import kotlin.time.toKotlinInstant
import kotlin.uuid.toKotlinUuid

data class RefreshTokenEntity(
    val id: RefreshTokenId,
    val userId: UserId,
    val deviceInfo: String?,
    val expiresAt: Instant,
    val revokedAt: Instant?,
    val createdAt: Instant,
)

internal fun RefreshTokensRecord.toEntity() =
    RefreshTokenEntity(
        id = RefreshTokenId(id!!.toKotlinUuid()),
        userId = UserId(userId.toKotlinUuid()),
        deviceInfo = deviceInfo,
        expiresAt = expiresAt.toInstant().toKotlinInstant(),
        revokedAt = revokedAt?.toInstant()?.toKotlinInstant(),
        createdAt = createdAt!!.toInstant().toKotlinInstant(),
    )

internal fun RefreshTokenEntity.toSessionDto(current: Boolean) =
    SessionDto(
        id = id.value,
        deviceInfo = deviceInfo,
        createdAt = createdAt,
        expiresAt = expiresAt,
        current = current,
    )
