package ru.kovalenko.errors

data class RetryPolicy(
    val maxAttempts: Int = 3,
    val backoffBaseMs: Long = 1_000,
) {
    fun backoffMillis(attempt: Int): Long = backoffBaseMs shl (attempt - 1)
}
