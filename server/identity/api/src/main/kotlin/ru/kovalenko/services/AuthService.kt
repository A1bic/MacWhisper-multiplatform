package ru.kovalenko.services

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

interface AuthService {
    suspend fun register(req: RegisterUser.Request): RegisterUser.Response

    suspend fun login(req: LoginUser.Request): LoginUser.Response

    suspend fun refresh(req: UpdateRefreshToken.Request): UpdateRefreshToken.Response

    suspend fun logout(req: LogoutUser.Request): LogoutUser.Response

    suspend fun getMe(req: GetMe.Request): GetMe.Response

    suspend fun updateMe(req: UpdateMe.Request): UpdateMe.Response

    suspend fun deleteMe(req: DeleteMe.Request): DeleteMe.Response

    suspend fun changePassword(req: ChangePassword.Request): ChangePassword.Response

    suspend fun getSessions(req: GetSessions.Request): GetSessions.Response

    suspend fun deleteSession(req: DeleteSession.Request): DeleteSession.Response
}
