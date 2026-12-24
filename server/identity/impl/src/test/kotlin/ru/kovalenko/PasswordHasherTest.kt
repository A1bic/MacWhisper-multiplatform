package ru.kovalenko

import kotlinx.coroutines.runBlocking
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class PasswordHasherTest {
    private val hasher = PasswordHasher()

    @Test
    fun `hash does not contain the raw password`() {
        val hash = runBlocking { hasher.hash("password123") }

        assertThat(hash).isNotEqualTo("password123").doesNotContain("password123")
    }

    @Test
    fun `verify accepts the original password`() {
        val hash = runBlocking { hasher.hash("password123") }

        assertThat(runBlocking { hasher.verify("password123", hash) }).isTrue()
    }

    @Test
    fun `verify rejects a different password`() {
        val hash = runBlocking { hasher.hash("password123") }

        assertThat(runBlocking { hasher.verify("password124", hash) }).isFalse()
    }

    @Test
    fun `same password gets a different hash each time`() {
        val first = runBlocking { hasher.hash("password123") }
        val second = runBlocking { hasher.hash("password123") }

        assertThat(first).isNotEqualTo(second)
    }
}
