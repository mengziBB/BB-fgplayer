package com.bbfg.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bbfg.player.BuildConfig
import com.bbfg.player.ui.theme.liquidGlassSurface
import com.bbfg.player.ui.theme.rememberLiquidGlassPalette
import com.bbfg.player.update.AppUpdater
import com.bbfg.player.update.UpdateInfo
import com.bbfg.player.update.UpdateUiState
import java.util.Locale

private fun formatMb(bytes: Long): String =
    String.format(Locale.US, "%.2f MB", bytes.coerceAtLeast(0L) / 1048576.0)

/**
 * [2026-12-28] 订阅 [AppUpdater.state] 并挂载更新弹窗；把状态收集限制在此处，
 * 下载进度刷新不会让媒体库/设置等主界面跟着重组。
 */
@Composable
fun UpdateDialogHostConnected() {
    val state by AppUpdater.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    UpdateDialogHost(
        state = state,
        onDismiss = { AppUpdater.dismiss() },
        onSkipVersion = { AppUpdater.skipCurrentVersion(context) },
        onStartDownload = { AppUpdater.startDownload(context) },
        onCancelDownload = { AppUpdater.cancelDownload() },
        onInstall = { AppUpdater.installReady(context) },
        onRetry = { AppUpdater.retry(context) },
        onOpenBrowser = { url -> AppUpdater.openReleasePage(context, url) },
    )
}

/**
 * [2026-12-28] 应用内更新弹窗：可用 → 下载进度 → 下载完成/安装 → 错误重试。
 * 由 [AppUpdater] 驱动状态，AppRoot 在脱离播放器的主界面统一挂载。
 */
@Composable
private fun UpdateDialogHost(
    state: UpdateUiState,
    onDismiss: () -> Unit,
    onSkipVersion: () -> Unit,
    onStartDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onInstall: () -> Unit,
    onRetry: () -> Unit,
    onOpenBrowser: (String) -> Unit,
) {
    when (state) {
        UpdateUiState.Idle, UpdateUiState.Checking -> Unit
        is UpdateUiState.Available -> AvailableUpdateDialog(
            info = state.info,
            onDismiss = onDismiss,
            onSkip = onSkipVersion,
            onUpdate = onStartDownload,
            onOpenBrowser = { onOpenBrowser(state.info.htmlUrl) },
        )
        is UpdateUiState.Downloading -> DownloadingUpdateDialog(
            state = state,
            onCancel = onCancelDownload,
        )
        is UpdateUiState.ReadyToInstall -> ReadyToInstallDialog(
            info = state.info,
            onDismiss = onDismiss,
            onInstall = onInstall,
        )
        is UpdateUiState.Error -> UpdateErrorDialog(
            message = state.message,
            hasDownloadInfo = state.info != null,
            onDismiss = onDismiss,
            onRetry = onRetry,
        )
    }
}

