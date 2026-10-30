package com.cloudsound.music.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.webDavDataStore: DataStore<Preferences> by preferencesDataStore(name = "webdav_config")

/**
 * 只负责 WebDAV 凭据的读写，与 UI 完全解耦。
 * 内存中保留一份副本供 OkHttp 拦截器同步读取。
 */
class CredentialsStore(private val context: Context) {

    private object Keys {
        val SERVER = stringPreferencesKey("server_url")
        val USER = stringPreferencesKey("username")
        val PASSWORD = stringPreferencesKey("password")
    }

    @Volatile
    private var cached: WebDavConfig? = null

    val current: WebDavConfig? get() = cached

    val flow: Flow<WebDavConfig?> = context.webDavDataStore.data.map { prefs ->
        prefs.toConfig().also { cached = it }
    }

    suspend fun load(): WebDavConfig? {
        val prefs = context.webDavDataStore.data.first()
        return prefs.toConfig().also { cached = it }
    }

    suspend fun save(config: WebDavConfig) {
        context.webDavDataStore.edit { prefs ->
            prefs[Keys.SERVER] = config.serverUrl
            prefs[Keys.USER] = config.username
            prefs[Keys.PASSWORD] = config.password
        }
        cached = config
    }

    suspend fun clear() {
        context.webDavDataStore.edit { it.clear() }
        cached = null
    }

    private fun Preferences.toConfig(): WebDavConfig? {
        val server = this[Keys.SERVER]?.takeIf { it.isNotBlank() } ?: return null
        return WebDavConfig(
            serverUrl = server,
            username = this[Keys.USER].orEmpty(),
            password = this[Keys.PASSWORD].orEmpty()
        )
    }
}
