package ru.kovalenko

import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.response.respond
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import kotlinx.serialization.Serializable

@Serializable
data class HealthResponse(
    val status: String,
    val version: String,
)

fun Application.configureHealthRouting() {
    routing {
        get("/api/v1/health") {
            call.respond(HttpStatusCode.OK, HealthResponse("ok", "0.2.0"))
        }
    }
}
