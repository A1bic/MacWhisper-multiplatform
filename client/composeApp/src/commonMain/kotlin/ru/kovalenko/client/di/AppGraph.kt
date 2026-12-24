package ru.kovalenko.client.di

import kotlinx.coroutines.flow.MutableStateFlow
import ru.kovalenko.client.data.ApiClient
import ru.kovalenko.client.data.KeyValueStore
import ru.kovalenko.client.data.SettingsStore
import ru.kovalenko.client.data.TokenStore
import ru.kovalenko.client.data.createKeyValueStore

object AppGraph {
    val keyValueStore: KeyValueStore by lazy { createKeyValueStore() }
    val tokenStore: TokenStore by lazy { TokenStore(keyValueStore) }
    val settingsStore: SettingsStore by lazy { SettingsStore(keyValueStore) }
    val api: ApiClient by lazy { ApiClient(settingsStore, tokenStore) }

    val session = MutableStateFlow(tokenStore.isLoggedIn())

    fun onLoggedIn() {
        session.value = true
    }

    fun onLoggedOut() {
        session.value = false
    }
}
