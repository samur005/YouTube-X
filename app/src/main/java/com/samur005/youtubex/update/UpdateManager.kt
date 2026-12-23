package com.samur005.youtubex.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.samur005.youtubex.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

sealed class UpdateState {
    object Idle : UpdateState()
    object Checking : UpdateState()
    data class UpToDate(val message: String) : UpdateState()
    data class CheckFailed(val message: String) : UpdateState()
    data class Available(val release: ReleaseInfo) : UpdateState()
    data class WaitingForWifi(val release: ReleaseInfo) : UpdateState()
    data class Downloading(val release: ReleaseInfo, val downloaded: Long, val total: Long) : UpdateState()
    data class DownloadFailed(val release: ReleaseInfo, val message: String) : UpdateState()
    /** Файл скачан и проверен. [waitingForPlayback] — ждём, пока видео перестанет играть. */
    data class ReadyToInstall(val release: ReleaseInfo, val waitingForPlayback: Boolean) : UpdateState()
    data class NeedsInstallPermission(val release: ReleaseInfo) : UpdateState()
    data class Installing(val release: ReleaseInfo) : UpdateState()
    data class Refused(val release: ReleaseInfo?, val message: String) : UpdateState()
    data class InstallFailed(val release: ReleaseInfo?, val message: String) : UpdateState()
}

