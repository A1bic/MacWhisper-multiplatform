package ru.kovalenko.services

import ru.kovalenko.JwtConfig
import ru.kovalenko.PasswordHasher
import ru.kovalenko.TokenService
import ru.kovalenko.dto.RefreshTokenDto
import ru.kovalenko.operations.ChangePassword
import ru.kovalenko.operations.DeleteMe
import ru.kovalenko.operations.DeleteSession
import ru.kovalenko.operations.GetMe
import ru.kovalenko.operations.GetSessions
import ru.kovalenko.operations.LoginUser
import ru.kovalenko.operations.LogoutUser
import ru.kovalenko.operations.RegisterUser
import ru.kovalenko.operations.UpdateMe
import ru.kovalenko.operations.UpdateRefreshToken
import ru.kovalenko.repository.RefreshTokenRepository
import ru.kovalenko.repository.UserRepository
import ru.kovalenko.repository.entity.NewRefreshToken
import ru.kovalenko.repository.entity.NewUser
import ru.kovalenko.repository.entity.UserEntity
import ru.kovalenko.repository.entity.toDto
import ru.kovalenko.repository.entity.toSessionDto
import kotlin.time.Clock

class AuthServiceImpl(
    private val users: UserRepository,
    private val refreshTokens: RefreshTokenRepository,
    private val passwords: PasswordHasher,
    private val tokens: TokenService,
    private val cfg: JwtConfig,
) : AuthService {
    override suspend fun register(req: RegisterUser.Request): RegisterUser.Response {
        if (!req.email.contains('@')) return RegisterUser.Response.Failure("Invalid Email")
        if (req.password.length < 8) return RegisterUser.Response.Failure("Password too short (should be more than 8 characters)")
        if (users.findByEmail(req.email) != null) return RegisterUser.Response.EmailTaken("Email is already in use")

        val user =
            users.save(
                NewUser(
                    email = req.email,
                    password = passwords.hash(req.password),
                    displayName = req.displayName,
                ),
            )

        return RegisterUser.Response.Success(issueToken(user, req.deviceInfo))
    }

    override suspend fun login(req: LoginUser.Request): LoginUser.Response {
        if (!req.email.contains('@')) return LoginUser.Response.Failure("Invalid Email")
        if (req.password.length < 8) return LoginUser.Response.Failure("Password too short (should be more than 8 characters)")

        val user = users.findByEmail(req.email) ?: return LoginUser.Response.Failure("Invalid email or password")

        if (!passwords.verify(req.password, user.passwordHash)) return LoginUser.Response.Failure("Invalid email or password")

        return LoginUser.Response.Success(issueToken(user, req.deviceInfo))
    }

    override suspend fun refresh(req: UpdateRefreshToken.Request): UpdateRefreshToken.Response {
        val hash = tokens.hashRefreshToken(req.refreshToken)
        val token =
            refreshTokens.findByTokenHash(hash)
                ?: return UpdateRefreshToken.Response.Failure("Invalid refresh token")

        if (token.revokedAt != null) {
            refreshTokens.revokeAllForUser(token.userId)
            return UpdateRefreshToken.Response.Failure("Invalid refresh token")
        }

        if (token.expiresAt < Clock.System.now()) {
            return UpdateRefreshToken.Response.Failure("Invalid refresh token")
        }

        val user =
            users.findById(token.userId)
                ?: return UpdateRefreshToken.Response.Failure("Invalid refresh token")

        refreshTokens.revoke(token.id)
        return UpdateRefreshToken.Response.Success(issueToken(user, token.deviceInfo))
    }

    override suspend fun logout(req: LogoutUser.Request): LogoutUser.Response {
        val token = refreshTokens.findByTokenHash(tokens.hashRefreshToken(req.refreshToken))
        if (token != null && token.revokedAt == null) {
            refreshTokens.revoke(token.id)
        }
        return LogoutUser.Response.Success
    }

    override suspend fun getMe(req: GetMe.Request): GetMe.Response {
        val user =
            users.findById(req.userId)
                ?: return GetMe.Response.NotFound("User not found")
        return GetMe.Response.Success(user.toDto())
    }

    override suspend fun updateMe(req: UpdateMe.Request): UpdateMe.Response {
        val current =
            users.findById(req.userId)
                ?: return UpdateMe.Response.NotFound("User not found")

        val email = req.email ?: current.email
        val displayName = req.displayName ?: current.displayName

        if (!email.equals(current.email, ignoreCase = true)) {
            val existing = users.findByEmail(email)
            if (existing != null && existing.id != current.id) {
                return UpdateMe.Response.EmailTaken("Email is already in use")
            }
        }

        val updated = users.update(current.id, email, displayName)
        return UpdateMe.Response.Success(updated.toDto())
    }

    override suspend fun deleteMe(req: DeleteMe.Request): DeleteMe.Response {
        val user =
            users.findById(req.userId)
                ?: return DeleteMe.Response.NotFound("User not found")
        if (!passwords.verify(req.password, user.passwordHash)) {
            return DeleteMe.Response.InvalidCredentials("Invalid password")
        }
        users.delete(user.id)
        return DeleteMe.Response.Success
    }

    override suspend fun changePassword(req: ChangePassword.Request): ChangePassword.Response {
        val user =
            users.findById(req.userId)
                ?: return ChangePassword.Response.NotFound("User not found")
        if (!passwords.verify(req.currentPassword, user.passwordHash)) {
            return ChangePassword.Response.InvalidCredentials("Invalid password")
        }
        if (req.newPassword.length < 8) {
            return ChangePassword.Response.InvalidCredentials("Password too short (should be more than 8 characters)")
        }
        users.updatePassword(user.id, passwords.hash(req.newPassword))
        refreshTokens.revokeAllForUser(user.id)
        return ChangePassword.Response.Success
    }

    override suspend fun getSessions(req: GetSessions.Request): GetSessions.Response {
        val sessions = refreshTokens.findActiveByUserId(req.userId)
        return GetSessions.Response.Success(sessions.map { it.toSessionDto(current = false) })
    }

    override suspend fun deleteSession(req: DeleteSession.Request): DeleteSession.Response {
        val sessions = refreshTokens.findActiveByUserId(req.userId)
        val session =
            sessions.find { it.id == req.sessionId }
                ?: return DeleteSession.Response.NotFound("Session not found")
        refreshTokens.revoke(session.id)
        return DeleteSession.Response.Success
    }

    private suspend fun issueToken(
        user: UserEntity,
        deviceInfo: String?,
    ): RefreshTokenDto {
        val refresh = tokens.createRefreshToken()
        refreshTokens.save(
            NewRefreshToken(
                userId = user.id,
                tokenHash = tokens.hashRefreshToken(refresh),
                deviceInfo = deviceInfo,
                expiresAt = Clock.System.now() + cfg.refreshTtl,
            ),
        )
        return RefreshTokenDto(
            accessToken = tokens.createAccessToken(user.id),
            refreshToken = refresh,
            expiresIn = cfg.accessTtl.inWholeSeconds,
            user = user.toDto(),
        )
    }
}
