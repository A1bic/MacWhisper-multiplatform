package ru.kovalenko.repository

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jooq.DSLContext
import org.jooq.impl.DSL
import ru.kovalenko.id.UserId
import ru.kovalenko.identity.jooq.tables.references.USERS
import ru.kovalenko.repository.entity.NewUser
import ru.kovalenko.repository.entity.UserEntity
import ru.kovalenko.repository.entity.toEntity
import java.time.OffsetDateTime
import kotlin.uuid.toJavaUuid

class UserRepositoryImpl(
    private val dsl: DSLContext,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : UserRepository {
    override suspend fun save(user: NewUser): UserEntity =
        withContext(io) {
            dsl
                .insertInto(USERS)
                .set(USERS.EMAIL, user.email)
                .set(USERS.PASSWORD_HASH, user.password)
                .set(USERS.DISPLAY_NAME, user.displayName)
                .returning()
                .fetchSingle()
                .toEntity()
        }

    override suspend fun findById(id: UserId): UserEntity? =
        withContext(io) {
            dsl
                .selectFrom(USERS)
                .where(USERS.ID.eq(id.value.toJavaUuid()))
                .fetchOne()
                ?.toEntity()
        }

    override suspend fun findByEmail(email: String): UserEntity? =
        withContext(io) {
            dsl
                .selectFrom(USERS)
                .where(DSL.lower(USERS.EMAIL).eq(email.lowercase()))
                .fetchOne()
                ?.toEntity()
        }

    override suspend fun update(
        id: UserId,
        email: String,
        displayName: String?,
    ): UserEntity =
        withContext(io) {
            dsl
                .update(USERS)
                .set(USERS.EMAIL, email)
                .set(USERS.DISPLAY_NAME, displayName)
                .set(USERS.UPDATED_AT, OffsetDateTime.now())
                .where(USERS.ID.eq(id.value.toJavaUuid()))
                .returning()
                .fetchSingle()
                .toEntity()
        }

    override suspend fun updatePassword(
        id: UserId,
        passwordHash: String,
    ): Unit =
        withContext(io) {
            dsl
                .update(USERS)
                .set(USERS.PASSWORD_HASH, passwordHash)
                .set(USERS.UPDATED_AT, OffsetDateTime.now())
                .where(USERS.ID.eq(id.value.toJavaUuid()))
                .execute()
        }

    override suspend fun delete(id: UserId): Unit =
        withContext(io) {
            dsl
                .deleteFrom(USERS)
                .where(USERS.ID.eq(id.value.toJavaUuid()))
                .execute()
        }
}
