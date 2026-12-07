package com.tvkids.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tvkids.app.data.db.MediaCategory
import com.tvkids.app.data.db.MediaSourceEntity
import com.tvkids.app.data.db.SourceType
import com.tvkids.app.ui.AppViewModel
import com.tvkids.app.ui.components.TvPillButton
import com.tvkids.app.ui.theme.KidsColors

@Composable
fun SettingsScreen(
    viewModel: AppViewModel,
    onRequestStoragePermission: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val sources by viewModel.sources.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val scanState by viewModel.scanState.collectAsState()
    val todayStats by viewModel.todayStats.collectAsState()

    var showAddLocalDialog by remember { mutableStateOf(false) }
    var showAddSmbDialog by remember { mutableStateOf(false) }
    var tmdbKeyDraft by remember(settings.tmdbApiKey) { mutableStateOf(settings.tmdbApiKey) }
    var pinDraft by remember(settings.parentPin) { mutableStateOf(settings.parentPin) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(KidsColors.Background)
            .padding(horizontal = 32.dp, vertical = 20.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TvPillButton(
                    text = "返回",
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    onClick = onBack
                )
                Spacer(modifier = Modifier.width(18.dp))
                Text(
                    text = "设置",
                    color = KidsColors.TextPrimary,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }

            TvPillButton(
                text = if (scanState.isScanning) "扫描中..." else "扫描全部",
                icon = Icons.Rounded.Refresh,
                selected = true,
                accentColor = KidsColors.AccentHome,
                onClick = { viewModel.scanAllSources() }
            )
        }

        if (scanState.statusText.isNotBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = KidsColors.SurfaceElevated,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = scanState.statusText,
                    color = KidsColors.AccentHome,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(bottom = 32.dp)
        ) {
            // Video Sources
            item {
                SettingsCard(title = "视频源") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            TvPillButton(
                                text = "添加本地目录",
                                icon = Icons.Rounded.Folder,
                                selected = true,
                                accentColor = KidsColors.AccentKids,
                                onClick = {
                                    onRequestStoragePermission()
                                    showAddLocalDialog = true
                                }
                            )
                            TvPillButton(
                                text = "添加 SMB",
                                icon = Icons.Rounded.Lan,
                                selected = true,
                                accentColor = KidsColors.AccentAnime,
                                onClick = { showAddSmbDialog = true }
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "启动时自动扫描",
                                color = KidsColors.TextPrimary,
                                fontSize = 16.sp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            ClearTvSwitch(
                                checked = settings.autoScanOnLaunch,
                                onCheckedChange = { enabled ->
                                    viewModel.updateSettings { it.copy(autoScanOnLaunch = enabled) }
                                }
                            )
                        }
                    }
                }
            }

            if (sources.isNotEmpty()) {
                items(sources, key = { it.id }) { source ->
                    SourceRowCard(
                        source = source,
                        onRescan = { viewModel.scanSingleSource(source) },
                        onDelete = { viewModel.deleteSource(source) }
                    )
                }
            }

            // Watch Limits
            item {
                SettingsCard(title = "观看限制") {
                    val watchedMinutes = todayStats.watchedSeconds / 60L
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "今日已看 $watchedMinutes 分钟 · ${todayStats.completedEpisodes} 集",
                            color = KidsColors.AccentHome,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        TvPillButton(
                            text = "重置计时",
                            onClick = { viewModel.resetTodayWatchStats() }
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "每日时长",
                        color = KidsColors.TextSecondary,
                        fontSize = 14.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf(0 to "不限", 15 to "15分", 30 to "30分", 45 to "45分", 60 to "60分", 90 to "90分").forEach { (min, label) ->
                            TvPillButton(
                                text = label,
                                selected = settings.dailyLimitMinutes == min,
                                accentColor = KidsColors.AccentKids,
                                onClick = { viewModel.updateSettings { it.copy(dailyLimitMinutes = min) } }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "单次集数",
                        color = KidsColors.TextSecondary,
                        fontSize = 14.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf(0 to "不限", 1 to "1集", 2 to "2集", 3 to "3集", 5 to "5集").forEach { (eps, label) ->
                            TvPillButton(
                                text = label,
                                selected = settings.sessionEpisodeLimit == eps,
                                accentColor = KidsColors.AccentAnime,
                                onClick = { viewModel.updateSettings { it.copy(sessionEpisodeLimit = eps) } }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "自动连播下一集",
                            color = KidsColors.TextPrimary,
                            fontSize = 16.sp
                        )
                        ClearTvSwitch(
                            checked = settings.autoPlayNext,
                            onCheckedChange = { enabled ->
                                viewModel.updateSettings { it.copy(autoPlayNext = enabled) }
                            }
                        )
                    }
                }
            }

            // TMDB Scraper
            item {
                SettingsCard(title = "TMDB 刮削") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "开启封面与简介刮削",
                            color = KidsColors.TextPrimary,
                            fontSize = 16.sp
                        )
                        ClearTvSwitch(
                            checked = settings.tmdbEnabled,
                            onCheckedChange = { enabled ->
                                viewModel.updateSettings { it.copy(tmdbEnabled = enabled) }
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedTextField(
                            value = tmdbKeyDraft,
                            onValueChange = { tmdbKeyDraft = it },
                            singleLine = true,
                            label = { Text("TMDB Token / API Key") },
                            modifier = Modifier.weight(1f),
                            colors = textFieldColors()
                        )
                        TvPillButton(
                            text = "保存",
                            selected = true,
                            onClick = {
                                viewModel.updateSettings { it.copy(tmdbApiKey = tmdbKeyDraft.trim()) }
                            }
                        )
                    }
                }
            }

            // Parent PIN
            item {
                SettingsCard(title = "家长密码") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedTextField(
                            value = pinDraft,
                            onValueChange = { if (it.length <= 6) pinDraft = it },
                            singleLine = true,
                            label = { Text("解锁 PIN（留空使用算术题）") },
                            modifier = Modifier.weight(1f),
                            colors = textFieldColors()
                        )
                        TvPillButton(
                            text = "保存",
                            onClick = {
                                viewModel.updateSettings { it.copy(parentPin = pinDraft.trim()) }
                            }
                        )
                    }
                }
            }
        }
    }

    if (showAddLocalDialog) {
        AddLocalSourceDialog(
            onDismiss = { showAddLocalDialog = false },
            onConfirm = { source ->
                showAddLocalDialog = false
                viewModel.addSourceAndScan(source)
            }
        )
    }

    if (showAddSmbDialog) {
        AddSmbSourceDialog(
            viewModel = viewModel,
            onDismiss = { showAddSmbDialog = false },
            onConfirm = { source ->
                showAddSmbDialog = false
                viewModel.addSourceAndScan(source)
            }
        )
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = KidsColors.Surface,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                text = title,
                color = KidsColors.TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun SourceRowCard(
    source: MediaSourceEntity,
    onRescan: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = KidsColors.SurfaceElevated,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = source.name,
                    color = KidsColors.TextPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = source.displayLocation(),
                    color = KidsColors.TextSecondary,
                    fontSize = 13.sp
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TvPillButton(
                    text = "扫描",
                    icon = Icons.Rounded.Refresh,
                    onClick = onRescan
                )
                TvPillButton(
                    text = "删除",
                    icon = Icons.Rounded.Delete,
                    accentColor = KidsColors.Danger,
                    onClick = onDelete
                )
            }
        }
    }
}