class UpdateManager(
    private val context: Context,
    private val client: GitHubReleaseClient,
    val store: UpdateStore,
    private val inspector: AndroidApkInspector = AndroidApkInspector(context),
    private val installedVersionName: String = BuildConfig.VERSION_NAME
) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val checkMutex = Mutex()

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    val prefs: StateFlow<UpdatePrefs> = store.prefs.stateIn(scope, SharingStarted.Eagerly, UpdatePrefs())

    /** true, пока играет видео на экране — установку в это время не запускаем. */
    @Volatile
    var playbackActive: Boolean = false

    private val updateDir: File get() = File(context.cacheDir, "updates")
    @Volatile private var verifiedApk: File? = null
    @Volatile private var downloadJob: kotlinx.coroutines.Job? = null

    val isDebugBuild: Boolean get() = inspector.installedIsDebuggable()

    // ---------- Проверка ----------

    /** Проверка при запуске: только если включена и прошли сутки. Никогда не блокирует запуск. */
    fun checkOnStartIfDue() {
        scope.launch {
            try {
                val p = store.current()
                restorePending(p)
                if (!p.autoCheckEnabled) return@launch
                val failed = p.lastResult.startsWith(FAILED_PREFIX)
                if (UpdatePolicy.isCheckDue(p.lastCheckAt, failed, System.currentTimeMillis())) {
                    check(manual = false)
                }
            } catch (t: Throwable) {
                // проверка обновлений не должна влиять на работу приложения
            }
        }
    }

    private suspend fun restorePending(p: UpdatePrefs) {
        if (p.pendingReleaseJson.isBlank() || _state.value != UpdateState.Idle) return
        val r = decodeRelease(p.pendingReleaseJson) ?: return
        if (UpdatePolicy.shouldOffer(r.version, installedVersionName, p.skippedVersion, p.postponedVersion, p.postponedUntil, System.currentTimeMillis(), manual = false)) {
            _state.value = UpdateState.Available(r)
        } else if ((AppVersion.parse(installedVersionName) ?: return) >= r.version) {
            store.setPendingRelease("")
            updateDir.deleteRecursively()
        }
    }

    suspend fun check(manual: Boolean): CheckOutcome = checkMutex.withLock {
        val prev = _state.value
        if (manual) _state.value = UpdateState.Checking
        val outcome = withContext(Dispatchers.IO) { client.checkLatest() }
        val now = System.currentTimeMillis()
        val p = store.current()
        when (outcome) {
            is CheckOutcome.Release -> {
                val r = outcome.info
                val offer = UpdatePolicy.shouldOffer(
                    r.version, installedVersionName, p.skippedVersion, p.postponedVersion, p.postponedUntil, now, manual
                )
                val newer = AppVersion.isNewer(r.version.toString(), installedVersionName)
                val text = when {
                    !newer -> "Установлена последняя версия"
                    offer -> "Доступна версия ${r.version}"
                    else -> "Доступна версия ${r.version} (пропущена или отложена)"
                }
                store.setLastCheck(now, text)
                if (newer) store.setPendingRelease(encodeRelease(r))
                if (offer) {
                    if (prev !is UpdateState.Downloading && prev !is UpdateState.ReadyToInstall) _state.value = UpdateState.Available(r)
                } else if (manual) {
                    _state.value = UpdateState.UpToDate(text)
                } else if (_state.value == UpdateState.Checking) {
                    _state.value = UpdateState.Idle
                }
            }
            is CheckOutcome.NoRelease -> {
                store.setLastCheck(now, outcome.message)
                if (manual) _state.value = UpdateState.UpToDate(outcome.message) else restoreAfterBackground(prev)
            }
            is CheckOutcome.Failed -> {
                store.setLastCheck(now, FAILED_PREFIX + outcome.message)
                if (manual) _state.value = UpdateState.CheckFailed(outcome.message) else restoreAfterBackground(prev)
            }
        }
        outcome
    }

    private fun restoreAfterBackground(prev: UpdateState) {
        if (_state.value == UpdateState.Checking) _state.value = prev
    }

    fun setAutoCheckAsync(enabled: Boolean) { scope.launch { store.setAutoCheck(enabled) } }
    fun setWifiOnlyAsync(enabled: Boolean) { scope.launch { store.setWifiOnly(enabled) } }

    fun checkNowAsync() {
        scope.launch { runCatching { check(manual = true) } }
    }

    // ---------- Действия пользователя ----------

    fun later(release: ReleaseInfo) {
        scope.launch {
            store.postpone(release.version.toString(), System.currentTimeMillis() + UpdatePolicy.POSTPONE_MS)
            _state.value = UpdateState.Idle
        }
    }

    fun skip(release: ReleaseInfo) {
        scope.launch {
            store.skipVersion(release.version.toString())
            store.setPendingRelease("")
            updateDir.deleteRecursively()
            _state.value = UpdateState.Idle
        }
    }

    fun dismiss() {
        if (_state.value is UpdateState.Downloading) return
        _state.value = UpdateState.Idle
    }

    fun isOnWifi(): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        } catch (t: Throwable) {
            false
        }
    }

    /** «Обновить»: скачать (если нужно), проверить и установить. [ignoreWifi] — пользователь согласился качать не по Wi-Fi. */
    fun startUpdate(release: ReleaseInfo, ignoreWifi: Boolean = false) {
        if (downloadJob?.isActive == true) return
        downloadJob = scope.launch {
            try {
                if (isDebugBuild) {
                    _state.value = UpdateState.Refused(
                        release,
                        "Это отладочная (debug) сборка: она подписана другим ключом, поэтому обновить её поверх релизом нельзя. Установите релизную версию вручную."
                    )
                    return@launch
                }
                val verified = verifiedApk?.takeIf { it.exists() && it.name.contains(release.version.toString()) }
                val apk = verified ?: run {
                    if (store.current().wifiOnlyDownload && !ignoreWifi && !isOnWifi()) {
                        _state.value = UpdateState.WaitingForWifi(release)
                        return@launch
                    }
                    downloadAndVerify(release) ?: return@launch
                }
                verifiedApk = apk
                _state.value = UpdateState.ReadyToInstall(release, waitingForPlayback = playbackActive)
                if (!playbackActive) install(release, apk)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _state.value = UpdateState.DownloadFailed(release, "Ошибка обновления: ${t.javaClass.simpleName}")
            }
        }
    }

    private suspend fun downloadAndVerify(release: ReleaseInfo): File? {
        ApkVerifier.checkHttps(listOf(release.assetUrl))?.let {
            _state.value = UpdateState.Refused(release, it.message)
            return null
        }
        updateDir.mkdirs()
        val safeVer = release.version.toString().replace(Regex("[^0-9.]"), "_")
        val part = File(updateDir, "YouTube-X-v$safeVer.apk.part")
        val apk = File(updateDir, "YouTube-X-v$safeVer.apk")
        // Удаляем файлы других версий
        updateDir.listFiles()?.forEach { if (it != part && it != apk) it.delete() }

        var chain: List<String> = listOf(release.assetUrl)
        if (!(apk.exists() && release.assetSize > 0 && apk.length() == release.assetSize)) {
            _state.value = UpdateState.Downloading(release, if (part.exists()) part.length() else 0L, release.assetSize)
            var lastEmit = 0L
            try {
                chain = withContext(Dispatchers.IO) {
                    client.download(release.assetUrl, part, release.assetSize) { d, t ->
                        val now = System.currentTimeMillis()
                        if (now - lastEmit > 200 || d == t) {
                            lastEmit = now
                            _state.value = UpdateState.Downloading(release, d, t)
                        }
                    }
                }
            } catch (e: GitHubReleaseClient.DownloadException) {
                _state.value = UpdateState.DownloadFailed(release, e.message ?: "Ошибка загрузки")
                return null
            } catch (e: java.io.IOException) {
                _state.value = UpdateState.DownloadFailed(
                    release,
                    "Загрузка прервана (${e.javaClass.simpleName}). Нажмите «Обновить», чтобы продолжить или повторить."
                )
                return null
            }
            apk.delete()
            if (!part.renameTo(apk)) {
                part.copyTo(apk, overwrite = true); part.delete()
            }
        }

        // ---- Проверки перед установкой ----
        fun refuse(msg: String): File? {
            apk.delete(); part.delete()
            _state.value = UpdateState.Refused(release, msg)
            return null
        }
        ApkVerifier.checkHttps(chain + release.assetUrl)?.let { return refuse(it.message) }
        val actual = ApkVerifier.sha256Hex(apk)
        ApkVerifier.checkDigest(actual, release.sha256)?.let { return refuse(it.message) }
        val installed = inspector.installed()
        ApkVerifier.checkPackage(inspector.archive(apk), installed, inspector.installedIsDebuggable())?.let { return refuse(it.message) }
        return apk
    }

    // ---------- Установка ----------

    fun canInstallPackages(): Boolean =
        Build.VERSION.SDK_INT < 26 || context.packageManager.canRequestPackageInstalls()

    fun installPermissionIntent(): Intent =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Вызывается, когда видео остановилось или пользователь вышел из плеера. */
    fun onPlaybackBecameIdle() {
        val s = _state.value
        if (s is UpdateState.ReadyToInstall && s.waitingForPlayback) {
            val apk = verifiedApk ?: return
            scope.launch { install(s.release, apk) }
        }
    }

    /** Повторная попытка установки после выдачи разрешения. */
    fun retryInstall() {
        val s = _state.value
        val release = when (s) {
            is UpdateState.NeedsInstallPermission -> s.release
            is UpdateState.ReadyToInstall -> s.release
            is UpdateState.InstallFailed -> s.release
            else -> null
        } ?: return
        val apk = verifiedApk ?: return
        scope.launch { install(release, apk) }
    }

    private suspend fun install(release: ReleaseInfo, apk: File) = withContext(Dispatchers.IO) {
        if (playbackActive) {
            _state.value = UpdateState.ReadyToInstall(release, waitingForPlayback = true)
            return@withContext
        }
        if (!canInstallPackages()) {
            _state.value = UpdateState.NeedsInstallPermission(release)
            return@withContext
        }
        // Повторная проверка непосредственно перед установкой.
        val installed = inspector.installed()
        val refusal = ApkVerifier.checkDigest(ApkVerifier.sha256Hex(apk), release.sha256)
            ?: ApkVerifier.checkPackage(inspector.archive(apk), installed, inspector.installedIsDebuggable())
        if (refusal != null) {
            apk.delete(); verifiedApk = null
            _state.value = UpdateState.Refused(release, refusal.message)
            return@withContext
        }
        try {
            _state.value = UpdateState.Installing(release)
            val installer = context.packageManager.packageInstaller
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
            params.setAppPackageName(ApkVerifier.EXPECTED_PACKAGE)
            if (Build.VERSION.SDK_INT >= 31) {
                params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED)
            }
            val sessionId = installer.createSession(params)
            installer.openSession(sessionId).use { session ->
                apk.inputStream().use { input ->
                    session.openWrite("update.apk", 0, apk.length()).use { out ->
                        input.copyTo(out)
                        session.fsync(out)
                    }
                }
                val intent = Intent(context, UpdateInstallReceiver::class.java).setAction(UpdateInstallReceiver.ACTION)
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
                val pi = PendingIntent.getBroadcast(context, sessionId, intent, flags)
                session.commit(pi.intentSender)
            }
        } catch (t: Throwable) {
            _state.value = UpdateState.InstallFailed(release, "Не удалось запустить установку: ${t.javaClass.simpleName}")
        }
    }

    fun onInstallStatus(status: Int, message: String?) {
        val release = (_state.value as? UpdateState.Installing)?.release
        _state.value = when (status) {
            PackageInstaller.STATUS_SUCCESS -> UpdateState.Idle
            PackageInstaller.STATUS_FAILURE_ABORTED -> UpdateState.InstallFailed(release, "Установка отменена")
            else -> UpdateState.InstallFailed(release, "Установка не выполнена" + (message?.let { ": $it" } ?: "") + " (код $status)")
        }
    }

    // ---------- сериализация найденного релиза ----------

    private fun encodeRelease(r: ReleaseInfo): String = JSONObject()
        .put("tag", r.tagName).put("version", r.version.toString()).put("title", r.title).put("notes", r.notes)
        .put("assetName", r.assetName).put("url", r.assetUrl).put("size", r.assetSize).put("sha256", r.sha256 ?: "")
        .toString()

    private fun decodeRelease(s: String): ReleaseInfo? = try {
        val o = JSONObject(s)
        val v = AppVersion.parse(o.optString("version")) ?: return null
        ReleaseInfo(
            tagName = o.optString("tag"), version = v, title = o.optString("title"), notes = o.optString("notes"),
            assetName = o.optString("assetName"), assetUrl = o.optString("url"),
            assetSize = o.optLong("size", -1L),
            sha256 = o.optString("sha256").takeIf { it.isNotBlank() }
        )
    } catch (t: Throwable) {
        null
    }

    companion object {
        const val FAILED_PREFIX = "Ошибка: "
    }
}
