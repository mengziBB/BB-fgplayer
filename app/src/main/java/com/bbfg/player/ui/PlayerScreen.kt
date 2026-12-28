package com.bbfg.player.ui

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.DocumentsContract
import android.provider.Settings as AndroidSettings
import android.util.Rational
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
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
import com.bbfg.player.player.MpvController
import com.bbfg.player.player.PlayerRequest
import com.bbfg.player.player.PlayerState
import com.bbfg.player.util.findSubtitlesFor
import com.bbfg.player.util.formatTime
import com.bbfg.player.util.isPlayableMedia
import com.bbfg.player.util.sortedEntries
import com.bbfg.player.webdav.LocalRepository
import com.bbfg.player.webdav.WebDavRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import kotlin.math.hypot
import kotlin.math.roundToInt

private enum class PlayerSheet { None, Speed, Subtitle, Audio, More, Playlist, Chapters, SkipMarkers }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(request: PlayerRequest, onBack: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as LsfgApp
    val settings = app.settings
    val state by MpvController.state.collectAsStateWithLifecycle()
    val view = LocalView.current

    BackHandler { onBack() }

    val initOk = remember { MpvController.ensureInit(context) }
    var currentRequest by rememberSaveable(stateSaver = PlayerRequestSaver) {
        mutableStateOf(request)
    }
    val activeRequest = currentRequest ?: request
    var siblings by remember { mutableStateOf<List<MediaEntry>>(emptyList()) }
    var siblingIndex by remember { mutableStateOf(-1) }
    var loaded by remember { mutableStateOf(false) }
    var controlsVisible by remember { mutableStateOf(true) }
    // [PATCH-02] UI 交互触发计数，每次操作递增以重置 8 秒自动隐藏倒计时
    var controlsInteraction by remember { mutableStateOf(0) }
    var sheet by remember { mutableStateOf(PlayerSheet.None) }
    var resumePrompt by remember { mutableStateOf<Double?>(null) }
    var errorDismissed by remember { mutableStateOf(false) }
    var tracksRestoredFor by remember { mutableStateOf("") }
    val orientationMode = remember { settings.orientationMode() }
    // [T06] 播放模式（单个循环 / 随机播放 / 顺序播放 / 列表循环）
    var playbackMode by remember { mutableStateOf(settings.playbackMode()) }
    // [T07] 防误触锁屏 / 解锁按钮 / 画中画
    var screenLocked by remember { mutableStateOf(false) }
    var unlockButtonVisible by remember { mutableStateOf(false) }
    var pipActive by remember { mutableStateOf(false) }
    // [T09] 睡眠定时 / 片头跳过
    var sleepTimerMode by remember { mutableStateOf("off") }
    var sleepRemainingSec by remember { mutableStateOf(0) }
    var sleepTimerJob by remember { mutableStateOf<Job?>(null) }
    // [2026-12-28] 跳过片头/片尾：默认全部关闭，片头与片尾独立开关与时长
    var skipIntroEnabled by remember { mutableStateOf(settings.skipIntroEnabled()) }
    var skipIntroSec by remember { mutableStateOf(settings.skipIntroSec()) }
    var skipOutroEnabled by remember { mutableStateOf(settings.skipOutroEnabled()) }
    var skipOutroSec by remember { mutableStateOf(settings.skipOutroSec()) }
    // 每个视频每轮播放仅自动触发一次（切换视频或重新加载时随 ready 重置）
    var introSkipHandled by remember(activeRequest.url, state.ready) { mutableStateOf(false) }
    var outroSkipHandled by remember(activeRequest.url, state.ready) { mutableStateOf(false) }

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
        )
    }
    val macros = remember { settings.macros() }
    var fg by remember { mutableStateOf(settings.frameGen()) }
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
    val haptics = LocalHapticFeedback.current
    val refreshRate = remember {
        runCatching {
            val dm = context.getSystemService(Context.DISPLAY_SERVICE)
                as android.hardware.display.DisplayManager
            dm.getDisplay(android.view.Display.DEFAULT_DISPLAY)?.refreshRate ?: 0f
        }.getOrDefault(0f)
    }

    val lsfgBaseFps: Double = when {
        !state.lsfgActive -> state.containerFps
        state.lsfgInputFps > 0.1 -> state.lsfgInputFps
        state.containerFps > 0 -> state.containerFps
        else -> 0.0
    }
    val presentFps: Double = when {
        state.lsfgActive -> state.lsfgOutputFps
        !fg.enabled -> state.estimatedFps
        fg.fillDisplay -> {
            if (state.displayFps > 0) state.displayFps else refreshRate.toDouble()
        }
        state.containerFps > 0 -> {
            val target = state.containerFps * fg.multiplier
            if (refreshRate > 0) minOf(target, refreshRate.toDouble()) else target
        }
        state.displayFps > 0 -> state.displayFps
        else -> refreshRate.toDouble()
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
                val path = resolveExternalMediaPath(context, uri)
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
                val path = resolveExternalMediaPath(context, uri)
                if (path == null) {
                    showHint("无法读取所选音轨文件")
                } else {
                    val ok = MpvController.addExternalAudio(path)
                    showHint(if (ok) "已加载外部音轨" else "加载音轨失败")
                }
            }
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

    val targetOrientation = when {
        manualOrientation != null -> manualOrientation!!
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

    fun playEpisode(entry: MediaEntry, allEntries: List<MediaEntry> = siblings) {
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
        )
        resumePrompt = null
        errorDismissed = false
        currentRequest = nextReq
        loaded = true
        MpvController.load(
            nextReq.title,
            nextReq.url,
            nextReq.headers,
            nextReq.subtitles,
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

    // [PATCH-02] 全屏播放或暂停期间，无弹层打开时 8 秒自动隐藏 UI
    LaunchedEffect(controlsVisible, controlsInteraction, sheet, state.paused) {
        if (controlsVisible && sheet == PlayerSheet.None) {
            delay(8_000)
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
        MpvController.setFrameGenRuntime(fg)
        val savedDelay = settings.subDelay()
        val savedFont = settings.subFontSize()
        if (savedDelay != 0.0) MpvController.setSubDelay(savedDelay)
        if (savedFont > 0.0) MpvController.setSubFontSize(savedFont)
        if (settings.subPos() != 100) MpvController.setSubPos(settings.subPos())
        if (settings.subCodepage() != "auto") MpvController.setSubCodepage(settings.subCodepage())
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

    LaunchedEffect(resumePrompt) {
        if (resumePrompt != null) {
            delay(12_000)
            resumePrompt = null
        }
    }

    LaunchedEffect(state.error, state.lsfgError) {
        errorDismissed = false
    }

    LaunchedEffect(activeRequest.url, activeRequest.sourceKey) {
        val req = activeRequest
        val list = runCatching {
            loadPlayableSiblings(context.applicationContext, settings, req)
        }.getOrDefault(emptyList())
        siblings = list
        siblingIndex = list.indexOfFirst { it.url == req.url }
    }

    // Record playback history and keep the resume position up to date.
    // Writes are throttled to 30s (plus pause/eof/exit) instead of rewriting
    // the whole JSON list every 10 seconds while playing.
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
        var lastWriteAt = 0L
        var lastPosition = 0.0
        var lastDuration = 0.0
        var lastEof = false
        try {
            while (true) {
                delay(5_000)
                val s = MpvController.state.value
                lastPosition = s.position
                lastDuration = s.duration
                lastEof = s.eof
                val now = SystemClock.elapsedRealtime()
                if (now - lastWriteAt >= 30_000L || s.paused || s.eof) {
                    if (lastPosition > 0.0 || lastDuration > 0.0) {
                        lastWriteAt = now
                        settings.updateHistoryPosition(
                            url,
                            historyPosition(lastPosition, lastDuration, s.eof),
                            lastDuration,
                        )
                    }
                }
            }
        } finally {
            settings.updateHistoryPosition(
                url,
                historyPosition(lastPosition, lastDuration, lastEof),
                lastDuration,
            )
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
        val list = siblings.ifEmpty {
            runCatching {
                loadPlayableSiblings(context.applicationContext, settings, req)
            }.getOrDefault(emptyList())
        }
        val next = nextEntryForMode(list, req) ?: return@LaunchedEffect
        settings.updateHistoryPosition(req.url, 0.0, state.duration)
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
        val currentPos = state.position
        if (currentPos >= skipIntroSec) {
            introSkipHandled = true
            return@LaunchedEffect
        }
        introSkipHandled = true
        MpvController.seekTo(skipIntroSec.toDouble())
        showHint("已跳过片头 ${formatTime(skipIntroSec.toDouble())}")
    }

    // [2026-12-28] 片尾自动跳过：到达触发点仅触发一次；尊重「播完本集」定时关闭
    LaunchedEffect(
        activeRequest.url,
        state.ready,
        state.position,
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
        if (state.position < threshold - 0.15) return@LaunchedEffect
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
        settings.updateHistoryPosition(req.url, 0.0, duration)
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
            runCatching {
                val s = MpvController.state.value
                settings.updateHistoryPosition(
                    activeRequest.url,
                    historyPosition(s.position, s.duration, s.eof),
                    s.duration,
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
        if (initOk) {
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
                                if (startAt > 5.0) resumePrompt = startAt
                                errorDismissed = false
                                MpvController.load(
                                    req.title,
                                    req.url,
                                    resolvedHeaders(),
                                    req.subtitles,
                                    startAt,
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
                            MpvController.detachSurface()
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
                            MpvController.updateSurfaceSize(size.width, size.height)
                        }
                    },
            )
        } else {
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

        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(screenLocked) {
                    // [T07] 锁屏时屏蔽手势
                    if (screenLocked) return@pointerInput
                    // Long-press 2x: require the finger to stay almost still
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
                                MpvController.setSpeed(2.0)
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
                            MpvController.togglePause()
                            poke()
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
                                        seekStart = s.position
                                        seekTarget = s.position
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
                Box(
                    Modifier
                        .align(Alignment.Center)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f))
                        .clickable {
                            screenLocked = false
                            unlockButtonVisible = false
                            poke()
                        }
                        .padding(horizontal = 26.dp, vertical = 18.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.LockOpen,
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
            fg = it
            settings.saveFrameGen(it)
            MpvController.setFrameGenRuntime(it)
            poke()
        }

        AnimatedVisibility(visible = controlsVisible && !screenLocked, enter = fadeIn(), exit = fadeOut()) {
            PlayerControls(
                state = state,
                title = activeRequest.title,
                fg = fg,
                onBack = onBack,
                onToggleLock = {
                    if (screenLocked) {
                        screenLocked = false
                        unlockButtonVisible = false
                        poke()
                    } else {
                        sheet = PlayerSheet.None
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
                onTogglePause = { MpvController.togglePause(); poke() },
                onSpeed = { MpvController.setSpeed(it); poke() },
                onSubtitle = { MpvController.setSubtitle(it); poke() },
                onAudio = { MpvController.setAudio(it); poke() },
                onFgChange = updateFg,
                onScreenshot = { MpvController.screenshot(context) { showHint(it) } },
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
                onCyclePlaybackMode = {
                    val next = playbackMode.next()
                    playbackMode = next
                    settings.setPlaybackMode(next)
                    showHint("播放模式：${next.label}")
                    poke()
                },
                skipMarkersActive = skipIntroEnabled || skipOutroEnabled,
                onOpenSkipMarkers = {
                    sheet = PlayerSheet.SkipMarkers
                    poke()
                },
                onPrevious = { queuePrev(); poke() },
                onNext = { queueNext(); poke() },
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

        if (fpsOverlayEnabled && state.playing) {
            val isTop = fpsOverlayPosition.startsWith("top_")
            val isBottom = fpsOverlayPosition.startsWith("bottom_")
            FpsBadge(
                base = lsfgBaseFps,
                delivered = presentFps,
                modifier = Modifier
                    .align(fpsOverlayAlignment(fpsOverlayPosition))
                    .padding(12.dp)
                    .padding(
                        top = if (isTop && controlsVisible) 52.dp else 0.dp,
                        bottom = if (isBottom && controlsVisible) 138.dp else 0.dp,
                    ),
            )
        }

        resumePrompt?.let { pos ->
            if (loaded) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(
                            start = 16.dp,
                            end = 16.dp,
                            bottom = if (controlsVisible) 150.dp else 48.dp,
                        ),
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xE6222222),
                ) {
                    Row(
                        Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "已从 ${formatTime(pos)} 继续播放",
                            color = Color.White,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = {
                            MpvController.seekTo(0.0)
                            settings.updateHistoryPosition(
                                activeRequest.url,
                                0.0,
                                state.duration,
                            )
                            resumePrompt = null
                            showHint("已从头开始播放")
                        }) { Text("从头开始", color = MaterialTheme.colorScheme.primary) }
                        TextButton(onClick = { resumePrompt = null }) {
                            Text("知道了", color = Color.White.copy(alpha = 0.8f))
                        }
                    }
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
                                fg = updated
                                settings.saveFrameGen(updated)
                                MpvController.setFrameGenRuntime(updated)
                                errorDismissed = true
                            }) { Text("关闭插帧", color = Color.White) }
                            TextButton(onClick = {
                                val updated = fg.copy(
                                    enabled = true,
                                    fillDisplay = false,
                                    multiplier = 2,
                                    bypass = false,
                                )
                                fg = updated
                                settings.saveFrameGen(updated)
                                MpvController.setFrameGenRuntime(updated)
                                resumePrompt = null
                                errorDismissed = true
                                showHint("已切换为固定 2× 重试")
                            }) { Text("2× 重试", color = Color.White) }
                        }
                        if (state.error != null) {
                            TextButton(onClick = {
                                errorDismissed = true
                                loaded = true
                                val req = activeRequest
                                resumePrompt = null
                                MpvController.load(
                                    req.title,
                                    req.url,
                                    resolvedHeaders(),
                                    req.subtitles,
                                    req.startPosition,
                                )
                                showHint("正在重试")
                            }) { Text("重试", color = Color.White) }
                            TextButton(onClick = {
                                MpvController.setHardwareDecode(false)
                                errorDismissed = true
                                val req = activeRequest
                                val at = state.position.coerceAtLeast(0.0)
                                resumePrompt = null
                                MpvController.load(
                                    req.title,
                                    req.url,
                                    resolvedHeaders(),
                                    req.subtitles,
                                    at,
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
                    fpsOverlayEnabled = fpsOverlayEnabled,
                    presentFps = presentFps,
                    refreshRate = refreshRate.toDouble(),
                    sleepTimerMode = sleepTimerMode,
                    sleepRemainingSec = sleepRemainingSec,
                    onFpsOverlayToggle = {
                        fpsOverlayEnabled = it
                        settings.setFpsOverlayEnabled(it)
                    },
                    onFgChange = {
                        fg = it
                        settings.saveFrameGen(it)
                        MpvController.setFrameGenRuntime(it)
                    },
                    onAspectMode = { MpvController.setAspectMode(it) },
                    onVolumeGain = { pct ->
                        MpvController.setVolumeGain(pct)
                        settings.setVolumeGain(pct)
                        showHint("软件音量增益：$pct%")
                    },
                    onSleepTimer = { mode -> setSleepTimer(mode) },
                    onSetAbA = {
                        MpvController.setAbLoopA()
                        showHint("已设置 A 点：${formatTime(state.position)}")
                    },
                    onSetAbB = {
                        MpvController.setAbLoopB()
                        showHint("已设置 B 点：${formatTime(state.position)}")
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
                        sheet = PlayerSheet.None
                        poke()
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
                    position = state.position,
                    duration = state.duration,
                    introEnabled = skipIntroEnabled,
                    introSec = skipIntroSec,
                    outroEnabled = skipOutroEnabled,
                    outroSec = skipOutroSec,
                    onIntroEnabledChange = { checked ->
                        skipIntroEnabled = checked
                        settings.setSkipIntroEnabled(checked)
                    },
                    onIntroSecChange = { sec ->
                        val value = sec.coerceIn(0, 600)
                        skipIntroSec = value
                        settings.setSkipIntroSec(value)
                    },
                    onOutroEnabledChange = { checked ->
                        skipOutroEnabled = checked
                        settings.setSkipOutroEnabled(checked)
                    },
                    onOutroSecChange = { sec ->
                        val value = sec.coerceIn(0, 600)
                        skipOutroSec = value
                        settings.setSkipOutroSec(value)
                    },
                    onDisableAll = {
                        skipIntroEnabled = false
                        skipOutroEnabled = false
                        settings.setSkipIntroEnabled(false)
                        settings.setSkipOutroEnabled(false)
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

// [T06] 播放队列面板：黑底白字（由 PlayerSidePanel 提供），高亮当前项，点击切集，X 移除单项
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
        Spacer(Modifier.height(8.dp))
        if (entries.isEmpty()) {
            Text("当前没有播放队列", color = Color(0xFFD0D8D8))
        } else {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                entries.forEachIndexed { index, entry ->
                    val active = entry.url == currentUrl
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPick(entry) }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "${index + 1}. ${entry.name}",
                            color = if (active) Color(0xFF9CF1F0) else Color.White,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(vertical = 8.dp),
                        )
                        IconButton(onClick = { onRemove(entry) }) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = "从队列移除",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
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
        Spacer(Modifier.height(8.dp))
        if (state.chapters.isEmpty()) {
            Text("当前视频没有章节信息", color = Color(0xFFD0D8D8))
        } else {
            Column(Modifier.verticalScroll(rememberScrollState())) {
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
    PlaybackMode.SINGLE_LOOP -> Icons.Filled.RepeatOne
    PlaybackMode.SHUFFLE -> Icons.Filled.Shuffle
    PlaybackMode.SEQUENTIAL -> Icons.Filled.FormatListNumbered
    PlaybackMode.LIST_LOOP -> Icons.Filled.Repeat
}

private fun historyPosition(position: Double, duration: Double, eof: Boolean): Double {
    if (eof) return 0.0
    if (duration <= 0.0) return position.coerceAtLeast(0.0)
    if (position >= duration - 5.0 || position / duration >= 0.95) return 0.0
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
    val targetAspect = fixedAspect ?: videoAspect ?: screenAspect
    val safeAspect = targetAspect.takeIf { it.isFinite() && it > 0f } ?: screenAspect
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

@Composable
private fun FpsBadge(base: Double, delivered: Double, modifier: Modifier = Modifier) {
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
    Row(
        modifier = modifier
            .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(50))
            .padding(horizontal = 9.dp, vertical = 3.dp),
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlayerControls(
    state: PlayerState,
    title: String,
    fg: FrameGenConfig,
    onBack: () -> Unit,
    onToggleLock: () -> Unit,
    onEnterPip: () -> Unit,
    onSeek: (Double) -> Unit,
    onTogglePause: () -> Unit,
    onSpeed: (Double) -> Unit,
    onSubtitle: (String) -> Unit,
    onAudio: (String) -> Unit,
    onFgChange: (FrameGenConfig) -> Unit,
    onScreenshot: () -> Unit,
    onRotate: () -> Unit,
    hasPrevious: Boolean,
    hasNext: Boolean,
    playbackMode: PlaybackMode,
    onCyclePlaybackMode: () -> Unit,
    skipMarkersActive: Boolean,
    onOpenSkipMarkers: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onOpenSheet: (PlayerSheet) -> Unit,
) {
    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0.7f),
                    0.3f to Color.Transparent,
                    0.6f to Color.Transparent,
                    1f to Color.Black.copy(alpha = 0.85f),
                ),
            ),
    ) {
        Column(Modifier.fillMaxSize().systemBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircleIconButton(onClick = onBack) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "返回",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp),
                    )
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
                // [2026-12-28] 更多入口：增加边框与文字标注，并放大三点图标，避免不显眼
                val moreShape = RoundedCornerShape(14.dp)
                Row(
                    Modifier
                        .heightIn(min = 48.dp)
                        .clip(moreShape)
                        .background(Color.Black.copy(alpha = 0.48f))
                        .border(1.5.dp, Color.White.copy(alpha = 0.85f), moreShape)
                        .clickable { onOpenSheet(PlayerSheet.More) }
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Filled.MoreVert,
                        contentDescription = "更多",
                        tint = Color.White,
                        modifier = Modifier.size(32.dp),
                    )
                    Spacer(Modifier.size(4.dp))
                    Text(
                        "更多选项面板",
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }

            // [PATCH-03] FXFG 快捷调试选项（开关/倍率/着色器变体/光流分辨率）
            // [2026-12-28] 插帧选项整行上移到屏幕顶部标题栏下方，把进度条上方留给播放操作按钮
            FlowRow(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 2.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                // 顶部插帧选项与下方操作按钮共用 52dp 高 / 15sp 字的工具栏 Chip 尺寸
                PanelFilterChip(
                    selected = fg.enabled,
                    onClick = { onFgChange(fg.copy(enabled = !fg.enabled)) },
                    text = if (fg.enabled) "插帧: 开" else "插帧: 关",
                    height = PanelToolbarChipHeight,
                    fontSize = PanelToolbarChipFontSize,
                )
                PanelFilterChip(
                    selected = fg.fillDisplay,
                    onClick = { onFgChange(fg.copy(fillDisplay = true)) },
                    text = "自动",
                    height = PanelToolbarChipHeight,
                    fontSize = PanelToolbarChipFontSize,
                )
                (2..6).forEach { m ->
                    PanelFilterChip(
                        selected = !fg.fillDisplay && fg.multiplier == m,
                        onClick = { onFgChange(fg.copy(fillDisplay = false, multiplier = m)) },
                        text = "${m}×",
                        height = PanelToolbarChipHeight,
                        fontSize = PanelToolbarChipFontSize,
                    )
                }
                PanelFilterChip(
                    selected = !fg.performanceMode,
                    onClick = { onFgChange(fg.copy(performanceMode = false)) },
                    text = "着色器: 标准",
                    height = PanelToolbarChipHeight,
                    fontSize = PanelToolbarChipFontSize,
                )
                PanelFilterChip(
                    selected = fg.performanceMode,
                    onClick = { onFgChange(fg.copy(performanceMode = true)) },
                    text = "着色器: 性能",
                    height = PanelToolbarChipHeight,
                    fontSize = PanelToolbarChipFontSize,
                )
                PanelFilterChip(
                    selected = !fg.halfFlow,
                    onClick = { onFgChange(fg.copy(halfFlow = false)) },
                    text = "光流: 全分辨率",
                    height = PanelToolbarChipHeight,
                    fontSize = PanelToolbarChipFontSize,
                )
                PanelFilterChip(
                    selected = fg.halfFlow,
                    onClick = { onFgChange(fg.copy(halfFlow = true)) },
                    text = "光流: 半分辨率",
                    height = PanelToolbarChipHeight,
                    fontSize = PanelToolbarChipFontSize,
                )
            }

            Spacer(Modifier.weight(1f))

            Spacer(Modifier.weight(1f))

            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 10.dp)) {
                // [2026-12-28] 操作按钮改为与插帧选项同款描边胶囊 Chip，并整体放大；
                // 最大宽度约束让宽屏也自然排成两行，而不是挤成一行小按钮。
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    FlowRow(
                        Modifier.widthIn(max = 980.dp).fillMaxWidth().padding(bottom = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        PanelActionChip(
                            text = "${"%.2g".format(state.speed)}×",
                            onClick = { onOpenSheet(PlayerSheet.Speed) },
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.Speed,
                                    contentDescription = null,
                                    tint = PanelChipUnselectedText,
                                    modifier = Modifier.size(22.dp),
                                )
                            },
                        )
                        // [T06] 播放模式循环切换按钮（单个循环 / 随机播放 / 顺序播放 / 列表循环）
                        PanelActionChip(
                            text = playbackMode.label,
                            onClick = onCyclePlaybackMode,
                            leadingIcon = {
                                Icon(
                                    playbackModeIcon(playbackMode),
                                    contentDescription = playbackMode.label,
                                    tint = PanelChipUnselectedText,
                                    modifier = Modifier.size(22.dp),
                                )
                            },
                        )
                        // [2026-12-28] 独立入口：跳过片头和片尾（任一开启时高亮）
                        PanelActionChip(
                            text = "跳片头尾",
                            onClick = onOpenSkipMarkers,
                            selected = skipMarkersActive,
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.SkipNext,
                                    contentDescription = "跳过片头和片尾",
                                    tint = if (skipMarkersActive) Color.White else PanelChipUnselectedText,
                                    modifier = Modifier.size(22.dp),
                                )
                            },
                        )
                        // [2026-12-28 P1] 截图按钮：点击直接保存到相册并提示结果
                        PanelActionChip(
                            text = "截图",
                            onClick = onScreenshot,
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.PhotoCamera,
                                    contentDescription = "截图",
                                    tint = PanelChipUnselectedText,
                                    modifier = Modifier.size(22.dp),
                                )
                            },
                        )
                        // [T07] 画中画入口：从右上角移入进度条上方快捷栏，与其它功能一起排列
                        PanelActionChip(
                            text = "画中画",
                            onClick = onEnterPip,
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.PictureInPictureAlt,
                                    contentDescription = "小窗播放（画中画）",
                                    tint = PanelChipUnselectedText,
                                    modifier = Modifier.size(22.dp),
                                )
                            },
                        )
                        // [T09] 章节入口：仅在当前视频有章节时显示
                        if (state.chapters.isNotEmpty()) {
                            PanelActionChip(
                                text = "章节",
                                onClick = { onOpenSheet(PlayerSheet.Chapters) },
                                leadingIcon = {
                                    Icon(
                                        Icons.Filled.FormatListNumbered,
                                        contentDescription = "章节",
                                        tint = PanelChipUnselectedText,
                                        modifier = Modifier.size(22.dp),
                                    )
                                },
                            )
                        }
                        // [T06] 播放列表入口
                        PanelActionChip(
                            text = "播放列表",
                            onClick = { onOpenSheet(PlayerSheet.Playlist) },
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.QueueMusic,
                                    contentDescription = "播放列表",
                                    tint = PanelChipUnselectedText,
                                    modifier = Modifier.size(22.dp),
                                )
                            },
                        )
                        PanelActionChip(
                            text = "字幕",
                            onClick = { onOpenSheet(PlayerSheet.Subtitle) },
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.Subtitles,
                                    contentDescription = "字幕",
                                    tint = PanelChipUnselectedText,
                                    modifier = Modifier.size(22.dp),
                                )
                            },
                        )
                        PanelActionChip(
                            text = "音轨",
                            onClick = { onOpenSheet(PlayerSheet.Audio) },
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.Audiotrack,
                                    contentDescription = "音轨",
                                    tint = PanelChipUnselectedText,
                                    modifier = Modifier.size(22.dp),
                                )
                            },
                        )
                        PanelActionChip(
                            text = "旋转",
                            onClick = onRotate,
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.ScreenRotation,
                                    contentDescription = "旋转屏幕",
                                    tint = PanelChipUnselectedText,
                                    modifier = Modifier.size(22.dp),
                                )
                            },
                        )
                        // [T07] 防误触锁屏
                        PanelActionChip(
                            text = "锁屏",
                            onClick = onToggleLock,
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.Lock,
                                    contentDescription = "锁屏",
                                    tint = PanelChipUnselectedText,
                                    modifier = Modifier.size(22.dp),
                                )
                            },
                        )
                    }
                }
                // [2026-12-28 P1] 进度条缩短并居中，避免横跨整屏
                SeekBarRow(state = state, onSeek = { onSeek(it) })
                // [2026-12-28 P1] 主控行：居中大号播放/暂停 + 放大上一集/下一集
                PrimaryPlaybackRow(
                    paused = state.paused,
                    hasPrevious = hasPrevious,
                    hasNext = hasNext,
                    onPrevious = onPrevious,
                    onNext = onNext,
                    onTogglePause = onTogglePause,
                )
            }
        }
    }
}

