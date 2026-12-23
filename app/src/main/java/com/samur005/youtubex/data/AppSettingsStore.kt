package com.samur005.youtubex.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.samur005.youtubex.core.innertube.network.ProxyConfig
import com.samur005.youtubex.core.innertube.network.ProxyMode
import com.samur005.youtubex.core.ui.theme.ColorStyle
import com.samur005.youtubex.core.ui.theme.ThemeMode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore by preferencesDataStore(name = "youtubex_settings")

enum class AppIconStyle(val label: String) {
    DARK_17("Тёмная (17)"),
    LIGHT_16("Светлая (16)")
}

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.AUTO,
    val colorStyle: ColorStyle = ColorStyle.YOUTUBE_ORIGINAL,
    val appIcon: AppIconStyle = AppIconStyle.DARK_17,
    val backgroundPlayback: Boolean = true,
    val defaultQualityHeight: Int = 720,
    val saveToMediaStore: Boolean = true,
    val proxyConfig: ProxyConfig = ProxyConfig()
)

@Singleton
class AppSettingsStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    val settings: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        val themeMode = prefs[KEY_THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
            ?: ThemeMode.AUTO
        val colorStyle = prefs[KEY_COLOR_STYLE]?.let { runCatching { ColorStyle.valueOf(it) }.getOrNull() }
            ?: ColorStyle.YOUTUBE_ORIGINAL
        val appIcon = prefs[KEY_APP_ICON]?.let { runCatching { AppIconStyle.valueOf(it) }.getOrNull() }
            ?: AppIconStyle.DARK_17
        val proxyMode = prefs[KEY_PROXY_MODE]?.let { runCatching { ProxyMode.valueOf(it) }.getOrNull() }
            ?: ProxyMode.NONE

        AppSettings(
            themeMode = themeMode,
            colorStyle = colorStyle,
            appIcon = appIcon,
            backgroundPlayback = prefs[KEY_BACKGROUND_PLAYBACK] ?: true,
            defaultQualityHeight = prefs[KEY_DEFAULT_QUALITY] ?: 720,
            saveToMediaStore = prefs[KEY_SAVE_MEDIASTORE] ?: true,
            proxyConfig = ProxyConfig(
                mode = proxyMode,
                host = prefs[KEY_PROXY_HOST] ?: "",
                port = prefs[KEY_PROXY_PORT] ?: 1080
            )
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[KEY_THEME_MODE] = mode.name }
    }

    suspend fun setColorStyle(style: ColorStyle) {
        context.dataStore.edit { it[KEY_COLOR_STYLE] = style.name }
    }

    suspend fun setAppIcon(icon: AppIconStyle) {
        context.dataStore.edit { it[KEY_APP_ICON] = icon.name }
    }

    suspend fun setBackgroundPlayback(enabled: Boolean) {
        context.dataStore.edit { it[KEY_BACKGROUND_PLAYBACK] = enabled }
    }

    suspend fun setDefaultQuality(height: Int) {
        context.dataStore.edit { it[KEY_DEFAULT_QUALITY] = height }
    }

    suspend fun setSaveToMediaStore(enabled: Boolean) {
        context.dataStore.edit { it[KEY_SAVE_MEDIASTORE] = enabled }
    }

    suspend fun setProxyConfig(config: ProxyConfig) {
        context.dataStore.edit {
            it[KEY_PROXY_MODE] = config.mode.name
            it[KEY_PROXY_HOST] = config.host
            it[KEY_PROXY_PORT] = config.port
        }
    }

    companion object {
        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_COLOR_STYLE = stringPreferencesKey("color_style")
        private val KEY_APP_ICON = stringPreferencesKey("app_icon")
        private val KEY_BACKGROUND_PLAYBACK = booleanPreferencesKey("background_playback")
        private val KEY_DEFAULT_QUALITY = intPreferencesKey("default_quality")
        private val KEY_SAVE_MEDIASTORE = booleanPreferencesKey("save_mediastore")
        private val KEY_PROXY_MODE = stringPreferencesKey("proxy_mode")
        private val KEY_PROXY_HOST = stringPreferencesKey("proxy_host")
        private val KEY_PROXY_PORT = intPreferencesKey("proxy_port")
    }
}
