package com.tvkids.app.ui.screens

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.tvkids.app.data.db.ShowEntity
import com.tvkids.app.ui.AppViewModel
import com.tvkids.app.ui.components.ShowPosterCard
import com.tvkids.app.ui.components.TvPillButton
import com.tvkids.app.ui.theme.KidsColors

@OptIn(ExperimentalFoundationApi::class)
private val SmoothTvBringIntoViewSpec = object : BringIntoViewSpec {
    override val scrollAnimationSpec: AnimationSpec<Float> =
        tween(durationMillis = 110, easing = LinearOutSlowInEasing)

    override fun calculateScrollDistance(
        offset: Float,
        size: Float,
        containerSize: Float
    ): Float {
        val margin = containerSize * 0.12f
        val trailingEdge = containerSize - margin
        return when {
            offset < margin -> offset - margin
            offset + size > trailingEdge -> (offset + size) - trailingEdge
            else -> 0f
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    viewModel: AppViewModel,
    onOpenSettings: () -> Unit
) {
    val recentShows by viewModel.recentlyWatchedShows.collectAsState()
    val allShows by viewModel.allShows.collectAsState()
    val todayStats by viewModel.todayStats.collectAsState()
    val settings by viewModel.settings.collectAsState()

    val remainingMinutes = viewModel.watchLimitManager.remainingMinutesToday(todayStats, settings)
    val firstPosterFocusRequester = remember { FocusRequester() }

    LaunchedEffect(allShows.size) {
        if (allShows.isNotEmpty()) {
            runCatching { firstPosterFocusRequester.requestFocus() }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(KidsColors.Background)
            .padding(horizontal = 28.dp, vertical = 18.dp)
    ) {
        // Minimal Top Header (Logo + Remaining Time + Settings)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(KidsColors.AccentHome),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LiveTv,
                        contentDescription = null,
                        tint = Color(0xFF101828),
                        modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = "童趣电视",
                    color = KidsColors.TextPrimary,
                    fontSize = 23.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (remainingMinutes != null) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = KidsColors.Surface
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Timer,
                                contentDescription = null,
                                tint = KidsColors.AccentKids,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "今日剩余 ${remainingMinutes} 分钟",
                                color = KidsColors.TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                TvPillButton(
                    text = "设置",
                    icon = Icons.Rounded.Settings,
                    onClick = onOpenSettings
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        if (allShows.isEmpty()) {
            EmptyLibraryBanner(onOpenSettings = onOpenSettings)
        } else {
            CompositionLocalProvider(LocalBringIntoViewSpec provides SmoothTvBringIntoViewSpec) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(5),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    if (recentShows.isNotEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }, contentType = "recent") {
                            RecentWatchStrip(
                                shows = recentShows,
                                onSelectShow = { viewModel.openShowDetail(it.id) }
                            )
                        }
                    }

                    item(span = { GridItemSpan(maxLineSpan) }, contentType = "header") {
                        SectionHeading(
                            title = "全部节目（${allShows.size}）",
                            accentColor = KidsColors.AccentHome
                        )
                    }

                    itemsIndexed(
                        items = allShows,
                        key = { _, show -> show.id },
                        contentType = { _, _ -> "poster" }
                    ) { index, show ->
                        ShowPosterCard(
                            show = show,
                            onClick = { viewModel.openShowDetail(show.id) },
                            modifier = if (index == 0) {
                                Modifier.focusRequester(firstPosterFocusRequester)
                            } else {
                                Modifier
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeading(
    title: String,
    accentColor: Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(top = 2.dp, bottom = 2.dp)
    ) {
        Box(
            modifier = Modifier
                .width(6.dp)
                .height(20.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(accentColor)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = title,
            color = KidsColors.TextPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.ExtraBold
        )
    }
}

@Composable
private fun RecentWatchStrip(
    shows: List<ShowEntity>,
    onSelectShow: (ShowEntity) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        SectionHeading(title = "继续观看", accentColor = KidsColors.AccentKids)
        Spacer(modifier = Modifier.height(8.dp))
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(horizontal = 2.dp, vertical = 2.dp)
        ) {
            items(shows, key = { "recent_${it.id}" }) { show ->
                RecentCompactCard(
                    show = show,
                    onClick = { onSelectShow(show) }
                )
            }
        }
    }
}

@Composable
private fun RecentCompactCard(
    show: ShowEntity,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val posterModel = remember(show.posterLocalPath, show.posterUrl) { show.effectivePosterModel() }
    val thumbRequest = remember(posterModel) {
        posterModel?.let {
            ImageRequest.Builder(context)
                .data(it)
                .size(96, 132)
                .allowRgb565(true)
                .crossfade(false)
                .build()
        }
    }
    val border = remember(isFocused) {
        if (isFocused) BorderStroke(3.dp, KidsColors.FocusBorder)
        else BorderStroke(3.dp, Color.Transparent)
    }

    Surface(
        modifier = Modifier
            .width(240.dp)
            .height(68.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .focusable(interactionSource = interactionSource),
        shape = RoundedCornerShape(16.dp),
        color = if (isFocused) KidsColors.SurfaceElevated else KidsColors.Surface,
        border = border
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (thumbRequest != null) {
                AsyncImage(
                    model = thumbRequest,
                    contentDescription = show.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(width = 38.dp, height = 52.dp)
                        .clip(RoundedCornerShape(8.dp))
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(width = 38.dp, height = 52.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(KidsColors.posterColor(show.accentColorSeed)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = show.title,
                    color = if (isFocused) KidsColors.FocusBorder else KidsColors.TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "继续观看",
                    color = KidsColors.AccentKids,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun EmptyLibraryBanner(onOpenSettings: () -> Unit) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = KidsColors.Surface,
            modifier = Modifier.padding(24.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 48.dp, vertical = 40.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "欢迎来到童趣电视！",
                    color = KidsColors.AccentHome,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "请爸爸妈妈点击下方按钮，添加本机存储或局域网 SMB 共享目录，即可开始观看。",
                    color = KidsColors.TextSecondary,
                    fontSize = 18.sp
                )
                Spacer(modifier = Modifier.height(28.dp))
                TvPillButton(
                    text = "添加本地 / SMB 视频源",
                    icon = Icons.Rounded.Settings,
                    selected = true,
                    accentColor = KidsColors.AccentHome,
                    onClick = onOpenSettings
                )
            }
        }
    }
}