@Composable
private fun CircleIconButton(
    size: Dp = 48.dp,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.35f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

/**
 * [2026-12-28 P1] 独立居中的大号主控行：播放/暂停 68dp 圆形按钮，
 * 上一集/下一集 52dp，间距 32dp，不再和倍速/播放模式/锁屏等小按钮挤在一排。
 */
@Composable
private fun PrimaryPlaybackRow(
    paused: Boolean,
    hasPrevious: Boolean,
    hasNext: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onTogglePause: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.38f))
                .clickable(enabled = hasPrevious, onClick = onPrevious),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Filled.SkipPrevious,
                contentDescription = "上一集",
                tint = Color.White.copy(alpha = if (hasPrevious) 0.95f else 0.3f),
                modifier = Modifier.size(30.dp),
            )
        }
        Spacer(Modifier.size(32.dp))
        Box(
            Modifier
                .size(68.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.48f))
                .clickable(onClick = onTogglePause),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (paused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                contentDescription = if (paused) "播放" else "暂停",
                tint = Color.White,
                modifier = Modifier.size(40.dp),
            )
        }
        Spacer(Modifier.size(32.dp))
        Box(
            Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.38f))
                .clickable(enabled = hasNext, onClick = onNext),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Filled.SkipNext,
                contentDescription = "下一集",
                tint = Color.White.copy(alpha = if (hasNext) 0.95f else 0.3f),
                modifier = Modifier.size(30.dp),
            )
        }
    }
}

