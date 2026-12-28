package com.bbfg.player.ui

import android.app.Activity
import android.content.pm.ActivityInfo
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.bbfg.player.player.PlayerRequest
import com.bbfg.player.update.AppUpdater

@Composable
fun AppRoot(
    externalRequest: PlayerRequest? = null,
    onExternalRequestConsumed: () -> Unit = {},
) {
    var tab by rememberSaveable { mutableStateOf(0) }
    var player by rememberSaveable(stateSaver = PlayerRequestSaver) {
        mutableStateOf<PlayerRequest?>(null)
    }
    val context = LocalContext.current

    // [2026-12-28] 应用内更新：从「安装未知应用」系统授权页返回时自动继续调起安装器
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) AppUpdater.onHostResume(context)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    // 启动后后台静默检查更新（24 小时冷却，失败不打扰）
    LaunchedEffect(Unit) { AppUpdater.autoCheck(context) }

    // [T10] 外部 Intent 播放请求：进入播放器后立即通知 Activity 清空，避免重建时重复起播
    LaunchedEffect(externalRequest) {
        if (externalRequest != null) {
            player = externalRequest
            onExternalRequestConsumed()
        }
    }

    // [PATCH-04] 主界面（媒体库/历史/设置）启用全四向重力感应，支持横屏且切集不再闪回竖屏
    LaunchedEffect(player) {
        if (player == null) {
            val activity = context as? Activity ?: return@LaunchedEffect
            if (activity.requestedOrientation != ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR) {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
            }
        }
    }

    val current = player
    if (current != null) {
        PlayerScreen(current, onBack = { player = null })
        return
    }

    // [2026-12-28] 纯色背景 + 轻量胶囊底部导航，统一主界面视觉（已按反馈移除全屏渐变）
    val scheme = MaterialTheme.colorScheme
    // [2026-12-28 修复] 透明 Scaffold 不会自动提供 onBackground 内容色；必须显式提供，
    // 否则深色模式下未写 color 的默认文字（设置页等）会回落到黑色而看不清。
    CompositionLocalProvider(LocalContentColor provides scheme.onBackground) {
        Box(
            Modifier
                .fillMaxSize()
                .background(scheme.background),
        ) {
            Scaffold(
                containerColor = Color.Transparent,
                contentColor = scheme.onBackground,
                bottomBar = {
                    NavigationBar(
                        containerColor = scheme.surfaceContainer.copy(alpha = 0.94f),
                        tonalElevation = 0.dp,
                    ) {
                        val itemColors = NavigationBarItemDefaults.colors(
                            selectedIconColor = scheme.onPrimaryContainer,
                            selectedTextColor = scheme.primary,
                            indicatorColor = scheme.primaryContainer,
                            unselectedIconColor = scheme.onSurfaceVariant,
                            unselectedTextColor = scheme.onSurfaceVariant,
                        )
                        NavigationBarItem(
                            selected = tab == 0,
                            onClick = { tab = 0 },
                            icon = { Icon(Icons.Filled.VideoLibrary, contentDescription = null) },
                            label = {
                                Text(
                                    "媒体库",
                                    fontWeight = if (tab == 0) FontWeight.Bold else FontWeight.Medium,
                                )
                            },
                            colors = itemColors,
                        )
                        NavigationBarItem(
                            selected = tab == 1,
                            onClick = { tab = 1 },
                            icon = { Icon(Icons.Filled.QueueMusic, contentDescription = null) },
                            label = {
                                Text(
                                    "播放列表",
                                    fontWeight = if (tab == 1) FontWeight.Bold else FontWeight.Medium,
                                )
                            },
                            colors = itemColors,
                        )
                        NavigationBarItem(
                            selected = tab == 2,
                            onClick = { tab = 2 },
                            icon = { Icon(Icons.Filled.History, contentDescription = null) },
                            label = {
                                Text(
                                    "历史",
                                    fontWeight = if (tab == 2) FontWeight.Bold else FontWeight.Medium,
                                )
                            },
                            colors = itemColors,
                        )
                        NavigationBarItem(
                            selected = tab == 3,
                            onClick = { tab = 3 },
                            icon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                            label = {
                                Text(
                                    "设置",
                                    fontWeight = if (tab == 3) FontWeight.Bold else FontWeight.Medium,
                                )
                            },
                            colors = itemColors,
                        )
                    }
                },
            ) { padding ->
                Box(Modifier.padding(padding)) {
                    when (tab) {
                        0 -> LibraryScreen(onPlay = { player = it }, onOpenSettings = { tab = 3 })
                        1 -> PlaylistScreen(onPlay = { player = it })
                        2 -> HistoryScreen(onPlay = { player = it }, onOpenSettings = { tab = 3 })
                        else -> SettingsScreen(onBack = { tab = 0 })
                    }
                }
            }
        }
    }

    // [2026-12-28] 应用内更新弹窗（内部自行订阅状态，仅在主界面挂载；下载进度刷新不影响主界面）
    UpdateDialogHostConnected()
}
