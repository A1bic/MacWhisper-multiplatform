package ru.kovalenko.repository

import ru.kovalenko.id.RefreshTokenId
import ru.kovalenko.id.UserId
import ru.kovalenko.repository.entity.NewRefreshToken
import ru.kovalenko.repository.entity.RefreshTokenEntity

interface RefreshTokenRepository {
    suspend fun save(token: NewRefreshToken)

    suspend fun findByTokenHash(hash: String): RefreshTokenEntity?

    suspend fun revoke(id: RefreshTokenId)

    suspend fun revokeAllForUser(userId: UserId)

    suspend fun findActiveByUserId(userId: UserId): List<RefreshTokenEntity>
}
