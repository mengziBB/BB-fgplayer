package com.bbfg.player.ui

import android.Manifest
import android.app.Activity
import android.app.PictureInPictureParams
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.SystemClock
import android.provider.DocumentsContract
import android.provider.Settings as AndroidSettings
import android.util.Rational
import android.view.Surface
import android.widget.Toast
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.rounded.ArrowBackIosNew
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bbfg.player.LsfgApp
import com.bbfg.player.data.CustomMacro
import com.bbfg.player.data.FrameGenConfig
import com.bbfg.player.data.HistoryEntry
import com.bbfg.player.data.MediaEntry
import com.bbfg.player.data.PlaybackMode
import com.bbfg.player.data.SettingsStore
import com.bbfg.player.data.SkipScopeConfig
import com.bbfg.player.player.MpvController
import com.bbfg.player.player.PlayerPerformance
import com.bbfg.player.player.PlayerRequest
import com.bbfg.player.player.PlayerState
import com.bbfg.player.share.VideoShare
import com.bbfg.player.util.findSubtitlesFor
import com.bbfg.player.util.formatTime
import com.bbfg.player.util.isPlayableMedia
import com.bbfg.player.util.sortedEntries
import com.bbfg.player.ui.theme.LocalLiquidGlassDark
import com.bbfg.player.ui.theme.PlayerGlassVariant
import com.bbfg.player.ui.theme.liquidGlassActivePill
import com.bbfg.player.ui.theme.liquidGlassCircle
import com.bbfg.player.ui.theme.liquidGlassPressScale
import com.bbfg.player.ui.theme.liquidGlassSurface
import com.bbfg.player.ui.theme.rememberLiquidGlassPalette
import com.bbfg.player.webdav.LocalRepository
import com.bbfg.player.webdav.WebDavRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.hypot
import kotlin.math.roundToInt

