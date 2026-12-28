package com.wallsync.livewallpaper.ui.navigation

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesomeMosaic
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wallsync.livewallpaper.ui.components.AmbientAtmosphere
import com.wallsync.livewallpaper.ui.screens.GalleryScreen
import com.wallsync.livewallpaper.ui.screens.SettingsScreen
import com.wallsync.livewallpaper.ui.screens.UploadScreen
import com.wallsync.livewallpaper.ui.theme.AccentGradientDiagonal
import com.wallsync.livewallpaper.ui.theme.CyanSecondary
import com.wallsync.livewallpaper.ui.theme.GlassBorderGradient
import com.wallsync.livewallpaper.ui.theme.ObsidianBg
import com.wallsync.livewallpaper.ui.theme.ObsidianCardElevated
import com.wallsync.livewallpaper.ui.theme.ObsidianGlass
import com.wallsync.livewallpaper.ui.theme.TextSecondary
import com.wallsync.livewallpaper.ui.theme.VioletContainer
import com.wallsync.livewallpaper.ui.viewmodel.WallSyncViewModel

private enum class WallSyncTab(
    val label: String,
    val icon: ImageVector
) {
    GALLERY("Feed", Icons.Rounded.AutoAwesomeMosaic),
    UPLOAD("Studio", Icons.Rounded.Add),
    SETTINGS("Sync", Icons.Rounded.Tune)
}

@Composable
fun WallSyncApp(viewModel: WallSyncViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val hostContext = LocalContext.current
    var currentTab by rememberSaveable { mutableStateOf(WallSyncTab.GALLERY) }

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AmbientAtmosphere()

        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .navigationBarsPadding()
                        .padding(bottom = 92.dp, start = 20.dp, end = 20.dp)
                ) { data ->
                    Snackbar(
                        containerColor = ObsidianCardElevated,
                        contentColor = Color.White,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.border(
                            1.dp,
                            GlassBorderGradient,
                            RoundedCornerShape(16.dp)
                        )
                    ) {
                        Text(
                            text = data.visuals.message,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        ) { _ ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
            ) {
                AnimatedContent(
                    targetState = currentTab,
                    transitionSpec = {
                        (fadeIn(animationSpec = tween(220)) +
                            slideInVertically(animationSpec = tween(220)) { it / 28 })
                            .togetherWith(fadeOut(animationSpec = tween(150)))
                    },
                    label = "tabTransition"
                ) { tab ->
                    when (tab) {
                        WallSyncTab.GALLERY -> GalleryScreen(
                            state = state,
                            onActivateWallpaper = { viewModel.openWallpaperSetupPicker(hostContext) },
                            onQuickPickLocalVideo = { uri ->
                                viewModel.quickAddAndApplyLocalVideo(uri, hostContext)
                            },
                            onApplyWallpaper = { item ->
                                viewModel.applyWallpaper(item, hostContext)
                            },
                            onDeleteLocalWallpaper = viewModel::deleteLocalWallpaper,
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
                            onApplyLocallyClick = { viewModel.applySelectedVideoLocally(hostContext) }
                        )

                        WallSyncTab.SETTINGS -> SettingsScreen(
                            state = state,
                            onActivateWallpaper = { viewModel.openWallpaperSetupPicker(hostContext) },
                            onToggleAutoUpdate = viewModel::setAutoUpdateEnabled,
                            onToggleWifiOnly = viewModel::setWifiOnlyDownloads,
                            onClearCache = viewModel::clearCachedVideos
                        )
                    }
                }
            }
        }

        FloatingNavigationDock(
            currentTab = currentTab,
            onTabSelected = { currentTab = it },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 14.dp)
        )
    }
}

@Composable
private fun FloatingNavigationDock(
    currentTab: WallSyncTab,
    onTabSelected: (WallSyncTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    val dockShape = RoundedCornerShape(50)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(66.dp)
            .clip(dockShape)
            .background(ObsidianGlass)
            .border(1.dp, GlassBorderGradient, dockShape)
            .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        DockTabItem(
            tab = WallSyncTab.GALLERY,
            selected = currentTab == WallSyncTab.GALLERY,
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onTabSelected(WallSyncTab.GALLERY)
            },
            modifier = Modifier.weight(1f)
        )

        Box(
            modifier = Modifier
                .padding(horizontal = 8.dp)
                .size(50.dp)
                .clip(CircleShape)
                .background(AccentGradientDiagonal)
                .border(
                    width = if (currentTab == WallSyncTab.UPLOAD) 2.dp else 1.dp,
                    color = if (currentTab == WallSyncTab.UPLOAD) Color.White else Color.White.copy(alpha = 0.28f),
                    shape = CircleShape
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onTabSelected(WallSyncTab.UPLOAD)
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = "Add live wallpaper",
                tint = ObsidianBg,
                modifier = Modifier.size(26.dp)
            )
        }

        DockTabItem(
            tab = WallSyncTab.SETTINGS,
            selected = currentTab == WallSyncTab.SETTINGS,
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onTabSelected(WallSyncTab.SETTINGS)
            },
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun DockTabItem(
    tab: WallSyncTab,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor by animateColorAsState(
        targetValue = if (selected) VioletContainer.copy(alpha = 0.9f) else Color.Transparent,
        animationSpec = tween(200),
        label = "dockBg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) CyanSecondary else TextSecondary,
        animationSpec = tween(200),
        label = "dockContent"
    )

    Row(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(50))
            .background(bgColor)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = tab.icon,
            contentDescription = tab.label,
            tint = contentColor,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = tab.label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) Color.White else contentColor
        )
    }
}
