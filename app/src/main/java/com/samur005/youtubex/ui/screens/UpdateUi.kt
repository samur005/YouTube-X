package com.samur005.youtubex.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.samur005.youtubex.update.ReleaseInfo
import com.samur005.youtubex.update.UpdatePrefs
import com.samur005.youtubex.update.UpdateState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun fmtBytes(b: Long): String = when {
    b < 0 -> "?"
    b >= 1024 * 1024 -> String.format(Locale.US, "%.1f МБ", b / 1024.0 / 1024.0)
    else -> String.format(Locale.US, "%.0f КБ", b / 1024.0)
}

private fun fmtTime(t: Long): String =
    if (t <= 0) "ещё не выполнялась" else SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date(t))

/** Раздел настроек «Автообновление». */
@Composable
fun AutoUpdateSection(
    prefs: UpdatePrefs,
    state: UpdateState,
    currentVersion: String,
    isDebugBuild: Boolean,
    onAutoCheckChange: (Boolean) -> Unit,
    onWifiOnlyChange: (Boolean) -> Unit,
    onCheckNow: () -> Unit,
    onShowUpdate: (ReleaseInfo) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "Автообновление",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(modifier = Modifier.height(8.dp))
        UpdateSwitchRow(
            title = "Автоматически проверять обновления",
            subtitle = "Примерно раз в сутки, через GitHub (samur005/YouTube-X)",
            checked = prefs.autoCheckEnabled,
            onCheckedChange = onAutoCheckChange
        )
        Spacer(modifier = Modifier.height(8.dp))
        UpdateSwitchRow(
            title = "Скачивать обновления только по Wi-Fi",
            subtitle = "При другой сети приложение спросит перед загрузкой",
            checked = prefs.wifiOnlyDownload,
            onCheckedChange = onWifiOnlyChange
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text("Текущая версия: $currentVersion" + if (isDebugBuild) " (debug)" else "",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onBackground)
        Text("Последняя проверка: " + fmtTime(prefs.lastCheckAt),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (prefs.lastResult.isNotBlank()) {
            Text("Результат: " + prefs.lastResult,
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (prefs.skippedVersion.isNotBlank()) {
            Text("Пропущенная версия: " + prefs.skippedVersion,
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (isDebugBuild) {
            Text(
                "Это отладочная сборка: обновить её поверх релизом нельзя (другая подпись).",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary
            )
        }
        val statusText = when (state) {
            is UpdateState.Checking -> "Проверка..."
            is UpdateState.UpToDate -> state.message
            is UpdateState.CheckFailed -> state.message
            is UpdateState.Available -> "Доступна версия " + state.release.version
            is UpdateState.Downloading -> "Загрузка: " + fmtBytes(state.downloaded) + " из " + fmtBytes(state.total)
            is UpdateState.DownloadFailed -> state.message
            is UpdateState.Refused -> state.message
            is UpdateState.InstallFailed -> state.message
            is UpdateState.WaitingForWifi -> "Ожидание Wi-Fi"
            else -> null
        }
        if (statusText != null) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(statusText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onCheckNow, enabled = state !is UpdateState.Checking && state !is UpdateState.Downloading) {
                Text("Проверить сейчас")
            }
            val avail = (state as? UpdateState.Available)?.release
            if (avail != null) {
                Button(onClick = { onShowUpdate(avail) }) { Text("Обновить") }
            }
        }
    }
}

@Composable
private fun UpdateSwitchRow(title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onBackground)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

/** Диалог найденного обновления и хода загрузки/установки. */
@Composable
fun UpdateDialog(
    state: UpdateState,
    currentVersion: String,
    onUpdate: (ReleaseInfo, Boolean) -> Unit,
    onLater: (ReleaseInfo) -> Unit,
    onSkip: (ReleaseInfo) -> Unit,
    onDismiss: () -> Unit,
    onOpenInstallPermission: () -> Unit,
    onRetryInstall: () -> Unit
) {
    when (state) {
        is UpdateState.Available -> AlertDialog(
            onDismissRequest = { onLater(state.release) },
            title = { Text("Доступна версия " + state.release.version) },
            text = {
                Column(modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    Text("Установлена версия $currentVersion", style = MaterialTheme.typography.bodySmall)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(state.release.notes.ifBlank { "Описание изменений не указано." }, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { Button(onClick = { onUpdate(state.release, false) }) { Text("Обновить") } },
            dismissButton = {
                Row {
                    TextButton(onClick = { onSkip(state.release) }) { Text("Пропустить версию") }
                    TextButton(onClick = { onLater(state.release) }) { Text("Позже") }
                }
            }
        )
        is UpdateState.WaitingForWifi -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Нет подключения по Wi-Fi") },
            text = { Text("Включена загрузка обновлений только по Wi-Fi. Скачать версию " + state.release.version + " через текущую сеть?") },
            confirmButton = { Button(onClick = { onUpdate(state.release, true) }) { Text("Скачать сейчас") } },
            dismissButton = { TextButton(onClick = onDismiss) { Text("Позже") } }
        )
        is UpdateState.Downloading -> AlertDialog(
            onDismissRequest = { },
            title = { Text("Загрузка версии " + state.release.version) },
            text = {
                Column {
                    if (state.total > 0) {
                        LinearProgressIndicator(
                            progress = { (state.downloaded.toFloat() / state.total).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(fmtBytes(state.downloaded) + " из " + fmtBytes(state.total), style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { }
        )
        is UpdateState.DownloadFailed -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Не удалось скачать обновление") },
            text = { Text(state.message) },
            confirmButton = { Button(onClick = { onUpdate(state.release, true) }) { Text("Повторить") } },
            dismissButton = { TextButton(onClick = onDismiss) { Text("Закрыть") } }
        )
        is UpdateState.ReadyToInstall -> if (state.waitingForPlayback) AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Обновление готово") },
            text = { Text("Версия " + state.release.version + " скачана и проверена. Установка начнётся, когда видео перестанет воспроизводиться.") },
            confirmButton = { TextButton(onClick = onDismiss) { Text("Понятно") } }
        ) else Unit
        is UpdateState.NeedsInstallPermission -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Нужно разрешение на установку") },
            text = { Text("Разрешите YouTube X устанавливать приложения в системном окне, затем вернитесь и нажмите «Установить».") },
            confirmButton = { Button(onClick = onOpenInstallPermission) { Text("Открыть настройки") } },
            dismissButton = {
                Row {
                    TextButton(onClick = onRetryInstall) { Text("Установить") }
                    TextButton(onClick = onDismiss) { Text("Позже") }
                }
            }
        )
        is UpdateState.Installing -> AlertDialog(
            onDismissRequest = { },
            title = { Text("Установка обновления") },
            text = { Text("Подтвердите установку в системном окне Android.") },
            confirmButton = { }
        )
        is UpdateState.Refused -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Обновление отклонено") },
            text = { Text(state.message + "\nФайл удалён.") },
            confirmButton = { TextButton(onClick = onDismiss) { Text("Закрыть") } }
        )
        is UpdateState.InstallFailed -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Обновление не установлено") },
            text = { Text(state.message) },
            confirmButton = { if (state.release != null) Button(onClick = onRetryInstall) { Text("Повторить") } },
            dismissButton = { TextButton(onClick = onDismiss) { Text("Закрыть") } }
        )
        else -> Unit
    }
}