private enum class PlayerSheet { None, Speed, PlaybackModes, Subtitle, Audio, More, Playlist, Chapters, SkipMarkers }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(request: PlayerRequest, onBack: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as LsfgApp
    val settings = app.settings
    val state by MpvController.state.collectAsStateWithLifecycle()
    val view = LocalView.current
    val screenLayout = rememberWindowLayout()

    BackHandler { onBack() }

    val initOk = remember { MpvController.ensureInit(context) }
    // [2027-01-01 冷启动形变修复] 运行时配置（FrameGen/原生插值等）完成前不挂载 SurfaceView，
    // 避免 surfaceCreated 的首次 load() 早于 setFrameGenRuntime 造成 awaitingLsfgReady 竞态。
    var runtimeConfigured by remember { mutableStateOf(false) }
    var currentRequest by rememberSaveable(stateSaver = PlayerRequestSaver) {
        mutableStateOf(request)
    }
    val activeRequest = currentRequest ?: request
    // onDispose 闭包只创建一次，必须读取最新一集的请求地址，避免退出时把进度写回首集
    val latestActiveRequest by rememberUpdatedState(activeRequest)
    var siblings by remember { mutableStateOf<List<MediaEntry>>(emptyList()) }
    var siblingIndex by remember { mutableStateOf(-1) }
    var loaded by remember { mutableStateOf(false) }
    // [2026-12-29 S2] 进入播放默认隐藏 UI；开始/恢复播放时先隐藏 UI 再播放
    var controlsVisible by remember { mutableStateOf(false) }
    LaunchedEffect(controlsVisible) {
        MpvController.setControlsVisibleForPerf(controlsVisible)
    }
    // [2027-01-01 切集过渡体验] 切集期间用轻量渐变毛玻璃提示层替代死黑幕布
    var episodeSwitching by remember { mutableStateOf(false) }
    var manualTransitionActive by remember { mutableStateOf(false) }
    val transitionVisible = manualTransitionActive || !state.firstFrameReady
    LaunchedEffect(state.firstFrameReady) {
        if (state.firstFrameReady) {
            manualTransitionActive = false
            if (episodeSwitching) {
                delay(180)
                episodeSwitching = false
            }
        }
    }
    var pendingResumeJob by remember { mutableStateOf<Job?>(null) }
    // [PATCH-02] UI 交互触发计数，每次操作递增以重置自动隐藏倒计时（播放 5 秒 / 暂停 10 秒）
    var controlsInteraction by remember { mutableStateOf(0) }
    var sheet by remember { mutableStateOf(PlayerSheet.None) }
    var errorDismissed by remember { mutableStateOf(false) }
    var tracksRestoredFor by remember { mutableStateOf("") }
    val orientationMode = remember { settings.orientationMode() }
    // [T06] 播放模式（单个循环 / 随机播放 / 顺序播放 / 列表循环）
    var playbackMode by remember { mutableStateOf(settings.playbackMode()) }
    // [T07] 防误触锁屏 / 解锁按钮 / 画中画
    var screenLocked by remember { mutableStateOf(false) }
    // [2026-12-29 S1] 防误触锁屏时固定当前屏幕方向，解除锁屏后恢复手动/重力感应
    var lockedOrientation by remember { mutableStateOf<Int?>(null) }
    var unlockButtonVisible by remember { mutableStateOf(false) }
    var pipActive by remember { mutableStateOf(false) }
    // [T09] 睡眠定时 / 片头跳过
    var sleepTimerMode by remember { mutableStateOf("off") }
    var sleepRemainingSec by remember { mutableStateOf(0) }
    var sleepTimerJob by remember { mutableStateOf<Job?>(null) }
    // [2026-12-29] 跳过片头/片尾改为按「当前目录 / 当前播放列表」作用域独立保存；新作用域默认关闭
    var skipIntroEnabled by remember { mutableStateOf(false) }
    var skipIntroSec by remember { mutableStateOf(85) }
    var skipOutroEnabled by remember { mutableStateOf(false) }
    var skipOutroSec by remember { mutableStateOf(90) }
    var skipScopeKey by remember { mutableStateOf("") }
    // 每个视频每轮播放仅自动触发一次（切换视频或重新加载时随 ready 重置）
    var introSkipHandled by remember(activeRequest.url, state.ready) { mutableStateOf(false) }
    var outroSkipHandled by remember(activeRequest.url, state.ready) { mutableStateOf(false) }

    fun saveCurrentSkipScope() {
        val scope = skipScopeKey
        if (scope.isBlank()) return
        settings.saveSkipScopeConfig(
            scope,
            SkipScopeConfig(
                introEnabled = skipIntroEnabled,
                introSec = skipIntroSec,
                outroEnabled = skipOutroEnabled,
                outroSec = skipOutroSec,
            ),
        )
    }

    fun resolvedHeaders(): Map<String, String> {
        val req = activeRequest
        return if (req.headers.isEmpty() && req.sourceKey.isNotBlank()) {
            settings.headersForSourceKey(req.sourceKey)
        } else {
            req.headers
        }
    }

    fun requestLoad(startAt: Double) {
        val req = activeRequest
        MpvController.load(
            req.title,
            req.url,
            resolvedHeaders(),
            req.subtitles,
            startAt,
            knownVideoWidth = req.knownVideoWidth,
            knownVideoHeight = req.knownVideoHeight,
            knownVideoRotation = req.knownVideoRotation,
        )
    }

    // [2027-01-01 分享功能] 分享当前视频：网络链接只分享标题+脱敏链接，本地视频流式分享文件本身
    fun shareCurrentVideo() {
        val req = activeRequest
        val requiresAuth = req.sourceKey.startsWith("w:") || req.headers.isNotEmpty()
        val result = VideoShare.share(context, req.title, req.url, requiresAuth)
        result.message?.let { msg ->
            Toast.makeText(
                context,
                msg,
                if (requiresAuth && result.outcome == VideoShare.Outcome.STARTED) {
                    Toast.LENGTH_LONG
                } else {
                    Toast.LENGTH_SHORT
                },
            ).show()
        }
    }
    val macros = remember { settings.macros() }
    var fg by remember { mutableStateOf(settings.frameGen()) }
    // [2026-12-29 S4] 无伪影（mpv 原生插值）开关，与 FXFG 互斥
    var mpvNativeInterpolation by remember { mutableStateOf(settings.mpvNativeInterpolation()) }
    var fpsOverlayEnabled by remember { mutableStateOf(settings.fpsOverlayEnabled()) }
    val fpsOverlayPosition = remember { settings.fpsOverlayPosition() }
    val audioManager = remember {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }

    fun systemVolumePercent(): Int {
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        if (max <= 0) return 0
        val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        return (current * 100f / max).roundToInt().coerceIn(0, 100)
    }

    fun setSystemVolumePercent(percent: Int) {
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        if (max <= 0) return
        val index = (percent.coerceIn(0, 100) / 100f * max).roundToInt().coerceIn(0, max)
        runCatching {
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, index, 0)
        }
    }

    val scope = rememberCoroutineScope()
    // [2026-12-29 S2] 先淡出隐藏 UI，稍后恢复播放（双击/暂停按钮恢复共用）
    fun hideUiThenPlay() {
        pendingResumeJob?.cancel()
        sheet = PlayerSheet.None
        controlsVisible = false
        unlockButtonVisible = false
        pendingResumeJob = scope.launch {
            delay(160)
            if (MpvController.state.value.paused) MpvController.setPause(false)
        }
    }
    val haptics = LocalHapticFeedback.current
    val refreshRate = remember {
        runCatching {
            val dm = context.getSystemService(Context.DISPLAY_SERVICE)
                as android.hardware.display.DisplayManager
            dm.getDisplay(android.view.Display.DEFAULT_DISPLAY)?.refreshRate ?: 0f
        }.getOrDefault(0f)
    }

    // [2026-12-29 S3] 右上角电量胶囊：监听系统电池广播（sticky 初始化 + 实时更新）
    var batteryPercent by remember { mutableStateOf(0) }
    var batteryCharging by remember { mutableStateOf(false) }
    DisposableEffect(context) {
        fun applyBattery(intent: Intent?) {
            if (intent == null) return
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            if (level >= 0 && scale > 0) {
                batteryPercent = (level * 100f / scale).roundToInt().coerceIn(0, 100)
            }
            val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            batteryCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
        }
        val sticky = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        applyBattery(sticky)
        val batteryReceiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                applyBattery(intent)
            }
        }
        runCatching {
            ContextCompat.registerReceiver(
                context,
                batteryReceiver,
                IntentFilter(Intent.ACTION_BATTERY_CHANGED),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        }
        onDispose {
            runCatching { context.unregisterReceiver(batteryReceiver) }
        }
    }
    // [2026-12-29 补充] 电量旁显示 24 小时制时间（HH:mm），对齐到下一分钟刷新
    var clockText by remember {
        mutableStateOf(SimpleDateFormat("HH:mm", Locale.US).format(Date()))
    }
    LaunchedEffect(Unit) {
        val fmt = SimpleDateFormat("HH:mm", Locale.US)
        while (true) {
            clockText = fmt.format(Date())
            val now = System.currentTimeMillis()
            delay(60_000L - (now % 60_000L) + 50L)
        }
    }

    var gestureHint by remember { mutableStateOf<String?>(null) }
    var hintJob by remember { mutableStateOf<Job?>(null) }
    var longPressActive by remember { mutableStateOf(false) }
    var longPressPrevSpeed by remember { mutableStateOf(1.0) }
    var manualOrientation by remember { mutableStateOf<Int?>(null) }

    fun showHint(text: String) {
        gestureHint = text
        hintJob?.cancel()
        hintJob = scope.launch {
            delay(900)
            gestureHint = null
        }
    }

    // [T08] 手动选择本地字幕 / 音轨：content:// 先复制到 cacheDir 临时文件再交给 mpv
    val subtitlePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val path = resolveExternalMediaPath(context, uri, maxBytes = 32L * 1024 * 1024)
                if (path == null) {
                    showHint("无法读取所选字幕文件")
                } else {
                    val ok = MpvController.addExternalSubtitle(path)
                    showHint(if (ok) "已加载本地字幕" else "加载字幕失败")
                }
            }
        }
    }
    val audioPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val path = resolveExternalMediaPath(context, uri, maxBytes = 2L * 1024 * 1024 * 1024)
                if (path == null) {
                    showHint("无法读取所选音轨文件")
                } else {
                    val ok = MpvController.addExternalAudio(path)
                    showHint(if (ok) "已加载外部音轨" else "加载音轨失败")
                }
            }
        }
    }
    // [2027-01-01 优化 08] Android 9 (API 28) 写入相册需要运行时 WRITE_EXTERNAL_STORAGE 权限
    val screenshotPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            MpvController.screenshot(context) { showHint(it) }
        } else {
            showHint("未授予存储权限，无法保存截图")
        }
    }
    fun takeScreenshot() {
        if (
            Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            screenshotPermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            MpvController.screenshot(context) { showHint(it) }
        }
    }

    val landscapeVideo = remember(state.videoWidth, state.videoHeight, state.videoRotation) {
        if (state.videoWidth <= 0 || state.videoHeight <= 0) {
            false
        } else {
            val swapped = state.videoRotation % 180 != 0
            val w = if (swapped) state.videoHeight else state.videoWidth
            val h = if (swapped) state.videoWidth else state.videoHeight
            w > h
        }
    }

    val lockedOrientationValue = lockedOrientation
    val manualOrientationValue = manualOrientation
    val targetOrientation = when {
        screenLocked && lockedOrientationValue != null -> lockedOrientationValue
        manualOrientationValue != null -> manualOrientationValue
        orientationMode == SettingsStore.ORIENTATION_SYSTEM ->
            ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
        orientationMode == SettingsStore.ORIENTATION_LANDSCAPE ->
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        orientationMode == SettingsStore.ORIENTATION_PORTRAIT ->
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
        landscapeVideo -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        else -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
    }

    LaunchedEffect(targetOrientation) {
        val activity = context as? Activity ?: return@LaunchedEffect
        if (activity.requestedOrientation != targetOrientation) {
            activity.requestedOrientation = targetOrientation
        }
    }

    fun endLongPress() {
        if (!longPressActive) return
        longPressActive = false
        MpvController.setSpeed(longPressPrevSpeed)
    }

    /** [2027-01-02 历史进度修复] 在切换/重载导致 MpvController 位置清零前，先快照并落盘当前集进度。 */
    fun persistCurrentProgress(flush: Boolean = true) {
        val req = activeRequest
        val s = MpvController.state.value
        val position = MpvController.currentPositionSec()
        runCatching {
            settings.updateHistoryPosition(
                req.url,
                historyPosition(position, s.duration, s.eof),
                s.duration,
                allowZero = isPlaybackFinished(position, s.duration, s.eof),
                flush = flush,
            )
        }
    }

    fun playEpisode(entry: MediaEntry, allEntries: List<MediaEntry> = siblings) {
        // [2027-01-01 切集体验修复] 先隐藏 UI 与面板，等待淡出动画结束后再开始播放
        val uiWasVisible = controlsVisible || sheet != PlayerSheet.None || unlockButtonVisible
        pendingResumeJob?.cancel()
        sheet = PlayerSheet.None
        controlsVisible = false
        unlockButtonVisible = false
        // [2026-12-29 起播闪烁修复] 单曲循环 / 仅一个视频 / 仍是当前 URL：不重新 loadfile，
        // 不重置宽高与重启 FXFG，直接 seek 到 0 续播。
        if (entry.url == activeRequest.url) {
            if (uiWasVisible) {
                scope.launch {
                    delay(160)
                    MpvController.seekTo(0.0)
                    MpvController.setPause(false)
                }
            } else {
                MpvController.seekTo(0.0)
                MpvController.setPause(false)
            }
            return
        }
        // [2027-01-02 历史进度修复] 切集前先保存当前集进度，避免随后 load() 清零位置与 finally 竞态
        persistCurrentProgress(flush = true)
        // [T06] 播放列表 / 所有视频队列切集时保留 playlistId / fromAllVideos 语义
        val inPlaylist = activeRequest.playlistId != null
        val key = if (inPlaylist) {
            settings.playlists()
                .firstOrNull { it.id == activeRequest.playlistId }
                ?.items
                ?.firstOrNull { it.url == entry.url }
                ?.sourceKey
                ?.ifBlank { activeRequest.sourceKey }
                ?: activeRequest.sourceKey
        } else {
            activeRequest.sourceKey
        }
        val nextReq = PlayerRequest(
            title = entry.name,
            url = entry.url,
            headers = settings.headersForSourceKey(key),
            subtitles = if (inPlaylist) emptyList() else findSubtitlesFor(entry, allEntries),
            sourceKey = key,
            playlistId = activeRequest.playlistId,
            fromAllVideos = activeRequest.fromAllVideos,
            knownVideoWidth = entry.width,
            knownVideoHeight = entry.height,
            knownVideoRotation = entry.rotation,
        )
        errorDismissed = false
        // [2026-12-29 S2][2027-01-01 切集提速] 切集时先隐藏 UI 并立即拉起不透明过渡层；
        // 过渡层已完整遮住旧画面，无需再串行等待 UI 淡出 160ms，load 立即开始以压缩真实等待。
        episodeSwitching = true
        if (uiWasVisible) manualTransitionActive = true
        currentRequest = nextReq
        loaded = true
        MpvController.load(
            nextReq.title,
            nextReq.url,
            nextReq.headers,
            nextReq.subtitles,
            knownVideoWidth = nextReq.knownVideoWidth,
            knownVideoHeight = nextReq.knownVideoHeight,
            knownVideoRotation = nextReq.knownVideoRotation,
        )
    }

    fun currentQueueEntry(): MediaEntry? =
        siblings.getOrNull(siblingIndex) ?: siblings.firstOrNull { it.url == activeRequest.url }

    fun randomOtherEntry(): MediaEntry? {
        val list = siblings
        if (list.isEmpty()) return null
        val others = list.filter { it.url != activeRequest.url }
        return (others.ifEmpty { list }).random()
    }

    // 按当前播放模式计算下一集；片尾跳过与自然播完共用同一套判定
    fun nextEntryForMode(list: List<MediaEntry>, req: PlayerRequest): MediaEntry? {
        if (list.isEmpty()) return null
        val idx = list.indexOfFirst { it.url == req.url }
        return when (playbackMode) {
            PlaybackMode.SINGLE_LOOP -> list.getOrNull(idx) ?: list.first()
            PlaybackMode.SHUFFLE -> {
                val others = list.filter { it.url != req.url }
                (others.ifEmpty { list }).randomOrNull()
            }
            PlaybackMode.SEQUENTIAL -> {
                if (!settings.autoNextEnabled()) return null
                if (idx in 0 until list.lastIndex) list[idx + 1] else null
            }
            PlaybackMode.LIST_LOOP -> list.getOrNull(
                if (idx in 0 until list.lastIndex) idx + 1 else 0,
            )
        }
    }

    fun queuePrev() {
        when (playbackMode) {
            PlaybackMode.SINGLE_LOOP -> currentQueueEntry()?.let { playEpisode(it) }
            PlaybackMode.SHUFFLE -> randomOtherEntry()?.let { playEpisode(it) }
            PlaybackMode.SEQUENTIAL -> if (siblingIndex > 0) playEpisode(siblings[siblingIndex - 1])
            PlaybackMode.LIST_LOOP -> if (siblings.isNotEmpty()) {
                val i = if (siblingIndex <= 0) siblings.lastIndex else siblingIndex - 1
                playEpisode(siblings[i])
            }
        }
    }

    fun queueNext() {
        when (playbackMode) {
            PlaybackMode.SINGLE_LOOP -> currentQueueEntry()?.let { playEpisode(it) }
            PlaybackMode.SHUFFLE -> randomOtherEntry()?.let { playEpisode(it) }
            PlaybackMode.SEQUENTIAL -> if (siblingIndex in 0 until siblings.lastIndex) {
                playEpisode(siblings[siblingIndex + 1])
            }
            PlaybackMode.LIST_LOOP -> if (siblings.isNotEmpty()) {
                val i = if (siblingIndex < 0 || siblingIndex >= siblings.lastIndex) 0 else siblingIndex + 1
                playEpisode(siblings[i])
            }
        }
    }

    fun poke() {
        controlsVisible = true
        controlsInteraction++
    }

    // [2026-12-29 S4] FXFG 与「无伪影（mpv原生）」互斥：开启 FXFG 时自动关闭原生插值
    fun applyFgChange(newCfg: FrameGenConfig, showSwitchHint: Boolean = true) {
        if (newCfg.enabled && mpvNativeInterpolation) {
            mpvNativeInterpolation = false
            settings.setMpvNativeInterpolation(false)
            MpvController.setMpvNativeInterpolation(false)
            if (showSwitchHint) showHint("已关闭无伪影（mpv原生），启用 FXFG 插帧")
        }
        fg = newCfg
        settings.saveFrameGen(newCfg)
        MpvController.setFrameGenRuntime(newCfg)
    }

    fun setNativeInterpolation(enabled: Boolean) {
        if (mpvNativeInterpolation == enabled) return
        mpvNativeInterpolation = enabled
        settings.setMpvNativeInterpolation(enabled)
        if (enabled && fg.enabled) {
            // 开启无伪影时自动关闭 FXFG，避免两条插帧链路叠加
            val updated = fg.copy(enabled = false)
            fg = updated
            settings.saveFrameGen(updated)
            MpvController.setFrameGenRuntime(updated)
        }
        MpvController.setMpvNativeInterpolation(enabled)
        showHint(if (enabled) "已开启无伪影（mpv 原生插值）" else "已关闭无伪影（mpv 原生插值）")
        poke()
    }

    // [T09] 定时关闭：切换模式时取消旧倒计时 Job；到点暂停并提示；"eof" 由播完拦截
    fun setSleepTimer(mode: String) {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        sleepTimerMode = mode
        sleepRemainingSec = 0
        when (mode) {
            "15", "30", "60" -> {
                val total = mode.toInt() * 60
                sleepRemainingSec = total
                showHint("定时关闭：${mode} 分钟后暂停")
                sleepTimerJob = scope.launch {
                    var remain = total
                    while (remain > 0) {
                        delay(1_000)
                        remain -= 1
                        sleepRemainingSec = remain
                    }
                    if (sleepTimerMode == mode) {
                        sleepTimerMode = "off"
                        sleepRemainingSec = 0
                        MpvController.setPause(true)
                        showHint("定时关闭时间到，已暂停播放")
                    }
                }
            }
            "eof" -> showHint("播完本集后暂停")
            else -> showHint("已关闭定时关闭")
        }
    }

    // [PATCH-02] 无弹层打开时自动隐藏 UI：播放中 5 秒，暂停时停留 10 秒
    LaunchedEffect(controlsVisible, controlsInteraction, sheet, state.paused) {
        if (controlsVisible && sheet == PlayerSheet.None) {
            delay(if (state.paused) 10_000 else 5_000)
            controlsVisible = false
        }
    }

    // [T07] 锁屏时点击屏幕显示解锁按钮，5 秒后自动隐藏
    LaunchedEffect(screenLocked, unlockButtonVisible) {
        if (screenLocked && unlockButtonVisible) {
            delay(5_000)
            unlockButtonVisible = false
        }
    }

    LaunchedEffect(Unit) {
        // [2026-12-29 S4] 进入播放器同步「无伪影（mpv原生）」开关，并保证与 FXFG 互斥
        if (fg.enabled && mpvNativeInterpolation) {
            mpvNativeInterpolation = false
            settings.setMpvNativeInterpolation(false)
        }
        MpvController.setMpvNativeInterpolation(mpvNativeInterpolation)
        MpvController.setFrameGenRuntime(fg)
        val savedDelay = settings.subDelay()
        val savedFont = settings.subFontSize()
        if (savedDelay != 0.0) MpvController.setSubDelay(savedDelay)
        if (savedFont > 0.0) MpvController.setSubFontSize(savedFont)
        if (settings.subPos() != 100) MpvController.setSubPos(settings.subPos())
        if (settings.subCodepage() != "auto") MpvController.setSubCodepage(settings.subCodepage())
        runtimeConfigured = true
    }

    // [T08] 文件加载后重新应用持久化的字幕位置/编码（load 会重置 PlayerState）
    LaunchedEffect(state.ready) {
        if (state.ready) {
            MpvController.setSubPos(settings.subPos())
            MpvController.setSubCodepage(settings.subCodepage())
            // [T09] 从设置恢复软件音量增益
            MpvController.setVolumeGain(settings.volumeGain())
        }
    }

    LaunchedEffect(activeRequest.url, state.subtitles, state.audios) {
        val url = activeRequest.url
        if (tracksRestoredFor == url) return@LaunchedEffect
        if (state.subtitles.isEmpty() && state.audios.isEmpty()) return@LaunchedEffect
        val memory = settings.savedTracks(url)
        if (memory != null) {
            memory.sid?.let { sid ->
                if (sid == "no" || state.subtitles.any { it.id == sid }) {
                    MpvController.setSubtitle(sid)
                }
            }
            memory.aid?.let { aid ->
                if (aid == "no" || state.audios.any { it.id == aid }) {
                    MpvController.setAudio(aid)
                }
            }
        }
        tracksRestoredFor = url
    }

    LaunchedEffect(state.error, state.lsfgError) {
        errorDismissed = false
    }

    // [2026-12-28] 打开/切换视频时强制复位侧边面板；跳过片头片尾设置只能由用户手动点击入口打开
    LaunchedEffect(activeRequest.url) {
        if (sheet == PlayerSheet.SkipMarkers) sheet = PlayerSheet.None
    }
    // [2027-01-01 优化 04] 预热 WebDAV Authorization（Keystore 解密）到 IO，后续主线程读取缓存命中
    LaunchedEffect(activeRequest.sourceKey) {
        val key = activeRequest.sourceKey
        if (key.startsWith("w:")) {
            withContext(Dispatchers.IO) { settings.headersForSourceKey(key) }
        }
    }

    LaunchedEffect(activeRequest.url, activeRequest.sourceKey) {
        val req = activeRequest
        val list = runCatching {
            loadPlayableSiblings(context.applicationContext, settings, req)
        }.getOrDefault(emptyList())
        siblings = list
        siblingIndex = list.indexOfFirst { it.url == req.url }
    }

    // [2026-12-29] 加载当前「目录 / 播放列表」作用域的跳过片头片尾配置；未配置过的全新作用域默认关闭
    LaunchedEffect(activeRequest.url, activeRequest.sourceKey, activeRequest.playlistId, activeRequest.fromAllVideos) {
        val scope = resolveSkipScopeKey(context.applicationContext, settings, activeRequest)
        skipScopeKey = scope
        val cfg = settings.skipScopeConfig(scope)
        skipIntroEnabled = cfg.introEnabled
        skipIntroSec = cfg.introSec
        skipOutroEnabled = cfg.outroEnabled
        skipOutroSec = cfg.outroSec
        com.bbfg.player.util.DiagLog.log(
            "skip",
            "scope=$scope intro=${cfg.introEnabled}/${cfg.introSec}s outro=${cfg.outroEnabled}/${cfg.outroSec}s",
        )
    }

    // Record playback history and keep the resume position up to date.
    // Writes are throttled to 15s (plus pause/eof/exit) instead of rewriting
    // the whole JSON list every 5 seconds while playing.
    LaunchedEffect(activeRequest.url) {
        val req = activeRequest
        val url = req.url
        settings.recordHistory(
            HistoryEntry(
                title = req.title,
                url = url,
                sourceKey = req.sourceKey,
            ),
        )
        var lastWriteAt = SystemClock.elapsedRealtime()
        var lastPosition = 0.0
        var lastDuration = 0.0
        var lastEof = false
        var wasPaused = true
        try {
            while (true) {
                delay(5_000)
                val s = MpvController.state.value
                lastPosition = MpvController.currentPositionSec()
                lastDuration = s.duration
                val now = SystemClock.elapsedRealtime()
                val pauseEdge = s.paused && !wasPaused
                val eofEdge = s.eof && !lastEof
                lastEof = s.eof
                // [2027-01-02 历史进度修复] 周期写入缩短到 15s；暂停/EOF 沿同步 flush，避免退出/强杀丢失
                if (now - lastWriteAt >= 15_000L || pauseEdge || eofEdge) {
                    if (lastPosition > 0.0 || lastDuration > 0.0) {
                        lastWriteAt = now
                        val snapshotPosition = lastPosition
                        val snapshotDuration = lastDuration
                        val snapshotEof = lastEof
                        val snapshotFinished = isPlaybackFinished(snapshotPosition, snapshotDuration, snapshotEof)
                        withContext(Dispatchers.IO) {
                            settings.updateHistoryPosition(
                                url,
                                historyPosition(snapshotPosition, snapshotDuration, snapshotEof),
                                snapshotDuration,
                                allowZero = snapshotFinished,
                                flush = pauseEdge || eofEdge,
                            )
                        }
                    }
                }
                wasPaused = s.paused
            }
        } finally {
            // 退出/切集时可能已被 MpvController.load()/stop() 清零：回退到循环缓存的最近进度，
            // 仍为 0 时由 SettingsStore 的 allowZero=false 保护，绝不覆盖已有正进度。
            val livePosition = MpvController.currentPositionSec()
            val snapshotState = MpvController.state.value
            val snapshotDuration = snapshotState.duration.takeIf { it > 0.0 } ?: lastDuration
            val snapshotEof = snapshotState.eof
            val snapshotPosition = if (livePosition <= 0.0 && !snapshotEof && lastPosition > 0.0) {
                lastPosition
            } else {
                livePosition
            }
            val snapshotFinished = isPlaybackFinished(snapshotPosition, snapshotDuration, snapshotEof)
            withContext(NonCancellable + Dispatchers.IO) {
                settings.updateHistoryPosition(
                    url,
                    historyPosition(snapshotPosition, snapshotDuration, snapshotEof),
                    snapshotDuration,
                    allowZero = snapshotFinished,
                    flush = true,
                )
            }
        }
    }

    // [T06] Auto-advance: when a file ends, follow the selected playback mode.
    LaunchedEffect(state.eof, activeRequest.url, playbackMode) {
        if (!state.eof) return@LaunchedEffect
        // [T09] 定时关闭「播完本集」优先拦截自动连播
        if (sleepTimerMode == "eof") {
            sleepTimerMode = "off"
            MpvController.setPause(true)
            showHint("已播完本集，定时关闭")
            return@LaunchedEffect
        }
        val req = activeRequest
        // [2026-12-29 起播闪烁修复] 单曲循环不重载文件（避免清零几何/重启 FXFG 造成形变闪烁）
        if (playbackMode == PlaybackMode.SINGLE_LOOP) {
            settings.updateHistoryPosition(
                req.url, 0.0, state.duration,
                allowZero = true, flush = true,
            )
            MpvController.seekTo(0.0)
            MpvController.setPause(false)
            return@LaunchedEffect
        }
        val list = siblings.ifEmpty {
            runCatching {
                loadPlayableSiblings(context.applicationContext, settings, req)
            }.getOrDefault(emptyList())
        }
        val next = nextEntryForMode(list, req) ?: return@LaunchedEffect
        settings.updateHistoryPosition(
            req.url, 0.0, state.duration,
            allowZero = true, flush = true,
        )
        if (list !== siblings) siblings = list
        playEpisode(next, list)
    }

    // [2026-12-28] 片头自动跳过：起播/时长就绪后仅触发一次
    LaunchedEffect(
        activeRequest.url,
        state.ready,
        state.duration,
        skipIntroEnabled,
        skipIntroSec,
        introSkipHandled,
    ) {
        if (!state.ready || introSkipHandled) return@LaunchedEffect
        if (!skipIntroEnabled || skipIntroSec <= 0) return@LaunchedEffect
        val duration = state.duration
        if (!duration.isFinite() || duration <= 0.0) return@LaunchedEffect
        if (duration <= skipIntroSec + 10.0) return@LaunchedEffect
        val currentPos = MpvController.currentPositionSec()
        if (currentPos >= skipIntroSec) {
            introSkipHandled = true
            return@LaunchedEffect
        }
        introSkipHandled = true
        MpvController.seekTo(skipIntroSec.toDouble())
        showHint("已跳过片头 ${formatTime(skipIntroSec.toDouble())}")
    }

    // [2027-01-01 优化 04] 片尾自动跳过：订阅内部高精度进度流等待阈值，不再依赖被节流的 state.position
    LaunchedEffect(
        activeRequest.url,
        state.ready,
        state.duration,
        skipOutroEnabled,
        skipOutroSec,
        playbackMode,
        sleepTimerMode,
        outroSkipHandled,
    ) {
        if (!state.ready || outroSkipHandled) return@LaunchedEffect
        if (!skipOutroEnabled || skipOutroSec <= 0) return@LaunchedEffect
        val duration = state.duration
        if (!duration.isFinite() || duration <= skipOutroSec + 10.0) return@LaunchedEffect
        val threshold = duration - skipOutroSec
        if (MpvController.currentPositionSec() < threshold - 0.15) {
            MpvController.precisePositionFlow.first { it >= threshold - 0.15 }
        }
        if (outroSkipHandled) return@LaunchedEffect
        outroSkipHandled = true
        // 定时关闭「播完本集」优先：不切下一集，让本集自然结束并由 EOF 逻辑暂停
        if (sleepTimerMode == "eof") return@LaunchedEffect
        val req = activeRequest
        val list = siblings.ifEmpty {
            runCatching {
                loadPlayableSiblings(context.applicationContext, settings, req)
            }.getOrDefault(emptyList())
        }
        val next = nextEntryForMode(list, req)
        settings.updateHistoryPosition(
            req.url, 0.0, duration,
            allowZero = true, flush = true,
        )
        if (next != null) {
            if (list !== siblings) siblings = list
            showHint("已跳过片尾，播放下一集")
            playEpisode(next, list)
        } else {
            MpvController.seekTo(duration)
            MpvController.setPause(true)
            showHint("已跳过片尾")
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    val backgroundPlayMode = remember { settings.backgroundPlayMode() }
    DisposableEffect(lifecycleOwner) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        var pausedByFocus = false
        val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
            when (change) {
                AudioManager.AUDIOFOCUS_LOSS,
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                    if (!MpvController.state.value.paused) {
                        pausedByFocus = true
                        MpvController.setPause(true)
                    }
                }
                AudioManager.AUDIOFOCUS_GAIN -> {
                    if (pausedByFocus) {
                        pausedByFocus = false
                        MpvController.setPause(false)
                    }
                }
            }
        }
        val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                    .build(),
            )
            .setWillPauseWhenDucked(true)
            .setOnAudioFocusChangeListener(focusListener)
            .build()
        fun requestFocus() {
            runCatching { am.requestAudioFocus(focusRequest) }
        }
        requestFocus()
        val noisyReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                MpvController.setPause(true)
            }
        }
        runCatching {
            ContextCompat.registerReceiver(
                context,
                noisyReceiver,
                IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> requestFocus()
                Lifecycle.Event.ON_PAUSE -> {
                    // [T07] 进入画中画时隐藏控制栏与侧边面板，退出后恢复
                    val act = context as? Activity
                    if (
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
                        act?.isInPictureInPictureMode == true
                    ) {
                        pipActive = true
                        sheet = PlayerSheet.None
                        controlsVisible = false
                        unlockButtonVisible = false
                    }
                }
                Lifecycle.Event.ON_RESUME -> {
                    if (pipActive && (context as? Activity)?.isInPictureInPictureMode != true) {
                        pipActive = false
                        controlsVisible = true
                        controlsInteraction++
                    }
                }
                Lifecycle.Event.ON_STOP -> {
                    if (backgroundPlayMode != SettingsStore.BACKGROUND_CONTINUE) {
                        MpvController.setPause(true)
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            runCatching { am.abandonAudioFocusRequest(focusRequest) }
            runCatching { context.unregisterReceiver(noisyReceiver) }
        }
    }

    DisposableEffect(Unit) {
        val window = (context as? Activity)?.window
        val originalBrightness = window?.attributes?.screenBrightness
            ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        // [T09] 从设置恢复软件音量增益（默认 100%），系统音量手势仍作用于硬件音乐流
        MpvController.setVolumeGain(settings.volumeGain())
        onDispose {
            pendingResumeJob?.cancel()
            pendingResumeJob = null
            if (longPressActive) {
                longPressActive = false
                MpvController.setSpeed(longPressPrevSpeed)
            }
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            window?.let { w ->
                val lp = w.attributes
                lp.screenBrightness = originalBrightness
                w.attributes = lp
            }
            controller?.show(WindowInsetsCompat.Type.systemBars())
            // [2027-01-02 历史进度修复] 必须在前方 detachSurface()/stop() 清零位置前同步快照并落盘；
            // 使用 rememberUpdatedState 跟踪最新一集的 URL，且 allowZero 只对真实播完为 true。
            runCatching {
                val s = MpvController.state.value
                val position = MpvController.currentPositionSec()
                val finished = isPlaybackFinished(position, s.duration, s.eof)
                settings.updateHistoryPosition(
                    latestActiveRequest.url,
                    historyPosition(position, s.duration, s.eof),
                    s.duration,
                    allowZero = finished,
                    flush = true,
                )
            }
            MpvController.detachSurface()
            MpvController.stop()
        }
    }

    Box(Modifier.fillMaxSize()) {
    // [2026-12-28 P0] 固定纯黑底 + clipToBounds；SurfaceView 尺寸按画面比例单独计算，
    // 外层黑底填充留白，避免 FXFG 把视频抓帧直接拉伸铺满整屏。
    Box(
        Modifier.fillMaxSize().background(Color.Black).clipToBounds(),
        contentAlignment = Alignment.Center,
    ) {
        if (initOk && runtimeConfigured) {
            AndroidView(
                factory = { ctx ->
                    val surfaceView = SurfaceView(ctx)
                    surfaceView.holder.addCallback(object : SurfaceHolder.Callback {
                        override fun surfaceCreated(holder: SurfaceHolder) {
                            MpvController.attachDisplaySurface(
                                holder.surface,
                                surfaceView.geometryWidth(holder),
                                surfaceView.geometryHeight(holder),
                            )
                            if (!loaded) {
                                loaded = true
                                val req = activeRequest
                                val startAt = req.startPosition
                                errorDismissed = false
                                // [2026-12-29 S2] 首次起播前先隐藏 UI 与侧边面板
                                pendingResumeJob?.cancel()
                                sheet = PlayerSheet.None
                                controlsVisible = false
                                MpvController.load(
                                    req.title,
                                    req.url,
                                    resolvedHeaders(),
                                    req.subtitles,
                                    startAt,
                                    knownVideoWidth = req.knownVideoWidth,
                                    knownVideoHeight = req.knownVideoHeight,
                                    knownVideoRotation = req.knownVideoRotation,
                                )
                            }
                        }

                        override fun surfaceChanged(
                            holder: SurfaceHolder,
                            format: Int,
                            width: Int,
                            height: Int,
                        ) {
                            // The callback width/height can still describe the
                            // previous rotation for a short moment (and was
                            // observed to arrive ~1s late, resetting a correct
                            // landscape picture back to the portrait size).
                            // The SurfaceView's own layout bounds are already
                            // in the new orientation, so prefer them.
                            val geometryW = surfaceView.geometryWidth(holder)
                            val geometryH = surfaceView.geometryHeight(holder)
                            com.bbfg.player.util.DiagLog.log(
                                "surface",
                                "surfaceChanged ${width}x$height " +
                                    "frame=${holder.surfaceFrame.width()}x" +
                                    "${holder.surfaceFrame.height()} " +
                                    "view=${surfaceView.width}x${surfaceView.height} " +
                                    "use=${geometryW}x$geometryH",
                            )
                            // Rotation may reuse the same Surface (only
                            // surfaceChanged fires). Rebind it explicitly so
                            // FXFG never keeps writing to a stale ANativeWindow
                            // / old capture size.
                            MpvController.attachDisplaySurface(
                                holder.surface,
                                geometryW,
                                geometryH,
                            )
                        }
                        override fun surfaceDestroyed(holder: SurfaceHolder) {
                            // [2027-01-01 旋转修复] 旋转瞬时销毁 Surface 时保留 FXFG 管线，仅解绑输出窗口
                            MpvController.onDisplaySurfaceDestroyed()
                        }
                    })
                    surfaceView
                },
                modifier = Modifier
                    // 由 aspectMode 决定 SurfaceView 的显示尺寸与位置：
                    // fit/16:9/4:3 等比居中适配；fill 等比放大超出屏幕并从父容器裁切；
                    // stretch 铺满全屏。SurfaceView 尺寸变化会驱动 mpv/FXFG 重建输出。
                    .aspectControlledFrame(
                        mode = state.aspectMode,
                        videoWidth = state.videoWidth,
                        videoHeight = state.videoHeight,
                        videoRotation = state.videoRotation,
                    )
                    // SurfaceHolder.surfaceChanged can lag behind or be
                    // skipped when the Activity handles the rotation itself.
                    // Compose's layout size is authoritative, so sync it here
                    // to make sure mpv/FXFG always recalculates the aspect.
                    .onSizeChanged { size ->
                        if (size.width > 0 && size.height > 0) {
                            // [2027-01-01 冷启动形变修复] Compose 真实布局尺寸单独记录，供严格布局门控使用
                            MpvController.onSurfaceViewMeasured(size.width, size.height)
                        }
                    },
            )
        } else if (!initOk) {
            Column(
                Modifier.fillMaxSize().padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text("播放器内核初始化失败", color = Color.White, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                Text(
                    "请到 设置 → 诊断与崩溃日志 导出日志后反馈。",
                    color = Color.White.copy(alpha = 0.7f),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }

        // [2027-01-01 切集过渡体验] 轻盈深空渐变 + 毛玻璃胶囊提示，替代死黑等待；
        // 仍位于手势层与控制条之下，不拦截触摸，不增加实际起播耗时。
        PlayerTransitionOverlay(
            visible = transitionVisible,
            title = activeRequest.title,
            nextEpisode = episodeSwitching,
            modifier = Modifier.fillMaxSize(),
        )

        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(screenLocked) {
                    // [T07] 锁屏时屏蔽手势
                    if (screenLocked) return@pointerInput
                    // Long-press 3x: require the finger to stay almost still
                    // (8dp) for 700ms so slow swipes are not mistaken for it.
                    val holdDelay = 700L
                    val cancelSlop = 8.dp.toPx()
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val downPos = down.position
                        var elapsed = 0L
                        var armed = true
                        var started = false
                        while (true) {
                            val timeout = (holdDelay - elapsed).coerceAtLeast(16L)
                            val event = if (armed) {
                                withTimeoutOrNull(timeout) { awaitPointerEvent() }
                            } else {
                                awaitPointerEvent()
                            }
                            if (event == null) {
                                started = true
                                armed = false
                                longPressPrevSpeed = MpvController.state.value.speed
                                longPressActive = true
                                // [2026-12-29] 长按屏幕手势：3 倍加速（松手恢复原速度）
                                MpvController.setSpeed(3.0)
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                continue
                            }
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            elapsed = change.uptimeMillis - down.uptimeMillis
                            val dist = hypot(
                                change.position.x - downPos.x,
                                change.position.y - downPos.y,
                            )
                            if (!started && dist > cancelSlop) armed = false
                            if (started && dist > cancelSlop * 4) {
                                endLongPress()
                                started = false
                                armed = false
                            }
                            if (!change.pressed) break
                        }
                        endLongPress()
                    }
                }
                .pointerInput(screenLocked) {
                    if (screenLocked) return@pointerInput
                    detectTapGestures(
                        onTap = {
                            if (controlsVisible) {
                                controlsVisible = false
                            } else {
                                poke()
                            }
                        },
                        onDoubleTap = {
                            // [2026-12-29 S2] 暂停时先隐藏 UI 再恢复播放；播放中则暂停并显示 UI
                            if (MpvController.state.value.paused) {
                                hideUiThenPlay()
                            } else {
                                pendingResumeJob?.cancel()
                                MpvController.setPause(true)
                                poke()
                            }
                        },
                        // Swallow the platform long press so a hold does not
                        // also register as a single tap on release.
                        onLongPress = { },
                    )
                }
                .pointerInput(screenLocked) {
                                if (screenLocked) return@pointerInput
                                var seekTarget = 0.0
                                var seekStart = 0.0
                                var startX = 0f
                                var range = 60.0
                                var wasPaused = false
                                var lastSeekAt = 0L

                                detectHorizontalDragGestures(
                                    onDragStart = { offset ->
                                        val s = MpvController.state.value
                                        seekStart = MpvController.currentPositionSec()
                                        seekTarget = seekStart
                                        startX = offset.x
                                        range = if (s.duration > 0) {
                                            s.duration.coerceAtMost(180.0).coerceAtLeast(30.0)
                                        } else {
                                            60.0
                                        }
                                        wasPaused = s.paused
                                        if (!wasPaused) MpvController.setPause(true)
                                        lastSeekAt = 0L
                                    },
                                    onDragEnd = {
                                        MpvController.seekTo(seekTarget)
                                        if (!wasPaused) MpvController.setPause(false)
                                    },
                                    onDragCancel = {
                                        if (!wasPaused) MpvController.setPause(false)
                                        gestureHint = null
                                    },
                                ) { change, _ ->
                                    change.consume()
                                    val width = size.width.toDouble().coerceAtLeast(1.0)
                                    val delta = (change.position.x - startX) / width * range
                                    val duration = MpvController.state.value.duration
                                    seekTarget = (seekStart + delta).coerceAtLeast(0.0)
                                    if (duration > 0) {
                                        seekTarget = seekTarget.coerceAtMost(duration)
                                    }
                                    val sign = if (delta >= 0) "+" else ""
                                    showHint(
                                        "${formatTime(seekTarget)}  " +
                                            "$sign${delta.roundToInt()}s",
                                    )
                                    val now = SystemClock.uptimeMillis()
                                    if (now - lastSeekAt >= 120) {
                                        lastSeekAt = now
                                        MpvController.seekTo(seekTarget)
                                    }
                                }
                            }
                            .pointerInput(screenLocked) {
                                if (screenLocked) return@pointerInput
                                var startY = 0f
                                var leftSide = true
                                var startBrightness = 0.5f
                                var startVolume = 0
                                var lastBrightness = -1
                                var lastVolume = -1
                                val window = (context as? Activity)?.window

                                detectVerticalDragGestures(
                                    onDragStart = { offset ->
                                        startY = offset.y
                                        leftSide = offset.x < size.width / 2f
                                        startBrightness = window?.attributes?.screenBrightness
                                            ?.takeIf { it >= 0f }
                                            ?: runCatching {
                                                AndroidSettings.System.getInt(
                                                    context.contentResolver,
                                                    AndroidSettings.System.SCREEN_BRIGHTNESS,
                                                ).toFloat() / 255f
                                            }.getOrDefault(0.5f)
                                        startVolume = systemVolumePercent()
                                        lastBrightness = -1
                                        lastVolume = -1
                                    },
                                    onDragEnd = {},
                                    onDragCancel = {},
                                ) { change, _ ->
                                    change.consume()
                                    val dy = (startY - change.position.y) /
                                        size.height.toFloat().coerceAtLeast(1f)
                                    if (leftSide) {
                                        val value = (startBrightness + dy).coerceIn(0.05f, 1f)
                                        val percent = (value * 100).roundToInt()
                                        if (percent != lastBrightness) {
                                            lastBrightness = percent
                                            window?.let { w ->
                                                val lp = w.attributes
                                                lp.screenBrightness = value
                                                w.attributes = lp
                                            }
                                        }
                                        showHint("亮度 $percent%")
                                    } else {
                                        val percent = (startVolume + dy * 100.0)
                                            .roundToInt()
                                            .coerceIn(0, 100)
                                        if (percent != lastVolume) {
                                            lastVolume = percent
                                            setSystemVolumePercent(percent)
                                        }
                                        showHint("音量 $percent%")
                                    }
                                }
                },
        )

        // [T07] 锁屏遮罩：拦截点击与手势；点击屏幕显示解锁按钮（5 秒自动隐藏）
        if (screenLocked) {
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = { unlockButtonVisible = true },
                            onDoubleTap = { },
                            onLongPress = { },
                        )
                    },
            )
            if (unlockButtonVisible) {
                // 已锁定状态提示：保留冰蓝/主题色状态指示（Clear 液态玻璃），与非锁定烟熏玻璃区分
                val lockedPalette = rememberLiquidGlassPalette(
                    player = true,
                    playerVariant = PlayerGlassVariant.Clear,
                )
                Box(
                    Modifier
                        .align(Alignment.Center)
                        .clip(CircleShape)
                        .liquidGlassActivePill(shape = CircleShape, palette = lockedPalette)
                        .clickable {
                            screenLocked = false
                            lockedOrientation = null
                            unlockButtonVisible = false
                            poke()
                        }
                        .padding(horizontal = 26.dp, vertical = 18.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.LockOpen,
                            contentDescription = "解锁",
                            tint = Color.White,
                            modifier = Modifier.size(30.dp),
                        )
                        Spacer(Modifier.size(8.dp))
                        Text(
                            "点击解锁",
                            color = Color.White,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }

        val updateFg: (FrameGenConfig) -> Unit = {
            applyFgChange(it, showSwitchHint = true)
            poke()
        }

        AnimatedVisibility(
            visible = controlsVisible && !screenLocked,
            enter = fadeIn(),
            exit = fadeOut(animationSpec = tween(durationMillis = 150)),
        ) {
            PlayerControls(
                state = state,
                title = activeRequest.title,
                fg = fg,
                mpvNativeInterpolation = mpvNativeInterpolation,
                onBack = onBack,
                onToggleLock = {
                    if (screenLocked) {
                        screenLocked = false
                        lockedOrientation = null
                        unlockButtonVisible = false
                        poke()
                    } else {
                        sheet = PlayerSheet.None
                        lockedOrientation = currentFixedOrientation(context)
                        screenLocked = true
                        unlockButtonVisible = false
                        controlsVisible = false
                        showHint("屏幕已锁定")
                    }
                },
                onEnterPip = {
                    val activity = context as? Activity
                    if (activity == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
                        showHint("当前系统不支持小窗播放")
                    } else {
                        val params = PictureInPictureParams.Builder()
                            .setAspectRatio(pipRational(state.videoWidth, state.videoHeight))
                            .build()
                        runCatching { activity.enterPictureInPictureMode(params) }
                            .onSuccess {
                                pipActive = true
                                sheet = PlayerSheet.None
                                controlsVisible = false
                                unlockButtonVisible = false
                            }
                            .onFailure { showHint("无法进入小窗模式") }
                    }
                },
                onSeek = { MpvController.seekTo(it) },
                onTogglePause = {
                    // [2026-12-29 S2] 与双击一致：恢复播放前先隐藏 UI；暂停时保留显示
                    if (MpvController.state.value.paused) {
                        hideUiThenPlay()
                    } else {
                        pendingResumeJob?.cancel()
                        MpvController.setPause(true)
                        poke()
                    }
                },
                onSpeed = { MpvController.setSpeed(it); poke() },
                onSubtitle = { MpvController.setSubtitle(it); poke() },
                onAudio = { MpvController.setAudio(it); poke() },
                onFgChange = updateFg,
                onMpvNativeChange = { setNativeInterpolation(it) },
                onScreenshot = { takeScreenshot() },
                onShare = { shareCurrentVideo() },
                onRotate = {
                    val next = nextOrientation90(context, manualOrientation)
                    manualOrientation = next
                    showHint(orientationLabel(next))
                    poke()
                },
                hasPrevious = when (playbackMode) {
                    PlaybackMode.SEQUENTIAL -> siblingIndex > 0
                    else -> siblings.isNotEmpty()
                },
                hasNext = when (playbackMode) {
                    PlaybackMode.SEQUENTIAL -> siblingIndex in 0 until siblings.lastIndex
                    else -> siblings.isNotEmpty()
                },
                playbackMode = playbackMode,
                onOpenPlaybackMode = {
                    sheet = PlayerSheet.PlaybackModes
                    poke()
                },
                skipMarkersActive = skipIntroEnabled || skipOutroEnabled,
                onOpenSkipMarkers = {
                    sheet = PlayerSheet.SkipMarkers
                    poke()
                },
                onPrevious = {
                    val before = currentRequest?.url
                    queuePrev()
                    if (currentRequest?.url == before) poke()
                },
                onNext = {
                    val before = currentRequest?.url
                    queueNext()
                    if (currentRequest?.url == before) poke()
                },
                onOpenSheet = { sheet = it; poke() },
            )
        }

        gestureHint?.let { hint ->
            Text(
                hint,
                color = Color.White,
                fontWeight = FontWeight.Medium,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier
                    .align(Alignment.Center)
                    .background(
                        Color.Black.copy(alpha = 0.62f),
                        RoundedCornerShape(12.dp),
                    )
                    .padding(horizontal = 18.dp, vertical = 9.dp),
            )
        }

        // [2026-12-29] 帧率、电量、24 小时制时间统一由「实时信息胶囊」开关与位置控制：
        // 关闭时三者一起隐藏；开启后作为一个 Row 整体对齐到所选位置。
        if (fpsOverlayEnabled && (state.playing || !pipActive)) {
            val isTop = fpsOverlayPosition.startsWith("top_")
            val isBottom = fpsOverlayPosition.startsWith("bottom_")
            val compactOverlay = screenLayout.isCompactWidth || screenLayout.isShortHeight
            Row(
                modifier = Modifier
                    .align(fpsOverlayAlignment(fpsOverlayPosition))
                    .padding(if (compactOverlay) 8.dp else 12.dp)
                    .padding(
                        // [2026-12-29] 顶部标题栏 + 插帧胶囊行约占 100dp：顶部状态下移出胶囊行安全区，
                        // 彻底避免帧率/电量/时间徽标遮挡最右侧的「光流: 半分辨率」等插帧按钮。
                        top = if (isTop && controlsVisible) (if (compactOverlay) 104.dp else 112.dp) else 0.dp,
                        bottom = if (isBottom && controlsVisible) 138.dp else 0.dp,
                    ),
                horizontalArrangement = Arrangement.spacedBy(if (compactOverlay) 4.dp else 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (state.playing) {
                    FpsBadge(
                        containerFps = state.containerFps,
                        lsfgActive = state.lsfgActive,
                        fg = fg,
                        refreshRate = refreshRate.toDouble(),
                        compact = compactOverlay,
                    )
                }
                if (!pipActive) {
                    BatteryBadge(percent = batteryPercent, charging = batteryCharging, compact = compactOverlay)
                    ClockBadge(text = clockText, compact = compactOverlay)
                }
            }
        }

        val playerError = listOfNotNull(state.error, state.lsfgError).joinToString("\n")
        if (playerError.isNotBlank() && !errorDismissed) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(
                        start = 16.dp,
                        end = 16.dp,
                        bottom = if (controlsVisible) 150.dp else 64.dp,
                    ),
                shape = RoundedCornerShape(14.dp),
                color = Color(0xEE2A1D1D),
            ) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Text(
                        playerError,
                        color = Color(0xFFFFB4AB),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (state.lsfgError != null && fg.enabled) {
                            TextButton(onClick = {
                                val updated = fg.copy(enabled = false)
                                applyFgChange(updated, showSwitchHint = false)
                                errorDismissed = true
                            }) { Text("关闭插帧", color = Color.White) }
                            TextButton(onClick = {
                                val updated = fg.copy(
                                    enabled = true,
                                    fillDisplay = false,
                                    multiplier = 2,
                                    bypass = false,
                                )
                                // [2026-12-29 S2] 重试起播前先隐藏 UI
                                pendingResumeJob?.cancel()
                                sheet = PlayerSheet.None
                                controlsVisible = false
                                applyFgChange(updated, showSwitchHint = false)
                                errorDismissed = true
                                showHint("已切换为固定 2× 重试")
                            }) { Text("2× 重试", color = Color.White) }
                        }
                        if (state.error != null) {
                            TextButton(onClick = {
                                errorDismissed = true
                                loaded = true
                                val req = activeRequest
                                // [2026-12-29 S2] 重试重新起播前先隐藏 UI 与面板
                                pendingResumeJob?.cancel()
                                sheet = PlayerSheet.None
                                controlsVisible = false
                                MpvController.load(
                                    req.title,
                                    req.url,
                                    resolvedHeaders(),
                                    req.subtitles,
                                    req.startPosition,
                                    knownVideoWidth = req.knownVideoWidth,
                                    knownVideoHeight = req.knownVideoHeight,
                                    knownVideoRotation = req.knownVideoRotation,
                                )
                                showHint("正在重试")
                            }) { Text("重试", color = Color.White) }
                            TextButton(onClick = {
                                MpvController.setHardwareDecode(false)
                                errorDismissed = true
                                val req = activeRequest
                                val at = MpvController.currentPositionSec().coerceAtLeast(0.0)
                                // [2026-12-29 S2] 软件解码重试前先隐藏 UI 与面板
                                pendingResumeJob?.cancel()
                                sheet = PlayerSheet.None
                                controlsVisible = false
                                MpvController.load(
                                    req.title,
                                    req.url,
                                    resolvedHeaders(),
                                    req.subtitles,
                                    at,
                                    knownVideoWidth = req.knownVideoWidth,
                                    knownVideoHeight = req.knownVideoHeight,
                                    knownVideoRotation = req.knownVideoRotation,
                                )
                                showHint("已切换软件解码重试")
                            }) { Text("软件解码重试", color = Color.White) }
                        }
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = { errorDismissed = true }) {
                            Text("忽略", color = Color.White.copy(alpha = 0.75f))
                        }
                    }
                }
            }
        }
    }

    if (sheet != PlayerSheet.None) {
        PlayerSidePanel(onDismiss = { sheet = PlayerSheet.None }) {
            when (sheet) {
                PlayerSheet.Speed -> SpeedSheet(state.speed) {
                    MpvController.setSpeed(it); sheet = PlayerSheet.None
                }
                PlayerSheet.PlaybackModes -> PlaybackModeSheet(
                    current = playbackMode,
                    onPick = { next ->
                        playbackMode = next
                        settings.setPlaybackMode(next)
                        showHint("播放模式：${next.label}")
                        sheet = PlayerSheet.None
                        poke()
                    },
                )
                PlayerSheet.Subtitle -> SubtitleSheet(
                    state = state,
                    onPick = {
                        MpvController.setSubtitle(it)
                        settings.setSavedSubtitle(activeRequest.url, it)
                        sheet = PlayerSheet.None
                    },
                    onDelayChange = {
                        val delay = (state.subDelay + it).coerceIn(-60.0, 60.0)
                        MpvController.setSubDelay(delay)
                        settings.setSubDelay(delay)
                    },
                    onFontSizeChange = {
                        val size = (state.subFontSize + it).coerceIn(20.0, 120.0)
                        MpvController.setSubFontSize(size)
                        settings.setSubFontSize(size)
                    },
                    onLoadLocalSubtitle = {
                        runCatching {
                            subtitlePicker.launch(arrayOf("*/*"))
                        }.onFailure { showHint("无法打开文件选择器") }
                    },
                    onSubPosChange = { delta ->
                        val pos = (state.subPos + delta).coerceIn(0, 100)
                        MpvController.setSubPos(pos)
                        settings.setSubPos(pos)
                    },
                    onSubPosReset = {
                        MpvController.setSubPos(100)
                        settings.setSubPos(100)
                    },
                    onCodepagePick = { cp ->
                        MpvController.setSubCodepage(cp)
                        settings.setSubCodepage(cp)
                    },
                    onSecondaryPick = { sid ->
                        MpvController.setSecondarySubtitle(sid)
                    },
                )
                PlayerSheet.Audio -> AudioSheet(
                    state = state,
                    onPick = {
                        MpvController.setAudio(it)
                        settings.setSavedAudio(activeRequest.url, it)
                        sheet = PlayerSheet.None
                    },
                    onLoadExternalAudio = {
                        runCatching {
                            audioPicker.launch(arrayOf("audio/*", "video/*"))
                        }.onFailure { showHint("无法打开文件选择器") }
                    },
                )
                PlayerSheet.More -> MoreSheet(
                    state = state,
                    fg = fg,
                    mpvNativeInterpolation = mpvNativeInterpolation,
                    fpsOverlayEnabled = fpsOverlayEnabled,
                    performanceFlow = MpvController.performance,
                    refreshRate = refreshRate.toDouble(),
                    sleepTimerMode = sleepTimerMode,
                    sleepRemainingSec = sleepRemainingSec,
                    onFpsOverlayToggle = {
                        fpsOverlayEnabled = it
                        settings.setFpsOverlayEnabled(it)
                    },
                    onFgChange = { applyFgChange(it, showSwitchHint = true) },
                    onMpvNativeChange = { setNativeInterpolation(it) },
                    onAspectMode = { MpvController.setAspectMode(it) },
                    onVolumeGain = { pct ->
                        MpvController.setVolumeGain(pct)
                        settings.setVolumeGain(pct)
                        showHint("软件音量增益：$pct%")
                    },
                    onSleepTimer = { mode -> setSleepTimer(mode) },
                    onSetAbA = {
                        MpvController.setAbLoopA()
                        showHint("已设置 A 点：${formatTime(MpvController.currentPositionSec())}")
                    },
                    onSetAbB = {
                        MpvController.setAbLoopB()
                        showHint("已设置 B 点：${formatTime(MpvController.currentPositionSec())}")
                    },
                    onClearAb = {
                        MpvController.clearAbLoop()
                        showHint("已清除 AB 循环")
                    },
                    onFramePrev = { MpvController.frameStepBackward() },
                    onFrameNext = { MpvController.frameStepForward() },
                )
                PlayerSheet.Playlist -> PlaylistSheet(
                    entries = siblings,
                    currentUrl = activeRequest.url,
                    onPick = { entry ->
                        playEpisode(entry)
                    },
                    onRemove = { entry ->
                        activeRequest.playlistId?.let { pid ->
                            settings.removeFromPlaylist(pid, entry.url)
                        }
                        siblings = siblings.filterNot { it.url == entry.url }
                        siblingIndex = siblings.indexOfFirst { it.url == activeRequest.url }
                    },
                )
                PlayerSheet.Chapters -> ChaptersSheet(state) { index ->
                    MpvController.seekToChapter(index)
                    sheet = PlayerSheet.None
                    poke()
                }
                PlayerSheet.SkipMarkers -> SkipMarkerSheet(
                    context = context,
                    videoUrl = activeRequest.url,
                    position = MpvController.currentPositionSec(),
                    duration = state.duration,
                    introEnabled = skipIntroEnabled,
                    introSec = skipIntroSec,
                    outroEnabled = skipOutroEnabled,
                    outroSec = skipOutroSec,
                    onIntroEnabledChange = { checked ->
                        skipIntroEnabled = checked
                        saveCurrentSkipScope()
                    },
                    onIntroSecChange = { sec ->
                        skipIntroSec = sec.coerceIn(0, 600)
                        saveCurrentSkipScope()
                    },
                    onOutroEnabledChange = { checked ->
                        skipOutroEnabled = checked
                        saveCurrentSkipScope()
                    },
                    onOutroSecChange = { sec ->
                        skipOutroSec = sec.coerceIn(0, 600)
                        saveCurrentSkipScope()
                    },
                    onDisableAll = {
                        skipIntroEnabled = false
                        skipOutroEnabled = false
                        saveCurrentSkipScope()
                    },
                    onDismiss = {
                        sheet = PlayerSheet.None
                        poke()
                    },
                )
                PlayerSheet.None -> Unit
            }
        }
    }
    }
}

