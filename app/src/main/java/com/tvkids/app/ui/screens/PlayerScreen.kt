package com.tvkids.app.ui.screens

import android.graphics.Color as AndroidColor
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.ClosedCaptionDisabled
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import com.tvkids.app.data.db.EpisodeEntity
import com.tvkids.app.player.KidsPlayerFactory
import com.tvkids.app.player.OnlineSubtitleCandidate
import com.tvkids.app.player.SubtitleMatcher
import com.tvkids.app.ui.AppViewModel
import com.tvkids.app.ui.components.TvPillButton
import com.tvkids.app.ui.theme.KidsColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    showId: Long,
    initialEpisodeId: Long,
    viewModel: AppViewModel,
    onExit: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val show by viewModel.observeShow(showId).collectAsState(initial = null)
    val episodes by viewModel.observeEpisodes(showId).collectAsState(initial = emptyList())
    val settings by viewModel.settings.collectAsState()
    val restLimitReason by viewModel.restLimitReason.collectAsState()

    var currentEpisodeId by remember(initialEpisodeId) { mutableLongStateOf(initialEpisodeId) }
    val currentEpisode = remember(episodes, currentEpisodeId) {
        episodes.firstOrNull { it.id == currentEpisodeId }
    }
    val nextEpisode = remember(episodes, currentEpisodeId) {
        val idx = episodes.indexOfFirst { it.id == currentEpisodeId }
        if (idx >= 0 && idx + 1 < episodes.size) episodes[idx + 1] else null
    }

    var isPlaying by remember { mutableStateOf(true) }
    var isBuffering by remember { mutableStateOf(true) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var pendingSeekTargetMs by remember { mutableStateOf<Long?>(null) }
    var showOverlay by remember { mutableStateOf(true) }
    var showEpisodeDrawer by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var nextCountdownSec by remember { mutableIntStateOf(0) }

    // Online subtitle state
    var showSubtitlePanel by remember { mutableStateOf(false) }
    var isSearchingSubtitles by remember { mutableStateOf(false) }
    var subtitleCandidates by remember { mutableStateOf<List<OnlineSubtitleCandidate>>(emptyList()) }
    var subtitleStatusMsg by remember { mutableStateOf<String?>(null) }
    var activeSubtitleLabel by remember { mutableStateOf<String?>(null) }

    // Subtle video spec badge (resolution + HDR), auto-hides after 5s
    var videoSpecBadge by remember { mutableStateOf<String?>(null) }
    var showVideoSpecBadge by remember { mutableStateOf(false) }

    val rootFocusRequester = remember { FocusRequester() }
    val firstDrawerButtonFocus = remember { FocusRequester() }
    val firstSubtitleItemFocus = remember { FocusRequester() }

    val exoPlayer = remember(context) {
        KidsPlayerFactory.create(context, viewModel.database.mediaSourceDao())
    }

    fun reloadWithSubtitle(ep: EpisodeEntity, subFile: File?, resumePosMs: Long, shouldPlay: Boolean) {
        val mediaItem = KidsPlayerFactory.buildMediaItem(ep, subFile)
        exoPlayer.setMediaItem(mediaItem, resumePosMs.coerceAtLeast(0L))
        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, subFile == null)
            .build()
        exoPlayer.prepare()
        exoPlayer.playWhenReady = shouldPlay
    }

    LaunchedEffect(restLimitReason) {
        if (restLimitReason != null) {
            exoPlayer.pause()
        }
    }

    // Load episode whenever currentEpisode changes (auto-attaching saved subtitle if present)
    LaunchedEffect(currentEpisode?.id) {
        val ep = currentEpisode ?: return@LaunchedEffect
        errorMessage = null
        nextCountdownSec = 0
        isBuffering = true
        videoSpecBadge = null
        showVideoSpecBadge = false
        val savedSub = SubtitleMatcher.getSavedSubtitleFile(context, ep.id)
        activeSubtitleLabel = if (savedSub != null) "已加载在线字幕" else null
        val startPos = if (ep.positionMs > 3_000L && !ep.isCompleted) ep.positionMs else 0L
        val mediaItem = KidsPlayerFactory.buildMediaItem(ep, savedSub)
        exoPlayer.setMediaItem(mediaItem, startPos)
        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .build()
        exoPlayer.prepare()
        exoPlayer.playWhenReady = (restLimitReason == null)
        showOverlay = true
    }

    DisposableEffect(exoPlayer, currentEpisode?.id, nextEpisode?.id, settings.autoPlayNext) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(state: Int) {
                isBuffering = (state == Player.STATE_BUFFERING)
                if (state == Player.STATE_READY) {
                    durationMs = exoPlayer.duration.coerceAtLeast(0L)
                }
                if (state == Player.STATE_ENDED) {
                    val ep = currentEpisode
                    if (ep != null) {
                        viewModel.saveEpisodeProgress(
                            showId = showId,
                            episodeId = ep.id,
                            positionMs = exoPlayer.duration.coerceAtLeast(0L),
                            durationMs = exoPlayer.duration.coerceAtLeast(0L),
                            markCompleted = true
                        )
                    }
                    val limitHit = viewModel.onEpisodeCompleted()
                    if (!limitHit && settings.autoPlayNext && nextEpisode != null) {
                        nextCountdownSec = 5
                    } else if (!limitHit) {
                        showOverlay = true
                    }
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                val badge = extractVideoSpecBadge(tracks, exoPlayer.videoSize)
                if (badge != null && badge != videoSpecBadge) {
                    videoSpecBadge = badge
                    showVideoSpecBadge = true
                }
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    val badge = extractVideoSpecBadge(exoPlayer.currentTracks, videoSize)
                    if (badge != null && badge != videoSpecBadge) {
                        videoSpecBadge = badge
                        showVideoSpecBadge = true
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                isBuffering = false
                val causeDetail = error.cause?.localizedMessage?.takeIf { it.isNotBlank() }
                val baseDetail = error.localizedMessage ?: error.errorCodeName
                errorMessage = if (causeDetail != null && causeDetail != baseDetail) {
                    "视频播放失败：$baseDetail\n$causeDetail"
                } else {
                    "视频播放失败：$baseDetail"
                }
                showOverlay = true
            }
        }
        exoPlayer.addListener(listener)
        onDispose { exoPlayer.removeListener(listener) }
    }

    DisposableEffect(Unit) {
        onDispose {
            val ep = currentEpisode
            if (ep != null) {
                viewModel.saveEpisodeProgress(
                    showId = showId,
                    episodeId = ep.id,
                    positionMs = exoPlayer.currentPosition.coerceAtLeast(0L),
                    durationMs = exoPlayer.duration.coerceAtLeast(0L)
                )
            }
            exoPlayer.release()
            com.tvkids.app.smb.SmbDataSource.releasePooledHandle()
        }
    }

    // Debounced seek so rapid Left/Right taps don't flush MediaCodec 20 times/sec
    LaunchedEffect(pendingSeekTargetMs) {
        val target = pendingSeekTargetMs ?: return@LaunchedEffect
        delay(280L)
        exoPlayer.seekTo(target)
        positionMs = target
        pendingSeekTargetMs = null
    }

    // Zero-recomposition background ticker: only updates Compose positionMs when overlay is visible!
    LaunchedEffect(exoPlayer, currentEpisode?.id, restLimitReason, showOverlay) {
        var elapsedSec = 0
        while (true) {
            delay(1_000L)
            val livePos = exoPlayer.currentPosition.coerceAtLeast(0L)
            val liveDur = exoPlayer.duration.coerceAtLeast(0L)
            if (showOverlay && pendingSeekTargetMs == null) {
                positionMs = livePos
                durationMs = liveDur
            }
            if (exoPlayer.isPlaying && restLimitReason == null) {
                elapsedSec++
                if (elapsedSec >= 5) {
                    elapsedSec = 0
                    viewModel.recordPlaybackTick(5L)
                    val ep = currentEpisode
                    if (ep != null && liveDur > 0L) {
                        viewModel.saveEpisodeProgress(
                            showId = showId,
                            episodeId = ep.id,
                            positionMs = livePos,
                            durationMs = liveDur
                        )
                    }
                }
            }
        }
    }

    // Auto-hide HUD overlay after 4 seconds
    LaunchedEffect(showOverlay, showEpisodeDrawer, showSubtitlePanel, isPlaying) {
        if (showOverlay && !showEpisodeDrawer && !showSubtitlePanel && isPlaying && errorMessage == null) {
            delay(4_000L)
            showOverlay = false
        }
    }

    // Auto-clear brief subtitle status toast
    LaunchedEffect(subtitleStatusMsg) {
        if (subtitleStatusMsg != null && !showSubtitlePanel) {
            delay(3_000L)
            subtitleStatusMsg = null
        }
    }

    // Auto-hide subtle resolution/HDR badge after 5 seconds
    LaunchedEffect(videoSpecBadge, showVideoSpecBadge) {
        if (showVideoSpecBadge && videoSpecBadge != null) {
            delay(5_000L)
            showVideoSpecBadge = false
        }
    }

    // Focus management when opening/closing drawers
    LaunchedEffect(showEpisodeDrawer, showSubtitlePanel) {
        when {
            showSubtitlePanel -> {
                delay(80L)
                runCatching { firstSubtitleItemFocus.requestFocus() }
            }
            showEpisodeDrawer -> {
                delay(80L)
                runCatching { firstDrawerButtonFocus.requestFocus() }
            }
            else -> {
                runCatching { rootFocusRequester.requestFocus() }
            }
        }
    }

    LaunchedEffect(nextCountdownSec) {
        if (nextCountdownSec > 0) {
            delay(1_000L)
            if (nextCountdownSec == 1) {
                nextEpisode?.let { currentEpisodeId = it.id }
                nextCountdownSec = 0
            } else {
                nextCountdownSec -= 1
            }
        }
    }

    BackHandler {
        when {
            showSubtitlePanel -> showSubtitlePanel = false
            showEpisodeDrawer -> showEpisodeDrawer = false
            nextCountdownSec > 0 -> {
                nextCountdownSec = 0
                onExit()
            }
            else -> onExit()
        }
    }

    fun openSubtitleMatcher() {
        val ep = currentEpisode ?: return
        showEpisodeDrawer = false
        showSubtitlePanel = true
        isSearchingSubtitles = true
        subtitleStatusMsg = "正在在线搜索匹配字幕..."
        scope.launch {
            val found = SubtitleMatcher.searchSubtitles(
                fileName = ep.fileName,
                showTitle = show?.title.orEmpty()
            )
            subtitleCandidates = found
            isSearchingSubtitles = false
            subtitleStatusMsg = if (found.isEmpty()) {
                "未找到匹配的在线字幕"
            } else {
                "找到 ${found.size} 条匹配字幕，点击即可加载"
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(rootFocusRequester)
            .focusable()
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.type != KeyEventType.KeyDown || showEpisodeDrawer || showSubtitlePanel || nextCountdownSec > 0) {
                    return@onPreviewKeyEvent false
                }
                when (keyEvent.nativeKeyEvent.keyCode) {
                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                        if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                        positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                        durationMs = exoPlayer.duration.coerceAtLeast(0L)
                        showOverlay = true
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_LEFT -> {
                        val base = pendingSeekTargetMs ?: exoPlayer.currentPosition
                        val target = (base - 15_000L).coerceAtLeast(0L)
                        pendingSeekTargetMs = target
                        positionMs = target
                        durationMs = exoPlayer.duration.coerceAtLeast(0L)
                        showOverlay = true
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        val maxPos = exoPlayer.duration.coerceAtLeast(0L)
                        val base = pendingSeekTargetMs ?: exoPlayer.currentPosition
                        val target = (base + 15_000L).coerceAtMost(maxPos)
                        pendingSeekTargetMs = target
                        positionMs = target
                        durationMs = maxPos
                        showOverlay = true
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_MENU -> {
                        positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                        durationMs = exoPlayer.duration.coerceAtLeast(0L)
                        showOverlay = true
                        showEpisodeDrawer = true
                        true
                    }
                    else -> false
                }
            }
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = false
                    keepScreenOn = true
                    subtitleView?.apply {
                        setStyle(
                            CaptionStyleCompat(
                                AndroidColor.WHITE,
                                AndroidColor.TRANSPARENT,
                                AndroidColor.TRANSPARENT,
                                CaptionStyleCompat.EDGE_TYPE_OUTLINE,
                                AndroidColor.BLACK,
                                null
                            )
                        )
                        setFractionalTextSize(0.062f)
                        setBottomPaddingFraction(0.06f)
                    }
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        if (isBuffering && errorMessage == null) {
            CircularProgressIndicator(
                color = KidsColors.AccentHome,
                strokeWidth = 5.dp,
                modifier = Modifier
                    .size(60.dp)
                    .align(Alignment.Center)
            )
        }

        // Subtle resolution + HDR badge in top-right (auto-hides after 5s)
        if (showVideoSpecBadge && videoSpecBadge != null && subtitleStatusMsg == null && !showSubtitlePanel) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(horizontal = 24.dp, vertical = 18.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.Black.copy(alpha = 0.36f))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = videoSpecBadge!!,
                    color = Color.White.copy(alpha = 0.68f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        // Brief subtitle status banner when panel is closed
        if (subtitleStatusMsg != null && !showSubtitlePanel) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.Black.copy(alpha = 0.78f),
                border = BorderStroke(1.5.dp, KidsColors.AccentHome),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(28.dp)
            ) {
                Text(
                    text = subtitleStatusMsg!!,
                    color = KidsColors.AccentHome,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                )
            }
        }

        if (errorMessage != null) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = KidsColors.Surface.copy(alpha = 0.95f),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Column(
                    modifier = Modifier.padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = errorMessage ?: "",
                        color = KidsColors.TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    TvPillButton(
                        text = "返回",
                        selected = true,
                        onClick = onExit
                    )
                }
            }
        }

        // Clean kids-friendly playback HUD
        if (showOverlay && errorMessage == null && nextCountdownSec == 0 && !showSubtitlePanel) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Black.copy(alpha = 0.78f), Color.Transparent)
                        )
                    )
                    .padding(horizontal = 36.dp, vertical = 24.dp)
            ) {
                Column {
                    Text(
                        text = show?.title.orEmpty(),
                        color = KidsColors.TextPrimary,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    val subtitleNote = activeSubtitleLabel?.let { "  ·  $it" }.orEmpty()
                    currentEpisode?.let {
                        Text(
                            text = it.title + subtitleNote,
                            color = KidsColors.AccentHome,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f))
                        )
                    )
                    .padding(horizontal = 36.dp, vertical = 24.dp)
            ) {
                val fraction = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
                LinearProgressIndicator(
                    progress = { fraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(5.dp)),
                    color = KidsColors.AccentHome,
                    trackColor = Color.White.copy(alpha = 0.25f)
                )

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = KidsColors.AccentHome,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "${formatDuration(positionMs)} / ${formatDuration(durationMs)}",
                            color = Color.White,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Text(
                        text = "确认：暂停/继续   左右：快进快退   上下键：在线字幕与选集   返回：退出",
                        color = KidsColors.TextSecondary,
                        fontSize = 14.sp
                    )
                }

                if (showEpisodeDrawer) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        TvPillButton(
                            text = "在线匹配字幕",
                            icon = Icons.Rounded.ClosedCaption,
                            selected = true,
                            accentColor = KidsColors.AccentAnime,
                            modifier = Modifier.focusRequester(firstDrawerButtonFocus),
                            onClick = { openSubtitleMatcher() }
                        )
                        TvPillButton(
                            text = "关闭字幕",
                            icon = Icons.Rounded.ClosedCaptionDisabled,
                            onClick = {
                                val ep = currentEpisode ?: return@TvPillButton
                                SubtitleMatcher.clearSavedSubtitle(context, ep.id)
                                activeSubtitleLabel = null
                                reloadWithSubtitle(
                                    ep = ep,
                                    subFile = null,
                                    resumePosMs = exoPlayer.currentPosition,
                                    shouldPlay = exoPlayer.isPlaying
                                )
                                subtitleStatusMsg = "已关闭字幕"
                                showEpisodeDrawer = false
                            }
                        )
                    }

                    if (episodes.size > 1) {
                        Spacer(modifier = Modifier.height(12.dp))
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(vertical = 4.dp)
                        ) {
                            items(episodes, key = { it.id }) { ep ->
                                PlayerEpisodeChip(
                                    episode = ep,
                                    isCurrent = ep.id == currentEpisodeId,
                                    onClick = {
                                        currentEpisodeId = ep.id
                                        showEpisodeDrawer = false
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Online Subtitle Picker Panel
        if (showSubtitlePanel) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.65f)),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = KidsColors.Surface,
                    border = BorderStroke(2.dp, KidsColors.AccentAnime),
                    modifier = Modifier
                        .fillMaxWidth(0.72f)
                        .heightIn(max = 440.dp)
                ) {
                    Column(modifier = Modifier.padding(24.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "在线匹配字幕",
                                color = KidsColors.TextPrimary,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            TvPillButton(
                                text = "关闭",
                                onClick = { showSubtitlePanel = false }
                            )
                        }

                        if (subtitleStatusMsg != null) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = subtitleStatusMsg!!,
                                color = KidsColors.AccentHome,
                                fontSize = 14.sp
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        if (isSearchingSubtitles) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(160.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = KidsColors.AccentHome)
                            }
                        } else if (subtitleCandidates.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(120.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "未搜到对应在线字幕，可检查影片名称或网络后重试",
                                    color = KidsColors.TextSecondary,
                                    fontSize = 16.sp
                                )
                            }
                        } else {
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                itemsIndexed(subtitleCandidates, key = { _, item -> item.url }) { index, candidate ->
                                    SubtitleCandidateRow(
                                        candidate = candidate,
                                        modifier = if (index == 0) {
                                            Modifier.focusRequester(firstSubtitleItemFocus)
                                        } else {
                                            Modifier
                                        },
                                        onClick = {
                                            val ep = currentEpisode ?: return@SubtitleCandidateRow
                                            subtitleStatusMsg = "正在下载并加载：${candidate.displayName}..."
                                            scope.launch {
                                                val result = SubtitleMatcher.downloadAndSave(context, ep.id, candidate)
                                                result.fold(
                                                    onSuccess = { file ->
                                                        activeSubtitleLabel = candidate.displayName
                                                        val pos = exoPlayer.currentPosition
                                                        val playing = exoPlayer.isPlaying
                                                        reloadWithSubtitle(ep, file, pos, playing)
                                                        showSubtitlePanel = false
                                                        subtitleStatusMsg = "已加载字幕：${candidate.displayName}"
                                                    },
                                                    onFailure = { err ->
                                                        subtitleStatusMsg = "加载失败：${err.message ?: "请换一条字幕"}"
                                                    }
                                                )
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Auto-play next episode countdown overlay
        if (nextCountdownSec > 0 && nextEpisode != null) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = KidsColors.Surface.copy(alpha = 0.94f),
                border = BorderStroke(2.dp, KidsColors.AccentHome),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(36.dp)
            ) {
                Column(modifier = Modifier.padding(24.dp)) {
                    Text(
                        text = "${nextCountdownSec} 秒后自动播放下一集",
                        color = KidsColors.AccentHome,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = nextEpisode.title,
                        color = KidsColors.TextPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        TvPillButton(
                            text = "立即播放",
                            icon = Icons.Rounded.SkipNext,
                            selected = true,
                            onClick = {
                                nextCountdownSec = 0
                                currentEpisodeId = nextEpisode.id
                            }
                        )
                        TvPillButton(
                            text = "返回",
                            onClick = {
                                nextCountdownSec = 0
                                onExit()
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SubtitleCandidateRow(
    candidate: OnlineSubtitleCandidate,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .focusable(interactionSource = interactionSource),
        shape = RoundedCornerShape(14.dp),
        color = if (isFocused) KidsColors.SurfaceElevated else KidsColors.Background,
        border = if (isFocused) {
            BorderStroke(3.dp, KidsColors.FocusBorder)
        } else {
            BorderStroke(1.dp, Color.White.copy(alpha = 0.1f))
        }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = candidate.displayName,
                color = if (isFocused) KidsColors.FocusBorder else KidsColors.TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = candidate.ext.uppercase(),
                color = KidsColors.AccentAnime,
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }
    }
}

@Composable
private fun PlayerEpisodeChip(
    episode: EpisodeEntity,
    isCurrent: Boolean,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()

    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .focusable(interactionSource = interactionSource),
        shape = RoundedCornerShape(14.dp),
        color = when {
            isCurrent -> KidsColors.AccentHome
            isFocused -> KidsColors.SurfaceElevated
            else -> KidsColors.Surface
        },
        border = if (isFocused) BorderStroke(3.dp, KidsColors.FocusBorder) else null
    ) {
        Text(
            text = "第 ${episode.episodeNumber} 集",
            color = if (isCurrent) Color(0xFF101828) else KidsColors.TextPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
        )
    }
}

private fun extractVideoSpecBadge(tracks: Tracks, videoSize: VideoSize): String? {
    var width = videoSize.width
    var height = videoSize.height
    var hdrLabel: String? = null

    for (group in tracks.groups) {
        if (group.type == C.TRACK_TYPE_VIDEO && group.isSelected) {
            for (i in 0 until group.length) {
                if (group.isTrackSelected(i)) {
                    val format = group.getTrackFormat(i)
                    if (width <= 0 && format.width > 0) width = format.width
                    if (height <= 0 && format.height > 0) height = format.height
                    hdrLabel = when {
                        format.sampleMimeType == MimeTypes.VIDEO_DOLBY_VISION -> "Dolby Vision"
                        format.colorInfo?.colorTransfer == C.COLOR_TRANSFER_ST2084 -> "HDR10"
                        format.colorInfo?.colorTransfer == C.COLOR_TRANSFER_HLG -> "HLG"
                        else -> null
                    }
                    break
                }
            }
        }
    }

    if (width <= 0 || height <= 0) return null
    val resLabel = when {
        width >= 3800 || height >= 2100 -> "4K (${width}×${height})"
        width >= 2500 || height >= 1400 -> "2K (${width}×${height})"
        width >= 1900 || height >= 1060 -> "1080P"
        width >= 1260 || height >= 700 -> "720P"
        else -> "${width}×${height}"
    }
    return if (hdrLabel != null) "$resLabel · $hdrLabel" else "$resLabel · SDR"
}

private fun formatDuration(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format("%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format("%02d:%02d", minutes, seconds)
    }
}
