package ru.kovalenko.repository

import ru.kovalenko.id.UserId
import ru.kovalenko.repository.entity.NewUser
import ru.kovalenko.repository.entity.UserEntity

interface UserRepository {
    suspend fun save(user: NewUser): UserEntity

    suspend fun findById(id: UserId): UserEntity?

    suspend fun findByEmail(email: String): UserEntity?

    suspend fun update(
        id: UserId,
        email: String,
        displayName: String?,
    ): UserEntity

    suspend fun updatePassword(
        id: UserId,
        passwordHash: String,
    )

    suspend fun delete(id: UserId)
}