// [T06] 播放队列面板：每项使用清晰胶囊边框，高亮当前项，点击切集，X 移除单项
@Composable
private fun PlaylistSheet(
    entries: List<MediaEntry>,
    currentUrl: String,
    onPick: (MediaEntry) -> Unit,
    onRemove: (MediaEntry) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(16.dp)) {
        Text(
            "播放队列（${entries.size}）",
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
        )
        Spacer(Modifier.height(10.dp))
        if (entries.isEmpty()) {
            PanelValueCapsule("当前没有播放队列")
        } else {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                entries.forEachIndexed { index, entry ->
                    val active = entry.url == currentUrl
                    PanelWideCapsule(
                        text = "${index + 1}. ${entry.name}",
                        onClick = { onPick(entry) },
                        modifier = Modifier.fillMaxWidth(),
                        selected = active,
                        minHeight = 56.dp,
                        fontSize = 14.sp,
                        centerText = false,
                        trailing = {
                            IconButton(onClick = { onRemove(entry) }) {
                                Icon(
                                    Icons.Filled.Close,
                                    contentDescription = "从队列移除",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        },
                    )
                }
            }
        }
    }
}

// [T09 占位] 章节面板：章节数据来自 PlayerState.chapters（T05 已接入刷新）
@Composable
private fun ChaptersSheet(state: PlayerState, onPick: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(16.dp)) {
        Text("章节", style = MaterialTheme.typography.titleMedium, color = Color.White)
        Spacer(Modifier.height(10.dp))
        if (state.chapters.isEmpty()) {
            PanelValueCapsule("当前视频没有章节信息")
        } else {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                state.chapters.forEach { ch ->
                    TrackRow(
                        "${ch.title}  ${formatTime(ch.timeSec)}",
                        state.currentChapter == ch.index,
                    ) { onPick(ch.index) }
                }
            }
        }
    }
}

