package ru.kovalenko

import io.ktor.server.config.ApplicationConfigurationException
import io.ktor.server.config.ConfigLoader
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test

class ConfigLoadingTest {
    @Test
    fun `base config provides development defaults`() {
        val config = ConfigLoader.loadAll("application.yaml")

        assertThat(config.property("db.url").getString()).contains("jdbc:postgresql")
        assertThat(config.property("jwt.issuer").getString()).isEqualTo("macwhisper-backend")
        assertThat(config.property("minio.buckets.recordings").getString()).isEqualTo("recordings")
    }

    @Test
    fun `production profile requires secrets from environment`() {
        assertThatThrownBy { ConfigLoader.loadAll("application.yaml", "application-production.yaml") }
            .isInstanceOf(ApplicationConfigurationException::class.java)
    }
}
