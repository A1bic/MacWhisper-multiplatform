package ru.kovalenko.client.data

class TokenStore(private val kv: KeyValueStore) {
    var accessToken: String?
        get() = kv.get(KEY_ACCESS)
        set(value) = set(KEY_ACCESS, value)

    var refreshToken: String?
        get() = kv.get(KEY_REFRESH)
        set(value) = set(KEY_REFRESH, value)

    fun save(access: String, refresh: String) {
        accessToken = access
        refreshToken = refresh
    }

    fun clear() {
        kv.remove(KEY_ACCESS)
        kv.remove(KEY_REFRESH)
    }

    fun isLoggedIn(): Boolean = !accessToken.isNullOrBlank()

    private fun set(key: String, value: String?) {
        if (value == null) kv.remove(key) else kv.put(key, value)
    }

    private companion object {
        const val KEY_ACCESS = "token.access"
        const val KEY_REFRESH = "token.refresh"
    }
}
