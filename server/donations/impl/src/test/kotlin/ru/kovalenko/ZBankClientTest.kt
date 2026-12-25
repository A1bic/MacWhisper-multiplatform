package ru.kovalenko

import io.ktor.client.engine.mock.MockRequestHandler
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.runBlocking
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import ru.kovalenko.errors.ProviderException

class ZBankClientTest {
    private fun client(handler: MockRequestHandler): ZBankClient =
        ZBankClient(mockHttpClient(handler), "https://bank.example", "merchant-key")

    private val request = ZBankPaymentRequest("4000000000000002", 10, 2029, "007", 10000)

    @Test
    fun `parses succeeded operation and sends idempotency key`() {
        val keys = mutableListOf<String?>()
        val client =
            client { req ->
                keys += req.headers["Idempotency-Key"]
                respond(
                    """{"id":"op-1","status":"SUCCEEDED","amountKopecks":10000,"createdAt":"2026-12-25T10:44:38Z"}""",
                    HttpStatusCode.OK,
                    headersOf(HttpHeaders.ContentType, "application/json"),
                )
            }

        val operation = runBlocking { client.pay(request, "idem-1") }

        assertThat(operation.status).isEqualTo("SUCCEEDED")
        assertThat(operation.id).isEqualTo("op-1")
        assertThat(keys).containsExactly("idem-1")
    }

    @Test
    fun `parses declined operation on 422`() {
        val client =
            client {
                respond(
                    """{"id":"op-2","status":"DECLINED","amountKopecks":10000,"errorCode":"INSUFFICIENT_FUNDS","createdAt":"2026-12-25T10:44:38Z"}""",
                    HttpStatusCode.UnprocessableEntity,
                    headersOf(HttpHeaders.ContentType, "application/json"),
                )
            }

        val operation = runBlocking { client.pay(request, "idem-2") }

        assertThat(operation.status).isEqualTo("DECLINED")
        assertThat(operation.errorCode).isEqualTo("INSUFFICIENT_FUNDS")
    }

    @Test
    fun `throws retryable on 503`() {
        val client =
            client {
                respond("", HttpStatusCode.ServiceUnavailable)
            }

        assertThatThrownBy {
            runBlocking { client.pay(request, "idem-3") }
        }.isInstanceOf(ProviderException.Retryable::class.java)
    }

    @Test
    fun `throws permanent on 401`() {
        val client =
            client {
                respond(
                    """{"code":"UNAUTHORIZED","message":"bad key"}""",
                    HttpStatusCode.Unauthorized,
                    headersOf(HttpHeaders.ContentType, "application/json"),
                )
            }

        assertThatThrownBy {
            runBlocking { client.pay(request, "idem-4") }
        }.isInstanceOf(ProviderException.Permanent::class.java)
    }
}
