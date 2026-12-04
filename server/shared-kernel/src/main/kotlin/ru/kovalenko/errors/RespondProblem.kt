package ru.kovalenko.errors

import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.request.path
import io.ktor.server.response.respondText
import kotlinx.serialization.json.Json

val ProblemJson: ContentType = ContentType("application", "problem+json")

private val problemFormat =
    Json {
        encodeDefaults = true
        explicitNulls = false
    }

suspend fun ApplicationCall.respondProblem(
    status: HttpStatusCode,
    detail: String? = null,
    code: String? = null,
    errors: List<FieldError> = emptyList(),
) {
    val problem =
        ErrorResponse(
            title = status.description,
            status = status.value,
            detail = detail,
            instance = request.path(),
            code = code,
            errors = errors,
        )
    respondText(problemFormat.encodeToString(problem), ProblemJson, status)
}
