package com.wallsync.livewallpaper.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.AutoAwesomeMosaic
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wallsync.livewallpaper.ui.screens.GalleryScreen
import com.wallsync.livewallpaper.ui.screens.SettingsScreen
import com.wallsync.livewallpaper.ui.screens.UploadScreen
import com.wallsync.livewallpaper.ui.theme.ObsidianBg
import com.wallsync.livewallpaper.ui.theme.ObsidianSurface
import com.wallsync.livewallpaper.ui.theme.TextSecondary
import com.wallsync.livewallpaper.ui.theme.VioletContainer
import com.wallsync.livewallpaper.ui.theme.VioletPrimary
import com.wallsync.livewallpaper.ui.viewmodel.WallSyncViewModel

private enum class WallSyncTab(
    val label: String,
    val icon: ImageVector
) {
    GALLERY("Feed", Icons.Rounded.AutoAwesomeMosaic),
    UPLOAD("Upload", Icons.Rounded.AddCircleOutline),
    SETTINGS("Sync", Icons.Rounded.Tune)
}

@Composable
fun WallSyncApp(viewModel: WallSyncViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var currentTab by rememberSaveable { mutableStateOf(WallSyncTab.GALLERY) }

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    Scaffold(
        containerColor = ObsidianBg,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            NavigationBar(containerColor = ObsidianSurface) {
                WallSyncTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = currentTab == tab,
                        onClick = { currentTab = tab },
                        icon = { Icon(imageVector = tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = VioletPrimary,
                            selectedTextColor = VioletPrimary,
                            indicatorColor = VioletContainer,
                            unselectedIconColor = TextSecondary,
                            unselectedTextColor = TextSecondary
                        )
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (currentTab) {
                WallSyncTab.GALLERY -> GalleryScreen(
                    state = state,
                    onActivateWallpaper = viewModel::openWallpaperSetupPicker,
                    onApplyWallpaper = viewModel::applyCommunityWallpaper,
                    onReportWallpaper = viewModel::reportWallpaper,
                    onGoToUpload = { currentTab = WallSyncTab.UPLOAD },
                    onRetryFeed = viewModel::retryLoadFeed
                )

                WallSyncTab.UPLOAD -> UploadScreen(
                    state = state,
                    onVideoPicked = viewModel::onVideoPicked,
                    onClearVideo = viewModel::clearSelectedVideo,
                    onCaptionChanged = viewModel::onCaptionChanged,
                    onUploadClick = viewModel::uploadSelectedVideo,
                    onApplyLocallyClick = viewModel::applySelectedVideoLocally
                )

                WallSyncTab.SETTINGS -> SettingsScreen(
                    state = state,
                    onActivateWallpaper = viewModel::openWallpaperSetupPicker,
                    onToggleAutoUpdate = viewModel::setAutoUpdateEnabled,
                    onToggleWifiOnly = viewModel::setWifiOnlyDownloads,
                    onClearCache = viewModel::clearCachedVideos
                )
            }
        }
    }
}
