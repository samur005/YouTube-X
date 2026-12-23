package com.samur005.youtubex.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.samur005.youtubex.core.database.entity.DownloadEntity
import com.samur005.youtubex.core.database.entity.DownloadStatus
import com.samur005.youtubex.core.database.entity.WatchHistoryEntity
import com.samur005.youtubex.core.innertube.model.AccountState
import com.samur005.youtubex.core.ui.components.ChannelAvatar
import com.samur005.youtubex.core.ui.components.DurationBadge

@Composable
fun YouScreen(
    accountState: AccountState,
    watchHistory: List<WatchHistoryEntity>,
    downloads: List<DownloadEntity>,
    onSignInClick: () -> Unit,
    onSignOutClick: () -> Unit,
    onOpenSettings: () -> Unit,
    onHistoryVideoClick: (String) -> Unit,
    onClearHistory: () -> Unit,
    onPlayDownload: (DownloadEntity) -> Unit,
    onCancelDownload: (String) -> Unit,
    onDeleteDownload: (DownloadEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    ChannelAvatar(
                        url = accountState.avatarUrl,
                        name = accountState.accountName ?: "Г",
                        size = 54.dp
                    )
                    Column {
                        Text(
                            text = if (accountState.isSignedIn) {
                                accountState.accountName ?: "Аккаунт YouTube"
                            } else "Гость",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = if (accountState.isSignedIn) "Вход выполнен (без GMS)" else "Войдите для подписок и истории",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (accountState.isSignedIn) {
                    IconButton(onClick = onSignOutClick) {
                        Icon(
                            imageVector = Icons.Default.Logout,
                            contentDescription = "Выйти",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    Button(onClick = onSignInClick) {
                        Text("Войти")
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Настройки")
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline, thickness = 0.5.dp)
        }

        // Watch History Section
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "История просмотров",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground
                )
                if (watchHistory.isNotEmpty()) {
                    TextButton(onClick = onClearHistory) {
                        Text("Очистить")
                    }
                }
            }

            if (watchHistory.isEmpty()) {
                Text(
                    text = "Просмотренные видео появятся здесь",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            } else {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(watchHistory, key = { it.videoId }) { item ->
                        Column(
                            modifier = Modifier
                                .width(156.dp)
                                .clickable { onHistoryVideoClick(item.videoId) }
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(16f / 9f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                AsyncImage(
                                    model = item.thumbnailUrl,
                                    contentDescription = item.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.matchParentSize()
                                )
                                DurationBadge(
                                    duration = item.durationText,
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(4.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = item.author,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline, thickness = 0.5.dp)
        }

        // Downloads Section
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Загрузки (${downloads.size})",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
        }

        if (downloads.isEmpty()) {
            item {
                Text(
                    text = "Скачанные клипы и музыка будут доступны здесь без интернета",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
        } else {
            items(downloads, key = { it.id }) { dl ->
                DownloadRowItem(
                    entity = dl,
                    onClick = {
                        if (dl.status == DownloadStatus.COMPLETED) onPlayDownload(dl)
                    },
                    onCancel = { onCancelDownload(dl.id) },
                    onDelete = { onDeleteDownload(dl) }
                )
            }
        }
    }
}

@Composable
private fun DownloadRowItem(
    entity: DownloadEntity,
    onClick: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = entity.status == DownloadStatus.COMPLETED, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .width(104.dp)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            AsyncImage(
                model = entity.thumbnailUrl,
                contentDescription = entity.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
            Icon(
                imageVector = if (entity.isAudioOnly) Icons.Default.Audiotrack else Icons.Default.Movie,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(4.dp)
                    .size(16.dp)
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entity.title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            val statusLabel = when (entity.status) {
                DownloadStatus.QUEUED -> "В очереди..."
                DownloadStatus.DOWNLOADING -> "Загрузка ${entity.progress}%"
                DownloadStatus.MUXING -> "Склейка MP4..."
                DownloadStatus.COMPLETED -> "Готово • ${entity.qualityLabel}"
                DownloadStatus.PAUSED -> "Приостановлено"
                DownloadStatus.CANCELLED -> "Отменено"
                DownloadStatus.FAILED -> "Ошибка: ${entity.errorMessage ?: "сбой"}"
                else -> entity.status
            }
            Text(
                text = statusLabel,
                style = MaterialTheme.typography.labelSmall,
                color = if (entity.status == DownloadStatus.FAILED) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (entity.status == DownloadStatus.DOWNLOADING || entity.status == DownloadStatus.MUXING) {
                Spacer(modifier = Modifier.height(4.dp))
                LinearProgressIndicator(
                    progress = { (entity.progress / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp),
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        if (entity.status == DownloadStatus.DOWNLOADING || entity.status == DownloadStatus.QUEUED) {
            IconButton(onClick = onCancel) {
                Icon(Icons.Default.Cancel, contentDescription = "Отменить", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            if (entity.status == DownloadStatus.COMPLETED) {
                Icon(
                    imageVector = Icons.Default.DownloadDone,
                    contentDescription = "Готово",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, contentDescription = "Удалить", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
