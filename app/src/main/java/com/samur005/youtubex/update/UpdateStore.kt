package com.samur005.youtubex.update

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.updateDataStore by preferencesDataStore(name = "youtubex_update")

data class UpdatePrefs(
    val autoCheckEnabled: Boolean = true,
    val wifiOnlyDownload: Boolean = true,
    val lastCheckAt: Long = 0L,
    val lastResult: String = "",
    val skippedVersion: String = "",
    val postponedVersion: String = "",
    val postponedUntil: Long = 0L,
    /** JSON найденного релиза, чтобы предложить его после перезапуска. */
    val pendingReleaseJson: String = ""
)

class UpdateStore(private val context: Context) {
    private object K {
        val AUTO = booleanPreferencesKey("auto_check")
        val WIFI = booleanPreferencesKey("wifi_only")
        val LAST_AT = longPreferencesKey("last_check_at")
        val LAST_RESULT = stringPreferencesKey("last_result")
        val SKIPPED = stringPreferencesKey("skipped_version")
        val POSTPONED = stringPreferencesKey("postponed_version")
        val POSTPONED_UNTIL = longPreferencesKey("postponed_until")
        val PENDING = stringPreferencesKey("pending_release")
    }

    val prefs: Flow<UpdatePrefs> = context.updateDataStore.data.map { p ->
        UpdatePrefs(
            autoCheckEnabled = p[K.AUTO] ?: true,
            wifiOnlyDownload = p[K.WIFI] ?: true,
            lastCheckAt = p[K.LAST_AT] ?: 0L,
            lastResult = p[K.LAST_RESULT] ?: "",
            skippedVersion = p[K.SKIPPED] ?: "",
            postponedVersion = p[K.POSTPONED] ?: "",
            postponedUntil = p[K.POSTPONED_UNTIL] ?: 0L,
            pendingReleaseJson = p[K.PENDING] ?: ""
        )
    }

    suspend fun current(): UpdatePrefs = prefs.first()

    suspend fun setAutoCheck(enabled: Boolean) = context.updateDataStore.edit { it[K.AUTO] = enabled }
    suspend fun setWifiOnly(enabled: Boolean) = context.updateDataStore.edit { it[K.WIFI] = enabled }
    suspend fun setLastCheck(at: Long, result: String) = context.updateDataStore.edit {
        it[K.LAST_AT] = at
        it[K.LAST_RESULT] = result
    }
    suspend fun skipVersion(version: String) = context.updateDataStore.edit { it[K.SKIPPED] = version }
    suspend fun postpone(version: String, until: Long) = context.updateDataStore.edit {
        it[K.POSTPONED] = version
        it[K.POSTPONED_UNTIL] = until
    }
    suspend fun setPendingRelease(json: String) = context.updateDataStore.edit { it[K.PENDING] = json }
}