@Composable
private fun AddLocalSourceDialog(
    onDismiss: () -> Unit,
    onConfirm: (MediaSourceEntity) -> Unit
) {
    var name by remember { mutableStateOf("本地视频") }
    var path by remember { mutableStateOf("/sdcard/Movies") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = KidsColors.Surface,
        title = {
            Text("添加本地目录", color = KidsColors.TextPrimary, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    label = { Text("名称") },
                    colors = textFieldColors()
                )
                OutlinedTextField(
                    value = path,
                    onValueChange = { path = it },
                    singleLine = true,
                    label = { Text("目录路径") },
                    colors = textFieldColors()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TvPillButton(text = "/sdcard/Movies", onClick = { path = "/sdcard/Movies" })
                    TvPillButton(text = "/sdcard/Download", onClick = { path = "/sdcard/Download" })
                }
            }
        },
        confirmButton = {
            TvPillButton(
                text = "保存",
                icon = Icons.Rounded.Add,
                selected = true,
                onClick = {
                    if (path.isNotBlank()) {
                        onConfirm(
                            MediaSourceEntity(
                                name = name.ifBlank { "本地视频" },
                                category = MediaCategory.KIDS.name,
                                type = SourceType.LOCAL.name,
                                localPath = path.trim()
                            )
                        )
                    }
                }
            )
        },
        dismissButton = {
            TvPillButton(text = "取消", onClick = onDismiss)
        }
    )
}

