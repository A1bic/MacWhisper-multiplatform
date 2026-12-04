package ru.kovalenko

import io.ktor.server.application.Application
import ru.kovalenko.identity.jooq.IdentitySchema
import ru.kovalenko.infrastructure.Database
import ru.kovalenko.repository.RefreshTokenRepositoryImpl
import ru.kovalenko.repository.UserRepositoryImpl
import ru.kovalenko.services.AuthServiceImpl

fun Application.identityModule(database: Database) {
    database.migrate(IdentitySchema.IDENTITY_SCHEMA.name)

    val jwtConfig = jwtConfig()
    val authService =
        AuthServiceImpl(
            users = UserRepositoryImpl(database.dsl),
            refreshTokens = RefreshTokenRepositoryImpl(database.dsl),
            passwords = PasswordHasher(),
            tokens = TokenService(jwtConfig),
            cfg = jwtConfig,
        )

    configureAuthRouting(authService)
}