// [T07] 画中画比例钳制到系统允许的 0.4184 ~ 2.39
private fun pipRational(width: Int, height: Int): Rational {
    val base = if (width > 0 && height > 0) width.toFloat() / height.toFloat() else 16f / 9f
    val clamped = base.coerceIn(0.4184f, 2.39f)
    return if (width > 0 && height > 0 && base == clamped) {
        Rational(width, height)
    } else {
        Rational((clamped * 1000f).roundToInt().coerceAtLeast(1), 1000)
    }
}

private fun playbackModeIcon(mode: PlaybackMode) = when (mode) {
    PlaybackMode.SINGLE_LOOP -> Icons.Rounded.RepeatOne
    PlaybackMode.SHUFFLE -> Icons.Rounded.Shuffle
    PlaybackMode.SEQUENTIAL -> Icons.Rounded.FormatListNumbered
    PlaybackMode.LIST_LOOP -> Icons.Rounded.Repeat
}

internal fun isPlaybackFinished(position: Double, duration: Double, eof: Boolean): Boolean {
    if (eof) return true
    if (!position.isFinite() || position <= 0.0 || !duration.isFinite() || duration <= 0.0) return false
    return position >= duration - 5.0 || position / duration >= 0.95
}

internal fun historyPosition(position: Double, duration: Double, eof: Boolean): Double {
    if (isPlaybackFinished(position, duration, eof)) return 0.0
    return position.coerceAtLeast(0.0)
}

/**
 * [2026-12-28 P0] 根据画面比例模式与视频真实宽高（旋转 90/270 时交换宽高）
 * 计算 SurfaceView 的尺寸。SurfaceView 是独立 Surface 层，不能依赖 Compose 对
 * 其内容做变换；因此把最终显示比例直接做进 Surface 几何本身：
 * - fit / 16:9 / 4:3：等比缩放到屏幕内最大完整矩形，剩余区域露出外层纯黑底；
 * - fill：按视频比例等比放大到覆盖整屏（大于屏幕的部分超出窗口被裁切）；
 * - stretch：铺满全屏（由 mpv/FXFG 拉伸到该矩形）。
 * FXFG 抓帧仍由 captureSize() 按视频原始宽高比决定，不受这里影响。
 */
private fun Modifier.aspectControlledFrame(
    mode: String,
    videoWidth: Int,
    videoHeight: Int,
    videoRotation: Int,
): Modifier = layout { measurable, constraints ->
    val screenW = constraints.maxWidth.coerceAtLeast(1)
    val screenH = constraints.maxHeight.coerceAtLeast(1)
    val rotated = ((videoRotation % 180) + 180) % 180 != 0
    val vw = if (rotated) videoHeight else videoWidth
    val vh = if (rotated) videoWidth else videoHeight
    val videoAspect = if (vw > 0 && vh > 0) vw.toFloat() / vh.toFloat() else null
    val screenAspect = screenW.toFloat() / screenH.toFloat()
    val fixedAspect = when (mode) {
        "16:9" -> 16f / 9f
        "4:3" -> 4f / 3f
        else -> null
    }
    // [2026-12-29 起播闪烁修复] 全新打开且视频尺寸尚未知时使用中性 16:9 占位，
    // 不再用 screenAspect 强制拉伸成全屏比例；首组真实 (w,h,rotate) 到达后一次性切换。
    val placeholderAspect = 16f / 9f
    val targetAspect = fixedAspect ?: videoAspect ?: placeholderAspect
    val safeAspect = targetAspect.takeIf { it.isFinite() && it > 0f } ?: placeholderAspect
    var w: Int
    var h: Int
    when (mode) {
        "fill" -> {
            if (screenAspect >= safeAspect) {
                w = screenW
                h = (screenW / safeAspect).roundToInt().coerceAtLeast(screenH)
            } else {
                h = screenH
                w = (screenH * safeAspect).roundToInt().coerceAtLeast(screenW)
            }
        }
        "stretch" -> {
            w = screenW
            h = screenH
        }
        else -> {
            if (screenAspect >= safeAspect) {
                h = screenH
                w = (screenH * safeAspect).roundToInt().coerceIn(1, screenW)
            } else {
                w = screenW
                h = (screenW / safeAspect).roundToInt().coerceIn(1, screenH)
            }
        }
    }
    w = w.coerceAtLeast(1)
    h = h.coerceAtLeast(1)
    val placeable = measurable.measure(Constraints.fixed(w, h))
    layout(w, h) { placeable.place(0, 0) }
}

