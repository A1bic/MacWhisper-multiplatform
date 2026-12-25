package ru.kovalenko.services

import io.ktor.client.engine.mock.MockRequestHandler
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.runBlocking
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import ru.kovalenko.ZBankClient
import ru.kovalenko.errors.RetryPolicy
import ru.kovalenko.mockHttpClient
import ru.kovalenko.operations.Donate

class DonationServiceImplTest {
    private val validRequest =
        Donate.Request(
            number = "4000 0000 0000 0002",
            expiryMonth = 10,
            expiryYear = 2029,
            cvv = "007",
            amountKopecks = 10000,
        )

    private fun succeededOperation(id: String) =
        """{"id":"$id","status":"SUCCEEDED","amountKopecks":10000,"createdAt":"2026-12-25T10:44:38Z"}"""

    private fun service(
        handler: MockRequestHandler,
        retry: RetryPolicy = RetryPolicy(),
    ): DonationServiceImpl =
        DonationServiceImpl(
            ZBankClient(mockHttpClient(handler), "https://bank.example", "key"),
            retry,
        )

    @Test
    fun `rejects malformed card without calling provider`() {
        var calls = 0
        val service =
            service(
                {
                    calls++
                    respond(succeededOperation("op-1"), HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
                },
            )

        val response = runBlocking { service.donate(validRequest.copy(number = "1234")) }

        assertThat(response).isInstanceOf(Donate.Response.Invalid::class.java)
        assertThat(calls).isZero()
    }

    @Test
    fun `returns success with operation id`() {
        val service =
            service({
                respond(succeededOperation("op-9"), HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
            })

        val response = runBlocking { service.donate(validRequest) }

        assertThat(response).isEqualTo(Donate.Response.Success("op-9"))
    }

    @Test
    fun `returns declined with error code`() {
        val service =
            service({
                respond(
                    """{"id":"op-2","status":"DECLINED","errorCode":"INSUFFICIENT_FUNDS","createdAt":"2026-12-25T10:44:38Z"}""",
                    HttpStatusCode.UnprocessableEntity,
                    headersOf(HttpHeaders.ContentType, "application/json"),
                )
            })

        val response = runBlocking { service.donate(validRequest) }

        assertThat(response).isEqualTo(Donate.Response.Declined("op-2", "INSUFFICIENT_FUNDS"))
    }

    @Test
    fun `retries with the same idempotency key then succeeds`() {
        val keys = mutableListOf<String?>()
        var call = 0
        val service =
            service(
                { req ->
                    call++
                    keys += req.headers["Idempotency-Key"]
                    if (call == 1) {
                        respond("", HttpStatusCode.ServiceUnavailable)
                    } else {
                        respond(succeededOperation("op-3"), HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
                    }
                },
                retry = RetryPolicy(maxAttempts = 3, backoffBaseMs = 1),
            )

        val response = runBlocking { service.donate(validRequest) }

        assertThat(response).isEqualTo(Donate.Response.Success("op-3"))
        assertThat(keys).hasSize(2)
        assertThat(keys[0]).isEqualTo(keys[1])
        assertThat(keys[0]).isNotNull()
    }

    @Test
    fun `returns unavailable after retries exhausted`() {
        val service =
            service(
                { respond("", HttpStatusCode.ServiceUnavailable) },
                retry = RetryPolicy(maxAttempts = 2, backoffBaseMs = 1),
            )

        val response = runBlocking { service.donate(validRequest) }

        assertThat(response).isInstanceOf(Donate.Response.Unavailable::class.java)
    }
}
