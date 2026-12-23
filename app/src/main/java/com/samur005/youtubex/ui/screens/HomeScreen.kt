package com.samur005.youtubex.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.samur005.youtubex.core.innertube.model.VideoItem
import com.samur005.youtubex.core.ui.components.VideoCardSkeleton
import com.samur005.youtubex.core.ui.components.YouTubeVideoCard
import com.samur005.youtubex.ui.HomeUiState

@Composable
fun HomeScreen(
    state: HomeUiState,
    onChipSelected: (Int) -> Unit,
    onVideoClick: (VideoItem) -> Unit,
    onDownloadClick: (VideoItem) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        if (state.chips.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                itemsIndexed(state.chips) { idx, chip ->
                    val selected = idx == state.selectedChipIndex
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                if (selected) MaterialTheme.colorScheme.inverseSurface
                                else MaterialTheme.colorScheme.surfaceVariant
                            )
                            .clickable { onChipSelected(idx) }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = chip.title,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                            ),
                            color = if (selected) MaterialTheme.colorScheme.inverseOnSurface
                            else MaterialTheme.colorScheme.onBackground
                        )
                    }
                }
            }
        }

        when {
            state.isLoading && state.videos.isEmpty() -> {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(5) { VideoCardSkeleton() }
                }
            }
            state.error != null && state.videos.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = state.error,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(onClick = onRetry) {
                            Text("Повторить")
                        }
                    }
                }
            }
            else -> {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(state.videos, key = { it.id }) { video ->
                        YouTubeVideoCard(
                            title = video.title,
                            channelName = video.channelName,
                            thumbnailUrl = video.thumbnailUrl,
                            channelAvatarUrl = video.channelAvatarUrl,
                            durationText = video.durationText,
                            metadataText = video.metadataText,
                            isLive = video.isLive,
                            onClick = { onVideoClick(video) },
                            onDownloadClick = { onDownloadClick(video) }
                        )
                    }
                }
            }
        }
    }
}
