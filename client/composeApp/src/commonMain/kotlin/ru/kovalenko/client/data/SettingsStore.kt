package ru.kovalenko.client.data

import kotlinx.serialization.Serializable

@Serializable
data class EngineSettings(
    val baseUrl: String = "",
    val apiKey: String = "",
    val model: String = "",
) {
    fun toDto() = EngineDto(baseUrl, apiKey, model)

    fun isComplete(): Boolean = baseUrl.isNotBlank() && model.isNotBlank()
}

@Serializable
data class AppSettings(
    val serverUrl: String = "",
    val transcribeEngine: EngineSettings = EngineSettings(),
    val chatEngine: EngineSettings = EngineSettings(),
)

class SettingsStore(private val kv: KeyValueStore) {
    fun load(): AppSettings {
        val raw = kv.get(KEY) ?: return AppSettings(serverUrl = defaultBaseUrl())
        return runCatching { appJson.decodeFromString<AppSettings>(raw) }
            .getOrElse { AppSettings(serverUrl = defaultBaseUrl()) }
    }

    fun save(settings: AppSettings) {
        kv.put(KEY, appJson.encodeToString(settings))
    }

    fun update(transform: (AppSettings) -> AppSettings): AppSettings {
        val updated = transform(load())
        save(updated)
        return updated
    }

    private companion object {
        const val KEY = "settings"
    }
}
