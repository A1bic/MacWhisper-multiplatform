package ru.kovalenko.repository

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jooq.DSLContext
import ru.kovalenko.id.RefreshTokenId
import ru.kovalenko.id.UserId
import ru.kovalenko.identity.jooq.tables.references.REFRESH_TOKENS
import ru.kovalenko.repository.entity.NewRefreshToken
import ru.kovalenko.repository.entity.RefreshTokenEntity
import ru.kovalenko.repository.entity.toEntity
import java.time.OffsetDateTime
import java.time.ZoneOffset
import kotlin.time.toJavaInstant
import kotlin.uuid.toJavaUuid

class RefreshTokenRepositoryImpl(
    private val dsl: DSLContext,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : RefreshTokenRepository {
    override suspend fun save(token: NewRefreshToken): Unit =
        withContext(io) {
            dsl
                .insertInto(REFRESH_TOKENS)
                .set(REFRESH_TOKENS.USER_ID, token.userId.value.toJavaUuid())
                .set(REFRESH_TOKENS.TOKEN_HASH, token.tokenHash)
                .set(REFRESH_TOKENS.DEVICE_INFO, token.deviceInfo)
                .set(REFRESH_TOKENS.EXPIRES_AT, token.expiresAt.toJavaInstant().atOffset(ZoneOffset.UTC))
                .execute()
        }

    override suspend fun findByTokenHash(hash: String): RefreshTokenEntity? =
        withContext(io) {
            dsl
                .selectFrom(REFRESH_TOKENS)
                .where(REFRESH_TOKENS.TOKEN_HASH.eq(hash))
                .fetchOne()
                ?.toEntity()
        }

    override suspend fun revoke(id: RefreshTokenId): Unit =
        withContext(io) {
            dsl
                .update(REFRESH_TOKENS)
                .set(REFRESH_TOKENS.REVOKED_AT, OffsetDateTime.now())
                .where(REFRESH_TOKENS.ID.eq(id.value.toJavaUuid()))
                .execute()
        }

    override suspend fun revokeAllForUser(userId: UserId): Unit =
        withContext(io) {
            dsl
                .update(REFRESH_TOKENS)
                .set(REFRESH_TOKENS.REVOKED_AT, OffsetDateTime.now())
                .where(REFRESH_TOKENS.USER_ID.eq(userId.value.toJavaUuid()))
                .and(REFRESH_TOKENS.REVOKED_AT.isNull)
                .execute()
        }

    override suspend fun findActiveByUserId(userId: UserId): List<RefreshTokenEntity> =
        withContext(io) {
            dsl
                .selectFrom(REFRESH_TOKENS)
                .where(REFRESH_TOKENS.USER_ID.eq(userId.value.toJavaUuid()))
                .and(REFRESH_TOKENS.REVOKED_AT.isNull)
                .and(REFRESH_TOKENS.EXPIRES_AT.gt(OffsetDateTime.now()))
                .orderBy(REFRESH_TOKENS.CREATED_AT.desc())
                .fetch()
                .map { it.toEntity() }
        }
}