private fun SurfaceView.geometryWidth(holder: SurfaceHolder): Int =
    width.takeIf { it > 0 } ?: holder.surfaceFrame.width()

private fun SurfaceView.geometryHeight(holder: SurfaceHolder): Int =
    height.takeIf { it > 0 } ?: holder.surfaceFrame.height()

/**
 * [2026-12-29] 计算「跳过片头片尾」的作用域键：
 * - 持久化播放列表：playlist:<playlistId>
 * - 整机「所有视频」：all_videos:<sourceKey>
 * - WebDAV 目录：webdav:<sourceKey>:<父目录URL>
 * - 整机视频目录：device_bucket:<MediaStore bucketId>（取不到时退回完整目录路径）
 * - SAF 本地目录：saf:<sourceKey>:<父文档ID>；普通文件/网络链接按父目录路径
 * 同一目录 / 同一播放列表内共享设置，切换目录或播放列表后得到新的键并默认关闭。
 */
private suspend fun resolveSkipScopeKey(
    context: Context,
    settings: SettingsStore,
    req: PlayerRequest,
): String {
    req.playlistId?.takeIf { it.isNotBlank() }?.let { return "playlist:$it" }
    val sourceKey = req.sourceKey
    if (req.fromAllVideos) return "all_videos:${sourceKey.ifBlank { "device" }}"
    if (sourceKey.startsWith("w:")) {
        val parent = req.url.substringBeforeLast('/', "")
        return "webdav:$sourceKey:$parent"
    }
    if (sourceKey.startsWith("l:")) {
        val root = settings.localRoots().firstOrNull { "l:${it.id}" == sourceKey }
        if (root != null && root.treeUri == LocalRepository.DEVICE_VIDEOS_URI) {
            val bucket = LocalRepository.findBucketIdForVideo(context, req.url)
            if (!bucket.isNullOrBlank()) return "device_bucket:$bucket"
            val folder = LocalRepository.findFolderNameForVideo(context, req.url)
            if (!folder.isNullOrBlank()) return "device_dir:$folder"
            return "device_unknown:$sourceKey"
        }
        if (req.url.startsWith("content://")) {
            val docId = runCatching {
                DocumentsContract.getDocumentId(Uri.parse(req.url))
            }.getOrNull()
            val parent = docId?.substringBeforeLast('/')?.takeIf { it.isNotBlank() && it != docId }
            if (parent != null) return "saf:$sourceKey:$parent"
            val folder = LocalRepository.findFolderNameForVideo(context, req.url)
            if (!folder.isNullOrBlank()) return "saf_dir:$sourceKey:$folder"
            return "local:$sourceKey:${req.url.substringBeforeLast('/')}"
        }
        val parent = req.url.substringBeforeLast('/', "")
        return "local:$sourceKey:${if (parent.isBlank()) req.url else parent}"
    }
    if (req.url.startsWith("content://")) {
        val bucket = LocalRepository.findBucketIdForVideo(context, req.url)
        if (!bucket.isNullOrBlank()) return "device_bucket:$bucket"
        val folder = LocalRepository.findFolderNameForVideo(context, req.url)
        if (!folder.isNullOrBlank()) return "dir:$folder"
        return "content:${req.url.substringBeforeLast('/')}"
    }
    val parent = req.url.substringBeforeLast('/', "")
    return "dir:${if (parent.isBlank()) req.url else parent}"
}

private suspend fun loadPlayableSiblings(
    context: Context,
    settings: SettingsStore,
    req: PlayerRequest,
): List<MediaEntry> {
    val key = req.sourceKey
    val entries = when {
        // [T06] 播放列表队列：来自持久化列表条目
        req.playlistId != null -> {
            val playlist = settings.playlists().firstOrNull { it.id == req.playlistId }
                ?: return emptyList()
            playlist.items.map { item ->
                MediaEntry(
                    name = item.title,
                    url = item.url,
                    isDirectory = false,
                    size = item.size,
                    lastModified = item.lastModified,
                    durationMs = item.durationMs,
                )
            }
        }
        // [T06] 「所有视频」队列：整机扁平扫描结果
        req.fromAllVideos -> LocalRepository.scanDeviceVideos(context)
        key.startsWith("w:") -> {
            val conn = settings.connections().firstOrNull { "w:${it.id}" == key }
                ?: return emptyList()
            val parent = req.url.substringBeforeLast('/', "")
            if (parent.isBlank()) return emptyList()
            val folder = if (parent.endsWith("/")) parent else "$parent/"
            WebDavRepository.list(conn, settings.passwordOf(conn), folder)
        }
        key.startsWith("l:") -> {
            val root = settings.localRoots().firstOrNull { "l:${it.id}" == key }
                ?: return emptyList()
            // [PATCH-07] 整机视频源切集时仅在当前所属文件夹内切换
            if (root.treeUri == LocalRepository.DEVICE_VIDEOS_URI) {
                val bucketId = LocalRepository.findBucketIdForVideo(context, req.url)
                if (bucketId != null) {
                    LocalRepository.listDeviceVideosInBucket(context, bucketId)
                } else {
                    LocalRepository.scanDeviceVideos(context)
                }
            } else {
                val treeUri = Uri.parse(root.treeUri)
                val fileUri = Uri.parse(req.url)
                val fileDocId = runCatching {
                    DocumentsContract.getDocumentId(fileUri)
                }.getOrNull() ?: return emptyList()
                val parentId = fileDocId.substringBeforeLast('/', "")
                val parentUri = if (parentId.isBlank() || parentId == fileDocId) {
                    treeUri
                } else {
                    DocumentsContract.buildDocumentUriUsingTree(treeUri, parentId)
                }
                LocalRepository.list(context, root.treeUri, parentUri.toString())
            }
        }
        else -> return emptyList()
    }
    return sortedEntries(
        entries.filter { !it.isDirectory && isPlayableMedia(it.name) },
        asc = true,
    )
}

private fun fpsOverlayAlignment(position: String): Alignment = when (position) {
    SettingsStore.FPS_POSITION_TOP_LEFT -> Alignment.TopStart
    SettingsStore.FPS_POSITION_TOP_CENTER -> Alignment.TopCenter
    SettingsStore.FPS_POSITION_BOTTOM_LEFT -> Alignment.BottomStart
    SettingsStore.FPS_POSITION_BOTTOM_CENTER -> Alignment.BottomCenter
    SettingsStore.FPS_POSITION_BOTTOM_RIGHT -> Alignment.BottomEnd
    else -> Alignment.TopEnd
}

/**
 * [2027-01-01 切集过渡体验] 切集等待期间的轻量过渡层：
 * 深空渐变 + 柔和呼吸光晕 + 居中毛玻璃胶囊（三点加载动效/微提示）。
 * 不改变底层解码与门控时序；系统关闭动画时全部瞬切，退出仅 140ms 淡出。
 */
@Composable
private fun PlayerTransitionOverlay(
    visible: Boolean,
    title: String,
    nextEpisode: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val reduceMotion = remember(context) {
        runCatching {
            AndroidSettings.Global.getFloat(
                context.contentResolver,
                AndroidSettings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) == 0f
        }.getOrDefault(false)
    }
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn(tween(0)),
        exit = fadeOut(tween(if (reduceMotion) 0 else 140)),
    ) {
        // [2027-01-02 过渡层主题适配] 跟随应用深/浅色主题：深色沿用深空玻璃，浅色切换亮白玻璃与云雾底
        val darkTheme = LocalLiquidGlassDark.current
        val palette = rememberLiquidGlassPalette(
            player = darkTheme,
            playerVariant = PlayerGlassVariant.ClearProminent,
        )
        // [2027-01-01 过渡进度条] 快速到 ~82% 后缓慢爬升至 ~94%，揭幕瞬间滑满 100% 并短促淡出
        val progress = remember { Animatable(0f) }
        LaunchedEffect(visible, reduceMotion) {
            if (reduceMotion) {
                progress.snapTo(1f)
                return@LaunchedEffect
            }
            if (visible) {
                progress.snapTo(0f)
                progress.animateTo(0.82f, animationSpec = tween(420, easing = FastOutSlowInEasing))
                progress.animateTo(0.94f, animationSpec = tween(1400, easing = LinearOutSlowInEasing))
            } else {
                progress.animateTo(1f, animationSpec = tween(70, easing = LinearOutSlowInEasing))
            }
        }
        val shownProgress = if (reduceMotion) 0.88f else progress.value
        val glowAlpha = if (reduceMotion) {
            0.14f
        } else {
            val transition = rememberInfiniteTransition(label = "switchGlow")
            val value by transition.animateFloat(
                initialValue = 0.10f,
                targetValue = 0.20f,
                animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Reverse),
                label = "switchGlowAlpha",
            )
            value
        }
        val backgroundBrush = if (darkTheme) {
            Brush.verticalGradient(listOf(Color(0xFF0B101E), Color(0xFF111827)))
        } else {
            Brush.verticalGradient(palette.pageGradient)
        }
        val glowBrush = if (darkTheme) {
            Brush.radialGradient(
                listOf(
                    Color(0xFF3B9BFF).copy(alpha = glowAlpha),
                    Color(0xFF9B7BFF).copy(alpha = glowAlpha * 0.45f),
                    Color.Transparent,
                ),
            )
        } else {
            Brush.radialGradient(
                listOf(
                    Color(0xFF7FC4FF).copy(alpha = glowAlpha * 0.9f),
                    Color(0xFFC8B6FF).copy(alpha = glowAlpha * 0.55f),
                    Color.Transparent,
                ),
            )
        }
        val titleColor = palette.textPrimary
        val subtitleColor = palette.textSecondary
        val trackColor = if (darkTheme) {
            Color.White.copy(alpha = 0.14f)
        } else {
            Color(0xFF1B2A44).copy(alpha = 0.10f)
        }
        val barColors = if (darkTheme) {
            listOf(Color(0xFFC6EDFF), Color(0xFF82C8FF), Color(0xFF9AA7FF))
        } else {
            listOf(Color(0xFF9ADDFF), Color(0xFF52A9FF), Color(0xFF8D95FF))
        }
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(backgroundBrush),
            contentAlignment = Alignment.Center,
        ) {
            // [2027-01-02 过渡卡片重做] 按 PS 目标图：左右各留约 13.5% 屏宽、上下各留约 27.5% 屏高，
            // 卡片约占屏幕宽 73% × 高 45%，框内文字与进度条按卡体比例同步放大。
            val cardWidth = maxWidth * 0.73f
            val cardHeight = maxHeight * 0.45f
            val cardHorizontalPadding = cardWidth * 0.06f
            val cardVerticalPadding = cardHeight * 0.065f
            val titleSize = (cardHeight.value * 0.11f).sp
            val subtitleSize = (cardHeight.value * 0.075f).sp
            val barHeight = cardHeight * 0.115f
            val barShape = RoundedCornerShape(barHeight / 2)
            Box(
                Modifier
                    .fillMaxSize()
                    .background(glowBrush),
            )
            Box(
                modifier = Modifier
                    .width(cardWidth)
                    .height(cardHeight)
                    .liquidGlassSurface(
                        shape = RoundedCornerShape(50),
                        palette = palette,
                        borderWidth = 1.dp,
                        shadowElevation = if (darkTheme) 0.dp else 12.dp,
                    )
                    .padding(
                        horizontal = cardHorizontalPadding,
                        vertical = cardVerticalPadding,
                    ),
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = if (nextEpisode) "正在准备下一集" else "正在准备播放",
                        color = titleColor,
                        fontSize = titleSize,
                        lineHeight = titleSize * 1.15f,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                    if (title.isNotBlank()) {
                        Spacer(Modifier.height(cardHeight * 0.03f))
                        Text(
                            text = title,
                            color = subtitleColor,
                            fontSize = subtitleSize,
                            lineHeight = subtitleSize * 1.2f,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Spacer(Modifier.height(cardHeight * 0.13f))
                    // [2027-01-02 过渡进度条] 奶胖胶囊：按卡体比例加粗，轨道与填充严格半圆端头
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(barHeight)
                            .clip(barShape)
                            .background(trackColor, barShape),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(shownProgress.coerceIn(0.04f, 1f))
                                .height(barHeight)
                                .clip(barShape)
                                .background(
                                    Brush.horizontalGradient(barColors),
                                    barShape,
                                ),
                        )
                    }
                }
            }
        }
    }
}

private fun computeBaseFps(
    containerFps: Double,
    lsfgActive: Boolean,
    perf: PlayerPerformance,
): Double = when {
    !lsfgActive -> containerFps
    perf.lsfgInputFps > 0.1 -> perf.lsfgInputFps
    containerFps > 0 -> containerFps
    else -> 0.0
}

private fun computePresentFps(
    containerFps: Double,
    lsfgActive: Boolean,
    fg: FrameGenConfig,
    refreshRate: Double,
    perf: PlayerPerformance,
): Double = when {
    lsfgActive -> perf.lsfgOutputFps
    !fg.enabled -> perf.estimatedFps
    fg.fillDisplay -> {
        if (perf.displayFps > 0) perf.displayFps else refreshRate
    }
    containerFps > 0 -> {
        val target = containerFps * fg.multiplier
        if (refreshRate > 0) minOf(target, refreshRate) else target
    }
    perf.displayFps > 0 -> perf.displayFps
    else -> refreshRate
}

@Composable
private fun FpsBadge(
    containerFps: Double,
    lsfgActive: Boolean,
    fg: FrameGenConfig,
    refreshRate: Double,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    // [2027-01-01 优化 03] 仅帧率胶囊订阅高频性能流，性能统计更新不触发整页重组
    val perf by MpvController.performance.collectAsStateWithLifecycle()
    val base = computeBaseFps(containerFps, lsfgActive, perf)
    val delivered = computePresentFps(containerFps, lsfgActive, fg, refreshRate, perf)
    val source = base.roundToInt()
    val output = delivered.roundToInt()
    if (source <= 0 && output <= 0) return
    val active = source > 0 && output >= source * 1.15
    val low = source > 0 && output > 0 && output < source * 0.85
    val dotColor = when {
        active -> Color(0xFF69F0AE)
        low -> Color(0xFFFFB74D)
        else -> Color.White.copy(alpha = 0.85f)
    }
    val text = if (source > 0 && output > 0) "$source→$output" else "${if (source > 0) source else output}"
    val palette = rememberLiquidGlassPalette(player = true, playerVariant = PlayerGlassVariant.Clear)
    val shape = RoundedCornerShape(50)
    Row(
        modifier = modifier
            .liquidGlassSurface(shape = shape, palette = palette, borderWidth = 1.dp)
            .padding(horizontal = if (compact) 7.dp else 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(6.dp).background(dotColor, CircleShape))
        Spacer(Modifier.size(5.dp))
        Text(
            text,
            color = Color.White,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Medium,
            fontSize = 11.sp,
            lineHeight = 11.sp,
        )
    }
}

/** [2026-12-29 S3] 电量胶囊：充电中浅绿 ⚡xx%，未充电 ≤20% 橙色，其余白色。 */
@Composable
private fun BatteryBadge(
    percent: Int,
    charging: Boolean,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val text = if (charging) "⚡${percent}%" else "${percent}%"
    val color = when {
        charging -> Color(0xFF69F0AE)
        percent <= 20 -> Color(0xFFFFB74D)
        else -> Color.White
    }
    val palette = rememberLiquidGlassPalette(player = true, playerVariant = PlayerGlassVariant.Clear)
    val shape = RoundedCornerShape(50)
    Row(
        modifier = modifier
            .liquidGlassSurface(shape = shape, palette = palette, borderWidth = 1.dp)
            .padding(horizontal = if (compact) 7.dp else 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            color = color,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Medium,
            fontSize = 11.sp,
            lineHeight = 11.sp,
        )
    }
}

