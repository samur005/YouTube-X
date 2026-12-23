package com.samur005.youtubex.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.samur005.youtubex.core.innertube.network.ProxyConfig
import com.samur005.youtubex.core.innertube.network.ProxyMode
import com.samur005.youtubex.core.innertube.vanced.SponsorCategory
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

/** 0 = Авто (максимально доступное качество). */
const val QUALITY_AUTO = 0

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.AUTO,
    val colorStyle: ColorStyle = ColorStyle.YOUTUBE_ORIGINAL,
    val appIcon: AppIconStyle = AppIconStyle.DARK_17,
    val backgroundPlayback: Boolean = true,
    val defaultQualityHeight: Int = 720,
    val wifiQualityHeight: Int = 720,
    val mobileQualityHeight: Int = 480,
    val saveToMediaStore: Boolean = true,
    val proxyConfig: ProxyConfig = ProxyConfig(),
    // Vanced / ReVanced
    val sponsorBlockEnabled: Boolean = true,
    val sponsorCategories: Set<SponsorCategory> = SponsorCategory.defaultEnabled,
    val returnDislikeEnabled: Boolean = true,
    val playerGesturesEnabled: Boolean = true,
    val hideShorts: Boolean = false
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

        val legacyQuality = prefs[KEY_DEFAULT_QUALITY] ?: 720
        val sponsorCategories = prefs[KEY_SPONSOR_CATEGORIES]?.mapNotNull { name ->
            runCatching { SponsorCategory.valueOf(name) }.getOrNull()
        }?.toSet() ?: SponsorCategory.defaultEnabled

        AppSettings(
            themeMode = themeMode,
            colorStyle = colorStyle,
            appIcon = appIcon,
            backgroundPlayback = prefs[KEY_BACKGROUND_PLAYBACK] ?: true,
            defaultQualityHeight = legacyQuality,
            wifiQualityHeight = prefs[KEY_WIFI_QUALITY] ?: legacyQuality,
            mobileQualityHeight = prefs[KEY_MOBILE_QUALITY] ?: 480,
            saveToMediaStore = prefs[KEY_SAVE_MEDIASTORE] ?: true,
            proxyConfig = ProxyConfig(
                mode = proxyMode,
                host = prefs[KEY_PROXY_HOST] ?: "",
                port = prefs[KEY_PROXY_PORT] ?: 1080
            ),
            sponsorBlockEnabled = prefs[KEY_SPONSORBLOCK_ENABLED] ?: true,
            sponsorCategories = sponsorCategories,
            returnDislikeEnabled = prefs[KEY_RETURN_DISLIKE] ?: true,
            playerGesturesEnabled = prefs[KEY_PLAYER_GESTURES] ?: true,
            hideShorts = prefs[KEY_HIDE_SHORTS] ?: false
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

    suspend fun setWifiQuality(height: Int) {
        context.dataStore.edit { it[KEY_WIFI_QUALITY] = height }
    }

    suspend fun setMobileQuality(height: Int) {
        context.dataStore.edit { it[KEY_MOBILE_QUALITY] = height }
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

    suspend fun setSponsorBlockEnabled(enabled: Boolean) {
        context.dataStore.edit { it[KEY_SPONSORBLOCK_ENABLED] = enabled }
    }

    suspend fun setSponsorCategoryEnabled(category: SponsorCategory, enabled: Boolean) {
        context.dataStore.edit { prefs ->
            val current = prefs[KEY_SPONSOR_CATEGORIES]
                ?: SponsorCategory.defaultEnabled.map { it.name }.toSet()
            prefs[KEY_SPONSOR_CATEGORIES] = if (enabled) current + category.name else current - category.name
        }
    }

    suspend fun setReturnDislikeEnabled(enabled: Boolean) {
        context.dataStore.edit { it[KEY_RETURN_DISLIKE] = enabled }
    }

    suspend fun setPlayerGesturesEnabled(enabled: Boolean) {
        context.dataStore.edit { it[KEY_PLAYER_GESTURES] = enabled }
    }

    suspend fun setHideShorts(enabled: Boolean) {
        context.dataStore.edit { it[KEY_HIDE_SHORTS] = enabled }
    }

    companion object {
        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_COLOR_STYLE = stringPreferencesKey("color_style")
        private val KEY_APP_ICON = stringPreferencesKey("app_icon")
        private val KEY_BACKGROUND_PLAYBACK = booleanPreferencesKey("background_playback")
        private val KEY_DEFAULT_QUALITY = intPreferencesKey("default_quality")
        private val KEY_WIFI_QUALITY = intPreferencesKey("wifi_quality")
        private val KEY_MOBILE_QUALITY = intPreferencesKey("mobile_quality")
        private val KEY_SAVE_MEDIASTORE = booleanPreferencesKey("save_mediastore")
        private val KEY_PROXY_MODE = stringPreferencesKey("proxy_mode")
        private val KEY_PROXY_HOST = stringPreferencesKey("proxy_host")
        private val KEY_PROXY_PORT = intPreferencesKey("proxy_port")
        private val KEY_SPONSORBLOCK_ENABLED = booleanPreferencesKey("sponsorblock_enabled")
        private val KEY_SPONSOR_CATEGORIES = stringSetPreferencesKey("sponsorblock_categories")
        private val KEY_RETURN_DISLIKE = booleanPreferencesKey("return_dislike_enabled")
        private val KEY_PLAYER_GESTURES = booleanPreferencesKey("player_gestures_enabled")
        private val KEY_HIDE_SHORTS = booleanPreferencesKey("hide_shorts")
    }
}
