package com.tvkids.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.tvkids.app.data.db.EpisodeEntity
import com.tvkids.app.ui.AppViewModel
import com.tvkids.app.ui.components.CartoonPosterPlaceholder
import com.tvkids.app.ui.components.TvPillButton
import com.tvkids.app.ui.theme.KidsColors

@Composable
fun ShowDetailScreen(
    showId: Long,
    viewModel: AppViewModel,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val show by viewModel.observeShow(showId).collectAsState(initial = null)
    val episodes by viewModel.observeEpisodes(showId).collectAsState(initial = emptyList())

    val currentShow = show ?: return
    val resumeEpisode = remember(currentShow, episodes) {
        episodes.firstOrNull { it.id == currentShow.lastWatchedEpisodeId }
            ?: episodes.firstOrNull { !it.isCompleted }
            ?: episodes.firstOrNull()
    }
    val playButtonFocusRequester = remember { FocusRequester() }

    LaunchedEffect(resumeEpisode?.id) {
        if (resumeEpisode != null) {
            runCatching { playButtonFocusRequester.requestFocus() }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(KidsColors.Background)
            .padding(horizontal = 36.dp, vertical = 24.dp)
    ) {
        // Back Button
        Row(verticalAlignment = Alignment.CenterVertically) {
            TvPillButton(
                text = "返回首页",
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                onClick = onBack
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Header Info Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top
        ) {
            Surface(
                modifier = Modifier
                    .width(170.dp)
                    .aspectRatio(0.72f),
                shape = RoundedCornerShape(20.dp),
                color = KidsColors.Surface,
                border = BorderStroke(2.dp, Color.White.copy(alpha = 0.2f))
            ) {
                val posterModel = currentShow.effectivePosterModel()
                if (posterModel != null) {
                    AsyncImage(
                        model = posterModel,
                        contentDescription = currentShow.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    CartoonPosterPlaceholder(
                        title = currentShow.title,
                        category = currentShow.mediaCategory,
                        seed = currentShow.accentColorSeed
                    )
                }
            }

            Spacer(modifier = Modifier.width(28.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "共 ${episodes.size} 集",
                    color = KidsColors.TextSecondary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold
                )

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = currentShow.title,
                    color = KidsColors.TextPrimary,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                if (currentShow.overview.isNotBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = currentShow.overview,
                        color = KidsColors.TextSecondary,
                        fontSize = 16.sp,
                        lineHeight = 23.sp,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                if (resumeEpisode != null) {
                    val label = if (resumeEpisode.positionMs > 5_000L) {
                        "继续观看 · 第 ${resumeEpisode.episodeNumber} 集"
                    } else {
                        "立即播放 · 第 ${resumeEpisode.episodeNumber} 集"
                    }
                    TvPillButton(
                        text = label,
                        icon = Icons.Rounded.PlayArrow,
                        selected = true,
                        accentColor = KidsColors.AccentHome,
                        modifier = Modifier.focusRequester(playButtonFocusRequester),
                        onClick = { viewModel.openPlayer(currentShow.id, resumeEpisode.id) }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = "选集列表",
            color = KidsColors.TextPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(12.dp))

        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 190.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(4.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(episodes, key = { it.id }) { ep ->
                EpisodeTile(
                    episode = ep,
                    isLastWatched = ep.id == currentShow.lastWatchedEpisodeId,
                    onClick = { viewModel.openPlayer(currentShow.id, ep.id) }
                )
            }
        }
    }
}

@Composable
private fun EpisodeTile(
    episode: EpisodeEntity,
    isLastWatched: Boolean,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val border = remember(isFocused, isLastWatched) {
        when {
            isFocused -> BorderStroke(3.5.dp, KidsColors.FocusBorder)
            isLastWatched -> BorderStroke(2.dp, KidsColors.AccentAnime)
            else -> BorderStroke(3.5.dp, Color.Transparent)
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .focusable(interactionSource = interactionSource),
        shape = RoundedCornerShape(16.dp),
        color = if (isFocused) KidsColors.SurfaceElevated else KidsColors.Surface,
        border = border
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "第 ${episode.episodeNumber} 集",
                    color = if (isFocused) KidsColors.FocusBorder else KidsColors.TextPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                if (episode.isCompleted) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "已看完",
                        tint = KidsColors.AccentKids,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = episode.fileName.substringBeforeLast('.'),
                color = KidsColors.TextSecondary,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            if (episode.progressFraction > 0.02f && !episode.isCompleted) {
                Spacer(modifier = Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { episode.progressFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = KidsColors.AccentHome,
                    trackColor = Color.White.copy(alpha = 0.15f)
                )
            }
        }
    }
}