/** [2026-12-29 补充] 24 小时制时间胶囊（HH:mm），与电量/帧率胶囊同款样式。 */
@Composable
private fun ClockBadge(text: String, modifier: Modifier = Modifier, compact: Boolean = false) {
    val palette = rememberLiquidGlassPalette(player = true, playerVariant = PlayerGlassVariant.Clear)
    val shape = RoundedCornerShape(50)
    Row(
        modifier = modifier
            .liquidGlassSurface(shape = shape, palette = palette, borderWidth = 1.dp)
            .padding(horizontal = if (compact) 7.dp else 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            color = Color.White,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Medium,
            fontSize = 11.sp,
            lineHeight = 11.sp,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlayerControls(
    state: PlayerState,
    title: String,
    fg: FrameGenConfig,
    mpvNativeInterpolation: Boolean,
    onBack: () -> Unit,
    onToggleLock: () -> Unit,
    onEnterPip: () -> Unit,
    onSeek: (Double) -> Unit,
    onTogglePause: () -> Unit,
    onSpeed: (Double) -> Unit,
    onSubtitle: (String) -> Unit,
    onAudio: (String) -> Unit,
    onFgChange: (FrameGenConfig) -> Unit,
    onMpvNativeChange: (Boolean) -> Unit,
    onScreenshot: () -> Unit,
    onShare: () -> Unit,
    onRotate: () -> Unit,
    hasPrevious: Boolean,
    hasNext: Boolean,
    playbackMode: PlaybackMode,
    onOpenPlaybackMode: () -> Unit,
    skipMarkersActive: Boolean,
    onOpenSkipMarkers: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onOpenSheet: (PlayerSheet) -> Unit,
) {
    val layout = rememberWindowLayout()
    val compactControls = layout.isCompactWidth || layout.isShortHeight
    // Regular：承载文字的底部玻璃岛；Clear：浮在视频上的轻量圆形/胶囊控件
    val palette = rememberLiquidGlassPalette(player = true, playerVariant = PlayerGlassVariant.Regular)
    val clearPalette = rememberLiquidGlassPalette(player = true, playerVariant = PlayerGlassVariant.Clear)
    val prominentPalette = rememberLiquidGlassPalette(
        player = true,
        playerVariant = PlayerGlassVariant.ClearProminent,
    )
    val glassShape = RoundedCornerShape(50)
    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0.62f),
                    0.28f to Color.Transparent,
                    0.62f to Color.Transparent,
                    1f to Color.Black.copy(alpha = 0.80f),
                ),
            ),
    ) {
        Column(Modifier.fillMaxSize().systemBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // [2026-12-30] 返回按钮：Clear 玻璃 40dp 视觉圆钮，外层点击热区补足 44×44dp
                val backInteraction = remember { MutableInteractionSource() }
                Box(
                    Modifier
                        .size(44.dp)
                        .liquidGlassPressScale(backInteraction)
                        .clickable(
                            interactionSource = backInteraction,
                            indication = null,
                            onClick = onBack,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .size(40.dp)
                            .liquidGlassCircle(palette = clearPalette, shadowElevation = 2.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.ArrowBackIosNew,
                            contentDescription = "返回",
                            tint = Color.White,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
                Spacer(Modifier.size(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        title.ifBlank { state.title },
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleSmall,
                    )
                    val meta = buildString {
                        if (state.videoWidth > 0) append("${state.videoWidth}×${state.videoHeight}")
                        if (state.containerFps > 0) {
                            if (isNotEmpty()) append(" · ")
                            append("%.2f fps".format(state.containerFps))
                        }
                        if (fg.enabled) {
                            if (isNotEmpty()) append(" · ")
                            val shownMultiplier = if (state.lsfgActive) {
                                state.lsfgMultiplier
                            } else {
                                fg.multiplier
                            }
                            append(
                                when {
                                    state.lsfgActive -> "FXFG ${shownMultiplier}×"
                                    state.lsfgAutoPassthrough -> "FXFG 自动直通"
                                    else -> "FXFG 准备中"
                                },
                            )
                            if (state.lsfgThermalThrottled && state.lsfgActive) {
                                append(" · 温控降级中")
                            }
                        }
                    }
                    if (meta.isNotBlank()) {
                        Text(
                            meta,
                            color = Color.White.copy(alpha = 0.65f),
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
                // [2026-12-30] 更多入口：Clear 玻璃胶囊，触控热区 ≥44dp
                val moreInteraction = remember { MutableInteractionSource() }
                Row(
                    Modifier
                        .heightIn(min = 44.dp)
                        .liquidGlassPressScale(moreInteraction)
                        .liquidGlassSurface(
                            shape = glassShape,
                            palette = clearPalette,
                            borderWidth = 1.dp,
                            shadowElevation = 2.dp,
                        )
                        .clickable(
                            interactionSource = moreInteraction,
                            indication = null,
                            onClick = { onOpenSheet(PlayerSheet.More) },
                        )
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Rounded.MoreVert,
                        contentDescription = "更多",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.size(4.dp))
                    Text(
                        "更多",
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        maxLines = 1,
                    )
                }
            }

            // [PATCH-03] FXFG 快捷调试选项（开关/倍率/着色器变体/光流分辨率）
            // [2026-12-29 手机适配] 改为单行横向滚动 Row，全部 Chip 保留在表面、固定只占 1 行高度
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(top = 2.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 顶部插帧选项不常点击：使用 40dp 高 / 13sp 字的紧凑 Chip，避免喧宾夺主
                PanelFilterChip(
                    selected = fg.enabled,
                    onClick = { onFgChange(fg.copy(enabled = !fg.enabled)) },
                    text = if (fg.enabled) "插帧: 开" else "插帧: 关",
                    height = PanelTopChipHeight,
                    fontSize = PanelTopChipFontSize,
                    // [2026-12-30] 色彩预算：仅主开关使用着色激活胶囊，其余选中态中性单色
                    accentSelected = true,
                )
                // [2026-12-29 S4] 无伪影（mpv 原生插值）档位，与 FXFG 互斥
                PanelFilterChip(
                    selected = mpvNativeInterpolation,
                    onClick = { onMpvNativeChange(!mpvNativeInterpolation) },
                    text = "无伪影（mpv原生）",
                    height = PanelTopChipHeight,
                    fontSize = PanelTopChipFontSize,
                )
                PanelFilterChip(
                    selected = fg.fillDisplay,
                    onClick = { onFgChange(fg.copy(fillDisplay = true)) },
                    text = "自动",
                    height = PanelTopChipHeight,
                    fontSize = PanelTopChipFontSize,
                )
                (2..6).forEach { m ->
                    PanelFilterChip(
                        selected = !fg.fillDisplay && fg.multiplier == m,
                        onClick = { onFgChange(fg.copy(fillDisplay = false, multiplier = m)) },
                        text = "${m}×",
                        height = PanelTopChipHeight,
                        fontSize = PanelTopChipFontSize,
                    )
                }
                PanelFilterChip(
                    selected = !fg.performanceMode,
                    onClick = { onFgChange(fg.copy(performanceMode = false)) },
                    text = "着色器: 标准",
                    height = PanelTopChipHeight,
                    fontSize = PanelTopChipFontSize,
                )
                PanelFilterChip(
                    selected = fg.performanceMode,
                    onClick = { onFgChange(fg.copy(performanceMode = true)) },
                    text = "着色器: 性能",
                    height = PanelTopChipHeight,
                    fontSize = PanelTopChipFontSize,
                )
                PanelFilterChip(
                    selected = !fg.halfFlow,
                    onClick = { onFgChange(fg.copy(halfFlow = false)) },
                    text = "光流: 全分辨率",
                    height = PanelTopChipHeight,
                    fontSize = PanelTopChipFontSize,
                )
                PanelFilterChip(
                    selected = fg.halfFlow,
                    onClick = { onFgChange(fg.copy(halfFlow = true)) },
                    text = "光流: 半分辨率",
                    height = PanelTopChipHeight,
                    fontSize = PanelTopChipFontSize,
                )
            }

            Spacer(Modifier.weight(1f))

            Spacer(Modifier.weight(1f))

            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 10.dp)) {
                // [2026-12-29] 底部快捷栏：整条悬浮液态玻璃岛（RoundedCornerShape(32dp) + liquidGlassSurface），
                // 内部全部按钮去掉各自外边框，默认透明融于岛内，仅激活/按下显示柔和高亮。
                val actionPanelShape = RoundedCornerShape(32.dp)
                val actionGap = if (compactControls) 2.dp else 4.dp
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Row(
                        modifier = Modifier
                            .widthIn(max = 1040.dp)
                            .fillMaxWidth()
                            .liquidGlassSurface(
                                shape = actionPanelShape,
                                palette = palette,
                                borderWidth = 1.dp,
                                shadowElevation = palette.dockShadowElevation,
                            )
                            .horizontalScroll(rememberScrollState())
                            .padding(
                                horizontal = if (compactControls) 8.dp else 12.dp,
                                vertical = 6.dp,
                            ),
                        horizontalArrangement = Arrangement.spacedBy(actionGap),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PlayerActionChip(
                            text = "${"%.2g".format(state.speed)}×",
                            icon = Icons.Rounded.Speed,
                            onClick = { onOpenSheet(PlayerSheet.Speed) },
                            compact = compactControls,
                        )
                        // [2026-12-29] 本轮第 1 次修改：播放列表入口前移到播放模式之前
                        // [T06] 播放列表入口
                        PlayerActionChip(
                            text = "播放列表",
                            icon = Icons.Rounded.QueueMusic,
                            onClick = { onOpenSheet(PlayerSheet.Playlist) },
                            compact = compactControls,
                        )
                        // [2026-12-28] 播放模式改为弹出选项面板，不再循环切换
                        PlayerActionChip(
                            text = playbackMode.label,
                            icon = playbackModeIcon(playbackMode),
                            onClick = onOpenPlaybackMode,
                            compact = compactControls,
                        )
                        // 旋转入口
                        PlayerActionChip(
                            text = "旋转",
                            icon = Icons.Rounded.ScreenRotation,
                            onClick = onRotate,
                            compact = compactControls,
                        )
                        // [2026-12-28] 独立入口：跳过片头和片尾（任一开启时高亮）
                        PlayerActionChip(
                            text = "跳片头尾",
                            icon = Icons.Rounded.SkipNext,
                            onClick = onOpenSkipMarkers,
                            selected = skipMarkersActive,
                            compact = compactControls,
                        )
                        // [T09] 章节入口：仅在当前视频有章节时显示
                        if (state.chapters.isNotEmpty()) {
                            PlayerActionChip(
                                text = "章节",
                                icon = Icons.Rounded.FormatListNumbered,
                                onClick = { onOpenSheet(PlayerSheet.Chapters) },
                                compact = compactControls,
                            )
                        }
                        PlayerActionChip(
                            text = "字幕",
                            icon = Icons.Rounded.Subtitles,
                            onClick = { onOpenSheet(PlayerSheet.Subtitle) },
                            compact = compactControls,
                        )
                        PlayerActionChip(
                            text = "音轨",
                            icon = Icons.Rounded.Audiotrack,
                            onClick = { onOpenSheet(PlayerSheet.Audio) },
                            compact = compactControls,
                        )
                        // [2026-12-29] 画中画
                        PlayerActionChip(
                            text = "画中画",
                            icon = Icons.Rounded.PictureInPictureAlt,
                            onClick = onEnterPip,
                            compact = compactControls,
                        )
                        // [2026-12-28 P1] 截图按钮：点击直接保存到相册并提示结果
                        PlayerActionChip(
                            text = "截图",
                            icon = Icons.Rounded.PhotoCamera,
                            onClick = onScreenshot,
                            compact = compactControls,
                        )
                        // [2027-01-01 分享功能] 分享当前视频，固定在该行最右侧
                        PlayerActionChip(
                            text = "分享",
                            icon = Icons.Rounded.Share,
                            onClick = onShare,
                            compact = compactControls,
                        )
                    }
                }

                Spacer(Modifier.height(6.dp))
                // [2026-12-28 P1] 进度条缩短并居中，避免横跨整屏
                SeekBarRow(duration = state.duration, positionFlow = MpvController.positionFlow, onSeek = { onSeek(it) })
                // [2026-12-29] 主控三键已移至屏幕正中间；底部仅保留快捷操作栏 + 进度条，
                // 整体自然下沉贴近屏幕底部（不再被主控行顶住）。
            }
        }

        // [2026-12-29] 播放 / 上一集 / 下一集移到屏幕正中间：更大尺寸、更宽间距
        PrimaryPlaybackRow(
            paused = state.paused,
            hasPrevious = hasPrevious,
            hasNext = hasNext,
            onPrevious = onPrevious,
            onNext = onNext,
            onTogglePause = onTogglePause,
            compact = compactControls,
            modifier = Modifier.align(Alignment.Center),
        )

        // [2026-12-30] 防误触锁屏：ClearProminent 玻璃竖向胶囊，提高不透明度确保清晰；锁定态提示见锁屏遮罩中的冰蓝指示
        val lockShape = RoundedCornerShape(28.dp)
        val lockInteraction = remember { MutableInteractionSource() }
        Box(
            Modifier
                .align(Alignment.CenterEnd)
                .offset(y = if (layout.isCompactWidth) 132.dp else 0.dp)
                .padding(end = if (compactControls) 12.dp else 18.dp)
                .size(width = if (compactControls) 64.dp else 72.dp, height = if (compactControls) 72.dp else 80.dp)
                .liquidGlassPressScale(lockInteraction)
                .liquidGlassSurface(
                    shape = lockShape,
                    palette = prominentPalette,
                    borderWidth = 1.dp,
                    shadowElevation = 5.dp,
                )
                .clickable(
                    interactionSource = lockInteraction,
                    indication = null,
                    onClick = onToggleLock,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    Icons.Rounded.Lock,
                    contentDescription = "防误触锁屏",
                    tint = Color.White,
                    modifier = Modifier.size(if (compactControls) 26.dp else 29.dp),
                )
                Spacer(Modifier.size(4.dp))
                Text(
                    "防误触锁屏",
                    color = Color.White.copy(alpha = 0.92f),
                    fontSize = if (compactControls) 10.sp else 11.sp,
                    lineHeight = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * [2026-12-30] 底部悬浮玻璃岛内嵌无边框按钮：
 * 默认完全透明融于玻璃岛内，激活态仅使用柔和单色中性胶囊（White 0.16f），不再使用着色胶囊；
 * 每个按钮触控高度 ≥44dp，轻按 0.92f 缩放反馈（遵循系统减少动态效果）。
 */
@Composable
private fun PlayerActionChip(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    compact: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(50)
    Row(
        modifier = modifier
            .heightIn(min = 44.dp)
            .liquidGlassPressScale(interaction)
            .clip(shape)
            // [2026-12-30] 青春毛玻璃胶囊：每个可点按钮具备清晰胶囊轮廓与高光边
            .background(Color.White.copy(alpha = if (selected) 0.18f else 0.06f), shape)
            .border(
                width = 1.dp,
                color = Color.White.copy(alpha = if (selected) 0.34f else 0.14f),
                shape = shape,
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = if (compact) 9.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon,
            contentDescription = text,
            tint = if (selected) Color.White else Color.White.copy(alpha = 0.86f),
            modifier = Modifier.size(if (compact) 19.dp else 21.dp),
        )
        Spacer(Modifier.size(if (compact) 4.dp else 5.dp))
        Text(
            text,
            color = if (selected) Color.White else Color.White.copy(alpha = 0.90f),
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            fontSize = if (compact) 12.sp else 13.sp,
            maxLines = 1,
        )
    }
}

@Composable
private fun CircleIconButton(
    size: Dp = 40.dp,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val palette = rememberLiquidGlassPalette(player = true, playerVariant = PlayerGlassVariant.Clear)
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier
            .size(size)
            .liquidGlassPressScale(interaction)
            .liquidGlassCircle(palette = palette, shadowElevation = 2.dp)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

/**
 * [2026-12-30] 屏幕正中间的主控三键：播放/暂停与上一集/下一集。
 * 按要求将 3 个按钮按原尺寸（播放 68dp / 切集 48dp）放大至 3 倍；同时用 ClearProminent 玻璃提高不透明度。
 * 在手机等窄屏上按可用宽度自动收敛比例，避免溢出或遮挡，仍保持尽可能大的可见尺寸。
 */
@Composable
private fun PrimaryPlaybackRow(
    paused: Boolean,
    hasPrevious: Boolean,
    hasNext: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onTogglePause: () -> Unit,
    compact: Boolean = false,
    modifier: Modifier = Modifier,
) {
    // [2026-12-30] 提高不透明度的 ClearProminent 玻璃，按钮在亮/暗视频上都清晰可见
    val palette = rememberLiquidGlassPalette(
        player = true,
        playerVariant = PlayerGlassVariant.ClearProminent,
    )
    val baseMain = 68.dp
    val baseSide = 48.dp
    val baseGap = if (compact) 12.dp else 16.dp
    // 非紧凑/平板保留左右锁屏按钮安全区，避免放大后与右侧防误触锁屏按钮重叠
    val reserveSide = if (compact) 8.dp else 100.dp
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val available = (maxWidth - reserveSide * 2).coerceAtLeast(1.dp)
        val baseTotal = baseSide * 2 + baseMain + baseGap * 2
        val scale = (available / baseTotal).coerceIn(1f, 3f)
        val mainSize = baseMain * scale
        val sideSize = baseSide * scale
        val gap = baseGap * scale
        val mainIcon = 36.dp * scale
        val sideIcon = 24.dp * scale
        val prevInteraction = remember { MutableInteractionSource() }
        val playInteraction = remember { MutableInteractionSource() }
        val nextInteraction = remember { MutableInteractionSource() }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(sideSize)
                    .liquidGlassPressScale(prevInteraction)
                    .liquidGlassCircle(palette = palette, shadowElevation = 4.dp)
                    .clickable(
                        interactionSource = prevInteraction,
                        indication = null,
                        enabled = hasPrevious,
                        onClick = onPrevious,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.SkipPrevious,
                    contentDescription = "上一集",
                    tint = Color.White.copy(alpha = if (hasPrevious) 0.95f else 0.3f),
                    modifier = Modifier.size(sideIcon),
                )
            }
            Spacer(Modifier.size(gap))
            Box(
                Modifier
                    .size(mainSize)
                    .liquidGlassPressScale(playInteraction)
                    .liquidGlassCircle(palette = palette, shadowElevation = 6.dp, borderWidth = 1.dp)
                    .clickable(
                        interactionSource = playInteraction,
                        indication = null,
                        onClick = onTogglePause,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                    contentDescription = if (paused) "播放" else "暂停",
                    tint = Color.White,
                    modifier = Modifier.size(mainIcon),
                )
            }
            Spacer(Modifier.size(gap))
            Box(
                Modifier
                    .size(sideSize)
                    .liquidGlassPressScale(nextInteraction)
                    .liquidGlassCircle(palette = palette, shadowElevation = 4.dp)
                    .clickable(
                        interactionSource = nextInteraction,
                        indication = null,
                        enabled = hasNext,
                        onClick = onNext,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.SkipNext,
                    contentDescription = "下一集",
                    tint = Color.White.copy(alpha = if (hasNext) 0.95f else 0.3f),
                    modifier = Modifier.size(sideIcon),
                )
            }
        }
    }
}

/**
 * [2026-12-28 P1] 缩短的进度条行：左右留白 + 最大宽度 720dp 居中，
 * 时间标签与进度条一起居中，整体更紧凑。
 */
@Composable
private fun SeekBarRow(
    duration: Double,
    positionFlow: StateFlow<Double>,
    onSeek: (Double) -> Unit,
) {
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableStateOf(0f) }
    // [2027-01-01 P0-2] 仅进度条/当前时间订阅轻量 positionFlow，按可见性 5Hz/1Hz 更新
    val position by positionFlow.collectAsStateWithLifecycle()
    val fraction = when {
        dragging -> dragFraction
        duration > 0 -> (position / duration).toFloat().coerceIn(0f, 1f)
        else -> 0f
    }
    val current = if (dragging) dragFraction.toDouble() * duration else position
    val palette = rememberLiquidGlassPalette(player = true)
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Row(
            Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 720.dp)
                .height(44.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                formatTime(current),
                color = Color.White,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
            )
            Spacer(Modifier.size(10.dp))
            BoxWithConstraints(
                Modifier
                    .weight(1f)
                    .height(36.dp)
                    .padding(horizontal = 4.dp)
                    .pointerInput(duration) {
                        detectHorizontalDragGestures(
                            onDragStart = { offset ->
                                dragging = true
                                dragFraction = (offset.x / size.width.toFloat())
                                    .coerceIn(0f, 1f)
                            },
                            onDragEnd = {
                                dragging = false
                                onSeek(dragFraction.toDouble() * duration)
                            },
                            onDragCancel = { dragging = false },
                        ) { change, _ ->
                            change.consume()
                            dragFraction = (change.position.x / size.width.toFloat())
                                .coerceIn(0f, 1f)
                        }
                    }
                    .pointerInput(duration) {
                        detectTapGestures { offset ->
                            val f = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                            onSeek(f.toDouble() * duration)
                        }
                    },
            ) {
                val thumbSize = 14.dp
                val trackWidth = maxWidth
                // [2026-12-29] 纤细圆润滑轨：柔和玻璃底轨 + 冰蓝到浅青活跃渐变 + 微光白色圆点
                Box(
                    Modifier
                        .align(Alignment.CenterStart)
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.18f))
                        .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(50)),
                )
                Box(
                    Modifier
                        .align(Alignment.CenterStart)
                        .fillMaxWidth(fraction)
                        .height(5.dp)
                        .clip(RoundedCornerShape(50))
                        .background(
                            Brush.horizontalGradient(
                                listOf(palette.activeBase, Color(0xFF8FE6FF)),
                            ),
                        ),
                )
                Box(
                    Modifier
                        .align(Alignment.CenterStart)
                        .offset(x = (trackWidth - thumbSize) * fraction)
                        .size(thumbSize)
                        .clip(CircleShape)
                        .background(Color.White)
                        .border(2.dp, Color.White.copy(alpha = 0.45f), CircleShape)
                        .border(0.75.dp, palette.activeBase.copy(alpha = 0.55f), CircleShape),
                )
            }
            Spacer(Modifier.size(10.dp))
            Text(
                formatTime(duration),
                color = Color.White,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
            )
        }
    }
}

