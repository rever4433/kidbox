package com.tvkids.app

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.tvkids.app.data.db.MediaCategory
import com.tvkids.app.data.db.MediaSourceEntity
import com.tvkids.app.data.db.SourceType
import com.tvkids.app.ui.AppScreen
import com.tvkids.app.ui.AppViewModel
import com.tvkids.app.ui.screens.HomeScreen
import com.tvkids.app.ui.screens.PlayerScreen
import com.tvkids.app.ui.screens.RestLimitOverlay
import com.tvkids.app.ui.screens.SettingsScreen
import com.tvkids.app.ui.screens.ShowDetailScreen
import com.tvkids.app.ui.theme.KidsTvTheme

class MainActivity : ComponentActivity() {

    private val viewModel: AppViewModel by viewModels()

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { /* Permissions granted/denied handled lazily when scanning */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIncomingIntent(intent)
        setContent {
            KidsTvTheme {
                TvKidsAppRoot(
                    viewModel = viewModel,
                    onRequestStoragePermission = ::requestStorageAccess
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        val tmdbKey = intent?.getStringExtra("tmdb_key")?.trim().orEmpty()
        if (tmdbKey.isNotBlank()) {
            viewModel.updateSettings { it.copy(tmdbEnabled = true, tmdbApiKey = tmdbKey) }
            intent?.removeExtra("tmdb_key")
            viewModel.scanAllSources()
        }

        val host = intent?.getStringExtra("smb_host")?.trim().orEmpty()
        val share = intent?.getStringExtra("smb_share")?.trim().orEmpty()
        if (host.isNotBlank() && share.isNotBlank()) {
            val name = intent?.getStringExtra("smb_name")?.trim().orEmpty().ifBlank { "$host/$share" }
            val category = MediaCategory.fromString(intent?.getStringExtra("smb_category") ?: "ANIME")
            val subPath = intent?.getStringExtra("smb_path")?.trim().orEmpty()
            val user = intent?.getStringExtra("smb_user")?.trim().orEmpty()
            val pass = intent?.getStringExtra("smb_pass").orEmpty()
            viewModel.addSourceAndScan(
                MediaSourceEntity(
                    name = name,
                    category = category.name,
                    type = SourceType.SMB.name,
                    smbHost = host,
                    smbPort = intent?.getIntExtra("smb_port", 445) ?: 445,
                    smbShare = share,
                    smbPath = subPath,
                    smbUsername = user,
                    smbPassword = pass
                )
            )
            intent?.removeExtra("smb_host")
        }
    }

    private fun requestStorageAccess() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (!Environment.isExternalStorageManager()) {
                runCatching {
                    val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                        data = Uri.parse("package:$packageName")
                    }
                    startActivity(intent)
                }.onFailure {
                    permissionLauncher.launch(
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            arrayOf(
                                Manifest.permission.READ_MEDIA_VIDEO,
                                Manifest.permission.READ_MEDIA_IMAGES
                            )
                        } else {
                            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
                        }
                    )
                }
            }
        } else {
            permissionLauncher.launch(arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE))
        }
    }
}

@Composable
private fun TvKidsAppRoot(
    viewModel: AppViewModel,
    onRequestStoragePermission: () -> Unit
) {
    val currentScreen by viewModel.currentScreen.collectAsState()
    val restLimitReason by viewModel.restLimitReason.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val todayStats by viewModel.todayStats.collectAsState()

    Box(modifier = Modifier.fillMaxSize()) {
        when (val screen = currentScreen) {
            AppScreen.Home -> HomeScreen(
                viewModel = viewModel,
                onOpenSettings = { viewModel.openSettings() }
            )

            is AppScreen.ShowDetail -> ShowDetailScreen(
                showId = screen.showId,
                viewModel = viewModel,
                onBack = { viewModel.openHome() }
            )

            is AppScreen.Player -> PlayerScreen(
                showId = screen.showId,
                initialEpisodeId = screen.episodeId,
                viewModel = viewModel,
                onExit = { viewModel.openShowDetail(screen.showId) }
            )

            AppScreen.Settings -> SettingsScreen(
                viewModel = viewModel,
                onRequestStoragePermission = onRequestStoragePermission,
                onBack = { viewModel.openHome() }
            )
        }

        val limitReason = restLimitReason
        if (limitReason != null && currentScreen != AppScreen.Settings) {
            RestLimitOverlay(
                reason = limitReason,
                parentPin = settings.parentPin,
                watchedMinutesToday = todayStats.watchedSeconds / 60L,
                onUnlockExtraTime = { viewModel.dismissRestLimitAndGrantMore(15) },
                onBackToHome = {
                    viewModel.closeRestOverlayAndReturnHome()
                }
            )
        }
    }
}
