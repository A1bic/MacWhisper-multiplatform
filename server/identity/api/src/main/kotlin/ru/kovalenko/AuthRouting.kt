package ru.kovalenko

import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.auth.authenticate
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.patch
import io.ktor.server.routing.post
import io.ktor.server.routing.put
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import ru.kovalenko.errors.respondProblem
import ru.kovalenko.id.RefreshTokenId
import ru.kovalenko.operations.ChangePassword
import ru.kovalenko.operations.ChangePasswordRequest
import ru.kovalenko.operations.DeleteMe
import ru.kovalenko.operations.DeleteMeRequest
import ru.kovalenko.operations.DeleteSession
import ru.kovalenko.operations.GetMe
import ru.kovalenko.operations.GetSessions
import ru.kovalenko.operations.LoginUser
import ru.kovalenko.operations.LogoutUser
import ru.kovalenko.operations.RegisterUser
import ru.kovalenko.operations.UpdateMe
import ru.kovalenko.operations.UpdateMeRequest
import ru.kovalenko.operations.UpdateRefreshToken
import ru.kovalenko.services.AuthService
import kotlin.uuid.Uuid

fun Application.configureAuthRouting(authService: AuthService) {
    routing {
        route("/api/v1/auth") {
            post("/register") {
                val request = call.receive<RegisterUser.Request>()
                when (val r = authService.register(request)) {
                    is RegisterUser.Response.Success -> call.respond(HttpStatusCode.Created, r.userDto)
                    is RegisterUser.Response.Failure -> call.respondProblem(HttpStatusCode.BadRequest, r.message, "VALIDATION_ERROR")
                    is RegisterUser.Response.EmailTaken -> call.respondProblem(HttpStatusCode.Conflict, r.message, "EMAIL_TAKEN")
                }
            }
            post("/login") {
                val request = call.receive<LoginUser.Request>()
                when (val r = authService.login(request)) {
                    is LoginUser.Response.Success -> call.respond(HttpStatusCode.OK, r.dto)
                    is LoginUser.Response.Failure -> call.respondProblem(HttpStatusCode.Unauthorized, r.message, "INVALID_CREDENTIALS")
                }
            }
            post("/refresh") {
                val request = call.receive<UpdateRefreshToken.Request>()
                when (val r = authService.refresh(request)) {
                    is UpdateRefreshToken.Response.Success -> {
                        call.respond(HttpStatusCode.OK, r.dto)
                    }

                    is UpdateRefreshToken.Response.Failure -> {
                        call.respondProblem(
                            HttpStatusCode.Unauthorized,
                            r.error,
                            "INVALID_CREDENTIALS",
                        )
                    }
                }
            }
        }
        authenticate("jwt") {
            route("/api/v1/auth") {
                post("/logout") {
                    val request = call.receive<LogoutUser.Request>()
                    authService.logout(request)
                    call.respond(HttpStatusCode.NoContent)
                }
            }
            route("/api/v1/me") {
                get {
                    when (val r = authService.getMe(GetMe.Request(call.userId()))) {
                        is GetMe.Response.Success -> call.respond(HttpStatusCode.OK, r.user)
                        is GetMe.Response.NotFound -> call.respondProblem(HttpStatusCode.NotFound, r.message, "NOT_FOUND")
                    }
                }
                patch {
                    val body = call.receive<UpdateMeRequest>()
                    when (val r = authService.updateMe(UpdateMe.Request(call.userId(), body.email, body.displayName))) {
                        is UpdateMe.Response.Success -> call.respond(HttpStatusCode.OK, r.user)
                        is UpdateMe.Response.NotFound -> call.respondProblem(HttpStatusCode.NotFound, r.message, "NOT_FOUND")
                        is UpdateMe.Response.EmailTaken -> call.respondProblem(HttpStatusCode.Conflict, r.message, "EMAIL_TAKEN")
                    }
                }
                delete {
                    val body = call.receive<DeleteMeRequest>()
                    when (val r = authService.deleteMe(DeleteMe.Request(call.userId(), body.password))) {
                        is DeleteMe.Response.Success -> {
                            call.respond(HttpStatusCode.NoContent)
                        }

                        is DeleteMe.Response.InvalidCredentials -> {
                            call.respondProblem(
                                HttpStatusCode.Unauthorized,
                                r.message,
                                "INVALID_CREDENTIALS",
                            )
                        }

                        is DeleteMe.Response.NotFound -> {
                            call.respondProblem(HttpStatusCode.NotFound, r.message, "NOT_FOUND")
                        }
                    }
                }
                put("/password") {
                    val body = call.receive<ChangePasswordRequest>()
                    when (
                        val r =
                            authService.changePassword(
                                ChangePassword.Request(call.userId(), body.currentPassword, body.newPassword),
                            )
                    ) {
                        is ChangePassword.Response.Success -> {
                            call.respond(HttpStatusCode.NoContent)
                        }

                        is ChangePassword.Response.InvalidCredentials -> {
                            call.respondProblem(
                                HttpStatusCode.Unauthorized,
                                r.message,
                                "INVALID_CREDENTIALS",
                            )
                        }

                        is ChangePassword.Response.NotFound -> {
                            call.respondProblem(HttpStatusCode.NotFound, r.message, "NOT_FOUND")
                        }
                    }
                }
                get("/sessions") {
                    when (val r = authService.getSessions(GetSessions.Request(call.userId()))) {
                        is GetSessions.Response.Success -> call.respond(HttpStatusCode.OK, r.sessions)
                    }
                }
                delete("/sessions/{sessionId}") {
                    val sessionId =
                        call.parameters["sessionId"]
                            ?.let(Uuid::parseOrNull)
                            ?.let(::RefreshTokenId)
                            ?: return@delete call.respondProblem(HttpStatusCode.BadRequest, "Invalid sessionId", "INVALID_ID")

                    when (val r = authService.deleteSession(DeleteSession.Request(call.userId(), sessionId))) {
                        is DeleteSession.Response.Success -> call.respond(HttpStatusCode.NoContent)
                        is DeleteSession.Response.NotFound -> call.respondProblem(HttpStatusCode.NotFound, r.message, "NOT_FOUND")
                    }
                }
            }
        }
    }
}
