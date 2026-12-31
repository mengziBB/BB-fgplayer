package com.bbfg.player.ui

import android.app.Activity
import android.content.pm.ActivityInfo
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.bbfg.player.player.PlayerRequest
import com.bbfg.player.ui.theme.YouthAccentStart
import com.bbfg.player.ui.theme.YouthFreshStart
import com.bbfg.player.ui.theme.YouthPrimaryStart
import com.bbfg.player.ui.theme.liquidGlassPressScale
import com.bbfg.player.ui.theme.liquidGlassSurface
import com.bbfg.player.ui.theme.rememberLiquidGlassPalette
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

    // [2026-12-29] 深空液态玻璃：浅色/深色自适应页底 + 居中悬浮玻璃胶囊 Dock
    val palette = rememberLiquidGlassPalette()
    val scheme = MaterialTheme.colorScheme
    val tabs = listOf(
        Triple("媒体库", Icons.Rounded.VideoLibrary, 0),
        Triple("播放列表", Icons.Rounded.QueueMusic, 1),
        Triple("历史", Icons.Rounded.History, 2),
        Triple("设置", Icons.Rounded.Settings, 3),
    )
    CompositionLocalProvider(LocalContentColor provides palette.textPrimary) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(palette.pageGradient)),
        ) {
            // [2026-12-30] 青春云雾底：浅色 #F2F6FF→#F7F2FF→#EFFAF8 / 深色 #0D1220→#111827 + 柔彩光晕
            Box(
                Modifier
                    .size(280.dp)
                    .align(Alignment.TopEnd)
                    .offset(x = 90.dp, y = (-90).dp)
                    .background(
                        Brush.radialGradient(
                            listOf(
                                YouthPrimaryStart.copy(alpha = if (palette.isDark) 0.16f else 0.12f),
                                Color.Transparent,
                            ),
                        ),
                    ),
            )
            Box(
                Modifier
                    .size(260.dp)
                    .align(Alignment.BottomStart)
                    .offset(x = (-80).dp, y = 90.dp)
                    .background(
                        Brush.radialGradient(
                            listOf(
                                YouthAccentStart.copy(alpha = if (palette.isDark) 0.16f else 0.11f),
                                Color.Transparent,
                            ),
                        ),
                    ),
            )
            Box(
                Modifier
                    .size(200.dp)
                    .align(Alignment.TopStart)
                    .offset(x = (-60).dp, y = 120.dp)
                    .background(
                        Brush.radialGradient(
                            listOf(
                                YouthFreshStart.copy(alpha = if (palette.isDark) 0.12f else 0.10f),
                                Color.Transparent,
                            ),
                        ),
                    ),
            )
            Scaffold(
                containerColor = Color.Transparent,
                contentColor = palette.textPrimary,
                bottomBar = {
                    Box(
                        Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        // [2026-12-30] Scroll Edge Effect：Dock 下方背景层竖向渐隐带（44dp，不拦截点击），
                        // 让滚动到 Dock 后面的列表内容自然淡出，避免生硬裁切。
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(44.dp)
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            Color.Transparent,
                                            palette.pageBackground.copy(alpha = 0.92f),
                                        ),
                                    ),
                                ),
                        )
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(start = 18.dp, end = 18.dp, bottom = 10.dp, top = 4.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            val dockShape = RoundedCornerShape(32.dp)
                            Row(
                                modifier = Modifier
                                    .widthIn(max = 480.dp)
                                    .fillMaxWidth()
                                    .liquidGlassSurface(
                                        shape = dockShape,
                                        palette = palette,
                                        shadowElevation = 8.dp,
                                        borderWidth = 1.dp,
                                    )
                                    .padding(6.dp),
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                            tabs.forEach { (label, icon, index) ->
                                val selected = tab == index
                                val interaction = remember { MutableInteractionSource() }
                                val highlight by animateColorAsState(
                                    targetValue = if (selected) {
                                        palette.activeBase.copy(alpha = if (palette.isDark) 0.26f else 0.18f)
                                    } else {
                                        Color.Transparent
                                    },
                                    label = "glassDockHighlight",
                                )
                                val itemShape = RoundedCornerShape(24.dp)
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .liquidGlassPressScale(interaction)
                                        .clip(itemShape)
                                        .background(highlight, itemShape)
                                        .then(
                                            if (selected) {
                                                Modifier.border(
                                                    width = 1.dp,
                                                    color = palette.activeBase.copy(alpha = 0.55f),
                                                    shape = itemShape,
                                                )
                                            } else {
                                                Modifier
                                            },
                                        )
                                        .clickable(
                                            interactionSource = interaction,
                                            indication = null,
                                            onClick = { tab = index },
                                        )
                                        .padding(vertical = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = label,
                                        tint = if (selected) palette.activeBase else palette.textSecondary,
                                        modifier = Modifier.size(23.dp),
                                    )
                                    Spacer(Modifier.size(3.dp))
                                    Text(
                                        text = label,
                                        color = if (selected) palette.textPrimary else palette.textSecondary,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                        }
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
