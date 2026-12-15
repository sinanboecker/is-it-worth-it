package com.isitworthit.app.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "settings")
private val SERVER_URL = stringPreferencesKey("server_url")
private val THEME = stringPreferencesKey("theme")
private val LAST_SEEN_VERSION = stringPreferencesKey("last_seen_version")
private val TIMER_ITEM = intPreferencesKey("timer_item")
private val TIMER_NAME = stringPreferencesKey("timer_name")
private val TIMER_START = longPreferencesKey("timer_start")
private val UP_NEXT = stringPreferencesKey("up_next")

/** A running play timer: the game, and when it was started (epoch milliseconds). */
data class PlayTimer(val itemId: Int, val name: String, val startedAt: Long) {
    fun minutes(now: Long = System.currentTimeMillis()): Long = maxOf(0, (now - startedAt) / 60_000)
}

enum class ThemeMode(val label: String) { System("System"), Light("Light"), Dark("Dark") }

class AppPreferences(private val context: Context) {
    val serverUrl: Flow<String?> = context.dataStore.data.map { it[SERVER_URL] }
    val theme: Flow<ThemeMode> = context.dataStore.data.map { prefs ->
        ThemeMode.entries.find { it.name == prefs[THEME] } ?: ThemeMode.System
    }

    val upNext: Flow<UpNextOrder> = context.dataStore.data.map { prefs ->
        UpNextOrder.entries.find { it.name == prefs[UP_NEXT] } ?: UpNextOrder.Oldest
    }

    suspend fun setUpNext(order: UpNextOrder) {
        context.dataStore.edit { it[UP_NEXT] = order.name }
    }

    /** The version whose changes were shown last; null on the first start. */
    val lastSeenVersion: Flow<String?> = context.dataStore.data.map { it[LAST_SEEN_VERSION] }

    suspend fun setLastSeenVersion(version: String) {
        context.dataStore.edit { it[LAST_SEEN_VERSION] = version }
    }

    val timer: Flow<PlayTimer?> = context.dataStore.data.map { prefs ->
        prefs[TIMER_ITEM]?.let { PlayTimer(it, prefs[TIMER_NAME] ?: "", prefs[TIMER_START] ?: 0) }
    }

    suspend fun startTimer(itemId: Int, name: String) {
        context.dataStore.edit {
            it[TIMER_ITEM] = itemId
            it[TIMER_NAME] = name
            it[TIMER_START] = System.currentTimeMillis()
        }
    }

    suspend fun clearTimer() {
        context.dataStore.edit { prefs ->
            prefs.remove(TIMER_ITEM)
            prefs.remove(TIMER_NAME)
            prefs.remove(TIMER_START)
        }
    }

    suspend fun setServerUrl(url: String) {
        context.dataStore.edit { it[SERVER_URL] = normalizeServerUrl(url) }
    }

    suspend fun setTheme(mode: ThemeMode) {
        context.dataStore.edit { it[THEME] = mode.name }
    }
}

/** `192.168.1.10:8820/` → `http://192.168.1.10:8820`: plain HTTP unless a scheme is given, no trailing slash. */
fun normalizeServerUrl(input: String): String {
    val trimmed = input.trim().trimEnd('/')
    return if ("://" in trimmed) trimmed else "http://$trimmed"
}