@Composable
private fun PlayerSidePanel(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    // Render in the Activity window instead of a Dialog. A Dialog has its
    // own Window whose bounds can lag behind a forced orientation change;
    // that made the right-half panel measure against stale portrait size and
    // clipped the text after rotating to landscape.
    val layout = rememberWindowLayout()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // [2026-12-29 手机适配] 竖屏 92% 宽；横屏 min(72%, 420dp)；平板/宽屏保持 50%
        val panelWidth = when {
            layout.isCompactWidth -> maxWidth * 0.92f
            layout.isShortHeight -> minOf(maxWidth * 0.72f, 420.dp)
            else -> maxWidth * 0.5f
        }
        BackHandler { onDismiss() }
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.46f))
                .clickable(onClick = onDismiss),
        )
        // [2027-01-01] 侧边面板（速度/字幕/音轨/更多/播放列表等）提高至接近不透明，
        // 避免下方视频内容干扰阅读；保留 24dp 圆角与清晰 1dp 高光边。
        val basePlayerPalette = rememberLiquidGlassPalette(
            player = true,
            playerVariant = PlayerGlassVariant.Regular,
        )
        val playerPalette = basePlayerPalette.copy(
            glassTop = Color(0xFF1B2437).copy(alpha = 0.97f),
            glassBottom = Color(0xFF0F1522).copy(alpha = 0.98f),
            borderTop = Color.White,
            borderTopAlpha = 0.34f,
            borderBottom = Color.White.copy(alpha = 0.10f),
            shadowColor = Color.Black.copy(alpha = 0.58f),
        )
        val panelScheme = darkColorScheme(
            primary = playerPalette.activeBase,
            onPrimary = playerPalette.onActive,
            primaryContainer = playerPalette.activeBottom,
            onPrimaryContainer = Color.White,
            surface = Color(0xFF0E121A),
            onSurface = Color.White,
            surfaceVariant = Color(0xFF1D2433),
            onSurfaceVariant = Color.White.copy(alpha = 0.78f),
        )
        val panelShape = RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp)
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .width(panelWidth)
                .liquidGlassSurface(
                    shape = panelShape,
                    palette = playerPalette,
                    borderWidth = 1.dp,
                    shadowElevation = 12.dp,
                ),
        ) {
            MaterialTheme(colorScheme = panelScheme) {
                CompositionLocalProvider(LocalContentColor provides Color.White) {
                    Column(Modifier.fillMaxSize().systemBarsPadding()) {
                        content()
                    }
                }
            }
        }
    }
}

private fun formatSpeedNumber(value: Double): String =
    String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SpeedSheet(current: Double, onPick: (Double) -> Unit) {
    val speeds = listOf(0.5, 0.75, 1.0, 1.25, 1.5, 1.75, 2.0, 2.5, 3.0)
    val minSpeed = MpvController.MIN_PLAYBACK_SPEED
    val maxSpeed = MpvController.MAX_PLAYBACK_SPEED
    var customText by remember(current) { mutableStateOf(formatSpeedNumber(current)) }
    val parsed = customText.trim().toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 }
    val clamped = parsed?.coerceIn(minSpeed, maxSpeed)
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
    ) {
        Text("播放速度", style = MaterialTheme.typography.titleMedium, color = Color.White)
        Spacer(Modifier.height(10.dp))
        // [2027-01-01] 每个速度选项单独占一整行大胶囊，面板更饱满、更易点击
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            speeds.forEach { s ->
                val selected = kotlin.math.abs(current - s) < 0.01
                PanelWideCapsule(
                    text = "${"%.2g".format(s)}×",
                    onClick = { onPick(s) },
                    modifier = Modifier.fillMaxWidth(),
                    selected = selected,
                    accentSelected = selected,
                    minHeight = 56.dp,
                    fontSize = 16.sp,
                )
            }
        }
        // [2026-12-29] 自定义速度：输入倍率并显示可调上下限，超范围自动取边界
        Spacer(Modifier.height(16.dp))
        Text("自定义速度", style = MaterialTheme.typography.titleSmall, color = Color.White)
        Spacer(Modifier.height(6.dp))
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = customText,
                onValueChange = { raw ->
                    var seenDot = false
                    customText = raw.filter { ch ->
                        when {
                            ch.isDigit() -> true
                            ch == '.' && !seenDot -> {
                                seenDot = true
                                true
                            }
                            else -> false
                        }
                    }.take(6)
                },
                modifier = Modifier.weight(1f),
                singleLine = true,
                label = { Text("倍率") },
                suffix = { Text("×") },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(
                    onDone = { clamped?.let(onPick) },
                ),
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    color = Color.White,
                    fontFamily = FontFamily.Monospace,
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedContainerColor = Color.White.copy(alpha = 0.08f),
                    unfocusedContainerColor = Color.White.copy(alpha = 0.06f),
                    focusedBorderColor = Color(0xFF66FFF2),
                    unfocusedBorderColor = Color.White.copy(alpha = 0.30f),
                    focusedLabelColor = Color(0xFF66FFF2),
                    unfocusedLabelColor = Color.White.copy(alpha = 0.72f),
                    cursorColor = Color.White,
                    focusedSuffixColor = Color.White,
                    unfocusedSuffixColor = Color.White.copy(alpha = 0.8f),
                ),
            )
            Button(
                onClick = { clamped?.let(onPick) },
                enabled = clamped != null,
            ) {
                Text("应用")
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "可调范围：${formatSpeedNumber(minSpeed)}× ~ ${formatSpeedNumber(maxSpeed)}×" +
                "（超出范围会自动限制到上下限）",
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.72f),
        )
        if (parsed != null && clamped != null && kotlin.math.abs(parsed - clamped) > 0.0001) {
            Spacer(Modifier.height(2.dp))
            Text(
                "输入 ${formatSpeedNumber(parsed)}× 超出范围，应用时将使用 ${formatSpeedNumber(clamped)}×",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFFFFD180),
            )
        }
    }
}

/**
 * [2026-12-28] 播放模式选择面板：点击播放模式按钮后弹出，不再循环切换。
 * 每个选项同时展示模式名称与行为说明，选择后立即保存并关闭面板。
 */
