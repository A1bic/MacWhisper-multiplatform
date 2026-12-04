package ru.kovalenko

import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.application.log
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.plugins.NotFoundException
import io.ktor.server.plugins.statuspages.StatusPages
import ru.kovalenko.errors.respondProblem

fun Application.configureErrorHandling() {
    install(StatusPages) {
        exception<BadRequestException> { call, e ->
            call.respondProblem(HttpStatusCode.BadRequest, e.message, "BAD_REQUEST")
        }
        exception<NotFoundException> { call, e ->
            call.respondProblem(HttpStatusCode.NotFound, e.message, "NOT_FOUND")
        }
        exception<Throwable> { call, e ->
            call.application.log.error("Unhandled error on ${call.request.local.uri}", e)
            call.respondProblem(HttpStatusCode.InternalServerError, "Internal server error", "INTERNAL_ERROR")
        }
    }
}
