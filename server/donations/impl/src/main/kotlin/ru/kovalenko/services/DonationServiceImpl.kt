package ru.kovalenko.services

import kotlinx.coroutines.delay
import ru.kovalenko.ZBankClient
import ru.kovalenko.ZBankPaymentRequest
import ru.kovalenko.errors.ProviderException
import ru.kovalenko.errors.RetryPolicy
import ru.kovalenko.operations.Donate
import kotlin.uuid.Uuid

class DonationServiceImpl(
    private val zbank: ZBankClient,
    private val retryPolicy: RetryPolicy = RetryPolicy(),
) : DonationService {
    override suspend fun donate(request: Donate.Request): Donate.Response {
        val number = request.number.replace(" ", "")
        val invalid = validate(number, request.expiryMonth, request.expiryYear, request.cvv, request.amountKopecks)
        if (invalid != null) return Donate.Response.Invalid(invalid)

        val idempotencyKey = Uuid.random().toString()
        val payment = ZBankPaymentRequest(number, request.expiryMonth, request.expiryYear, request.cvv, request.amountKopecks)

        var attempt = 1
        while (true) {
            try {
                val operation = zbank.pay(payment, idempotencyKey)
                return when (operation.status) {
                    "SUCCEEDED" -> Donate.Response.Success(operation.id)
                    "DECLINED" -> Donate.Response.Declined(operation.id, operation.errorCode ?: "DECLINED")
                    else -> Donate.Response.Unavailable("Не удалось провести оплату")
                }
            } catch (_: ProviderException.Retryable) {
                if (attempt >= retryPolicy.maxAttempts) {
                    return Donate.Response.Unavailable("Сервис оплаты временно недоступен")
                }
                delay(retryPolicy.backoffMillis(attempt))
                attempt++
            } catch (_: ProviderException.Permanent) {
                return Donate.Response.Unavailable("Сервис оплаты временно недоступен")
            }
        }
    }

    private fun validate(
        number: String,
        expiryMonth: Int,
        expiryYear: Int,
        cvv: String,
        amountKopecks: Long,
    ): String? =
        when {
            !Regex("^\\d{16}$").matches(number) -> "Номер карты должен содержать 16 цифр"
            expiryMonth !in 1..12 -> "Неверный месяц окончания"
            expiryYear !in 2000..9999 -> "Неверный год окончания"
            !Regex("^\\d{3}$").matches(cvv) -> "CVV должен содержать 3 цифры"
            amountKopecks <= 0 -> "Сумма должна быть больше нуля"
            else -> null
        }
}
