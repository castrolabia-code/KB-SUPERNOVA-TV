package com.castrolabs.kbsupernova.core.data.repo

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

enum class NavigationMode(val label: String, val description: String) {
    BAR("Barra horizontal", "Logos de canales en la parte inferior mientras mirás"),
    GRID("Grilla tradicional", "Cuadrícula de canales con programación"),
}

data class AppSettings(
    val navigationMode: NavigationMode = NavigationMode.BAR,
    val epgEnabled: Boolean = true,
    val epgUrls: Set<String> = emptySet(),
)

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

class SettingsRepository(context: Context) {
    private val store = context.applicationContext.settingsStore

    private object Keys {
        val NAV = stringPreferencesKey("navigation_mode")
        val EPG = booleanPreferencesKey("epg_enabled")
        val EPG_URLS = stringSetPreferencesKey("epg_urls")
    }

    val settings: Flow<AppSettings> = store.data.map { p ->
        AppSettings(
            navigationMode = p[Keys.NAV]?.let { runCatching { NavigationMode.valueOf(it) }.getOrNull() } ?: NavigationMode.BAR,
            epgEnabled = p[Keys.EPG] ?: true,
            epgUrls = p[Keys.EPG_URLS] ?: emptySet(),
        )
    }

    suspend fun current(): AppSettings = settings.first()

    suspend fun setNavigationMode(mode: NavigationMode) = store.edit { it[Keys.NAV] = mode.name }
    suspend fun setEpgEnabled(enabled: Boolean) = store.edit { it[Keys.EPG] = enabled }
    suspend fun setEpgUrls(urls: Set<String>) = store.edit { it[Keys.EPG_URLS] = urls }
}
