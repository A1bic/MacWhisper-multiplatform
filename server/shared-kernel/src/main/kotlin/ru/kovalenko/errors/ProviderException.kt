package ru.kovalenko.errors

sealed class ProviderException(
    message: String,
) : RuntimeException(message) {
    class Retryable(
        message: String,
    ) : ProviderException(message)

    class Permanent(
        message: String,
    ) : ProviderException(message)
}