@Composable
private fun AvailableUpdateDialog(
    info: UpdateInfo,
    onDismiss: () -> Unit,
    onSkip: () -> Unit,
    onUpdate: () -> Unit,
    onOpenBrowser: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val palette = rememberLiquidGlassPalette()
    val dialogShape = RoundedCornerShape(24.dp)
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.liquidGlassSurface(
            shape = dialogShape,
            palette = palette,
            shadowElevation = 10.dp,
        ),
        shape = dialogShape,
        containerColor = Color.Transparent,
        title = {
            Column {
                Text("发现新版本 v${info.versionName}", fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(
                    "当前版本 v${BuildConfig.VERSION_NAME} · 版本 ${info.versionName}",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    fontWeight = FontWeight.Normal,
                )
            }
        },
        text = {
            Column {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(scheme.surfaceContainerHigh)
                        .padding(12.dp),
                ) {
                    Text(
                        info.releaseNotes,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurface,
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "安装包：${info.apkName}" +
                        if (info.apkSize > 0L) "（${formatMb(info.apkSize)}）" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CapsuleButton(text = "跳过此版本", onClick = onSkip, fontSize = 12.sp)
                    CapsuleButton(text = "浏览器打开", onClick = onOpenBrowser, fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            CapsuleButton(text = "立即更新", onClick = onUpdate, accent = true)
        },
        dismissButton = {
            CapsuleButton(text = "稍后再说", onClick = onDismiss)
        },
    )
}

@Composable
private fun DownloadingUpdateDialog(
    state: UpdateUiState.Downloading,
    onCancel: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val total = state.totalBytes
    val downloaded = state.downloadedBytes
    val fraction = if (total > 0L) (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f) else null
    val palette = rememberLiquidGlassPalette()
    val dialogShape = RoundedCornerShape(24.dp)
    AlertDialog(
        onDismissRequest = onCancel,
        modifier = Modifier.liquidGlassSurface(
            shape = dialogShape,
            palette = palette,
            shadowElevation = 10.dp,
        ),
        shape = dialogShape,
        containerColor = Color.Transparent,
        title = { Text("正在下载更新", fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text(
                    "BB-fgplayer v${state.info.versionName} · ${state.info.apkName}",
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(14.dp))
                if (fraction != null) {
                    LinearProgressIndicator(
                        progress = { fraction },
                        modifier = Modifier.fillMaxWidth(),
                        color = scheme.primary,
                        trackColor = scheme.surfaceVariant,
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = scheme.primary,
                        trackColor = scheme.surfaceVariant,
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    if (fraction != null) {
                        "${(fraction * 100).toInt()}% · ${formatMb(downloaded)} / ${formatMb(total)}"
                    } else {
                        "已下载 ${formatMb(downloaded)}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
                if (fraction != null) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "下载完成后会校验 SHA-256 与应用签名，再调起系统安装器",
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            CapsuleButton(
                text = if (fraction != null) "下载中 ${(fraction * 100).toInt()}%" else "下载中…",
                onClick = {},
                enabled = false,
                accent = true,
            )
        },
        dismissButton = {
            CapsuleButton(text = "取消下载", onClick = onCancel)
        },
    )
}

@Composable
private fun ReadyToInstallDialog(
    info: UpdateInfo,
    onDismiss: () -> Unit,
    onInstall: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val palette = rememberLiquidGlassPalette()
    val dialogShape = RoundedCornerShape(24.dp)
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.liquidGlassSurface(
            shape = dialogShape,
            palette = palette,
            shadowElevation = 10.dp,
        ),
        shape = dialogShape,
        containerColor = Color.Transparent,
        title = { Text("下载完成", fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text(
                    "BB-fgplayer v${info.versionName} 安装包已下载" +
                        if (!info.sha256.isNullOrBlank()) "并通过 SHA-256 校验。" else "。",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "点击「立即安装」调起系统安装器；首次使用需允许本应用「安装未知应用」，授权返回后会自动继续安装。",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            CapsuleButton(text = "立即安装", onClick = onInstall, accent = true)
        },
        dismissButton = {
            CapsuleButton(text = "稍后再说", onClick = onDismiss)
        },
    )
}

@Composable
private fun UpdateErrorDialog(
    message: String,
    hasDownloadInfo: Boolean,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
) {
    val palette = rememberLiquidGlassPalette()
    val dialogShape = RoundedCornerShape(24.dp)
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.liquidGlassSurface(
            shape = dialogShape,
            palette = palette,
            shadowElevation = 10.dp,
        ),
        shape = dialogShape,
        containerColor = Color.Transparent,
        title = { Text("更新失败", fontWeight = FontWeight.Bold) },
        text = { Text(message, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            CapsuleButton(
                text = if (hasDownloadInfo) "重新下载" else "重试",
                onClick = onRetry,
                accent = true,
            )
        },
        dismissButton = {
            CapsuleButton(text = "关闭", onClick = onDismiss)
        },
    )
}