@Composable
private fun AddSmbSourceDialog(
    viewModel: AppViewModel,
    onDismiss: () -> Unit,
    onConfirm: (MediaSourceEntity) -> Unit
) {
    var name by remember { mutableStateOf("SMB 共享") }
    var host by remember { mutableStateOf("192.168.1.100") }
    var port by remember { mutableStateOf("445") }
    var share by remember { mutableStateOf("") }
    var subPath by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var testStatus by remember { mutableStateOf<String?>(null) }

    fun buildCandidate() = MediaSourceEntity(
        name = name.ifBlank { share.ifBlank { host } },
        category = MediaCategory.KIDS.name,
        type = SourceType.SMB.name,
        smbHost = host.trim(),
        smbPort = port.trim().toIntOrNull() ?: 445,
        smbShare = share.trim(),
        smbPath = subPath.trim(),
        smbUsername = username.trim(),
        smbPassword = password
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = KidsColors.Surface,
        title = {
            Text("添加 SMB 共享", color = KidsColors.TextPrimary, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    label = { Text("名称") },
                    colors = textFieldColors()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = host,
                        onValueChange = { host = it },
                        singleLine = true,
                        label = { Text("主机 / IP") },
                        modifier = Modifier.weight(2f),
                        colors = textFieldColors()
                    )
                    OutlinedTextField(
                        value = port,
                        onValueChange = { port = it },
                        singleLine = true,
                        label = { Text("端口") },
                        modifier = Modifier.weight(1f),
                        colors = textFieldColors()
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = share,
                        onValueChange = { share = it },
                        singleLine = true,
                        label = { Text("共享名") },
                        modifier = Modifier.weight(1f),
                        colors = textFieldColors()
                    )
                    OutlinedTextField(
                        value = subPath,
                        onValueChange = { subPath = it },
                        singleLine = true,
                        label = { Text("子目录") },
                        modifier = Modifier.weight(1f),
                        colors = textFieldColors()
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        singleLine = true,
                        label = { Text("用户名") },
                        modifier = Modifier.weight(1f),
                        colors = textFieldColors()
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        singleLine = true,
                        label = { Text("密码") },
                        modifier = Modifier.weight(1f),
                        colors = textFieldColors()
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TvPillButton(
                        text = "测试连接",
                        onClick = {
                            testStatus = "连接中..."
                            viewModel.testSmbConnection(buildCandidate()) { _, msg ->
                                testStatus = msg
                            }
                        }
                    )
                    if (testStatus != null) {
                        Text(
                            text = testStatus!!,
                            color = KidsColors.AccentHome,
                            fontSize = 13.sp,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        },
        confirmButton = {
            TvPillButton(
                text = "保存",
                icon = Icons.Rounded.Add,
                selected = true,
                onClick = {
                    if (host.isNotBlank() && share.isNotBlank()) {
                        onConfirm(buildCandidate())
                    }
                }
            )
        },
        dismissButton = {
            TvPillButton(text = "取消", onClick = onDismiss)
        }
    )
}

@Composable
private fun ClearTvSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = if (checked) "已开启" else "已关闭",
            color = if (checked) Color(0xFF34D399) else Color(0xFF94A3B8),
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = Color(0xFF10B981),
                checkedBorderColor = Color(0xFF34D399),
                uncheckedThumbColor = Color(0xFFCBD5E1),
                uncheckedTrackColor = Color(0xFF334155),
                uncheckedBorderColor = Color(0xFF64748B)
            )
        )
    }
}

@Composable
private fun textFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = KidsColors.AccentHome,
    unfocusedBorderColor = KidsColors.TextSecondary.copy(alpha = 0.5f),
    focusedTextColor = KidsColors.TextPrimary,
    unfocusedTextColor = KidsColors.TextPrimary,
    focusedLabelColor = KidsColors.AccentHome,
    unfocusedLabelColor = KidsColors.TextSecondary
)
