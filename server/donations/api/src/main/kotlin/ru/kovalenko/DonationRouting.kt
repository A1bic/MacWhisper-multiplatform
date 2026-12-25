package ru.kovalenko

import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.auth.authenticate
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import ru.kovalenko.dto.DonationResultDto
import ru.kovalenko.errors.respondProblem
import ru.kovalenko.operations.Donate
import ru.kovalenko.services.DonationService

fun Application.configureDonationRouting(donationService: DonationService) {
    routing {
        authenticate("jwt") {
            route("/api/v1/donations") {
                post {
                    val request = call.receive<Donate.Request>()
                    when (val response = donationService.donate(request)) {
                        is Donate.Response.Success -> {
                            call.respond(
                                HttpStatusCode.OK,
                                DonationResultDto(status = "SUCCEEDED", operationId = response.operationId),
                            )
                        }

                        is Donate.Response.Declined -> {
                            call.respond(
                                HttpStatusCode.OK,
                                DonationResultDto(
                                    status = "DECLINED",
                                    operationId = response.operationId,
                                    errorCode = response.errorCode,
                                    message = messageFor(response.errorCode),
                                ),
                            )
                        }

                        is Donate.Response.Invalid -> {
                            call.respondProblem(HttpStatusCode.BadRequest, response.message, "VALIDATION_ERROR")
                        }

                        is Donate.Response.Unavailable -> {
                            call.respondProblem(HttpStatusCode.ServiceUnavailable, response.message, "PAYMENT_UNAVAILABLE")
                        }
                    }
                }
            }
        }
    }
}

private fun messageFor(errorCode: String): String =
    when (errorCode) {
        "INSUFFICIENT_FUNDS" -> "Недостаточно средств на карте"
        "INVALID_CARD_DETAILS" -> "Проверьте номер, срок действия и CVV"
        "CARD_UNAVAILABLE" -> "Карта недоступна для оплаты"
        "CVV_REISSUE_REQUIRED", "CVV_ENDPOINT_UNAVAILABLE" -> "Не удалось подтвердить CVV"
        "CHECK_STATUS" -> "Не удалось подтвердить статус карты"
        "CONFLICT" -> "Запрос уже был отправлен. Начните оплату заново"
        else -> "Оплата отклонена"
    }