/**
 * [2026-12-28 P1] 缩短的进度条行：左右留白 + 最大宽度 720dp 居中，
 * 时间标签与进度条一起居中，整体更紧凑。
 */
@Composable
private fun SeekBarRow(
    state: PlayerState,
    onSeek: (Double) -> Unit,
) {
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableStateOf(0f) }
    val duration = state.duration
    val fraction = when {
        dragging -> dragFraction
        duration > 0 -> (state.position / duration).toFloat().coerceIn(0f, 1f)
        else -> 0f
    }
    val current = if (dragging) dragFraction.toDouble() * duration else state.position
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
                Box(
                    Modifier
                        .align(Alignment.CenterStart)
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color.White.copy(alpha = 0.28f)),
                )
                Box(
                    Modifier
                        .align(Alignment.CenterStart)
                        .fillMaxWidth(fraction)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(MaterialTheme.colorScheme.primary),
                )
                Box(
                    Modifier
                        .align(Alignment.CenterStart)
                        .offset(x = (trackWidth - thumbSize) * fraction)
                        .size(thumbSize)
                        .clip(CircleShape)
                        .background(Color.White),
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
    Box(Modifier.fillMaxSize()) {
        BackHandler { onDismiss() }
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.24f))
                .clickable(onClick = onDismiss),
        )
        // [FIX-BLACK-TEXT] 侧边面板固定深色半透明底 + 白字；之前跟随浅色主题导致黑底黑字
        val panelDarkScheme = darkColorScheme(
            primary = Color(0xFF9CF1F0),
            onPrimary = Color(0xFF003737),
            surface = Color(0xFF141A1A),
            onSurface = Color.White,
            surfaceVariant = Color(0xFF2B3434),
            onSurfaceVariant = Color(0xFFD0D8D8),
        )
        Surface(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .fillMaxWidth(0.5f),
            shape = RoundedCornerShape(topStart = 22.dp, bottomStart = 22.dp),
            color = Color(0xE6121717),
            contentColor = Color.White,
        ) {
            MaterialTheme(colorScheme = panelDarkScheme) {
                CompositionLocalProvider(LocalContentColor provides Color.White) {
                    Column(Modifier.fillMaxSize().systemBarsPadding()) {
                        content()
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SpeedSheet(current: Double, onPick: (Double) -> Unit) {
    val speeds = listOf(0.5, 0.75, 1.0, 1.25, 1.5, 1.75, 2.0, 2.5, 3.0)
    Column(Modifier.fillMaxWidth().padding(16.dp)) {
        Text("播放速度", style = MaterialTheme.typography.titleMedium, color = Color.White)
        Spacer(Modifier.height(8.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            speeds.forEach { s ->
                PanelFilterChip(
                    selected = kotlin.math.abs(current - s) < 0.01,
                    onClick = { onPick(s) },
                    text = "${"%.2g".format(s)}×",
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
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "字幕",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                modifier = Modifier.weight(1f),
            )
            // [T08] 加载本地外挂字幕
            TextButton(onClick = onLoadLocalSubtitle) { Text("加载本地字幕", color = Color.White) }
        }
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("延迟", modifier = Modifier.weight(1f), color = Color.White)
            TextButton(onClick = { onDelayChange(-0.5) }) { Text("-0.5s", color = Color.White) }
            Text(
                "%+.1fs".format(state.subDelay),
                style = MaterialTheme.typography.labelMedium,
                color = Color(0xFFD0D8D8),
            )
            TextButton(onClick = { onDelayChange(0.5) }) { Text("+0.5s", color = Color.White) }
            TextButton(onClick = { onDelayChange(-state.subDelay) }) { Text("归零", color = Color.White) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("字号", modifier = Modifier.weight(1f), color = Color.White)
            TextButton(onClick = { onFontSizeChange(-4.0) }) { Text("A-", color = Color.White) }
            Text(
                state.subFontSize.roundToInt().toString(),
                style = MaterialTheme.typography.labelMedium,
                color = Color(0xFFD0D8D8),
            )
            TextButton(onClick = { onFontSizeChange(4.0) }) { Text("A+", color = Color.White) }
        }
        // [T08] 字幕位置：上移 -5 / 下移 +5 / 重置 100（持久化）
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("位置", modifier = Modifier.weight(1f), color = Color.White)
            TextButton(onClick = { onSubPosChange(-5) }) { Text("上移", color = Color.White) }
            Text(
                state.subPos.toString(),
                style = MaterialTheme.typography.labelMedium,
                color = Color(0xFFD0D8D8),
            )
            TextButton(onClick = { onSubPosChange(5) }) { Text("下移", color = Color.White) }
            TextButton(onClick = onSubPosReset) { Text("重置", color = Color.White) }
        }
        Spacer(Modifier.height(4.dp))
        // [T08] 字幕编码
        Text("字幕编码", style = MaterialTheme.typography.labelLarge, color = Color.White)
        Spacer(Modifier.height(4.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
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
        Spacer(Modifier.height(8.dp))
        TrackRow("关闭字幕", state.activeSubId == "no") { onPick("no") }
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
        // [T08] 次字幕
        Spacer(Modifier.height(8.dp))
        Text("次字幕", style = MaterialTheme.typography.labelLarge, color = Color.White)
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
}

@Composable
private fun AudioSheet(
    state: PlayerState,
    onPick: (String) -> Unit,
    onLoadExternalAudio: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(16.dp).verticalScroll(rememberScrollState())) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "音轨",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                modifier = Modifier.weight(1f),
            )
            // [T08] 加载外部音轨
            TextButton(onClick = onLoadExternalAudio) { Text("加载外部音轨", color = Color.White) }
        }
        Spacer(Modifier.height(8.dp))
        state.audios.forEach { t ->
            TrackRow(
                buildString {
                    append(t.title)
                    if (t.lang.isNotBlank()) append(" [${t.lang}]")
                },
                state.activeAudioId == t.id,
            ) { onPick(t.id) }
        }
        if (state.audios.isEmpty()) Text("没有可切换的音轨", color = Color(0xFFD0D8D8))
    }
}

// [T08] content:// 优先复制到 cacheDir 临时文件，返回可供 mpv 读取的本地路径
private suspend fun resolveExternalMediaPath(context: Context, uri: Uri): String? {
    if (uri.scheme == "file") return uri.path
    return withContext(Dispatchers.IO) {
        runCatching {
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
            val out = File(dir, "${System.currentTimeMillis()}_$safe")
            val input = resolver.openInputStream(uri) ?: return@runCatching null
            input.use { src ->
                out.outputStream().use { dst -> src.copyTo(dst) }
            }
            out.absolutePath
        }.getOrNull()
    }
}

@Composable
private fun TrackRow(label: String, active: Boolean, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Text(
            label,
            color = if (active) Color(0xFF9CF1F0) else Color.White,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MoreSheet(
    state: PlayerState,
    fg: FrameGenConfig,
    fpsOverlayEnabled: Boolean,
    presentFps: Double,
    refreshRate: Double,
    sleepTimerMode: String,
    sleepRemainingSec: Int,
    onFpsOverlayToggle: (Boolean) -> Unit,
    onFgChange: (FrameGenConfig) -> Unit,
    onAspectMode: (String) -> Unit,
    onVolumeGain: (Int) -> Unit,
    onSleepTimer: (String) -> Unit,
    onSetAbA: () -> Unit,
    onSetAbB: () -> Unit,
    onClearAb: () -> Unit,
    onFramePrev: () -> Unit,
    onFrameNext: () -> Unit,
) {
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
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            TextButton(onClick = onSetAbA) { Text("设 A", color = Color.White) }
            TextButton(onClick = onSetAbB) { Text("设 B", color = Color.White) }
            TextButton(onClick = onClearAb) { Text("清除 AB", color = Color.White) }
            TextButton(onClick = onFramePrev) { Text("上一帧", color = Color.White) }
            TextButton(onClick = onFrameNext) { Text("下一帧", color = Color.White) }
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
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("实时帧率胶囊", modifier = Modifier.weight(1f), color = Color.White)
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
                if (state.lsfgActive) {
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
        }
        Spacer(Modifier.height(10.dp))
        val context = LocalContext.current
        TextButton(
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
        ) {
            Text("导出 / 分享运行日志", color = Color.White)
        }

        // [2026-12-28 P1] 只读「播放信息」整体移至面板最底部
        Spacer(Modifier.height(18.dp))
        Text("播放信息", style = MaterialTheme.typography.titleMedium, color = Color.White)
        Spacer(Modifier.height(8.dp))
        InfoLine("分辨率", if (state.videoWidth > 0) "${state.videoWidth}×${state.videoHeight}" else "—")
        InfoLine("源帧率", if (state.containerFps > 0) "%.2f fps".format(state.containerFps) else "—")
        InfoLine("解码估计帧率", if (state.estimatedFps > 0) "%.2f fps".format(state.estimatedFps) else "—")
        InfoLine("mpv 显示帧率", if (state.displayFps > 0) "%.2f fps".format(state.displayFps) else "—")
        InfoLine(
            "估算显示帧率",
            if (state.estimatedDisplayFps > 0) "%.2f fps".format(state.estimatedDisplayFps) else "—",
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
            InfoLine("FXFG 输入帧率", "%.2f fps".format(state.lsfgInputFps))
            InfoLine("FXFG 生成帧率", "%.2f fps".format(state.lsfgGeneratedFps))
            InfoLine("FXFG 输出帧率", "%.2f fps".format(state.lsfgOutputFps))
            InfoLine("FXFG 平均延迟", "%.2f ms".format(state.lsfgLatencyMs))
            if (state.lsfgFlowMs > 0.0 || state.lsfgFusionMs > 0.0) {
                InfoLine("GPU 光流耗时", "%.2f ms".format(state.lsfgFlowMs))
                InfoLine("GPU 融合耗时", "%.2f ms".format(state.lsfgFusionMs))
            }
        } else {
            InfoLine("呈现帧率（估算）", if (presentFps > 0) "%.2f fps".format(presentFps) else "—")
        }
        InfoLine("解码丢帧", state.droppedFrames.toString())
        InfoLine("渲染丢帧", state.voDropFrames.toString())
        InfoLine("错时帧", state.mistimedFrames.toString())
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
