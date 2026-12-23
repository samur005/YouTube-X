package com.samur005.youtubex.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.samur005.youtubex.core.innertube.network.ProxyConfig
import com.samur005.youtubex.core.innertube.network.ProxyMode
import com.samur005.youtubex.core.innertube.vanced.SponsorCategory
import com.samur005.youtubex.core.ui.theme.ColorStyle
import com.samur005.youtubex.core.ui.theme.ThemeMode
import com.samur005.youtubex.data.AppIconStyle
import com.samur005.youtubex.data.AppSettings

@Composable
fun SettingsScreen(
    settings: AppSettings,
    onBack: () -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onColorStyleChange: (ColorStyle) -> Unit,
    onAppIconChange: (AppIconStyle) -> Unit,
    onBackgroundPlaybackChange: (Boolean) -> Unit,
    onDefaultQualityChange: (Int) -> Unit,
    onSaveToMediaStoreChange: (Boolean) -> Unit,
    onSaveProxy: (ProxyConfig) -> Unit,
    onWifiQualityChange: (Int) -> Unit = {},
    onMobileQualityChange: (Int) -> Unit = {},
    onSponsorBlockEnabledChange: (Boolean) -> Unit = {},
    onSponsorCategoryChange: (SponsorCategory, Boolean) -> Unit = { _, _ -> },
    onReturnDislikeChange: (Boolean) -> Unit = {},
    onPlayerGesturesChange: (Boolean) -> Unit = {},
    onHideShortsChange: (Boolean) -> Unit = {},
    updateSection: (@androidx.compose.runtime.Composable () -> Unit)? = null
) {
    var proxyMode by remember(settings.proxyConfig) { mutableStateOf(settings.proxyConfig.mode) }
    var proxyHost by remember(settings.proxyConfig) { mutableStateOf(settings.proxyConfig.host) }
    var proxyPort by remember(settings.proxyConfig) { mutableStateOf(settings.proxyConfig.port.toString()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Назад",
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            Text(
                text = "Настройки YouTube X",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline, thickness = 0.5.dp)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // 1. Theme Mode (Auto / Light / Dark)
            SectionHeader("Режим темы")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ThemeMode.entries.forEach { mode ->
                    val selected = settings.themeMode == mode
                    SelectableChip(
                        label = when (mode) {
                            ThemeMode.AUTO -> "Авто"
                            ThemeMode.LIGHT -> "Светлая"
                            ThemeMode.DARK -> "Тёмная"
                        },
                        selected = selected,
                        onClick = { onThemeModeChange(mode) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 2. Color Theme (5 palettes with color preview dots)
            SectionHeader("Цветовая тема")
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ColorStyle.entries.forEach { style ->
                    val selected = settings.colorStyle == style
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (selected) MaterialTheme.colorScheme.surfaceContainerHigh
                                else MaterialTheme.colorScheme.surfaceContainer
                            )
                            .border(
                                width = if (selected) 1.5.dp else 0.5.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outline,
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable { onColorStyleChange(style) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // Color preview dots: accent + dark bg + light bg
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                ColorDot(style.previewPrimary)
                                ColorDot(style.previewDarkBg)
                                ColorDot(style.previewLightBg)
                            }
                            Text(
                                text = style.label,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                ),
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        if (selected) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Выбрано",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline, thickness = 0.5.dp)

            // 3. App Icon Switcher (17 Dark / 16 Light)
            SectionHeader("Иконка приложения")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AppIconStyle.entries.forEach { iconStyle ->
                    SelectableChip(
                        label = iconStyle.label,
                        selected = settings.appIcon == iconStyle,
                        onClick = { onAppIconChange(iconStyle) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline, thickness = 0.5.dp)

            // 4. Playback Settings
            SectionHeader("Воспроизведение")
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Фоновое воспроизведение",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Продолжать играть музыку при сворачивании и выключении экрана",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = settings.backgroundPlayback,
                    onCheckedChange = onBackgroundPlaybackChange
                )
            }

            Text(
                text = "Качество по умолчанию — Wi-Fi",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            QualityChipsRow(selected = settings.wifiQualityHeight, onSelect = onWifiQualityChange)

            Text(
                text = "Качество по умолчанию — Мобильная сеть",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            QualityChipsRow(selected = settings.mobileQualityHeight, onSelect = onMobileQualityChange)

            HorizontalDivider(color = MaterialTheme.colorScheme.outline, thickness = 0.5.dp)

            // Vanced / ReVanced
            SectionHeader("Vanced / ReVanced")

            SettingsSwitchRow(
                title = "SponsorBlock",
                subtitle = "Автоматически пропускать спонсорские вставки и другие сегменты",
                checked = settings.sponsorBlockEnabled,
                onCheckedChange = onSponsorBlockEnabledChange
            )
            if (settings.sponsorBlockEnabled) {
                Column(
                    modifier = Modifier.padding(start = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    SponsorCategory.entries.forEach { category ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(Color(category.colorArgb.toInt()))
                                )
                                Column {
                                    Text(
                                        text = category.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                    if (!category.enabledByDefault) {
                                        Text(
                                            text = "Необязательно",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            Switch(
                                checked = category in settings.sponsorCategories,
                                onCheckedChange = { onSponsorCategoryChange(category, it) }
                            )
                        }
                    }
                }
            }

            SettingsSwitchRow(
                title = "Return YouTube Dislike",
                subtitle = "Показывать количество дизлайков рядом с кнопкой «Не нравится»",
                checked = settings.returnDislikeEnabled,
                onCheckedChange = onReturnDislikeChange
            )

            SettingsSwitchRow(
                title = "Жесты в плеере",
                subtitle = "Слева — яркость, справа — громкость, удержание — 2x, двойное касание — ±10 с",
                checked = settings.playerGesturesEnabled,
                onCheckedChange = onPlayerGesturesChange
            )

            SettingsSwitchRow(
                title = "Скрыть Shorts",
                subtitle = "Убрать вкладку Shorts из нижней панели и Shorts из главной ленты",
                checked = settings.hideShorts,
                onCheckedChange = onHideShortsChange
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outline, thickness = 0.5.dp)

            // 5. Downloads
            SectionHeader("Загрузки")
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Экспорт в Movies / Music",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Сохранять скачанные клипы и музыку в системные папки MediaStore",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = settings.saveToMediaStore,
                    onCheckedChange = onSaveToMediaStoreChange
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline, thickness = 0.5.dp)

            // 6. Proxy Settings
            SectionHeader("Прокси (HTTP / SOCKS5)")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ProxyMode.entries.forEach { mode ->
                    SelectableChip(
                        label = when (mode) {
                            ProxyMode.NONE -> "Выкл"
                            ProxyMode.HTTP -> "HTTP"
                            ProxyMode.SOCKS5 -> "SOCKS5"
                        },
                        selected = proxyMode == mode,
                        onClick = { proxyMode = mode },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (proxyMode != ProxyMode.NONE) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = proxyHost,
                        onValueChange = { proxyHost = it },
                        label = { Text("Хост (например 127.0.0.1)") },
                        singleLine = true,
                        modifier = Modifier.weight(2f)
                    )
                    OutlinedTextField(
                        value = proxyPort,
                        onValueChange = { proxyPort = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Порт") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Button(
                onClick = {
                    onSaveProxy(
                        ProxyConfig(
                            mode = proxyMode,
                            host = proxyHost.trim(),
                            port = proxyPort.toIntOrNull() ?: 1080
                        )
                    )
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Сохранить настройки прокси")
            }

            if (updateSection != null) {
                Spacer(modifier = Modifier.height(24.dp))
                updateSection()
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.onBackground
    )
}

@Composable
private fun ColorDot(color: Color) {
    Box(
        modifier = Modifier
            .size(16.dp)
            .clip(CircleShape)
            .background(color)
            .border(0.75.dp, MaterialTheme.colorScheme.outline, CircleShape)
    )
}

@Composable
private fun SelectableChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.inverseSurface
                else MaterialTheme.colorScheme.surfaceVariant
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = if (selected) MaterialTheme.colorScheme.inverseOnSurface
            else MaterialTheme.colorScheme.onBackground
        )
    }
}


@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun QualityChipsRow(selected: Int, onSelect: (Int) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        listOf(0 to "Авто", 1080 to "1080p", 720 to "720p", 480 to "480p", 360 to "360p").forEach { (q, label) ->
            SelectableChip(
                label = label,
                selected = selected == q,
                onClick = { onSelect(q) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}
