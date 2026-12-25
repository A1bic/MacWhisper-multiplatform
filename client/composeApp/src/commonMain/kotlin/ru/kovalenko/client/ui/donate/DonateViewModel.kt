package ru.kovalenko.client.ui.donate

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import ru.kovalenko.client.data.ApiClient
import ru.kovalenko.client.data.ApiError
import ru.kovalenko.client.data.DonateRequestDto

data class DonateState(
    val amountRub: Long = 100,
    val cardNumber: String = "",
    val expiry: String = "",
    val cvv: String = "",
    val loading: Boolean = false,
    val success: Boolean = false,
    val error: String? = null,
)

class DonateViewModel(
    private val api: ApiClient,
) : ViewModel() {
    var state by mutableStateOf(DonateState())
        private set

    fun onAmountSelected(amount: Long) {
        state = state.copy(amountRub = amount, error = null)
    }

    fun onCardNumberChange(value: String) {
        val digits = value.filter { it.isDigit() }.take(16)
        state = state.copy(cardNumber = digits.chunked(4).joinToString(" "), error = null)
    }

    fun onExpiryChange(value: String) {
        val digits = value.filter { it.isDigit() }.take(4)
        val formatted = if (digits.length > 2) digits.substring(0, 2) + "/" + digits.substring(2) else digits
        state = state.copy(expiry = formatted, error = null)
    }

    fun onCvvChange(value: String) {
        state = state.copy(cvv = value.filter { it.isDigit() }.take(3), error = null)
    }

    fun reset() {
        state = DonateState(amountRub = state.amountRub)
    }

    fun submit() {
        val cardNumber = state.cardNumber.replace(" ", "")
        val month =
            state.expiry
                .takeIf { it.length == 5 }
                ?.substringBefore("/")
                ?.toIntOrNull()

        val error =
            when {
                cardNumber.length != 16 -> "Введите 16 цифр номера карты"
                month == null || month !in 1..12 -> "Введите срок действия в формате ММ/ГГ"
                state.cvv.length != 3 -> "Введите CVV (3 цифры)"
                else -> null
            }
        if (error != null) {
            state = state.copy(error = error)
            return
        }
        if (state.loading) return

        val expiryMonth = month ?: return
        val year = state.expiry.substringAfter("/").toInt() + 2000
        val cvv = state.cvv
        val amountKopecks = state.amountRub * 100

        state = state.copy(loading = true, error = null)
        viewModelScope.launch {
            try {
                val result =
                    api.donate(
                        DonateRequestDto(
                            number = cardNumber,
                            expiryMonth = expiryMonth,
                            expiryYear = year,
                            cvv = cvv,
                            amountKopecks = amountKopecks,
                        ),
                    )
                if (result.status == "SUCCEEDED") {
                    state = state.copy(loading = false, success = true)
                } else {
                    state = state.copy(loading = false, error = result.message ?: "Оплата отклонена")
                }
            } catch (e: ApiError) {
                state = state.copy(loading = false, error = e.message ?: "Не удалось отправить донат")
            } catch (e: Exception) {
                state = state.copy(loading = false, error = "Неизвестная ошибка")
            }
        }
    }
}