@Composable
private fun PlaybackModeSheet(
    current: PlaybackMode,
    onPick: (PlaybackMode) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(16.dp)) {
        Text("播放模式", style = MaterialTheme.typography.titleMedium, color = Color.White)
        Spacer(Modifier.height(4.dp))
        Text(
            "选择当前视频播放结束或切换下一集时使用的方式",
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.72f),
        )
        Spacer(Modifier.height(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PlaybackMode.entries.forEach { mode ->
                val description = when (mode) {
                    PlaybackMode.SINGLE_LOOP -> "当前视频循环播放"
                    PlaybackMode.SHUFFLE -> "随机切换到其它视频"
                    PlaybackMode.SEQUENTIAL -> "按顺序播放，播完停止"
                    PlaybackMode.LIST_LOOP -> "列表播完后从头循环"
                }
                val selectedMode = mode == current
                PanelWideCapsule(
                    text = "${mode.label} · $description",
                    onClick = { onPick(mode) },
                    modifier = Modifier.fillMaxWidth(),
                    selected = selectedMode,
                    accentSelected = selectedMode,
                    minHeight = 56.dp,
                    fontSize = PanelToolbarChipFontSize,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SubtitleSheet(
    state: PlayerState,
    onPick: (String) -> Unit,
    onDelayChange: (Double) -> Unit,
    onFontSizeChange: (Double) -> Unit,
    onLoadLocalSubtitle: () -> Unit,
    onSubPosChange: (Int) -> Unit,
    onSubPosReset: () -> Unit,
    onCodepagePick: (String) -> Unit,
    onSecondaryPick: (String) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(16.dp).verticalScroll(rememberScrollState())) {
        Text(
            "字幕",
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
        )
        Spacer(Modifier.height(10.dp))

        // 延迟
        Text("延迟", style = MaterialTheme.typography.labelLarge, color = Color.White)
        Spacer(Modifier.height(4.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PanelFilterChip(
                selected = false,
                onClick = { onDelayChange(-0.5) },
                text = "-0.5s",
            )
            PanelValueCapsule("%+.1fs".format(state.subDelay), bold = true)
            PanelFilterChip(
                selected = false,
                onClick = { onDelayChange(0.5) },
                text = "+0.5s",
            )
            PanelFilterChip(
                selected = false,
                onClick = { onDelayChange(-state.subDelay) },
                text = "归零",
            )
        }
        Spacer(Modifier.height(10.dp))

        // 字号
        Text("字号", style = MaterialTheme.typography.labelLarge, color = Color.White)
        Spacer(Modifier.height(4.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PanelFilterChip(
                selected = false,
                onClick = { onFontSizeChange(-4.0) },
                text = "A-",
            )
            PanelValueCapsule(state.subFontSize.roundToInt().toString(), bold = true)
            PanelFilterChip(
                selected = false,
                onClick = { onFontSizeChange(4.0) },
                text = "A+",
            )
        }
        Spacer(Modifier.height(10.dp))

        // 字幕位置：上移 -5 / 下移 +5 / 重置 100（持久化）
        Text("位置", style = MaterialTheme.typography.labelLarge, color = Color.White)
        Spacer(Modifier.height(4.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PanelFilterChip(
                selected = false,
                onClick = { onSubPosChange(-5) },
                text = "上移",
            )
            PanelValueCapsule(state.subPos.toString(), bold = true)
            PanelFilterChip(
                selected = false,
                onClick = { onSubPosChange(5) },
                text = "下移",
            )
            PanelFilterChip(
                selected = false,
                onClick = onSubPosReset,
                text = "重置",
            )
        }
        Spacer(Modifier.height(10.dp))

        // 字幕编码
        Text("字幕编码", style = MaterialTheme.typography.labelLarge, color = Color.White)
        Spacer(Modifier.height(4.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(
                "auto" to "自动",
                "utf-8" to "UTF-8",
                "gb18030" to "GB18030",
                "gbk" to "GBK",
                "big5" to "Big5",
            ).forEach { (code, label) ->
                PanelFilterChip(
                    selected = state.subCodepage.equals(code, ignoreCase = true),
                    onClick = { onCodepagePick(code) },
                    text = label,
                )
            }
        }
        Spacer(Modifier.height(12.dp))

        // 字幕轨道（全部为清晰胶囊）
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (state.subtitles.isEmpty()) {
                PanelValueCapsule("未发现字幕轨道")
            }
            state.subtitles.forEach { t ->
                TrackRow(
                    buildString {
                        append(t.title)
                        if (t.lang.isNotBlank()) append(" [${t.lang}]")
                        if (t.external) append(" · 外挂")
                    },
                    state.activeSubId == t.id,
                ) { onPick(t.id) }
            }
        }

        // 次字幕
        Spacer(Modifier.height(12.dp))
        Text("次字幕", style = MaterialTheme.typography.labelLarge, color = Color.White)
        Spacer(Modifier.height(4.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TrackRow("无", state.secondarySubId == "no") { onSecondaryPick("no") }
            state.subtitles.forEach { t ->
                TrackRow(
                    buildString {
                        append("次字幕：${t.title}")
                        if (t.lang.isNotBlank()) append(" [${t.lang}]")
                        if (t.external) append(" · 外挂")
                    },
                    state.secondarySubId == t.id,
                ) { onSecondaryPick(t.id) }
            }
        }

        // [2027-01-01] 底部并排放置「关闭字幕」与「加载本地字幕」两个大胶囊按钮
        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PanelWideCapsule(
                text = "关闭字幕",
                onClick = { onPick("no") },
                modifier = Modifier.weight(1f),
                selected = state.activeSubId == "no",
                minHeight = 58.dp,
                fontSize = 15.sp,
            )
            PanelWideCapsule(
                text = "加载本地字幕",
                onClick = onLoadLocalSubtitle,
                modifier = Modifier.weight(1f),
                accentSelected = true,
                minHeight = 58.dp,
                fontSize = 15.sp,
            )
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun AudioSheet(
    state: PlayerState,
    onPick: (String) -> Unit,
    onLoadExternalAudio: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(16.dp).verticalScroll(rememberScrollState())) {
        Text(
            "音轨",
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
        )
        Spacer(Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (state.audios.isEmpty()) {
                PanelValueCapsule("没有可切换的音轨")
            }
            state.audios.forEach { t ->
                TrackRow(
                    buildString {
                        append(t.title)
                        if (t.lang.isNotBlank()) append(" [${t.lang}]")
                    },
                    state.activeAudioId == t.id,
                ) { onPick(t.id) }
            }
        }
        // [2027-01-01] 加载音轨移至底部并放大为显眼胶囊
        Spacer(Modifier.height(14.dp))
        PanelWideCapsule(
            text = "加载音轨",
            onClick = onLoadExternalAudio,
            modifier = Modifier.fillMaxWidth(),
            accentSelected = true,
            minHeight = 58.dp,
            fontSize = 15.sp,
        )
        Spacer(Modifier.height(10.dp))
    }
}

// [T08][2027-01-01 优化 11] content:// 复制到 cacheDir 临时文件：限制大小、可取消，并清理 24h 前旧缓存
private suspend fun resolveExternalMediaPath(
    context: Context,
    uri: Uri,
    maxBytes: Long,
): String? {
    if (uri.scheme == "file") return uri.path
    return withContext(Dispatchers.IO) {
        val outHolder = arrayOfNulls<File>(1)
        try {
            val resolver = context.contentResolver
            runCatching {
                resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            var display = uri.lastPathSegment.orEmpty()
            runCatching {
                resolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val idx = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                            if (idx >= 0) cursor.getString(idx)?.let { if (it.isNotBlank()) display = it }
                        }
                    }
            }
            val safe = display.replace(Regex("[^A-Za-z0-9._-]"), "_").takeLast(80)
                .ifBlank { "external_media" }
            val dir = File(context.cacheDir, "external_media").apply { mkdirs() }
            val cutoff = System.currentTimeMillis() - 24L * 60L * 60L * 1000L
            runCatching {
                dir.listFiles()?.forEach { f ->
                    if (f.isFile && f.lastModified() < cutoff) f.delete()
                }
            }
            val out = File(dir, "${System.currentTimeMillis()}_$safe")
            outHolder[0] = out
            val input = resolver.openInputStream(uri) ?: return@withContext null
            var total = 0L
            input.use { src ->
                out.outputStream().use { dst ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        ensureActive()
                        val n = src.read(buf)
                        if (n <= 0) break
                        total += n
                        if (total > maxBytes) error("文件超过大小上限")
                        dst.write(buf, 0, n)
                    }
                }
            }
            out.absolutePath
        } catch (t: Throwable) {
            runCatching { outHolder[0]?.delete() }
            null
        }
    }
}

@Composable
private fun TrackRow(label: String, active: Boolean, onClick: () -> Unit) {
    // [2027-01-01] 轨道/章节项统一为大号胶囊边框，边界清晰且触控热区充足
    PanelWideCapsule(
        text = label,
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        selected = active,
        accentSelected = active,
        minHeight = 54.dp,
        fontSize = 14.sp,
        centerText = false,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MoreSheet(
    state: PlayerState,
    fg: FrameGenConfig,
    mpvNativeInterpolation: Boolean,
    fpsOverlayEnabled: Boolean,
    performanceFlow: StateFlow<PlayerPerformance>,
    refreshRate: Double,
    sleepTimerMode: String,
    sleepRemainingSec: Int,
    onFpsOverlayToggle: (Boolean) -> Unit,
    onFgChange: (FrameGenConfig) -> Unit,
    onMpvNativeChange: (Boolean) -> Unit,
    onAspectMode: (String) -> Unit,
    onVolumeGain: (Int) -> Unit,
    onSleepTimer: (String) -> Unit,
    onSetAbA: () -> Unit,
    onSetAbB: () -> Unit,
    onClearAb: () -> Unit,
    onFramePrev: () -> Unit,
    onFrameNext: () -> Unit,
) {
    val perf by performanceFlow.collectAsStateWithLifecycle()
    val presentFps = computePresentFps(state.containerFps, state.lsfgActive, fg, refreshRate, perf)
    Column(Modifier.fillMaxWidth().padding(16.dp).verticalScroll(rememberScrollState())) {
        // [2026-12-28 P1] 常用交互设置优先展示，只读的「播放信息」整体移至面板底部。
        // [T07] 画面比例切换
        Text("画面比例", style = MaterialTheme.typography.titleMedium, color = Color.White)
        Spacer(Modifier.height(4.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            listOf(
                "fit" to "适应",
                "fill" to "填充",
                "stretch" to "拉伸",
                "16:9" to "16:9",
                "4:3" to "4:3",
            ).forEach { (mode, label) ->
                PanelFilterChip(
                    selected = state.aspectMode == mode,
                    onClick = { onAspectMode(mode) },
                    text = label,
                )
            }
        }

        // [T09] 软件音量增益 100~200%
        Spacer(Modifier.height(16.dp))
        Text("软件音量增益", style = MaterialTheme.typography.titleMedium, color = Color.White)
        Spacer(Modifier.height(4.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            listOf(100, 125, 150, 175, 200).forEach { pct ->
                PanelFilterChip(
                    selected = kotlin.math.abs(state.volume - pct) < 0.5,
                    onClick = { onVolumeGain(pct) },
                    text = "$pct%",
                )
            }
        }

        // [T09] 定时关闭
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "定时关闭",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                modifier = Modifier.weight(1f),
            )
            if (sleepRemainingSec > 0) {
                Text(
                    "剩余 ${sleepRemainingSec / 60}:${(sleepRemainingSec % 60).toString().padStart(2, '0')}",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFF9CF1F0),
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            listOf(
                "off" to "关闭",
                "15" to "15 分钟",
                "30" to "30 分钟",
                "60" to "60 分钟",
                "eof" to "播完本集",
            ).forEach { (mode, label) ->
                PanelFilterChip(
                    selected = sleepTimerMode == mode,
                    onClick = { onSleepTimer(mode) },
                    text = label,
                )
            }
        }

        // [T09] A-B 循环与逐帧
        Spacer(Modifier.height(16.dp))
        Text("A-B 循环与逐帧", style = MaterialTheme.typography.titleMedium, color = Color.White)
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "A: ${state.abLoopA?.let { formatTime(it) } ?: "未设置"}  B: ${state.abLoopB?.let { formatTime(it) } ?: "未设置"}",
                style = MaterialTheme.typography.labelMedium,
                color = Color(0xFFD0D8D8),
                modifier = Modifier.weight(1f),
            )
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            PanelFilterChip(
                selected = state.abLoopA != null,
                onClick = onSetAbA,
                text = "设 A",
            )
            PanelFilterChip(
                selected = state.abLoopB != null,
                onClick = onSetAbB,
                text = "设 B",
            )
            PanelFilterChip(
                selected = false,
                onClick = onClearAb,
                text = "清除 AB",
            )
            PanelFilterChip(
                selected = false,
                onClick = onFramePrev,
                text = "上一帧",
            )
            PanelFilterChip(
                selected = false,
                onClick = onFrameNext,
                text = "下一帧",
            )
        }

        Spacer(Modifier.height(16.dp))
        Text("Frayxel 插帧", style = MaterialTheme.typography.titleMedium, color = Color.White)
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("启用", modifier = Modifier.weight(1f), color = Color.White)
            Switch(
                checked = fg.enabled,
                onCheckedChange = { onFgChange(fg.copy(enabled = it)) },
            )
        }
        // [2026-12-29 S4] 无伪影（mpv 原生插值）与 FXFG 互斥
        Spacer(Modifier.height(6.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            PanelFilterChip(
                selected = mpvNativeInterpolation,
                onClick = { onMpvNativeChange(!mpvNativeInterpolation) },
                text = "无伪影（mpv原生）",
            )
        }
        Text(
            "关闭 FXFG 后启用 mpv display-resample 原生插值：无撕裂无鬼影、省电，适合窗户/栅栏多的片源；与 FXFG 互斥。",
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.72f),
        )
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("实时信息胶囊（帧率/电量/时间）", modifier = Modifier.weight(1f), color = Color.White)
            Switch(
                checked = fpsOverlayEnabled,
                onCheckedChange = onFpsOverlayToggle,
            )
        }
        if (fg.enabled) {
            Spacer(Modifier.height(8.dp))
            Text("输出倍率", style = MaterialTheme.typography.labelLarge, color = Color.White)
            Spacer(Modifier.height(4.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                PanelFilterChip(
                    selected = fg.fillDisplay,
                    onClick = { onFgChange(fg.copy(fillDisplay = true)) },
                    text = "自动",
                )
                (2..6).forEach { m ->
                    PanelFilterChip(
                        selected = !fg.fillDisplay && fg.multiplier == m,
                        onClick = {
                            onFgChange(fg.copy(fillDisplay = false, multiplier = m))
                        },
                        text = "${m}×",
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text("着色器变体", style = MaterialTheme.typography.labelLarge, color = Color.White)
            Spacer(Modifier.height(4.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                PanelFilterChip(
                    selected = !fg.performanceMode,
                    onClick = { onFgChange(fg.copy(performanceMode = false)) },
                    text = "标准",
                )
                PanelFilterChip(
                    selected = fg.performanceMode,
                    onClick = { onFgChange(fg.copy(performanceMode = true)) },
                    text = "性能",
                )
            }
            Spacer(Modifier.height(8.dp))
            Text("光流分辨率", style = MaterialTheme.typography.labelLarge, color = Color.White)
            Spacer(Modifier.height(4.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                PanelFilterChip(
                    selected = !fg.halfFlow,
                    onClick = { onFgChange(fg.copy(halfFlow = false)) },
                    text = "全分辨率",
                )
                PanelFilterChip(
                    selected = fg.halfFlow,
                    onClick = { onFgChange(fg.copy(halfFlow = true)) },
                    text = "半分辨率",
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("宽域运动（FXRT_WIDE_MOTION）", modifier = Modifier.weight(1f), color = Color.White)
                Switch(
                    checked = fg.wideMotion,
                    onCheckedChange = { onFgChange(fg.copy(wideMotion = it)) },
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("GPU 计时（FXRT_TIMING）", modifier = Modifier.weight(1f), color = Color.White)
                Switch(
                    checked = fg.gpuTiming,
                    onCheckedChange = { onFgChange(fg.copy(gpuTiming = it)) },
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("直通对比（Bypass）", modifier = Modifier.weight(1f), color = Color.White)
                Switch(
                    checked = fg.bypass,
                    onCheckedChange = { onFgChange(fg.copy(bypass = it)) },
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("温控降级（严重过热时）", modifier = Modifier.weight(1f), color = Color.White)
                Switch(
                    checked = fg.thermalThrottleEnabled,
                    onCheckedChange = { onFgChange(fg.copy(thermalThrottleEnabled = it)) },
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                if (mpvNativeInterpolation && !fg.enabled) {
                    "当前使用无伪影（mpv原生）：mpv display-resample 插值运行中，FXFG 已关闭。"
                } else if (state.lsfgActive) {
                    "Frayxel 已运行：实际倍率 ${state.lsfgMultiplier}×，" +
                        "${if (fg.halfFlow) "半" else "全"}分辨率光流，" +
                        "${if (fg.performanceMode) "性能" else "标准"}着色器。"
                } else if (fg.fillDisplay) {
                    "自动补满：按源帧率和屏幕刷新率选择 2×~6×。"
                } else {
                    "固定按源帧率 ×${fg.multiplier} 生成，实际倍率不超过屏幕刷新率。"
                },
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.78f),
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "宽域运动开启长距离搜索；GPU 计时在播放信息中显示光流/融合耗时。" +
                    "切换帧生成参数会重新初始化 FXFG。",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.78f),
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "高分辨率片源建议优先使用 2× + 全分辨率 + 标准着色器；" +
                    "高倍率可能因原生库算法限制出现残影。",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFFFFD180),
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "窗户/栅栏高速移动撕裂明显时：建议 2× + 标准 + 全分辨率 + 宽域运动，或切至无伪影（mpv原生）。",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFFFFD180),
            )
        }
        Spacer(Modifier.height(10.dp))
        val context = LocalContext.current
        PanelWideCapsule(
            text = "导出 / 分享运行日志",
            onClick = {
                val report = com.bbfg.player.util.DiagLog.exportShareReport(context)
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "FXFG Player 运行日志")
                    putExtra(Intent.EXTRA_TEXT, report)
                }
                context.startActivity(
                    Intent.createChooser(intent, "分享运行日志"),
                )
            },
            modifier = Modifier.fillMaxWidth(),
            minHeight = 54.dp,
            fontSize = 15.sp,
        )

        // [2026-12-28 P1] 只读「播放信息」整体移至面板最底部
        Spacer(Modifier.height(18.dp))
        Text("播放信息", style = MaterialTheme.typography.titleMedium, color = Color.White)
        Spacer(Modifier.height(8.dp))
        InfoLine("分辨率", if (state.videoWidth > 0) "${state.videoWidth}×${state.videoHeight}" else "—")
        InfoLine("源帧率", if (state.containerFps > 0) "%.2f fps".format(state.containerFps) else "—")
        InfoLine("解码估计帧率", if (perf.estimatedFps > 0) "%.2f fps".format(perf.estimatedFps) else "—")
        InfoLine("mpv 显示帧率", if (perf.displayFps > 0) "%.2f fps".format(perf.displayFps) else "—")
        InfoLine(
            "估算显示帧率",
            if (perf.estimatedDisplayFps > 0) "%.2f fps".format(perf.estimatedDisplayFps) else "—",
        )
        InfoLine("手机刷新率", if (refreshRate > 0) "%.2f Hz".format(refreshRate) else "—")
        InfoLine(
            "FXFG 状态",
            when {
                state.lsfgActive && state.lsfgThermalThrottled ->
                    "运行中 ${state.lsfgMultiplier}× · 温控降级中"
                state.lsfgActive -> "运行中 ${state.lsfgMultiplier}×"
                state.lsfgStarting -> "初始化中…"
                state.lsfgAutoPassthrough -> "自动直通（源帧率已接近刷新率）"
                state.lsfgError != null -> "未启用（直通）"
                else -> "关闭"
            },
        )
        if (state.lsfgThermalThrottled) {
            InfoLine("温控降级", "已开启（性能着色器 + 半分辨率光流，最高 2×）")
        }
        if (state.lsfgActive) {
            InfoLine("FXFG 输入帧率", "%.2f fps".format(perf.lsfgInputFps))
            InfoLine("FXFG 生成帧率", "%.2f fps".format(perf.lsfgGeneratedFps))
            InfoLine("FXFG 输出帧率", "%.2f fps".format(perf.lsfgOutputFps))
            InfoLine("FXFG 平均延迟", "%.2f ms".format(perf.lsfgLatencyMs))
            if (perf.lsfgFlowMs > 0.0 || perf.lsfgFusionMs > 0.0) {
                InfoLine("GPU 光流耗时", "%.2f ms".format(perf.lsfgFlowMs))
                InfoLine("GPU 融合耗时", "%.2f ms".format(perf.lsfgFusionMs))
            }
        } else {
            InfoLine("呈现帧率（估算）", if (presentFps > 0) "%.2f fps".format(presentFps) else "—")
        }
        InfoLine("解码丢帧", perf.droppedFrames.toString())
        InfoLine("渲染丢帧", perf.voDropFrames.toString())
        InfoLine("错时帧", perf.mistimedFrames.toString())
        InfoLine("速度", "%.2g×".format(state.speed))
        Spacer(Modifier.height(6.dp))
        Text(
            if (state.lsfgActive) {
                "FXFG 帧数来自 native 呈现计数：输入/生成/输出分别统计真实帧与插值帧。" +
                    "系统合成刷新率只表示屏幕刷新，不代表生成帧数。"
            } else if (state.lsfgAutoPassthrough) {
                "自动模式：源帧率已经接近屏幕刷新率，无需插帧，已自动直通以节省 GPU。" +
                    "需要强制插帧可改为固定倍率。"
            } else {
                "当前未运行真实 FXFG，显示为直通或 mpv 估算值。" +
                    "请先启用插帧并确认 FXFG 原生库已加载。"
            },
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.78f),
        )
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(
            label,
            color = Color.White.copy(alpha = 0.78f),
            modifier = Modifier.weight(1f),
        )
        Text(
            value,
            color = Color.White,
            modifier = Modifier.weight(1.2f),
            textAlign = TextAlign.End,
        )
    }
}

// [PATCH-06] 固定四向 90° 循环：横屏 -> 竖屏 -> 反向横屏 -> 反向竖屏 -> 横屏
private val ORIENTATION_CYCLE_90 = intArrayOf(
    ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE,
    ActivityInfo.SCREEN_ORIENTATION_PORTRAIT,
    ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE,
    ActivityInfo.SCREEN_ORIENTATION_REVERSE_PORTRAIT,
)

private fun currentDisplayRotation(context: Context): Int {
    val activity = context as? Activity
    val display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        activity?.display
    } else {
        @Suppress("DEPRECATION")
        activity?.windowManager?.defaultDisplay
    }
    return display?.rotation ?: Surface.ROTATION_0
}

/**
 * [2026-12-29 S1] 将当前实际屏幕方向映射为四向固定常量之一，用于防误触锁屏期间锁定旋转。
 */
private fun currentFixedOrientation(context: Context): Int {
    val rotation = currentDisplayRotation(context)
    return when (context.resources.configuration.orientation) {
        Configuration.ORIENTATION_LANDSCAPE -> {
            if (rotation == Surface.ROTATION_0 || rotation == Surface.ROTATION_90) {
                ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            } else {
                ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE
            }
        }
        Configuration.ORIENTATION_PORTRAIT -> {
            if (rotation == Surface.ROTATION_0 || rotation == Surface.ROTATION_270) {
                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            } else {
                ActivityInfo.SCREEN_ORIENTATION_REVERSE_PORTRAIT
            }
        }
        else -> ActivityInfo.SCREEN_ORIENTATION_LOCKED
    }
}

private fun nextOrientation90(context: Context, currentOrientation: Int?): Int {
    val idx = ORIENTATION_CYCLE_90.indexOf(currentOrientation ?: -1)
    val startIdx = if (idx >= 0) {
        idx
    } else {
        val rotation = currentDisplayRotation(context)
        val cfgOrientation = context.resources.configuration.orientation
        if (cfgOrientation == Configuration.ORIENTATION_LANDSCAPE) {
            if (rotation == Surface.ROTATION_0 || rotation == Surface.ROTATION_90) 0 else 2
        } else {
            if (rotation == Surface.ROTATION_0 || rotation == Surface.ROTATION_270) 1 else 3
        }
    }
    return ORIENTATION_CYCLE_90[(startIdx + 1) % ORIENTATION_CYCLE_90.size]
}

private fun orientationLabel(orientation: Int): String = when (orientation) {
    ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE -> "横屏"
    ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE -> "反向横屏"
    ActivityInfo.SCREEN_ORIENTATION_PORTRAIT -> "竖屏"
    ActivityInfo.SCREEN_ORIENTATION_REVERSE_PORTRAIT -> "反向竖屏"
    else -> "自动旋转"
}
