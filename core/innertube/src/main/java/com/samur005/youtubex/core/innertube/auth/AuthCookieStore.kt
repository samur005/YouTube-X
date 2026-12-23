package com.samur005.youtubex.core.innertube.auth

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.samur005.youtubex.core.innertube.model.AccountState
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AuthCookieStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val prefs: SharedPreferences by lazy {
        runCatching {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                context,
                PREFS_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        }.getOrElse {
            context.getSharedPreferences(PREFS_NAME_FALLBACK, Context.MODE_PRIVATE)
        }
    }

    private val _accountState = MutableStateFlow(loadInitialState())
    val accountState: StateFlow<AccountState> = _accountState.asStateFlow()

    private fun loadInitialState(): AccountState {
        val cookie = prefs.getString(KEY_COOKIE, null)
        val hasSapisid = !cookie.isNullOrBlank() && SapisidHashGenerator.extractSapisid(cookie) != null
        return AccountState(
            isSignedIn = hasSapisid,
            accountName = prefs.getString(KEY_ACCOUNT_NAME, null),
            accountHandle = prefs.getString(KEY_ACCOUNT_HANDLE, null),
            avatarUrl = prefs.getString(KEY_AVATAR_URL, null)
        )
    }

    fun getCookieHeader(): String? = prefs.getString(KEY_COOKIE, null)?.takeIf { it.isNotBlank() }

    fun getSapisid(): String? = getCookieHeader()?.let { SapisidHashGenerator.extractSapisid(it) }

    fun isSignedIn(): Boolean = _accountState.value.isSignedIn

    fun saveCookies(rawCookie: String, accountName: String? = null) {
        val sapisid = SapisidHashGenerator.extractSapisid(rawCookie)
        prefs.edit()
            .putString(KEY_COOKIE, rawCookie)
            .apply {
                if (!accountName.isNullOrBlank()) {
                    putString(KEY_ACCOUNT_NAME, accountName)
                }
            }
            .apply()
        _accountState.value = AccountState(
            isSignedIn = sapisid != null,
            accountName = accountName ?: prefs.getString(KEY_ACCOUNT_NAME, "YouTube Аккаунт"),
            accountHandle = prefs.getString(KEY_ACCOUNT_HANDLE, null),
            avatarUrl = prefs.getString(KEY_AVATAR_URL, null)
        )
    }

    fun updateProfile(name: String?, handle: String?, avatarUrl: String?) {
        prefs.edit()
            .putString(KEY_ACCOUNT_NAME, name)
            .putString(KEY_ACCOUNT_HANDLE, handle)
            .putString(KEY_AVATAR_URL, avatarUrl)
            .apply()
        _accountState.value = _accountState.value.copy(
            accountName = name ?: _accountState.value.accountName,
            accountHandle = handle,
            avatarUrl = avatarUrl
        )
    }

    fun clear() {
        prefs.edit().clear().apply()
        _accountState.value = AccountState(isSignedIn = false)
    }

    companion object {
        private const val PREFS_NAME = "youtubex_auth_secure"
        private const val PREFS_NAME_FALLBACK = "youtubex_auth_prefs"
        private const val KEY_COOKIE = "youtube_cookie"
        private const val KEY_ACCOUNT_NAME = "account_name"
        private const val KEY_ACCOUNT_HANDLE = "account_handle"
        private const val KEY_AVATAR_URL = "avatar_url"
    }
}
