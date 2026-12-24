package ru.kovalenko

import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.auth.authenticate
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import ru.kovalenko.errors.respondProblem
import ru.kovalenko.id.SummaryId
import ru.kovalenko.id.TranscriptionId
import ru.kovalenko.operations.CreateSummaryRequest
import ru.kovalenko.operations.DeleteSummary
import ru.kovalenko.operations.GetAllSummaries
import ru.kovalenko.operations.GetSummary
import ru.kovalenko.operations.QueueSummary
import ru.kovalenko.services.SummaryService
import kotlin.uuid.Uuid

fun Application.configureSummarizationRouting(summaryService: SummaryService) {
    routing {
        authenticate("jwt") {
            route("/api/v1") {
                route("/transcriptions/{transcriptionId}/summaries") {
                    get {
                        val transcriptionId =
                            call.parameters["transcriptionId"]
                                ?.let(Uuid::parseOrNull)
                                ?.let(::TranscriptionId)
                                ?: return@get call.respondProblem(HttpStatusCode.BadRequest, "Invalid transcriptionId", "INVALID_ID")

                        when (val r = summaryService.getAllSummaries(GetAllSummaries.Request(call.userId(), transcriptionId))) {
                            is GetAllSummaries.Response.Success -> call.respond(HttpStatusCode.OK, r.summaries)
                            is GetAllSummaries.Response.NotFound -> call.respondProblem(HttpStatusCode.NotFound, r.message, "NOT_FOUND")
                        }
                    }

                    post {
                        val transcriptionId =
                            call.parameters["transcriptionId"]
                                ?.let(Uuid::parseOrNull)
                                ?.let(::TranscriptionId)
                                ?: return@post call.respondProblem(HttpStatusCode.BadRequest, "Invalid transcriptionId", "INVALID_ID")

                        val body = call.receive<CreateSummaryRequest>()

                        when (
                            val r =
                                summaryService.queueSummary(
                                    QueueSummary.Request(call.userId(), transcriptionId, body.kind, body.engine, body.prompt),
                                )
                        ) {
                            is QueueSummary.Response.Success -> {
                                call.respond(HttpStatusCode.Accepted, r.dto)
                            }

                            is QueueSummary.Response.NotFound -> {
                                call.respondProblem(HttpStatusCode.NotFound, r.message, "NOT_FOUND")
                            }

                            is QueueSummary.Response.NotReady -> {
                                call.respondProblem(HttpStatusCode.Conflict, r.message, "NOT_READY")
                            }

                            is QueueSummary.Response.Invalid -> {
                                call.respondProblem(
                                    HttpStatusCode.BadRequest,
                                    r.message,
                                    "VALIDATION_ERROR",
                                )
                            }

                            is QueueSummary.Response.Unavailable -> {
                                call.respondProblem(
                                    HttpStatusCode.ServiceUnavailable,
                                    r.message,
                                    "SERVICE_UNAVAILABLE",
                                )
                            }
                        }
                    }
                }
                route("/summaries/{summaryId}") {
                    get {
                        val summaryId =
                            call.parameters["summaryId"]
                                ?.let(Uuid::parseOrNull)
                                ?.let(::SummaryId)
                                ?: return@get call.respondProblem(HttpStatusCode.BadRequest, "Invalid summaryId", "INVALID_ID")

                        when (val r = summaryService.getSummary(GetSummary.Request(call.userId(), summaryId))) {
                            is GetSummary.Response.Success -> call.respond(HttpStatusCode.OK, r.dto)
                            is GetSummary.Response.NotFound -> call.respondProblem(HttpStatusCode.NotFound, r.message, "NOT_FOUND")
                        }
                    }

                    delete {
                        val summaryId =
                            call.parameters["summaryId"]
                                ?.let(Uuid::parseOrNull)
                                ?.let(::SummaryId)
                                ?: return@delete call.respondProblem(HttpStatusCode.BadRequest, "Invalid summaryId", "INVALID_ID")

                        when (val r = summaryService.deleteSummary(DeleteSummary.Request(call.userId(), summaryId))) {
                            is DeleteSummary.Response.Success -> call.respond(HttpStatusCode.OK, r.dto)
                            is DeleteSummary.Response.NotFound -> call.respondProblem(HttpStatusCode.NotFound, r.message, "NOT_FOUND")
                        }
                    }
                }
            }
        }
    }
}
