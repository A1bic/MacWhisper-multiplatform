package ru.kovalenko

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.serialization.Serializable
import ru.kovalenko.errors.ProviderException
import kotlin.coroutines.cancellation.CancellationException

@Serializable
data class ZBankPaymentRequest(
    val number: String,
    val expiryMonth: Int,
    val expiryYear: Int,
    val cvv: String,
    val amountKopecks: Long,
)

@Serializable
data class ZBankOperation(
    val id: String,
    val kind: String = "",
    val status: String = "",
    val amountKopecks: Long = 0,
    val sourceAccountId: String? = null,
    val destinationAccountId: String? = null,
    val itemId: String? = null,
    val errorCode: String? = null,
    val createdAt: String = "",
)

class ZBankClient(
    private val http: HttpClient,
    private val baseUrl: String,
    private val apiKey: String,
) {
    suspend fun pay(
        request: ZBankPaymentRequest,
        idempotencyKey: String,
    ): ZBankOperation {
        val response =
            try {
                http.post(baseUrl.trimEnd('/') + "/api/partner/payments") {
                    contentType(ContentType.Application.Json)
                    bearerAuth(apiKey)
                    header("Idempotency-Key", idempotencyKey)
                    setBody(request)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                throw ProviderException.Retryable("Z-Bank unreachable: ${e::class.simpleName}")
            }

        return when (response.status.value) {
            200, 422 -> response.body()
            503, 504 -> throw ProviderException.Retryable("Z-Bank unavailable: ${response.status.value}")
            401, 403 -> throw ProviderException.Permanent("Z-Bank merchant key rejected: ${response.status.value}")
            else -> throw ProviderException.Permanent("Z-Bank error: ${response.status.value}")
        }
    }
}
