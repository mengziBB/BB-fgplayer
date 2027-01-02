package com.bbfg.player.player

import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.HardwareBuffer
import android.media.ImageReader
import android.os.Build
import android.os.PowerManager
import android.provider.MediaStore
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Choreographer
import android.view.PixelCopy
import android.view.Surface
import androidx.core.content.ContextCompat
import com.bbfg.player.data.AudioTrack
import com.bbfg.player.data.ChapterItem
import com.bbfg.player.data.CustomMacro
import com.bbfg.player.data.FrameGenConfig
import com.bbfg.player.data.SubtitleTrack
import com.bbfg.player.lsfg.LsfgFramegen
import com.bbfg.player.util.DiagLog
import com.bbfg.player.util.computeCaptureSize
import com.bbfg.player.util.normalizeCaptureSize
import dev.jdtech.mpv.MPVLib
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * Singleton wrapper around libmpv (via the prebuilt dev.jdtech.mpv:libmpv AAR).
 * Exposes playback state as a StateFlow so Compose can render MD3 controls.
 */
object MpvController {
    private const val TAG = "MpvController"
    private const val THERMAL_MODERATE = 2
    private const val THERMAL_SEVERE = 3

    private val _state = MutableStateFlow(PlayerState())
    val state: StateFlow<PlayerState> = _state.asStateFlow()
    // [2027-01-01 优化 03] 高频性能统计独立流：不再写入 PlayerState，避免每秒整页重组
    private val _performance = MutableStateFlow(PlayerPerformance())
    val performance: StateFlow<PlayerPerformance> = _performance.asStateFlow()

    private fun resetPerformance() {
        _performance.value = PlayerPerformance()
    }

    private fun clearLsfgPerformance() {
        _performance.update {
            it.copy(
                lsfgInputFps = 0.0,
                lsfgGeneratedFps = 0.0,
                lsfgOutputFps = 0.0,
                lsfgLatencyMs = 0.0,
                lsfgFlowMs = 0.0,
                lsfgFusionMs = 0.0,
            )
        }
    }
    // [2027-01-01 P0-2] 独立轻量进度流：仅进度条/当前时间订阅，避免 time-pos 高频触发整页重组
    private val _positionFlow = MutableStateFlow(0.0)
    val positionFlow: StateFlow<Double> = _positionFlow.asStateFlow()
    // [2027-01-01 优化 04] 独立内部高精度进度流：仅片尾跳过等关键逻辑订阅，不进入 PlayerState/不触发整页重组
    private val _precisePositionFlow = MutableStateFlow(0.0)
    internal val precisePositionFlow: StateFlow<Double> = _precisePositionFlow.asStateFlow()
    @Volatile private var lastPositionSec = 0.0
    @Volatile private var controlsVisibleForPerf = false
    private var lastPositionFlowEmitAt = 0L

    /** 控制条可见性提示：可见时 positionFlow 按 ~200ms 推送，隐藏时降至 ≥1000ms。 */
    fun setControlsVisibleForPerf(visible: Boolean) {
        controlsVisibleForPerf = visible
    }

    /** 最新精确播放进度（秒）：供 A-B 循环、跳过片头片尾、历史保存与单曲循环等使用。 */
    fun currentPositionSec(): Double = lastPositionSec

    private fun resetPositionTracking(value: Double = 0.0) {
        lastPositionSec = value
        _positionFlow.value = value
        _precisePositionFlow.value = value
        lastPositionFlowEmitAt = 0L
    }

    @Volatile private var initialized = false
    private var created = false
    private var appContext: Context? = null
    private var mpv: MPVLib? = null
    private val mpvCore: MPVLib
        get() = requireNotNull(mpv) { "libmpv core is not created" }
    private var pendingSubtitles: List<SubtitleTrack> = emptyList()
    private var cachedUserHeaderFields: String = ""
    private val observed = HashSet<String>()

    @Volatile
    private var surfaceAttached = false
    private var mpvSurface: Surface? = null
    private var lastSurfaceWidth = 0
    private var lastSurfaceHeight = 0
    private var currentSurface: Surface? = null
    private var displaySurface: Surface? = null
    private var displayWidth = 0
    private var displayHeight = 0
    private var lastSurfaceFrameRate = -1.0
    private var effectiveVo = "gpu"
    private var appliedVo = ""
    @Volatile private var fgEnabled = false
    // [2026-12-29 S4] 无伪影档位：FXFG 关闭时启用 mpv 原生 display-resample 插值
    @Volatile private var mpvNativeInterpolation = false
    private var fgMultiplier = 2
    // [2026-12-29] 默认组合：固定 2× + 标准 + 全分辨率 + 宽域运动
    private var fgFillDisplay = false
    private var fgHalfFlow = false
    private var fgPerformance = false
    private var fgWideMotion = true
    private var fgGpuTiming = false
    @Volatile private var fgConfig = FrameGenConfig()
    @Volatile private var deviceRefreshRate = 0.0
    private var lastSmoothingKey = ""
    private var smoothingSuspended = false
    @Volatile private var thermalStatus = 0
    @Volatile private var powerSaveMode = false
    private var thermalMonitorStarted = false
    private var thermalReceiver: BroadcastReceiver? = null
    private var thermalListener: Any? = null

    @Volatile private var captureReader: ImageReader? = null
    // [2027-01-02 方案A] 异比例重建时 mpv 暂留在旧捕获 ImageReader 上，等新捕获面提交后再关闭旧 reader。
    @Volatile private var retiredCaptureReader: ImageReader? = null
    @Volatile private var captureThread: HandlerThread? = null
    // Lightweight, rate-limited capture diagnostics. Summaries are logged on
    // the first callback and every 60th callback; exceptions only on the first
    // five occurrences per counter. No per-frame logging or capture behavior
    // change is introduced by these counters.
    private val cbCount = AtomicInteger()
    private val nullImgCount = AtomicInteger()
    private val nullBufCount = AtomicInteger()
    private val pushOkCount = AtomicInteger()
    private val pushErrCount = AtomicInteger()
    private val capErrLogCount = AtomicInteger()
    @Volatile private var captureSurfaceHash = 0
    // [2027-01-01 P0-1] GPU-only ImageReader usage 失败后自动回退到带 CPU_READ_OFTEN 的兼容 usage
    @Volatile private var forceLegacyCaptureUsage = false
    @Volatile private var captureUsageFallbackReason = ""
    private var lsfgExecutor: ExecutorService? = null
    @Volatile private var lsfgActive = false
    @Volatile private var lsfgStarting = false
    @Volatile private var lsfgToken = 0
    @Volatile private var lsfgWidth = 0
    @Volatile private var lsfgHeight = 0
    private var lsfgMultiplier = 0
    private var lsfgAttemptKey = ""
    // [2027-01-01 同规格切集复用] 不含 display 尺寸的复用 key / 切集管线状态
    private var lsfgReuseKey = ""
    // 复用期间保持旧 FXFG 捕获尺寸（新片源由 mpv 拉伸填入旧捕获面，输出端再还原正确比例）
    private var lsfgReuseCaptureHold = false
    // 复用切集期间临时解绑 FXFG 输出窗口：旧集 present 队列立即被丢弃，避免等待 40~80ms 排空
    private var reuseOutputDetached = false
    // [2027-01-01 冷启动提速] 首次播放几何防抖期间提前预热 FXFG，与 180ms 稳定等待重叠
    private var speculativeCaptureW = 0
    private var speculativeCaptureH = 0
    private var reusePipelineEligible = false
    @Volatile private var reusePipelineSelected = false
    @Volatile private var dropCaptureFrames = false
    @Volatile private var reuseRevealPending = false
    private var reuseRevealScheduled = false
    private var reuseGateReleasePending = false
    private var reuseBaselinePosted = 0L
    private val reuseNewFrameCount = AtomicInteger()
    @Volatile private var reuseNeedsReset = false
    private var syntheticTsOffsetNs = 0L
    private var lastPushedTsNs = 0L
    private var reuseWatchdogRunnable: Runnable? = null
    private var revealVsyncCallback: Choreographer.FrameCallback? = null
    private var reuseDrainAttempt = 0
    private var reuseDrainLastPosted = -1L
    private var reuseDrainStable = 0
    // [2027-01-01 switch-perf] 切集毫秒级阶段日志
    @Volatile private var switchStartAtMs = 0L
    @Volatile private var switchFileLoadedAtMs = -1L
    @Volatile private var switchGeomAtMs = -1L
    @Volatile private var switchDecisionAtMs = -1L
    @Volatile private var switchFirstNewFrameAtMs = -1L
    @Volatile private var switchLsfgInitStartAtMs = -1L
    @Volatile private var switchLsfgInitReadyAtMs = -1L
    @Volatile private var switchSurfaceReadyAtMs = -1L
    @Volatile private var switchGateReleaseAtMs = -1L
    // [2027-01-02 细分诊断] 异比例重建阶段拆分：旧FXFG销毁 / mpv attachDirect / cleanup / commit等待 / attach新捕获面
    @Volatile private var switchStopDestroyMs = -1L
    @Volatile private var switchAttachDirectMs = -1L
    @Volatile private var switchCleanupMs = -1L
    @Volatile private var switchCommitWaitMs = -1L
    @Volatile private var switchAttachCaptureMs = -1L
    @Volatile private var switchCommitTotalMs = -1L
    private var switchMode = "rebuild"
    private var switchReason = ""
    private var switchKey = ""
    private var switchKnownWidth = 0
    private var switchKnownHeight = 0
    private var switchKnownRotation = 0
    @Volatile private var videoLoaded = false
    private var videoFileLoaded = false
    @Volatile private var pendingLsfgCommit: (() -> Unit)? = null
    private var pendingStartPosition = 0.0
    private var lastStats: LsfgFramegen.Stats? = null
    private var lastStatsAt = 0L
    @Volatile private var statsRunning = false
    private var statsLogTicks = 0
    private var lsfgRestartRunnable: Runnable? = null
    @Volatile private var pendingVideoW = 0
    @Volatile private var pendingVideoH = 0
    @Volatile private var pendingVideoRotation = 0
    // [2026-12-29 起播闪烁第二次修复] 起播几何门控状态
    private var awaitingFirstGeometry = false
    private var awaitingSurfaceLayout = false
    private var autoResumeAfterGeometry = false
    // [2026-12-29 起播闪烁第三次修复] 开启 FXFG 时额外等待其就绪/回退直出，避免先露 mpv 直出帧再闪黑切换
    private var awaitingLsfgReady = false
    private var loadGeneration = 0
    private var firstFrameGateTimeoutRunnable: Runnable? = null
    private var fileLoadedCommitRunnable: Runnable? = null
    // [2027-01-01 闪烁修复] 黑幕解除与恢复播放解耦：先恢复解码/FXFG 首帧，确认真正出帧后再揭幕
    private var awaitingVisibleFrame = false
    private var firstFrameGateReleased = false
    // [2027-01-01 冷启动修复] 进程启动后是否已成功呈现过任一视频帧；首次播放使用更宽容门控
    private var firstVideoFramePresented = false
    // [2027-01-01 冷启动形变修复] 仅记录 Compose/AndroidView 真实 onSizeChanged 的测量尺寸，
    // 不再用 SurfaceHolder.surfaceFrame 之类的旧尺寸提前解除布局门控。
    private var measuredSurfaceWidth = 0
    private var measuredSurfaceHeight = 0
    private var revealFirstFrameRunnable: Runnable? = null
    private var revealFallbackRunnable: Runnable? = null
    private val refreshTracksRunnable = Runnable { refreshTracks() }
    // 只有新文件触发 FILE_LOADED / VIDEO_RECONFIG 后的几何才允许解除门控，避免旧 pending 误放行
    private var geometrySyncSeenForLoad = false
    private val lsfgNativeLock = Any()

    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }
    private val videoParamsCommitRunnable = Runnable { commitPendingVideoParams() }
    private val restoreSmoothing = Runnable {
        if (initialized && fgEnabled && !_state.value.paused) {
            smoothingSuspended = false
            applySmoothing(true, force = true)
        }
    }

    private val containerFpsCheck = Runnable {
        if (initialized && fgEnabled) applyFrameGenOutput(force = false)
    }

    private val statsTick = object : Runnable {
        override fun run() {
            if (!statsRunning || !lsfgActive) return
            // [2027-01-02 优化] 暂停/后台暂停态不再每秒轮询 7 个 JNI 统计与每 5 秒日志刷屏；
            // 清空基线，恢复播放后的第一帧只重建基线，不把暂停时长计入 FPS。
            if (_state.value.paused) {
                lastStats = null
                lastStatsAt = 0L
                mainHandler.postDelayed(this, 1000L)
                return
            }
            val now = SystemClock.elapsedRealtime()
            val snap = LsfgFramegen.stats()
            if (snap != null) {
                val prev = lastStats
                val prevAt = lastStatsAt
                lastStats = snap
                lastStatsAt = now
                if (prev != null && now > prevAt) {
                    val seconds = (now - prevAt) / 1000.0
                    val posted = (snap.posted - prev.posted).coerceAtLeast(0L)
                    val generated = (snap.generated - prev.generated).coerceAtLeast(0L)
                    val input = (posted - generated).coerceAtLeast(0L)
                    _state.update {
                        if (it.lsfgActive && !it.lsfgStarting && it.lsfgMultiplier == lsfgMultiplier) it
                        else it.copy(
                            lsfgActive = true,
                            lsfgStarting = false,
                            lsfgMultiplier = lsfgMultiplier,
                        )
                    }
                    _performance.update {
                        it.copy(
                            lsfgInputFps = input / seconds,
                            lsfgGeneratedFps = generated / seconds,
                            lsfgOutputFps = posted / seconds,
                            lsfgLatencyMs = snap.latencyMs,
                            lsfgFlowMs = snap.flowMs,
                            lsfgFusionMs = snap.fusionMs,
                        )
                    }
                    statsLogTicks++
                    if (statsLogTicks % 5 == 0) {
                        DiagLog.logLazy("lsfg-stats") {
                            "display=${displayWidth}x$displayHeight " +
                                "capture=${lsfgWidth}x$lsfgHeight " +
                                "mult=${lsfgMultiplier}x generated=${snap.generated} " +
                                "posted=${snap.posted} unique=${snap.unique} " +
                                "latency=${"%.1f".format(snap.latencyMs)}ms " +
                                "queue=${"%.1f".format(snap.queueMs)}ms " +
                                "flow=${"%.2f".format(snap.flowMs)}ms " +
                                "fusion=${"%.2f".format(snap.fusionMs)}ms"
                        }
                        DiagLog.logLazy("lsfg-diag") { LsfgFramegen.swapchainDiag() }
                    }
                }
            }
            mainHandler.postDelayed(this, 1000L)
        }
    }

    private val logObserver = object : MPVLib.LogObserver {
        override fun logMessage(prefix: String, level: Int, text: String) {
            if (level <= MPVLib.MpvLogLevel.MPV_LOG_LEVEL_INFO) {
                val tag = if (level <= MPVLib.MpvLogLevel.MPV_LOG_LEVEL_ERROR) "mpv/error" else "mpv/info"
                DiagLog.logLazy(tag) { "$prefix: $text" }
            }
            if (level <= MPVLib.MpvLogLevel.MPV_LOG_LEVEL_ERROR) Log.e(TAG, "$prefix: $text")
        }
    }

    private val observer = object : MPVLib.EventObserver {
        override fun eventProperty(property: String) {}
        override fun eventProperty(property: String, value: Long) = onProp(property, value)
        override fun eventProperty(property: String, value: Double) = onProp(property, value)
        override fun eventProperty(property: String, value: Boolean) = onProp(property, value)
        override fun eventProperty(property: String, value: String) = onProp(property, value)
        override fun event(eventId: Int) = onEvent(eventId)
        override fun eventEndFile(reason: Int, error: Int) {
            mainHandler.post { onEndFile(reason, error) }
        }
    }

    fun ensureInit(context: Context): Boolean {
        if (initialized) return true
        val app = context.applicationContext
        appContext = app
        ensureThermalMonitor(app)
        DiagLog.log("init", "开始初始化 libmpv, fxfg=${LsfgFramegen.isAvailable}")
        var justCreated = false
        val result = runCatching {
            // User editable config (loaded by libmpv because config=yes).
            MpvConfManager.ensureDefault(app)
            val conf = MpvConfManager.read(app)
            cachedUserHeaderFields = MpvConfManager.userHeaderFields(conf)
            val mpvDir = File(app.filesDir, "mpv").apply { mkdirs() }

            MpvFontConfig.ensure(app)
            mpv = MPVLib.create(app)
            justCreated = true
            opt("sub-fonts-dir", File(app.filesDir, "fonts").apply { mkdirs() }.absolutePath)
            created = true
            opt("config-dir", mpvDir.absolutePath)
            opt("config", "yes")
            // Only provide safety fallbacks when the user config omits a key,
            // so mpv.conf stays authoritative.
            fun fallback(key: String, value: String) {
                if (!MpvConfManager.mentions(conf, key)) opt(key, value)
            }
            fallback("vo", "gpu")
            fallback("gpu-context", "android")
            fallback("hwdec", "mediacodec")
            // vivo Pad 5 (Mali-G720 / Android 16) capture compatibility:
            // ImageReader is created as RGBA_8888 (PixelFormat 0x1 / GPU RGBA8),
            // but mpv's Android EGL context defaults to RGBX_8888 (0x2) on this
            // device. The producer/consumer format mismatch makes every
            // acquireLatestImage()/hardwareBuffer access throw
            // UnsupportedOperationException, so FXFG never gets a capture frame
            // (pushOk=0, generated=0, posted=0). Force mpv's EGL output to RGBA8
            // only when mpv.conf does not explicitly set egl-output-format:
            // the user's file is never rewritten and an explicit choice stays
            // authoritative. The prebuilt libfxfg-android.so and the
            // ImageReader format/usage (0x303) remain unchanged.
            fallback("egl-output-format", "rgba8")
            fallback("interpolation", "no")
            fallback("video-sync", "audio")
            fallback("tscale", "oversample")
            fallback("keep-open", "yes")
            fallback("idle", "yes")
            // Never let mpv open a window before the Android Surface is attached.
            opt("force-window", "no")
            fallback("keepaspect", "yes")
            fallback("panscan", "0")
            fallback("osc", "no")
            fallback("osd-level", "1")
            fallback("input-default-bindings", "no")
            fallback("input-vo-keyboard", "no")
            fallback("sub-auto", "no")
            fallback("audio-file-auto", "no")
            fallback("cache", "yes")
            fallback("ytdl", "no")
            opt("screenshot-format", "png")
            opt("screenshot-directory", File(app.filesDir, "screenshots").apply { mkdirs() }.absolutePath)
            mpvCore.init()
            mpvCore.addObserver(observer)
            mpvCore.addLogObserver(logObserver)

            observe("time-pos", MPVLib.MpvFormat.MPV_FORMAT_DOUBLE)
            observe("duration", MPVLib.MpvFormat.MPV_FORMAT_DOUBLE)
            observe("pause", MPVLib.MpvFormat.MPV_FORMAT_FLAG)
            observe("speed", MPVLib.MpvFormat.MPV_FORMAT_DOUBLE)
            observe("volume", MPVLib.MpvFormat.MPV_FORMAT_DOUBLE)
            observe("media-title", MPVLib.MpvFormat.MPV_FORMAT_STRING)
            observe("eof-reached", MPVLib.MpvFormat.MPV_FORMAT_FLAG)
            observe("container-fps", MPVLib.MpvFormat.MPV_FORMAT_DOUBLE)
            observe("estimated-vf-fps", MPVLib.MpvFormat.MPV_FORMAT_DOUBLE)
            observe("display-fps", MPVLib.MpvFormat.MPV_FORMAT_DOUBLE)
            observe("estimated-display-fps", MPVLib.MpvFormat.MPV_FORMAT_DOUBLE)
            observe("decoder-frame-drop-count", MPVLib.MpvFormat.MPV_FORMAT_INT64)
            observe("frame-drop-count", MPVLib.MpvFormat.MPV_FORMAT_INT64)
            observe("mistimed-frame-count", MPVLib.MpvFormat.MPV_FORMAT_INT64)
            observe("sid", MPVLib.MpvFormat.MPV_FORMAT_STRING)
            observe("aid", MPVLib.MpvFormat.MPV_FORMAT_STRING)
            observe("sub-delay", MPVLib.MpvFormat.MPV_FORMAT_DOUBLE)
            observe("sub-font-size", MPVLib.MpvFormat.MPV_FORMAT_INT64)
            observe("glsl-shaders", MPVLib.MpvFormat.MPV_FORMAT_STRING)
            observe("video-params/w", MPVLib.MpvFormat.MPV_FORMAT_INT64)
            observe("video-params/h", MPVLib.MpvFormat.MPV_FORMAT_INT64)
            observe("video-params/rotate", MPVLib.MpvFormat.MPV_FORMAT_INT64)
            observe("chapter", MPVLib.MpvFormat.MPV_FORMAT_INT64)
            logEffectiveOptions()
            initialized = true
        }
        result.onFailure {
            Log.e(TAG, "init failed", it)
            DiagLog.log("init", "libmpv 初始化失败")
            DiagLog.log("init", it)
        }
        if (!initialized && justCreated) {
            runCatching { mpvCore.destroy() }
            mpv = null
            created = false
        }
        DiagLog.log("init", if (initialized) "libmpv 初始化完成" else "libmpv 不可用")
        return initialized
    }

    private fun logEffectiveOptions() {
        val names = listOf(
            "config", "config-dir", "vo", "gpu-context", "hwdec", "hwdec-current",
            "egl-output-format", "force-window", "wid", "idle", "keep-open", "msg-level",
        )
        names.forEach { name ->
            val value = safeMpvProperty(name)
            DiagLog.log("opt", "$name=$value")
            if (name == "vo" && value != "null" && !value.startsWith("err(") && value.isNotBlank()) {
                effectiveVo = value
            }
        }
    }

    private fun safeMpvProperty(name: String): String =
        runCatching { mpvCore.getPropertyString(name) }.fold(
            onSuccess = { it ?: "null" },
            onFailure = { "err(${it.javaClass.simpleName}: ${it.message})" },
        )

    private fun opt(key: String, value: String) {
        runCatching { mpvCore.setOptionString(key, value) }
    }

    private fun observe(name: String, format: Int) {
        if (observed.add(name)) runCatching { mpvCore.observeProperty(name, format) }
    }

    /**
     * Binds the visible player SurfaceView. With framegen enabled this does
     * not feed mpv directly: an ImageReader receives mpv's GPU output and the
     * native FXFG render loop blits generated frames to this display surface.
     * If framegen is off or unavailable we fall back to the original direct
     * mpv Surface path.
     */
    fun attachDisplaySurface(surface: Surface, width: Int, height: Int) {
        if (!initialized) {
            DiagLog.log("surface", "跳过 attachDisplaySurface：libmpv 未初始化")
            return
        }
        val surfaceChanged = displaySurface !== surface
        DiagLog.log(
            "surface",
            "attachDisplaySurface valid=${surface.isValid} ${width}x$height " +
                "new=${surfaceChanged} hash=${System.identityHashCode(surface)}",
        )
        displaySurface = surface
        currentSurface = surface
        lastSurfaceFrameRate = -1.0
        deviceRefreshRate = readRefreshRate()
        // The same Surface is reused across rotations; only its geometry
        // changes. Let updateSurfaceSize() decide whether FXFG really needs a
        // restart, so duplicate surfaceChanged callbacks cannot reset the
        // output to a stale aspect ratio.
        if (surfaceAttached && !surfaceChanged) {
            updateSurfaceSize(width, height)
            return
        }
        val newW = max(width, 1)
        val newH = max(height, 1)
        // [2026-12-29 旋转黑屏修复] 旋转时若 Surface 对象被替换但 FXFG 正在运行、捕获尺寸未变，
        // 只做输出 Swapchain 热重绑，不销毁 FXFG 流、不切回 attachDirect、不重置 attemptKey。
        if (surfaceChanged && lsfgActive && surface.isValid) {
            displayWidth = newW
            displayHeight = newH
            if (reuseOutputDetached) {
                // 复用切集期间输出主动解绑，保留新 Surface 尺寸，等新集首帧前统一重绑
                maybeCompleteSurfaceLayout()
                return
            }
            val (capW, capH) = captureSizeForOutput()
            if (capW == lsfgWidth && capH == lsfgHeight) {
                if (hotRebindOutputSurface(surface, newW, newH, sameSurface = false, capW = capW, capH = capH)) {
                    maybeCompleteSurfaceLayout()
                    return
                }
            }
            DiagLog.log(
                "surface",
                "hotRebind=false sameSurface=false display=${newW}x$newH capture=${capW}x$capH " +
                    "running=${lsfgWidth}x$lsfgHeight valid=${surface.isValid} — fallback restart",
            )
        }
        // Geometry comes from the aspect-controlled Compose container and is
        // already in display orientation. Do NOT transpose it again here: a
        // portrait video fitted inside a landscape screen is legitimately
        // taller than wide, and normalizing by configuration would stretch it.
        displayWidth = newW
        displayHeight = newH
        // A new Surface object must never reuse the previous FXFG output
        // binding for a full restart path.
        if (surfaceChanged) lsfgAttemptKey = ""
        applyFrameGenOutput(force = true)
        maybeCompleteSurfaceLayout()
    }

    /** [2026-12-29 旋转黑屏修复] 仅调用原生 setOutputSurface 热更新输出 swapchain，保留 FXFG 流与捕获线程。 */
    private fun hotRebindOutputSurface(
        surface: Surface,
        width: Int,
        height: Int,
        sameSurface: Boolean,
        capW: Int,
        capH: Int,
    ): Boolean {
        if (!surface.isValid) return false
        return runCatching {
            LsfgFramegen.setOutputSurface(surface, width, height)
            val periodNs = if (deviceRefreshRate > 1.0) {
                (1_000_000_000.0 / deviceRefreshRate).roundToLong()
            } else {
                0L
            }
            LsfgFramegen.setVsyncPeriodNs(periodNs)
            applySurfaceFrameRate(if (fgEnabled) deviceRefreshRate else 0.0)
            lsfgAttemptKey = framegenKey(lsfgMultiplier.coerceAtLeast(2), lsfgWidth, lsfgHeight)
            DiagLog.log(
                "surface",
                "hotRebind=true sameSurface=$sameSurface display=${width}x$height capture=${capW}x$capH " +
                    "vsyncNs=$periodNs key=$lsfgAttemptKey",
            )
            true
        }.getOrElse { e ->
            DiagLog.log(
                "surface",
                "hotRebind=false sameSurface=$sameSurface display=${width}x$height capture=${capW}x$capH " +
                    "err=${e.message}",
            )
            false
        }
    }

    /**
     * [2027-01-01 冷启动形变修复] Compose 侧 onSizeChanged 的真实布局尺寸入口。
     * 只有这里写入的 measuredSurfaceWidth/Height 才可用于解除首帧布局门控。
     */
    fun onSurfaceViewMeasured(width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        measuredSurfaceWidth = width
        measuredSurfaceHeight = height
        updateSurfaceSize(width, height)
    }

    /**
     * libmpv's android gpu-context keeps its own swapchain size. Without
     * updating `android-surface-size` after rotation, the EGL surface keeps the
     * old (e.g. portrait) width/stride while the window is landscape, which
     * shows up as the picture being split into scrambled tiles.
     *
     * With framegen active the visible Surface belongs to FXFG, so mpv's
     * capture surface and the FXFG output swapchain have to be rebuilt for the
     * new geometry instead of only poking the property.
     */
    fun updateSurfaceSize(width: Int, height: Int) {
        if (!initialized) return
        if (width <= 0 || height <= 0) return
        // The SurfaceView is laid out by the aspect-controlled Compose
        // container, so its measured width/height are authoritative in the
        // current display orientation. Never transpose them by screen
        // orientation: "fit"/"fill" for a portrait video inside a landscape
        // screen intentionally produces a portrait-shaped Surface.
        val oldW = displayWidth
        val oldH = displayHeight
        val sizeChanged = width != oldW || height != oldH

        // [2026-12-29 旋转黑屏修复] 正在启动中只更新尺寸，跳过重复重启
        if (lsfgStarting) {
            if (sizeChanged) {
                displayWidth = width
                displayHeight = height
                // 启动过程中布局尺寸变化时同步刷新 attemptKey，避免 VR 就绪后因 display 尺寸变化被误判为需要重建
                if (lsfgWidth > 0 && lsfgHeight > 0) {
                    lsfgAttemptKey = framegenKey(lsfgMultiplier.coerceAtLeast(2), lsfgWidth, lsfgHeight)
                }
                DiagLog.log(
                    "surface",
                    "hotRebind=false lsfgStarting resize display=${oldW}x$oldH->${width}x$height " +
                        "capture=${lsfgWidth}x$lsfgHeight (skip restart)",
                )
            }
            maybeCompleteSurfaceLayout()
            return
        }

        // [2026-12-29 旋转黑屏修复] FXFG 已运行：显示尺寸变化但捕获尺寸未变时只热更新输出 swapchain，
        // 绝不 stopLsfgInternal / scheduleLsfgRestart / attachDirect。
        if (lsfgActive) {
            if (!sizeChanged) {
                DiagLog.log("surface", "skip duplicate FXFG resize (same size)")
                // [2026-12-29 起播闪烁第二次修复] 输出配置已匹配目标尺寸，检查是否可以撤除幕布
                maybeCompleteSurfaceLayout()
                return
            }
            displayWidth = width
            displayHeight = height
            deviceRefreshRate = readRefreshRate()
            lastSurfaceFrameRate = -1.0
            if (reuseOutputDetached) {
                if (lsfgWidth > 0 && lsfgHeight > 0) {
                    lsfgAttemptKey = framegenKey(lsfgMultiplier.coerceAtLeast(2), lsfgWidth, lsfgHeight)
                }
                maybeCompleteSurfaceLayout()
                return
            }
            val surface = displaySurface
            if (surface == null || !surface.isValid) {
                // [2027-01-01 旋转修复] 旋转过渡期显示 Surface 暂时不可用：只记录新尺寸，等新 Surface 到达后热重绑，不重启 FXFG
                DiagLog.log(
                    "surface",
                    "transient-display-surface resize ${oldW}x$oldH->${width}x$height running=${lsfgWidth}x$lsfgHeight keep-pipeline",
                )
                maybeCompleteSurfaceLayout()
                return
            }
            val (capW, capH) = captureSizeForOutput()
            val captureUnchanged = capW == lsfgWidth && capH == lsfgHeight
            if (surface != null && surface.isValid && captureUnchanged) {
                if (hotRebindOutputSurface(surface, width, height, sameSurface = true, capW = capW, capH = capH)) {
                    maybeCompleteSurfaceLayout()
                    return
                }
            }
            DiagLog.log(
                "surface",
                "hotRebind=false sameSurface=true display=${oldW}x$oldH->${width}x$height " +
                    "capture=${capW}x$capH running=${lsfgWidth}x$lsfgHeight " +
                    "surfaceValid=${surface?.isValid} — schedule restart",
            )
            applySurfaceFrameRate(if (fgEnabled) deviceRefreshRate else 0.0)
            // 仅捕获尺寸真的变化（或 surface 无效/热重绑失败）时才重建，缩短延迟到 150ms
            scheduleLsfgRestart(delayMs = 150L)
            maybeCompleteSurfaceLayout()
            return
        }

        displayWidth = width
        displayHeight = height
        if (!surfaceAttached) {
            maybeCompleteSurfaceLayout()
            return
        }
        if (width == lastSurfaceWidth && height == lastSurfaceHeight) {
            maybeCompleteSurfaceLayout()
            return
        }
        lastSurfaceWidth = width
        lastSurfaceHeight = height
        DiagLog.log("surface", "size=${width}x$height")
        runCatching { mpvCore.setPropertyString("android-surface-size", "${width}x$height") }
            .onFailure { DiagLog.log("surface", "设置 android-surface-size 失败: ${it.message}") }
        // [2026-12-29 起播闪烁第二次修复] 输出管道已按新尺寸配置，若比例匹配目标则撤除幕布并恢复播放
        maybeCompleteSurfaceLayout()
    }

    private fun normalizeOrientation(width: Int, height: Int): Pair<Int, Int> {
        if (width <= 0 || height <= 0 || width == height) return width to height
        val orientation = appContext?.resources?.configuration?.orientation ?: return width to height
        val wantsLandscape = width > height
        return when (orientation) {
            Configuration.ORIENTATION_LANDSCAPE ->
                if (!wantsLandscape) height to width else width to height
            Configuration.ORIENTATION_PORTRAIT ->
                if (wantsLandscape) height to width else width to height
            else -> width to height
        }
    }

    private fun scheduleLsfgRestart(delayMs: Long = 350L) {
        lsfgRestartRunnable?.let { mainHandler.removeCallbacks(it) }
        val runnable = Runnable {
            lsfgRestartRunnable = null
            if (initialized && fgEnabled) {
                DiagLog.log("surface", "surface settled — restart FXFG")
                applyFrameGenOutput(force = true)
            }
        }
        lsfgRestartRunnable = runnable
        mainHandler.postDelayed(runnable, delayMs)
    }

    private fun cancelScheduledLsfgRestart() {
        lsfgRestartRunnable?.let { mainHandler.removeCallbacks(it) }
        lsfgRestartRunnable = null
    }

    /**
     * [2027-01-01 旋转修复] SurfaceView 旋转/重建导致 surfaceDestroyed 时调用：
     * FXFG 正在运行时只解绑输出 ANativeWindow，保留捕获 ImageReader、FXFG 上下文与渲染线程，
     * 新 Surface 到达后由 attachDisplaySurface() 走 hotRebindOutputSurface 热绑定，避免重建黑屏。
     */
    fun onDisplaySurfaceDestroyed() {
        if (!initialized) return
        val keepPipeline = lsfgActive && fgEnabled
        DiagLog.log(
            "surface",
            "surface-destroyed keepPipeline=$keepPipeline lsfgActive=$lsfgActive lsfgStarting=$lsfgStarting " +
                "display=${displayWidth}x$displayHeight runningCapture=${lsfgWidth}x$lsfgHeight",
        )
        if (keepPipeline) {
            displaySurface = null
            currentSurface = null
            lastSurfaceFrameRate = -1.0
            runCatching { LsfgFramegen.setOutputSurface(null, 0, 0) }
                .onFailure { DiagLog.log("surface", "解绑 FXFG 输出 Surface 失败: ${it.message}") }
            return
        }
        // 未处于稳定 FXFG 状态：沿用完整清理，待新 Surface 重建输出
        detachSurface()
    }

    fun detachSurface() {
        lsfgToken++
        pendingLsfgCommit = null
        awaitingVisibleFrame = false
        firstFrameGateReleased = false
        cancelFirstFrameReveal()
        cancelFileLoadedCommit()
        mainHandler.removeCallbacks(refreshTracksRunnable)
        stopLsfgInternal()
        surfaceAttached = false
        mpvSurface = null
        appliedVo = ""
        currentSurface = null
        displaySurface = null
        displayWidth = 0
        displayHeight = 0
        lastSurfaceFrameRate = -1.0
        lastSurfaceWidth = 0
        lastSurfaceHeight = 0
        lsfgExecutor?.shutdownNow()
        lsfgExecutor = null
        if (!initialized) return
        // Uninit the video output before releasing the Surface so mpv never
        // touches a dead ANativeWindow (also mirrors mpv-android's lifecycle).
        runCatching { mpvCore.setPropertyString("vo", "null") }
        runCatching { mpvCore.setPropertyString("force-window", "no") }
        runCatching { mpvCore.detachSurface() }
        _state.update {
            it.copy(
                lsfgActive = false,
                lsfgStarting = false,
                lsfgAutoPassthrough = false,
                lsfgMultiplier = 0,
            )
        }
        clearLsfgPerformance()
    }

    private fun attachMpvTo(surface: Surface, width: Int, height: Int) {
        val changed = mpvSurface !== surface
        val surfaceHash = System.identityHashCode(surface)
        val captureSurface = runCatching { captureReader?.surface }.getOrNull()
        val isCaptureSurface = captureSurface != null && captureSurface === surface
        val attachStartAt = SystemClock.elapsedRealtime()
        DiagLog.log(
            "surface",
            "attachMpvTo hash=$surfaceHash captureHash=${captureSurface?.let { System.identityHashCode(it) } ?: "none"} " +
                "isCapture=$isCaptureSurface changed=$changed size=${width}x$height appliedVo=${appliedVo.ifBlank { "none" }}",
        )
        // attachSurface() only updates mpv's `wid` option. It does not
        // recreate an already-running gpu VO, so switching directly from the
        // visible SurfaceView to the capture ImageReader leaves mpv drawing
        // into the display while FXFG also blits into it (the large/small
        // duplicate image). Force a VO reinit by alternating the VO list name.
        // Keep gpu first in both variants: gpu-next/libplacebo changed the
        // captured frame on this device (portrait-stretched picture as soon
        // as framegen took over), while the original app only uses gpu.
        // Do not use vo=null here: that makes mpv insert the missing lavfi
        // rotate filter while it reconfigures, which loses 90° rotation.
        runCatching { mpvCore.attachSurface(surface) }
            .onSuccess {
                val afterAttachAt = SystemClock.elapsedRealtime()
                surfaceAttached = true
                mpvSurface = surface
                lastSurfaceWidth = width
                lastSurfaceHeight = height
                runCatching { mpvCore.setPropertyString("android-surface-size", "${width}x$height") }
                val afterSizeAt = SystemClock.elapsedRealtime()
                var voMs = 0L
                if (changed || appliedVo.isBlank()) {
                    val nextVo = if (changed && appliedVo.isNotBlank()) {
                        if (appliedVo == "gpu,lavfi") "gpu" else "gpu,lavfi"
                    } else {
                        "gpu"
                    }
                    val voStartAt = SystemClock.elapsedRealtime()
                    runCatching { mpvCore.setPropertyString("vo", nextVo) }
                    voMs = SystemClock.elapsedRealtime() - voStartAt
                    appliedVo = nextVo
                    DiagLog.log("surface", "mpv VO switch -> $nextVo")
                }
                val afterVoAt = SystemClock.elapsedRealtime()
                // Capture path (FXFG ImageReader) always receives the pure,
                // unmodified source frame: keepaspect=yes + panscan=0 +
                // aspect-override=-1. All fit/fill/stretch/16:9/4:3 geometry
                // is handled once by the SurfaceView container + FXFG output,
                // so mpv and the display never double-transform the picture.
                // On the direct display Surface we apply the same mode via mpv
                // so FXFG-off behaves identically to FXFG-on.
                applyAspectProperties(capture = isCaptureSurface)
                val afterAspectAt = SystemClock.elapsedRealtime()
                runCatching { mpvCore.setPropertyString("force-window", "yes") }
                val afterForceWindowAt = SystemClock.elapsedRealtime()
                // mpv 已切到新 Surface，此时才能安全关闭重建前保留的旧捕获 reader。
                releaseRetiredCaptureReaderIfDetached()
                val afterRetiredAt = SystemClock.elapsedRealtime()
                // [2027-01-02 性能] 不再在 VO 重建刚结束的主线程同步读取 6 个 mpv 属性做诊断，
                // 避免 getPropertyString 阻塞在 mpv 核心/VO 锁上，污染 attachCaptureMs；
                // 保留各子步骤耗时，便于后续定位真实瓶颈。
                DiagLog.log(
                    "switch-perf",
                    "phase=attach-steps hash=$surfaceHash capture=$isCaptureSurface changed=$changed " +
                        "size=${width}x$height vo=$appliedVo " +
                        "attachSurfaceMs=${afterAttachAt - attachStartAt} " +
                        "sizePropMs=${afterSizeAt - afterAttachAt} " +
                        "voMs=$voMs " +
                        "aspectMs=${afterAspectAt - afterVoAt} " +
                        "forceWindowMs=${afterForceWindowAt - afterAspectAt} " +
                        "retiredMs=${afterRetiredAt - afterForceWindowAt} " +
                        "totalMs=${afterRetiredAt - attachStartAt}",
                )
            }
            .onFailure {
                surfaceAttached = false
                mpvSurface = null
                DiagLog.log("surface", "attachSurface 失败 hash=$surfaceHash: ${it.message}")
            }
    }

    private fun attachDirect() {
        val surface = displaySurface ?: return
        attachMpvTo(surface, max(displayWidth, 1), max(displayHeight, 1))
    }

    private fun detachMpvOutput() {
        if (!initialized) return
        runCatching { mpvCore.setPropertyString("vo", "null") }
        runCatching { mpvCore.setPropertyString("force-window", "no") }
        runCatching { mpvCore.detachSurface() }
        surfaceAttached = false
        mpvSurface = null
        closeRetiredCaptureReader()
        appliedVo = ""
        lastSurfaceWidth = 0
        lastSurfaceHeight = 0
    }

    private fun executor(): ExecutorService {
        val current = lsfgExecutor
        if (current != null && !current.isShutdown) return current
        return Executors.newSingleThreadExecutor { r ->
            Thread(r, "lsfg-init").apply { isDaemon = true }
        }.also { lsfgExecutor = it }
    }

    /**
     * [2027-01-01 插帧复用] 判断新视频是否可复用当前捕获管线：
     * 仅要求同方向（横/竖，拒绝 90° 翻转导致约 3 倍拉伸）且长宽比差异不超过 35%，
     * 允许 16:9/4:3/21:9 等常见横向比例及分辨率差异通过拉伸捕获复用同一 FXFG 上下文；
     * 输出端按新的 SurfaceView 比例呈现，几何比例最终正确。
     */
    private fun captureAspectDelta(oldW: Int, oldH: Int, newW: Int, newH: Int): Float? {
        if (oldW <= 0 || oldH <= 0 || newW <= 0 || newH <= 0) return null
        val oldAspect = oldW.toFloat() / oldH.toFloat()
        val newAspect = newW.toFloat() / newH.toFloat()
        if ((oldAspect > 1f) != (newAspect > 1f)) return null
        return abs(oldAspect - newAspect) / newAspect
    }

    private fun captureAspectReusable(oldW: Int, oldH: Int, newW: Int, newH: Int): Boolean {
        val delta = captureAspectDelta(oldW, oldH, newW, newH) ?: return false
        return delta <= 0.35f
    }

    private fun captureResolutionReusable(oldW: Int, oldH: Int, newW: Int, newH: Int): Boolean {
        val oldLong = max(oldW, oldH)
        val newLong = max(newW, newH)
        // 旧捕获足够大，或至少达到 720p 级别：允许复用（新片源由 mpv 缩放到旧捕获面）
        return oldLong >= newLong || oldLong >= 1280
    }

    /** 输出/旋转热重绑判断用：复用期间当前管线捕获尺寸仍是权威值。 */
    private fun captureSizeForOutput(): Pair<Int, Int> {
        val raw = captureSize()
        if (lsfgReuseCaptureHold && lsfgActive && lsfgWidth > 0 && lsfgHeight > 0 &&
            captureAspectReusable(lsfgWidth, lsfgHeight, raw.first, raw.second)
        ) {
            return lsfgWidth to lsfgHeight
        }
        return raw
    }

    private fun applyReuseCaptureAspect() {
        if (!initialized) return
        // 把新片源拉伸填满旧捕获面，再由 FXFG 输出按新 SurfaceView 比例还原，
        // 避免 mpv 在旧捕获尺寸内留下黑边导致输出画面被二次缩放。
        runCatching {
            mpvCore.setPropertyDouble("panscan", 0.0)
            mpvCore.setPropertyString("keepaspect", "no")
            mpvCore.setPropertyString("video-aspect-override", "-1")
        }.onFailure {
            DiagLog.log("aspect", "apply reuse capture aspect failed: ${it.message}")
        }
    }

    private fun captureSize(): Pair<Int, Int> {
        val st = _state.value
        if (st.videoWidth > 0 && st.videoHeight > 0) {
            return computeCaptureSize(st.videoWidth, st.videoHeight, st.videoRotation)
        }
        val (orientedW, orientedH) = normalizeOrientation(displayWidth, displayHeight)
        return normalizeCaptureSize(orientedW, orientedH)
    }

    private fun ensureThermalMonitor(ctx: Context) {
        if (thermalMonitorStarted) return
        thermalMonitorStarted = true
        val pm = ctx.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        powerSaveMode = runCatching { pm.isPowerSaveMode }.getOrDefault(false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            thermalStatus = runCatching { pm.currentThermalStatus }.getOrDefault(0)
            val listener = PowerManager.OnThermalStatusChangedListener { status ->
                if (status == thermalStatus) return@OnThermalStatusChangedListener
                thermalStatus = status
                DiagLog.log(
                    "thermal",
                    "status=$status throttleEnabled=${fgConfig.thermalThrottleEnabled} " +
                        "downgrade=${fgConfig.thermalThrottleEnabled && status >= THERMAL_SEVERE}",
                )
                mainHandler.post {
                    if (fgEnabled) applyFrameGenOutput(force = false)
                }
            }
            runCatching { pm.addThermalStatusListener(listener) }
                .onSuccess { thermalListener = listener }
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                val current = appContext
                    ?.getSystemService(Context.POWER_SERVICE) as? PowerManager
                val now = runCatching { current?.isPowerSaveMode ?: false }.getOrDefault(false)
                if (now == powerSaveMode) return
                powerSaveMode = now
                DiagLog.log("thermal", "powersave=$now")
                mainHandler.post {
                    if (fgEnabled) applyFrameGenOutput(force = false)
                }
            }
        }
        runCatching {
            ContextCompat.registerReceiver(
                ctx,
                receiver,
                IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        }.onSuccess { thermalReceiver = receiver }
    }

    private fun refreshThermalState() {
        val ctx = appContext ?: return
        val pm = ctx.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        powerSaveMode = runCatching { pm.isPowerSaveMode }.getOrDefault(false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            thermalStatus = runCatching { pm.currentThermalStatus }.getOrDefault(thermalStatus)
        }
    }

    /** Thermal/power-save downgrade applies only at SEVERE (or battery saver) and can be disabled. */
    private fun thermalThrottleActive(): Boolean =
        fgConfig.thermalThrottleEnabled && (thermalStatus >= THERMAL_SEVERE || powerSaveMode)

    private fun activeFgConfig(): FrameGenConfig {
        if (!fgConfig.thermalThrottleEnabled) return fgConfig
        if (!thermalThrottleActive()) return fgConfig
        // MODERATE is informational only; SEVERE / power-save force the light
        // path so thermal pressure cannot be mistaken for normal quality.
        return fgConfig.copy(
            performanceMode = true,
            halfFlow = true,
            wideMotion = false,
            multiplier = fgConfig.multiplier.coerceAtMost(2),
        )
    }

    private fun effectiveMultiplier(): Int {
        val cap = activeFgConfig().multiplier.coerceIn(2, 6)
        if (!fgFillDisplay) return cap
        val base = _state.value.containerFps
        val refresh = if (deviceRefreshRate > 1.0) deviceRefreshRate else _performance.value.displayFps
        if (base > 1.0 && refresh > 1.0) {
            // Pick the largest integer multiplier whose output stays within the
            // panel refresh rate. 60fps on a 90Hz panel must not generate 120fps
            // just to be dropped again; when no multiplier fits, pass through.
            val maxAllowed = refresh * 1.02
            for (m in 6 downTo 2) {
                if (base * m <= maxAllowed) return minOf(m, cap)
            }
            return 0
        }
        return cap
    }

    private fun framegenKey(multiplier: Int, captureW: Int, captureH: Int): String =
        "$multiplier|${activeFgConfig().hashCode()}|$fgFillDisplay|" +
            "${displayWidth}x$displayHeight|${captureW}x$captureH"

    /** [2027-01-01 插帧复用] 只由倍率/插帧配置决定；捕获尺寸与长宽比由 trySelectReusePipeline 单独校验。 */
    private fun reuseConfigKey(multiplier: Int): String =
        "$multiplier|${activeFgConfig().hashCode()}"

    private fun cancelReuseWatchdog() {
        reuseWatchdogRunnable?.let { mainHandler.removeCallbacks(it) }
        reuseWatchdogRunnable = null
    }

    private fun cancelRevealVsync() {
        revealVsyncCallback?.let { Choreographer.getInstance().removeFrameCallback(it) }
        revealVsyncCallback = null
    }

    private fun clearReuseState() {
        cancelReuseWatchdog()
        cancelRevealVsync()
        reusePipelineEligible = false
        reusePipelineSelected = false
        reuseRevealPending = false
        reuseRevealScheduled = false
        reuseGateReleasePending = false
        reuseNeedsReset = false
        reuseOutputDetached = false
        dropCaptureFrames = false
        reuseNewFrameCount.set(0)
        reuseDrainAttempt = 0
        reuseDrainLastPosted = -1L
        reuseDrainStable = 0
    }

    private fun resetSwitchPerf(loadGen: Int, candidate: Boolean, reason: String) {
        switchStartAtMs = SystemClock.elapsedRealtime()
        switchFileLoadedAtMs = -1L
        switchGeomAtMs = -1L
        switchDecisionAtMs = -1L
        switchFirstNewFrameAtMs = -1L
        switchLsfgInitStartAtMs = -1L
        switchLsfgInitReadyAtMs = -1L
        switchSurfaceReadyAtMs = -1L
        switchGateReleaseAtMs = -1L
        switchStopDestroyMs = -1L
        switchAttachDirectMs = -1L
        switchCleanupMs = -1L
        switchCommitWaitMs = -1L
        switchAttachCaptureMs = -1L
        switchCommitTotalMs = -1L
        switchMode = "rebuild"
        switchReason = reason
        switchKey = ""
        if (candidate) {
            switchMode = "pending"
            switchReason = "candidate"
        }
        DiagLog.log(
            "switch-perf",
            "gen=$loadGen phase=load candidate=$candidate reason=$reason " +
                "prefetchKnownSize=${knownSizeForLog()}",
        )
    }

    private fun knownSizeForLog(): String =
        if (switchKnownWidth > 0 && switchKnownHeight > 0) {
            "${switchKnownWidth}x${switchKnownHeight}@${switchKnownRotation}"
        } else {
            "unknown"
        }

    private fun markReuseRejected(reason: String, key: String = "") {
        switchDecisionAtMs = SystemClock.elapsedRealtime()
        switchMode = "rebuild"
        switchReason = reason
        if (key.isNotBlank()) switchKey = key
        DiagLog.log(
            "switch-perf",
            "gen=$loadGeneration mode=rebuild reason=$reason key=$switchKey " +
                "lsfgActive=$lsfgActive starting=$lsfgStarting reuseKey=$lsfgReuseKey",
        )
    }

    private fun trySelectReusePipeline(): Boolean {
        if (!reusePipelineEligible) return false
        val st = _state.value
        val rejectReason = when {
            !fgEnabled -> "fg-disabled"
            !lsfgActive -> "pipeline-inactive"
            lsfgStarting -> "pipeline-starting"
            captureReader == null || captureThread == null -> "capture-missing"
            displaySurface?.isValid != true -> "display-invalid"
            st.videoWidth <= 0 || st.videoHeight <= 0 -> "no-geometry"
            else -> null
        }
        if (rejectReason != null) {
            markReuseRejected(rejectReason)
            return false
        }
        val multiplier = effectiveMultiplier()
        if (multiplier < 2) {
            markReuseRejected("multiplier-passthrough")
            return false
        }
        val (targetW, targetH) = captureSize()
        val runningW = lsfgWidth
        val runningH = lsfgHeight
        val configKey = reuseConfigKey(multiplier)
        val key = "$configKey|${runningW}x$runningH->${targetW}x$targetH"
        switchKey = key
        if (configKey != lsfgReuseKey) {
            markReuseRejected("config-mismatch new=$configKey", key)
            return false
        }
        if (runningW <= 0 || runningH <= 0) {
            markReuseRejected("capture-size-invalid", key)
            return false
        }
        val aspectDelta = captureAspectDelta(runningW, runningH, targetW, targetH)
        if (aspectDelta == null || aspectDelta > 0.35f) {
            markReuseRejected(
                "aspect-mismatch running=${runningW}x$runningH target=${targetW}x$targetH",
                key,
            )
            return false
        }
        if (!captureResolutionReusable(runningW, runningH, targetW, targetH)) {
            markReuseRejected(
                "resolution-too-low running=${runningW}x$runningH target=${targetW}x$targetH",
                key,
            )
            return false
        }
        // 命中可复用管线：不 stop/start FXFG，旧捕获尺寸保持；新片源由 mpv 拉伸填满旧捕获面，
        // 输出端 SurfaceView 按新比例热重绑并还原正确几何，跳过昂贵 Vulkan/FXFG 重建。
        cancelFileLoadedCommit()
        cancelScheduledLsfgRestart()
        cancelFirstFrameReveal()
        videoLoaded = true
        reusePipelineSelected = true
        lsfgReuseCaptureHold = true
        dropCaptureFrames = true
        reuseRevealPending = false
        reuseRevealScheduled = false
        reuseGateReleasePending = false
        applyReuseCaptureAspect()
        lsfgAttemptKey = framegenKey(multiplier, runningW, runningH)
        switchDecisionAtMs = SystemClock.elapsedRealtime()
        switchMode = "reuse"
        switchReason = if (runningW == targetW && runningH == targetH) "same-spec" else "same-orientation-scaled"
        DiagLog.log(
            "switch-perf",
            "gen=$loadGeneration mode=reuse-decision key=$key " +
                "capture=${runningW}x$runningH target=${targetW}x$targetH aspectDelta=" +
                "${"%.3f".format(aspectDelta)} mult=${multiplier}x display=${displayWidth}x$displayHeight",
        )
        clearAwaitingLsfgReady("reuse-pipeline")
        return true
    }

    private fun startReuseDrainCheck(reason: String) {
        if (reuseGateReleasePending) return
        reuseGateReleasePending = true
        reuseDrainAttempt = 0
        reuseDrainStable = 0
        // [2027-01-01 切集提速] 以当前 posted 作为首个采样基线：若队列已静默，
        // 连续两次采样一致即可放行（最短约 40ms），比固定首次探测少等约 20ms。
        reuseDrainLastPosted = LsfgFramegen.stats()?.posted ?: -1L
        scheduleReuseDrainTick(loadGeneration, reason)
    }

    private fun scheduleReuseDrainTick(generation: Int, reason: String) {
        val tick = object : Runnable {
            override fun run() {
                if (!initialized || generation != loadGeneration || !reusePipelineSelected || !awaitingVisibleFrame) {
                    reuseGateReleasePending = false
                    return
                }
                val posted = LsfgFramegen.stats()?.posted ?: 0L
                if (posted == reuseDrainLastPosted) reuseDrainStable++ else reuseDrainStable = 0
                reuseDrainLastPosted = posted
                reuseDrainAttempt++
                if (reuseDrainStable >= 2 || reuseDrainAttempt >= 10) {
                    if (reuseDrainStable < 2) {
                        DiagLog.log(
                            "switch-perf",
                            "gen=$generation mode=abort reason=pipeline-not-quiescent posted=$posted",
                        )
                        reuseGateReleasePending = false
                        failReuseAndRebuild("pipeline-not-quiescent")
                        return
                    }
                    reuseGateReleasePending = false
                    performFirstFrameGateRelease(reason, baselinePosted = posted)
                } else {
                    mainHandler.postDelayed(this, 20L)
                }
            }
        }
        // 第一次采样：确认暂停后旧集 present 队列已排空（posted 连续稳定两次，约 60ms 窗口）
        mainHandler.postDelayed(tick, 20L)
    }

    private fun scheduleReuseWatchdog(generation: Int, delayMs: Long = 900L) {
        cancelReuseWatchdog()
        val runnable = Runnable {
            reuseWatchdogRunnable = null
            if (generation != loadGeneration || !awaitingVisibleFrame || !reuseRevealPending) return@Runnable
            DiagLog.log(
                "switch-perf",
                "gen=$generation mode=abort reason=reuse-no-new-frame " +
                    "newFrames=${reuseNewFrameCount.get()} baselinePosted=$reuseBaselinePosted",
            )
            failReuseAndRebuild("reuse-no-new-frame")
        }
        reuseWatchdogRunnable = runnable
        mainHandler.postDelayed(runnable, delayMs)
    }

    /** 复用异常时在过渡层遮盖下回退到现有稳定重建路径。 */
    private fun failReuseAndRebuild(reason: String) {
        if (!initialized) return
        cancelReuseWatchdog()
        cancelRevealVsync()
        val generation = loadGeneration
        val wasGateReleased = firstFrameGateReleased
        switchDecisionAtMs = SystemClock.elapsedRealtime()
        switchMode = "rebuild"
        switchReason = reason
        switchFirstNewFrameAtMs = -1L
        reusePipelineSelected = false
        reuseRevealPending = false
        reuseRevealScheduled = false
        reuseGateReleasePending = false
        dropCaptureFrames = false
        reusePipelineEligible = false
        lsfgReuseCaptureHold = false
        lsfgAttemptKey = ""
        awaitingLsfgReady = fgEnabled
        stopLsfgInternal(detachMpv = false)
        attachDirect()
        cleanupCapture()
        applySmoothing(false, force = true)
        _state.update {
            it.copy(
                lsfgActive = false,
                lsfgStarting = false,
                lsfgAutoPassthrough = false,
                lsfgMultiplier = 0,
                lsfgError = null,
            )
        }
        if (generation != loadGeneration || !fgEnabled) {
            clearAwaitingLsfgReady("reuse-fallback-no-fg")
            if (!wasGateReleased) maybeReleaseFirstFrameGate("reuse-fallback-direct")
            return
        }
        // videoLoaded 在复用命中时已置 true，重建完成后会立即提交并重新走首帧捕获门控。
        applyFrameGenOutput(force = true)
        if (!wasGateReleased) {
            // 等待新 FXFG 提交完成后由 clearAwaitingLsfgReady 释放门控
            awaitingLsfgReady = true
        }
    }

    private fun checkReusePostedAndReveal(token: Int, generation: Int, attempt: Int) {
        if (!initialized || token != lsfgToken || generation != loadGeneration) return
        if (!reusePipelineSelected || !reuseRevealPending || !awaitingVisibleFrame || reuseRevealScheduled) return
        val posted = LsfgFramegen.stats()?.posted ?: 0L
        if (posted > reuseBaselinePosted) {
            reuseRevealScheduled = true
            scheduleRevealAfterVsync("reuse-first-new-frame")
            return
        }
        if (attempt < 16) {
            mainHandler.postDelayed({
                checkReusePostedAndReveal(token, generation, attempt + 1)
            }, 6L)
        }
    }

    private fun scheduleRevealAfterVsync(reason: String) {
        cancelRevealVsync()
        val generation = loadGeneration
        val cb = Choreographer.FrameCallback {
            revealVsyncCallback = null
            if (generation != loadGeneration || !awaitingVisibleFrame) return@FrameCallback
            if (reusePipelineSelected && reuseRevealPending) {
                val posted = LsfgFramegen.stats()?.posted ?: 0L
                if (posted <= reuseBaselinePosted) {
                    reuseRevealScheduled = false
                    return@FrameCallback
                }
            }
            revealFirstFrame(reason)
        }
        revealVsyncCallback = cb
        Choreographer.getInstance().postFrameCallback(cb)
    }

    /** Native bypass must be active while paused, seeking or playing at != 1x. */
    private fun applyRuntimeBypass() {
        if (!fgEnabled) return
        val suspended = smoothingSuspended ||
            _state.value.paused ||
            abs(_state.value.speed - 1.0) > 0.01
        LsfgFramegen.setBypass(fgConfig.bypass || suspended)
    }

    private fun applyFrameGenOutput(force: Boolean = false) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { applyFrameGenOutput(force) }
            return
        }
        val thermalThrottled = fgEnabled && thermalThrottleActive()
        if (_state.value.lsfgThermalThrottled != thermalThrottled) {
            _state.update { it.copy(lsfgThermalThrottled = thermalThrottled) }
        }
        val ctx = appContext ?: return
        if (displaySurface == null) return
        if (!fgEnabled) {
            lsfgAttemptKey = ""
            stopLsfgInternal(detachMpv = false)
            attachDirect()
            cleanupCapture()
            // [2026-12-29 S4] 直通/关闭 FXFG 时按「无伪影（mpv原生）」开关决定是否启用原生插值
            applySmoothing(mpvNativeInterpolation, force = true)
            _state.update {
                it.copy(
                    lsfgActive = false,
                    lsfgStarting = false,
                    lsfgAutoPassthrough = false,
                    lsfgMultiplier = 0,
                    lsfgError = null,
                )
            }
            // [2026-12-29 起播闪烁第三次修复] 用户在门控等待期间关闭插帧：解除 FXFG 等待
            clearAwaitingLsfgReady("fg-disabled")
            return
        }
        if (!LsfgFramegen.isAvailable || Build.VERSION.SDK_INT < 28) {
            lsfgAttemptKey = ""
            stopLsfgInternal(detachMpv = false)
            attachDirect()
            cleanupCapture()
            applySmoothing(false, force = true)
            val reason = when {
                !LsfgFramegen.isAvailable -> "FXFG 原生库未加载"
                Build.VERSION.SDK_INT < 28 -> "系统版本过低，无法读取 HardwareBuffer"
                else -> "FXFG 原生库不可用或未就绪"
            }
            _state.update {
                it.copy(
                    lsfgActive = false,
                    lsfgStarting = false,
                    lsfgAutoPassthrough = false,
                    lsfgMultiplier = 0,
                    lsfgError = reason,
                )
            }
            // [2026-12-29 起播闪烁第三次修复] FXFG 不可用回退直出：解除 FXFG 等待
            clearAwaitingLsfgReady("lsfg-unavailable")
            return
        }
        if (_state.value.videoWidth <= 0 || _state.value.videoHeight <= 0) {
            // Audio-only or dimensions not known yet: stay on the direct path
            // until video params arrive, then applyFrameGenOutput() is retried.
            // [2026-12-29 起播闪烁修复] 参数不完整阶段不要每次回调都重复
            // stopLsfgInternal() + attachDirect()；只在 FXFG 正在运行/启动中，
            // 或首次尚未挂载直出 Surface 时处理一次。
            if (lsfgActive || lsfgStarting) {
                lsfgAttemptKey = ""
                stopLsfgInternal(detachMpv = false)
                attachDirect()
                cleanupCapture()
                applySmoothing(false, force = true)
                _state.update {
                    it.copy(
                        lsfgActive = false,
                        lsfgStarting = false,
                        lsfgAutoPassthrough = false,
                        lsfgMultiplier = 0,
                        lsfgError = null,
                    )
                }
            } else if (!surfaceAttached) {
                lsfgAttemptKey = ""
                attachDirect()
                applySmoothing(false, force = true)
                _state.update {
                    it.copy(
                        lsfgActive = false,
                        lsfgStarting = false,
                        lsfgAutoPassthrough = false,
                        lsfgMultiplier = 0,
                        lsfgError = null,
                    )
                }
            }
            return
        }
        val multiplier = effectiveMultiplier()
        if (multiplier < 2) {
            // Auto mode: the source already matches the panel refresh rate,
            // interpolation would only waste GPU time and add latency.
            lsfgAttemptKey = "passthrough|${activeFgConfig().hashCode()}|$fgFillDisplay|" +
                "${displayWidth}x$displayHeight"
            stopLsfgInternal(detachMpv = false)
            attachDirect()
            cleanupCapture()
            applySmoothing(false, force = true)
            _state.update {
                it.copy(
                    lsfgActive = false,
                    lsfgStarting = false,
                    lsfgAutoPassthrough = true,
                    lsfgMultiplier = 0,
                    lsfgError = null,
                )
            }
            // [2026-12-29 起播闪烁第三次修复] 自动直通（multiplier < 2）：解除 FXFG 等待
            clearAwaitingLsfgReady("lsfg-passthrough")
            return
        }
        val (captureW, captureH) = captureSizeForOutput()
        val key = framegenKey(multiplier, captureW, captureH)
        val running = lsfgActive || lsfgStarting
        if (key == lsfgAttemptKey && (!force || running)) return
        // 若因倍率/配置/几何变化确实必须重建，则使用当前视频目标捕获尺寸并解除旧捕获保持
        var startW = captureW
        var startH = captureH
        if (lsfgReuseCaptureHold) {
            val (targetW, targetH) = captureSize()
            if (targetW != captureW || targetH != captureH) {
                startW = targetW
                startH = targetH
            }
        }
        lsfgReuseCaptureHold = false
        val startKey = framegenKey(multiplier, startW, startH)
        lsfgAttemptKey = startKey
        startLsfg(multiplier, startW, startH)
    }

    private fun startLsfg(multiplier: Int, captureW: Int, captureH: Int) {
        val ctx = appContext ?: return
        // Keep mpv on a real GPU output while the offscreen reader is rebuilt.
        // If we leave it on vo=null, mpv cannot apply the container rotation
        // (its lavfi rotate filter is not in this libmpv build), and the
        // video stays sideways even after the gpu VO is reattached.
        // [2027-01-02 细分诊断] 分别记录旧 FXFG 销毁、attachDirect、cleanup 耗时
        val syncGen = loadGeneration
        val oldCaptureSurface = captureReader?.let { r -> runCatching { r.surface }.getOrNull() }
        val oldCaptureAttached = surfaceAttached && oldCaptureSurface != null &&
            mpvSurface != null && mpvSurface === oldCaptureSurface
        val stopStartAt = SystemClock.elapsedRealtime()
        stopLsfgInternal(detachMpv = false)
        val stopEndAt = SystemClock.elapsedRealtime()
        // [2027-01-01 冷启动提速] mpv 已经在可见直出 Surface 上时不再重复 attachDirect，
        // 避免无意义的 VO 重建与 VIDEO_RECONFIG 事件（冷启动预热会被该事件重置几何防抖）。
        val alreadyOnDisplay = surfaceAttached && captureReader == null &&
            mpvSurface != null && mpvSurface === displaySurface &&
            displaySurface?.isValid == true
        // [2027-01-02 方案A] 异比例热重建：旧 FXFG 已销毁，但 mpv 仍可留在旧捕获 Surface 上；
        // 跳过 attachDirect 中转（约 160~360ms 的 VO 重建），等新 reader 就绪后直接 attach 到新捕获面。
        // 同时保留旧 reader 打开，直到 mpv 真正切走后再关闭，避免 mpv 写入已关闭 Surface。
        val retainOldCapture = !alreadyOnDisplay && oldCaptureAttached && captureReader != null
        var attachDirectMs = -1L
        if (!alreadyOnDisplay && !retainOldCapture) {
            val attachStartAt = SystemClock.elapsedRealtime()
            attachDirect()
            attachDirectMs = SystemClock.elapsedRealtime() - attachStartAt
        }
        val cleanupStartAt = SystemClock.elapsedRealtime()
        var cleanupMs = 0L
        if (retainOldCapture) {
            closeRetiredCaptureReader()
            retiredCaptureReader = captureReader
            captureReader = null
            captureThread = null
            cleanupMs = SystemClock.elapsedRealtime() - cleanupStartAt
        } else {
            cleanupCapture()
            cleanupMs = SystemClock.elapsedRealtime() - cleanupStartAt
        }
        val stopDestroyMs = stopEndAt - stopStartAt
        if (syncGen == loadGeneration) {
            switchStopDestroyMs = stopDestroyMs
            switchAttachDirectMs = attachDirectMs
            switchCleanupMs = cleanupMs
        }
        DiagLog.log(
            "switch-perf",
            "gen=$syncGen phase=start-sync stopDestroyMs=$stopDestroyMs attachDirectMs=$attachDirectMs " +
                "cleanupMs=$cleanupMs skipAttach=$alreadyOnDisplay retainOldCapture=$retainOldCapture",
        )
        val token = ++lsfgToken
        val activeConfig = activeFgConfig()
        lsfgStarting = true
        lsfgActive = false
        lsfgMultiplier = multiplier
        lsfgReuseKey = reuseConfigKey(multiplier)
        lsfgReuseCaptureHold = false
        // 启动期即记录目标捕获尺寸，供布局在启动窗口内变化时维护 attemptKey
        lsfgWidth = captureW
        lsfgHeight = captureH
        lastStats = null
        lastStatsAt = 0L
        val videoState = _state.value
        DiagLog.log(
            "lsfg",
            "start display=${displayWidth}x$displayHeight " +
                "video=${videoState.videoWidth}x${videoState.videoHeight} rot=${videoState.videoRotation} " +
                "aspect=${videoState.aspectMode} " +
                "capture=${captureW}x$captureH mult=${multiplier}x " +
                "flow=${if (activeConfig.halfFlow) "half" else "full"} " +
                "perf=${activeConfig.performanceMode} wide=${activeConfig.wideMotion} " +
                "timing=$fgGpuTiming refresh=$deviceRefreshRate " +
                "${mpvRenderOptionsText()} " +
                "thermal=$thermalStatus powersave=$powerSaveMode " +
                "thermalThrottle=${thermalThrottledText()}",
        )
        _state.update {
            it.copy(
                lsfgActive = false,
                lsfgStarting = true,
                lsfgAutoPassthrough = false,
                lsfgMultiplier = multiplier,
                lsfgError = null,
            )
        }
        clearLsfgPerformance()
        val periodNs = if (deviceRefreshRate > 1.0) {
            (1_000_000_000.0 / deviceRefreshRate).roundToLong()
        } else {
            0L
        }
        val initSwitchGen = loadGeneration
        executor().execute {
            val setupStartNs = SystemClock.elapsedRealtime()
            val thread = HandlerThread("lsfg-capture").apply { start() }
            cbCount.set(0)
            nullImgCount.set(0)
            nullBufCount.set(0)
            pushOkCount.set(0)
            pushErrCount.set(0)
            capErrLogCount.set(0)
            captureSurfaceHash = 0
            syntheticTsOffsetNs = 0L
            lastPushedTsNs = 0L
            reuseNeedsReset = false
            reuseNewFrameCount.set(0)
            // [2027-01-01 P0-1] 默认纯 GPU 用途（移除冗余 USAGE_CPU_READ_OFTEN），失败自动回退旧 usage
            val gpuOnlyUsage = HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE or
                HardwareBuffer.USAGE_GPU_COLOR_OUTPUT
            val legacyUsage = gpuOnlyUsage or HardwareBuffer.USAGE_CPU_READ_OFTEN
            val forcedLegacy = forceLegacyCaptureUsage
            var actualUsage = if (forcedLegacy) legacyUsage else gpuOnlyUsage
            var usageFallbackReason: String? = if (forcedLegacy) {
                "persisted:${captureUsageFallbackReason.ifBlank { "legacy" }}"
            } else {
                null
            }
            val reader = try {
                // RGBA_8888 (0x1) is intentional and must stay in sync with the
                // egl-output-format=rgba8 fallback injected in ensureInit().
                fun createReader(usage: Long): ImageReader = ImageReader.newInstance(
                    captureW,
                    captureH,
                    PixelFormat.RGBA_8888,
                    5,
                    usage,
                )
                val created = try {
                    createReader(actualUsage)
                } catch (t: Throwable) {
                    if (forcedLegacy) throw t
                    actualUsage = legacyUsage
                    usageFallbackReason =
                        "create:${t.javaClass.simpleName}:${t.message ?: "unknown"}"
                    forceLegacyCaptureUsage = true
                    captureUsageFallbackReason = usageFallbackReason.orEmpty()
                    DiagLog.log(
                        "lsfg-cap",
                        "gpu-only usage create failed, fallback to legacy usage=0x${legacyUsage.toString(16)} " +
                            "reason=$usageFallbackReason",
                    )
                    createReader(legacyUsage)
                }
                created.also { r ->
                    val surfaceHash = System.identityHashCode(r.surface)
                    captureSurfaceHash = surfaceHash
                    DiagLog.logLazy("lsfg-cap") {
                        "ImageReader created surfaceHash=$surfaceHash " +
                            "usage=0x${actualUsage.toString(16)} gpuOnly=${actualUsage == gpuOnlyUsage} " +
                            "fallback=${usageFallbackReason ?: "none"} " +
                            "format=${PixelFormat.RGBA_8888} maxImages=5 size=${captureW}x${captureH}"
                    }
                    r.setOnImageAvailableListener(
                        { source ->
                            if (token != lsfgToken) return@setOnImageAvailableListener
                            val cb = cbCount.incrementAndGet()
                            if (cb == 1) {
                                DiagLog.logLazy("lsfg-cap") {
                                    "firstImageAvailable cb=1 firstFrameMs=${SystemClock.elapsedRealtime() - setupStartNs} " +
                                        "usage=0x${actualUsage.toString(16)} gpuOnly=${actualUsage == gpuOnlyUsage} " +
                                        "fallback=${usageFallbackReason ?: "none"}"
                                }
                            }
                            // 运行期不兼容（取帧异常 / 空 HardwareBuffer / push 异常）时回退 legacy usage 并重启捕获
                            val triggerRuntimeFallback = { reason: String ->
                                if (actualUsage == gpuOnlyUsage && !forceLegacyCaptureUsage) {
                                    forceLegacyCaptureUsage = true
                                    captureUsageFallbackReason = "runtime:$reason"
                                    DiagLog.log(
                                        "lsfg-cap",
                                        "gpu-only usage runtime incompatible usage=0x${gpuOnlyUsage.toString(16)} " +
                                            "fallback to legacy usage reason=$reason",
                                    )
                                    mainHandler.postDelayed({
                                        if (token != lsfgToken) return@postDelayed
                                        lsfgAttemptKey = ""
                                        stopLsfgInternal(detachMpv = false)
                                        attachDirect()
                                        cleanupCapture()
                                        applySmoothing(false, force = true)
                                        val nextMultiplier = effectiveMultiplier()
                                        if (nextMultiplier >= 2) {
                                            val (cw, ch) = captureSize()
                                            lsfgAttemptKey = framegenKey(nextMultiplier, cw, ch)
                                            startLsfg(nextMultiplier, cw, ch)
                                        } else {
                                            applyFrameGenOutput(force = true)
                                        }
                                    }, 80L)
                                }
                            }
                            var acquireFailed = false
                            val image = try {
                                source.acquireLatestImage()
                            } catch (t: Throwable) {
                                acquireFailed = true
                                triggerRuntimeFallback("acquire:${t.javaClass.simpleName}")
                                val firstErr = recordCapError("acquireLatestImage", t)
                                if (firstErr || cb == 1 || cb % 60 == 0) {
                                    logCapSummary(cb, -1, -1, -1, -1L)
                                }
                                null
                            }
                            if (image == null) {
                                if (!acquireFailed) {
                                    nullImgCount.incrementAndGet()
                                    if (cb == 1 || cb % 60 == 0) {
                                        logCapSummary(cb, -1, -1, -1, -1L)
                                    }
                                }
                            } else {
                                // [2027-01-01 同规格切集复用] 切集遮罩期间丢弃旧集/暂停期捕获帧，避免跨集残影
                                if (dropCaptureFrames && token == lsfgToken) {
                                    runCatching { image.close() }
                                    return@setOnImageAvailableListener
                                }
                                var fmt = -1
                                var imgW = -1
                                var imgH = -1
                                var ts = -1L
                                var firstErr = false
                                try {
                                    fmt = image.format
                                    imgW = image.width
                                    imgH = image.height
                                    val buffer = image.hardwareBuffer
                                    if (buffer == null) {
                                        nullBufCount.incrementAndGet()
                                        triggerRuntimeFallback("null-hardware-buffer")
                                    } else {
                                        fmt = buffer.format
                                        imgW = buffer.width
                                        imgH = buffer.height
                                        val rawTs = if (image.timestamp > 0L) {
                                            image.timestamp
                                        } else {
                                            System.nanoTime()
                                        }
                                        val pushingReuse = reusePipelineSelected &&
                                            reuseRevealPending && token == lsfgToken
                                        if (pushingReuse && reuseNeedsReset) {
                                            // 强制首帧新集时间戳与前帧间隔 >500ms，触发原生光流 resetBefore
                                            val target = if (lastPushedTsNs > 0L) {
                                                lastPushedTsNs + 600_000_000L
                                            } else {
                                                rawTs
                                            }
                                            syntheticTsOffsetNs = target - rawTs
                                            reuseNeedsReset = false
                                        }
                                        ts = rawTs + syntheticTsOffsetNs
                                        if (LsfgFramegen.pushFrame(buffer, ts)) {
                                            lastPushedTsNs = ts
                                            val okCount = pushOkCount.incrementAndGet()
                                            if (pushingReuse) {
                                                val newCount = reuseNewFrameCount.incrementAndGet()
                                                if (newCount == 1 && switchFirstNewFrameAtMs < 0L) {
                                                    switchFirstNewFrameAtMs = SystemClock.elapsedRealtime()
                                                }
                                                // [2027-01-01 插帧提速] 旧集队列已在暂停期间静默 + 旧捕获帧全丢弃，
                                                // 首个被接受的新集捕获帧即属于新视频；立即轮询 posted 并接下一 VSync。
                                                if (newCount >= 1) {
                                                    mainHandler.post {
                                                        checkReusePostedAndReveal(token, loadGeneration, 0)
                                                    }
                                                }
                                            } else if (okCount == 1) {
                                                if (switchFirstNewFrameAtMs < 0L) {
                                                    switchFirstNewFrameAtMs = SystemClock.elapsedRealtime()
                                                }
                                                mainHandler.post {
                                                    if (token == lsfgToken) onCaptureFrameAvailable()
                                                }
                                            }
                                        } else {
                                            pushErrCount.incrementAndGet()
                                            triggerRuntimeFallback("push-frame-failed")
                                        }
                                    }
                                } catch (t: Throwable) {
                                    firstErr = recordCapError("callback", t)
                                    triggerRuntimeFallback("callback:${t.javaClass.simpleName}")
                                } finally {
                                    try {
                                        image.close()
                                    } catch (t: Throwable) {
                                        firstErr = recordCapError("close", t) || firstErr
                                    }
                                    if (firstErr || cb == 1 || cb % 60 == 0) {
                                        logCapSummary(cb, fmt, imgW, imgH, ts)
                                    }
                                }
                            }
                        },
                        Handler(thread.looper),
                    )
                }
            } catch (t: Throwable) {
                thread.quitSafely()
                mainHandler.post { lsfgInitFailed(token, "创建捕获 Surface 失败: ${t.message}") }
                return@execute
            }
            if (token != lsfgToken) {
                reader.close()
                thread.quitSafely()
                return@execute
            }
            if (awaitingVisibleFrame && firstFrameGateReleased) {
                // FXFG 重新初始化期间继续保持黑幕，等新首帧到达后再揭幕
                revealFirstFrameRunnable?.let { mainHandler.removeCallbacks(it) }
                revealFirstFrameRunnable = null
                scheduleRevealFallback(1000L)
            }
            captureReader = reader
            captureThread = thread
            // Native init/destroy must be strictly serialized. A rotation
            // can request a restart while the previous init is still running;
            // destroying that context underneath it leaves the output
            // surface frozen or black until the app is restarted.
            // [2027-01-02 诊断] 记录 FXFG 初始化阶段耗时，便于定位跨比例重建瓶颈
            val initStartAt = SystemClock.elapsedRealtime()
            if (initSwitchGen == loadGeneration) switchLsfgInitStartAtMs = initStartAt
            DiagLog.log(
                "switch-perf",
                "gen=$initSwitchGen phase=lsfg-init-start capture=${captureW}x$captureH mult=${multiplier}x",
            )
            val rc = synchronized(lsfgNativeLock) {
                LsfgFramegen.init(
                    ctx,
                    captureW,
                    captureH,
                    multiplier,
                    activeConfig,
                    periodNs,
                )
            }
            val initReadyAt = SystemClock.elapsedRealtime()
            if (initSwitchGen == loadGeneration) switchLsfgInitReadyAtMs = initReadyAt
            DiagLog.log(
                "switch-perf",
                "gen=$initSwitchGen phase=lsfg-init-ready rc=$rc elapsedMs=${initReadyAt - initStartAt}",
            )
            if (token != lsfgToken) {
                synchronized(lsfgNativeLock) {
                    cleanupCapture()
                    LsfgFramegen.destroy()
                }
                return@execute
            }
            if (rc != LsfgFramegen.OK) {
                synchronized(lsfgNativeLock) {
                    cleanupCapture()
                    LsfgFramegen.destroy()
                }
                mainHandler.post { lsfgInitFailed(token, "FXFG 初始化失败 code=$rc") }
                return@execute
            }
            mainHandler.post {
                if (token != lsfgToken) {
                    synchronized(lsfgNativeLock) {
                        cleanupCapture()
                        LsfgFramegen.destroy()
                    }
                    return@post
                }
                val display = displaySurface
                if (display == null) {
                    synchronized(lsfgNativeLock) {
                        cleanupCapture()
                        LsfgFramegen.destroy()
                    }
                    return@post
                }
                val commit = {
                    commitLsfgOutput(
                        token,
                        display,
                        reader,
                        captureW,
                        captureH,
                        multiplier,
                        periodNs,
                    )
                }
                if (videoLoaded) {
                    pendingLsfgCommit = null
                    commit()
                } else {
                    // mpv must stay on the visible gpu VO until the file is
                    // loaded, otherwise its missing lavfi rotate filter leaves
                    // the video sideways. The output switch is committed from
                    // FILE_LOADED once rotation has been applied.
                    pendingLsfgCommit = commit
                    DiagLog.log("lsfg", "等待 FILE_LOADED 后切换输出")
                }
            }
        }
    }

    private fun commitLsfgOutput(
        token: Int,
        display: Surface,
        reader: ImageReader,
        captureW: Int,
        captureH: Int,
        multiplier: Int,
        periodNs: Long,
    ) {
        if (token != lsfgToken) return
        val commitGen = loadGeneration
        val commitEnterAt = SystemClock.elapsedRealtime()
        val commitWaitMs = if (switchLsfgInitReadyAtMs > 0L) {
            (commitEnterAt - switchLsfgInitReadyAtMs).coerceAtLeast(0L)
        } else {
            -1L
        }
        if (commitGen == loadGeneration) switchCommitWaitMs = commitWaitMs
        // A rotation/flip can land between FXFG init and this commit. The
        // capture reader was sized for the old geometry, so committing it
        // would feed a portrait frame into a landscape swapchain (the picture
        // becomes stretched about a second after rotating). Rebuild instead.
        val (expectedW, expectedH) = captureSize()
        if (display !== displaySurface || captureW != expectedW || captureH != expectedH) {
            DiagLog.log(
                "lsfg",
                "丢弃过期捕获 ${captureW}x$captureH，当前 ${expectedW}x$expectedH " +
                    "surface=${if (display === displaySurface) "same" else "changed"}",
            )
            lsfgActive = false
            lsfgStarting = false
            lsfgAttemptKey = ""
            synchronized(lsfgNativeLock) {
                cleanupCapture()
                LsfgFramegen.destroy()
            }
            scheduleLsfgRestart()
            return
        }
        // Switch mpv to the capture Surface first. attachMpvTo() alternates the
        // VO list, which makes mpv reinitialize the running VO on the new
        // `wid` and releases the visible SurfaceView producer without going
        // through vo=null (which would break 90° autorotation).
        val attachCaptureStartAt = SystemClock.elapsedRealtime()
        attachMpvTo(reader.surface, captureW, captureH)
        val attachCaptureMs = SystemClock.elapsedRealtime() - attachCaptureStartAt
        if (token != lsfgToken) return
        synchronized(lsfgNativeLock) {
            if (token != lsfgToken) {
                cleanupCapture()
                LsfgFramegen.destroy()
                return
            }
            LsfgFramegen.setOutputSurface(display, displayWidth, displayHeight)
            LsfgFramegen.setVsyncPeriodNs(periodNs)
        }
        val commitDoneAt = SystemClock.elapsedRealtime()
        if (commitGen == loadGeneration) {
            switchAttachCaptureMs = attachCaptureMs
            switchCommitTotalMs = commitDoneAt - commitEnterAt
        }
        DiagLog.log(
            "switch-perf",
            "gen=$commitGen phase=commit-done commitWaitMs=$commitWaitMs " +
                "attachCaptureMs=$attachCaptureMs commitMs=${commitDoneAt - commitEnterAt}",
        )
        DiagLog.log(
            "lsfg-diag",
            "captureHash=$captureSurfaceHash readerHash=${System.identityHashCode(reader.surface)} " +
                LsfgFramegen.swapchainDiag(),
        )
        mainHandler.postDelayed({
            if (lsfgActive && token == lsfgToken) logMpvGeometry("capture")
        }, 450L)
        lsfgWidth = captureW
        lsfgHeight = captureH
        lsfgReuseKey = reuseConfigKey(multiplier)
        lsfgReuseCaptureHold = false
        lsfgActive = true
        lsfgStarting = false
        applySmoothing(true, force = true)
        applyRuntimeBypass()
        startStats()
        _state.update {
            it.copy(
                lsfgActive = true,
                lsfgStarting = false,
                lsfgAutoPassthrough = false,
                lsfgMultiplier = multiplier,
                lsfgError = null,
            )
        }
        // [2026-12-29 起播闪烁第三次修复] FXFG 已接管输出（lsfgActive=true），解除 FXFG 等待；
        // [2027-01-01 闪烁修复] 此时仍保持黑幕，等首个真实捕获帧再揭幕（见 revealFirstFrame）
        clearAwaitingLsfgReady("lsfg-active")
        // 冷启动预热失败后重新启动等场景下 awaiting 可能已提前清除，这里统一再尝试释放门控
        maybeReleaseFirstFrameGate("lsfg-active")
        if (awaitingVisibleFrame && firstFrameGateReleased) {
            if (pushOkCount.get() > 0) scheduleRevealFirstFrame(120L, "capture-ready")
            scheduleRevealFallback(1000L)
        }
        val activeConfig = activeFgConfig()
        val activeVideo = _state.value
        DiagLog.log(
            "lsfg",
            "active video=${activeVideo.videoWidth}x${activeVideo.videoHeight} rot=${activeVideo.videoRotation} " +
                "aspect=${activeVideo.aspectMode} " +
                "capture=${captureW}x$captureH mult=${multiplier}x " +
                "flow=${if (activeConfig.halfFlow) "half" else "full"} " +
                "perf=${activeConfig.performanceMode} wide=${activeConfig.wideMotion} " +
                "timing=$fgGpuTiming ${mpvRenderOptionsText()} " +
                "thermal=$thermalStatus powersave=$powerSaveMode " +
                "thermalThrottle=${thermalThrottledText()}",
        )
    }

    private fun lsfgInitFailed(token: Int, message: String) {
        if (token != lsfgToken) return
        lsfgActive = false
        lsfgStarting = false
        lsfgMultiplier = 0
        lsfgAttemptKey = ""
        synchronized(lsfgNativeLock) {
            cleanupCapture()
            LsfgFramegen.destroy()
        }
        attachDirect()
        applySmoothing(false, force = true)
        _state.update {
            it.copy(
                lsfgActive = false,
                lsfgStarting = false,
                lsfgAutoPassthrough = false,
                lsfgMultiplier = 0,
                lsfgError = null,
            )
        }
        clearLsfgPerformance()
        DiagLog.log("lsfg", message)
        // [2026-12-29 起播闪烁第三次修复] FXFG 启动失败已回退直出：解除 FXFG 等待
        clearAwaitingLsfgReady("lsfg-failed")
    }

    private fun logMpvGeometry(stage: String) {
        val props = listOf(
            "vo", "current-vo", "vo-configured", "wid", "android-surface-size",
            "estimated-frame-count", "vo-delayed-frame-count", "hwdec", "hwdec-current",
            "egl-output-format", "keepaspect", "panscan", "video-aspect-override",
            "video-zoom", "video-params/w", "video-params/h", "video-params/par",
            "video-params/aspect", "width", "height", "dwidth", "dheight",
            "osd-dimensions/w", "osd-dimensions/h", "osd-dimensions/aspect",
        )
        DiagLog.logLazy("mpv-geom") {
            val summary = props.joinToString(" ") { name -> "$name=${safeMpvProperty(name)}" }
            "$stage display=${displayWidth}x$displayHeight capture=${lsfgWidth}x$lsfgHeight $summary"
        }
    }

    private fun recordCapError(stage: String, t: Throwable): Boolean {
        val n = capErrLogCount.incrementAndGet()
        if (n <= 5) {
            DiagLog.logLazy("lsfg-cap") { "err#$n stage=$stage ${t.javaClass.name}: ${t.message}" }
        }
        return n == 1
    }

    /** mpv render pipeline snapshot included in [lsfg] start/active logs (P2 diagnostics). */
    private fun mpvRenderOptionsText(): String =
        "hwdec=${safeMpvProperty("hwdec")} hwdecCurrent=${safeMpvProperty("hwdec-current")} " +
            "scale=${safeMpvProperty("scale")} deband=${safeMpvProperty("deband")} " +
            "ditherDepth=${safeMpvProperty("dither-depth")}"

    private fun thermalThrottledText(): String = when {
        !fgConfig.thermalThrottleEnabled -> "disabled"
        thermalThrottleActive() -> "ON(severe/powersave)"
        thermalStatus >= THERMAL_MODERATE -> "moderate-info-only"
        else -> "off"
    }

    private fun logCapSummary(cb: Int, fmt: Int, w: Int, h: Int, ts: Long) {
        DiagLog.logLazy("lsfg-cap") {
            val perf = _performance.value
            "cb=$cb nullImg=${nullImgCount.get()} nullBuf=${nullBufCount.get()} " +
                "pushOk=${pushOkCount.get()} pushErr=${pushErrCount.get()} " +
                "fmt=$fmt size=${w}x${h} ts=$ts " +
                "mpvEstFrames=${safeMpvProperty("estimated-frame-count")} " +
                "mpvDropped=${perf.droppedFrames} mpvVoDropped=${perf.voDropFrames}"
        }
    }

    private fun cleanupCapture() {
        captureReader?.setOnImageAvailableListener(null, null)
        captureReader?.close()
        captureReader = null
        captureThread?.quitSafely()
        captureThread = null
        lsfgWidth = 0
        lsfgHeight = 0
    }

    private fun closeRetiredCaptureReader() {
        val old = retiredCaptureReader ?: return
        retiredCaptureReader = null
        runCatching { old.setOnImageAvailableListener(null, null) }
        runCatching { old.close() }
        DiagLog.logLazy("surface") { "retired capture reader closed hash=${System.identityHashCode(old)}" }
    }

    private fun releaseRetiredCaptureReaderIfDetached() {
        val old = retiredCaptureReader ?: return
        val oldSurface = runCatching { old.surface }.getOrNull()
        if (mpvSurface !== oldSurface) closeRetiredCaptureReader()
    }

    private fun stopLsfgInternal(detachMpv: Boolean = true) {
        cancelScheduledLsfgRestart()
        clearReuseState()
        lsfgReuseKey = ""
        lsfgReuseCaptureHold = false
        speculativeCaptureW = 0
        speculativeCaptureH = 0
        lsfgToken++
        pendingLsfgCommit = null
        statsRunning = false
        statsLogTicks = 0
        mainHandler.removeCallbacks(statsTick)
        lsfgActive = false
        lsfgStarting = false
        lsfgMultiplier = 0
        lastStats = null
        lastStatsAt = 0L
        if (detachMpv) detachMpvOutput()
        synchronized(lsfgNativeLock) {
            // Keep capture teardown and native destroy atomic with respect to
            // an in-flight init; otherwise rotating quickly can close the
            // ImageReader while init is still using its Surface.
            if (detachMpv) {
                cleanupCapture()
            } else {
                // mpv is still rendering into this reader's Surface. Leave
                // the reader open until the caller has reattached mpv to the
                // visible Surface, then cleanupCapture() closes it.
                captureReader?.setOnImageAvailableListener(null, null)
                captureThread?.quitSafely()
                captureThread = null
            }
            // Join the native worker before releasing the output window.
            // destroy() stops and joins the render thread while the
            // ANativeWindow is still owned by the render loop; then
            // setOutputSurface(null) can release it safely. The old order
            // released the window first, which let the worker write into a
            // detached buffer during a rotation restart (SIGSEGV in the CPU
            // blit, and a permanently broken SurfaceView afterwards).
            LsfgFramegen.destroy()
            LsfgFramegen.setOutputSurface(null, 0, 0)
        }
    }

    private fun startStats() {
        statsRunning = true
        statsLogTicks = 0
        lastStats = LsfgFramegen.stats()
        lastStatsAt = SystemClock.elapsedRealtime()
        mainHandler.removeCallbacks(statsTick)
        mainHandler.postDelayed(statsTick, 1000L)
    }

    fun load(
        title: String,
        url: String,
        headers: Map<String, String>,
        subtitles: List<SubtitleTrack>,
        startPosition: Double = 0.0,
        knownVideoWidth: Int = 0,
        knownVideoHeight: Int = 0,
        knownVideoRotation: Int = 0,
    ) {
        if (!initialized) {
            DiagLog.log("load", "拒绝播放：libmpv 未初始化")
            _state.update { it.copy(error = "播放器内核初始化失败，请在 设置 → 诊断与崩溃日志 导出日志") }
            return
        }
        pendingSubtitles = subtitles
        videoLoaded = false
        videoFileLoaded = false
        // [2027-01-01 同规格切集复用] 进入 load 前先判断旧 FXFG 管线是否完整健康；健康则暂不销毁。
        val reuseCandidate = fgEnabled && lsfgActive && !lsfgStarting &&
            captureReader != null && captureThread != null && displaySurface?.isValid == true
        loadGeneration++
        clearReuseState()
        reusePipelineEligible = reuseCandidate
        switchKnownWidth = knownVideoWidth.coerceAtLeast(0)
        switchKnownHeight = knownVideoHeight.coerceAtLeast(0)
        switchKnownRotation = ((knownVideoRotation % 360) + 360) % 360
        resetSwitchPerf(
            loadGeneration,
            reuseCandidate,
            when {
                !fgEnabled -> "fg-disabled"
                reuseCandidate -> "active-pipeline"
                else -> "no-active-pipeline"
            },
        )
        pendingLsfgCommit = null
        pendingStartPosition = startPosition.coerceAtLeast(0.0)
        // [2026-12-29 起播闪烁第二次修复] 起播几何门控：新文件 geometry + SurfaceView 布局都就绪前不推进播放
        // [2026-12-29 起播闪烁第三次修复] 开启 FXFG 时还需等 FXFG 接管输出/直通/回退，避免先露 mpv 直出帧再闪黑
        cancelFirstFrameGateTimeout()
        cancelFileLoadedCommit()
        mainHandler.removeCallbacks(refreshTracksRunnable)
        mainHandler.removeCallbacks(videoParamsCommitRunnable)
        awaitingFirstGeometry = true
        awaitingSurfaceLayout = true
        awaitingLsfgReady = fgEnabled
        autoResumeAfterGeometry = true
        geometrySyncSeenForLoad = false
        awaitingVisibleFrame = true
        firstFrameGateReleased = false
        cancelFirstFrameReveal()
        mainHandler.removeCallbacks(restoreSmoothing)
        mainHandler.removeCallbacks(containerFpsCheck)
        cancelScheduledLsfgRestart()
        if (!reuseCandidate) lsfgAttemptKey = ""
        DiagLog.log(
            "load",
            "gen=$loadGeneration title=$title url=${safeUrl(url)} headers=${headers.keys.joinToString(",")} " +
                "subs=${subtitles.size} reuseCandidate=$reuseCandidate",
        )
        val headerString = (listOf(cachedUserHeaderFields) + headers.entries.map { "${it.key}: ${it.value}" })
            .filter { it.isNotBlank() }
            .joinToString(",")
        runCatching {
            mpvCore.setOptionString("http-header-fields", headerString)
            mpvCore.setOptionString("force-media-title", title)
            mpvCore.setOptionString(
                "start",
                if (startPosition > 0.0) startPosition.toString() else "0",
            )
        }
        resetPositionTracking(0.0)
        _state.update {
            it.copy(
                ready = false,
                playing = true,
                // 门控期间先暂停 mpv/状态，避免错误几何下进度提前推进；放行时再恢复
                paused = true,
                firstFrameReady = false,
                title = title,
                error = null,
                duration = 0.0,
                eof = false,
                // [2027-01-01 切集提速] 热切集时保留上一集已知帧率，自动倍率可立即命中同规格复用；
                // 新文件真实 container-fps 到达后会更新并按既有防抖逻辑校准
                containerFps = if (firstVideoFramePresented) it.containerFps else 0.0,
                // [2026-12-29 起播闪烁修复] 不再清零 videoWidth/videoHeight/videoRotation：
                // 保留上一有效几何作为过渡，避免 aspectControlledFrame 瞬间退回 screenAspect 比例；
                // 新视频的 w/h/rotate 会经防抖/同步读取一次性原子提交并覆盖。
                lsfgAutoPassthrough = false,
                lsfgError = null,
            )
        }
        resetPerformance()
        // [2026-12-29 起播闪烁第二次修复] pending 从 0 开始：_state 仍保留上一部几何用于过渡布局，
        // 但门控只能由新文件到达后的几何解除，避免旧视频的 pending 值在 60ms 防抖回调里误放行。
        pendingVideoW = 0
        pendingVideoH = 0
        pendingVideoRotation = 0
        // loadfile 前将 mpv 置为暂停，直到几何门控放行（maybeReleaseFirstFrameGate）再恢复播放
        runCatching { mpvCore.setPropertyBoolean("pause", true) }
        if (reuseCandidate) {
            // [2027-01-01 同规格切集复用] 保留现有 FXFG/ImageReader 管线在过渡层后运行；
            // 暂停期间丢弃旧集捕获帧，并临时解绑输出窗口让旧集 present 队列瞬间失效，
            // 新集首帧准备前再重绑，省去每集 40~80ms 的旧队列排空等待。
            dropCaptureFrames = true
            cancelScheduledLsfgRestart()
            reuseOutputDetached = true
            runCatching { LsfgFramegen.setOutputSurface(null, 0, 0) }
                .onFailure { DiagLog.log("surface", "切集解绑 FXFG 输出失败: ${it.message}") }
            DiagLog.log(
                "switch-perf",
                "gen=$loadGeneration mode=candidate keep-pipeline lsfgActive=$lsfgActive " +
                    "capture=${lsfgWidth}x$lsfgHeight reuseKey=$lsfgReuseKey",
            )
        } else if (lsfgActive || lsfgStarting) {
            // [2026-12-29 起播闪烁第三次修复] 旧 FXFG 若仍在运行/启动中，立刻停止其向显示 Surface 推送旧比例帧，
            // 并切回直出让新文件重新初始化；lsfgAttemptKey 已清空，几何提交后会重新启动 FXFG。
            DiagLog.log(
                "first-frame-gate",
                "stop-old-lsfg gen=$loadGeneration active=$lsfgActive starting=$lsfgStarting",
            )
            stopLsfgInternal(detachMpv = false)
            attachDirect()
            cleanupCapture()
            applySmoothing(false, force = true)
            _state.update {
                it.copy(
                    lsfgActive = false,
                    lsfgStarting = false,
                    lsfgAutoPassthrough = false,
                    lsfgMultiplier = 0,
                    lsfgError = null,
                )
            }
        }
        runCatching { mpvCore.command(arrayOf("loadfile", playableUrl(url), "replace")) }
            .onFailure {
                DiagLog.log("load", "loadfile 失败: ${it.message}")
                _state.update { s -> s.copy(error = it.message) }
        }
        // [2027-01-01 冷启动形变修复] 冷启动首个视频从 FILE_LOADED 再开始计算更宽容的兜底；
        // 热启动切集保持 load() 起 1800ms 兜底（不会在 libmpv/FXFG 首次编译时提前强退）。
        if (firstVideoFramePresented) {
            scheduleFirstFrameGateTimeout(loadGeneration, 1800L)
        } else {
            cancelFirstFrameGateTimeout()
        }
    }

    fun stop() {
        if (!initialized) return
        DiagLog.log("player", "stop")
        mainHandler.removeCallbacks(restoreSmoothing)
        mainHandler.removeCallbacks(containerFpsCheck)
        mainHandler.removeCallbacks(videoParamsCommitRunnable)
        mainHandler.removeCallbacks(refreshTracksRunnable)
        cancelFirstFrameGateTimeout()
        cancelFileLoadedCommit()
        loadGeneration++
        awaitingFirstGeometry = false
        awaitingSurfaceLayout = false
        awaitingLsfgReady = false
        autoResumeAfterGeometry = false
        geometrySyncSeenForLoad = false
        awaitingVisibleFrame = false
        firstFrameGateReleased = false
        cancelFirstFrameReveal()
        clearReuseState()
        pendingVideoW = 0
        pendingVideoH = 0
        pendingVideoRotation = 0
        smoothingSuspended = false
        lastSmoothingKey = ""
        runCatching { mpvCore.command(arrayOf("stop")) }
        pendingSubtitles = emptyList()
        videoLoaded = false
        videoFileLoaded = false
        pendingLsfgCommit = null
        pendingStartPosition = 0.0
        controlsVisibleForPerf = false
        resetPositionTracking(0.0)
        _state.update { PlayerState() }
        resetPerformance()
    }

    fun setHardwareDecode(enabled: Boolean) {
        if (!initialized) return
        val value = if (enabled) "mediacodec" else "no"
        DiagLog.log("player", "切换解码模式 hwdec=$value")
        runCatching { mpvCore.setPropertyString("hwdec", value) }
        runCatching { mpvCore.command(arrayOf("video-reload")) }
    }

    /** Recreates the mpv core so an edited mpv.conf takes effect immediately. */
    fun reloadCore() {
        if (!initialized && !created) return
        DiagLog.log("player", "重载 mpv 内核")
        mainHandler.removeCallbacks(restoreSmoothing)
        mainHandler.removeCallbacks(containerFpsCheck)
        mainHandler.removeCallbacks(videoParamsCommitRunnable)
        mainHandler.removeCallbacks(refreshTracksRunnable)
        cancelFirstFrameGateTimeout()
        cancelFileLoadedCommit()
        loadGeneration++
        awaitingFirstGeometry = false
        awaitingSurfaceLayout = false
        awaitingLsfgReady = false
        autoResumeAfterGeometry = false
        geometrySyncSeenForLoad = false
        awaitingVisibleFrame = false
        firstFrameGateReleased = false
        cancelFirstFrameReveal()
        clearReuseState()
        pendingVideoW = 0
        pendingVideoH = 0
        pendingVideoRotation = 0
        smoothingSuspended = false
        lastSmoothingKey = ""
        stopLsfgInternal()
        runCatching { mpvCore.command(arrayOf("stop")) }
        runCatching { mpvCore.detachSurface() }
        runCatching { mpvCore.destroy() }
        mpv = null
        initialized = false
        created = false
        pendingSubtitles = emptyList()
        videoLoaded = false
        videoFileLoaded = false
        pendingLsfgCommit = null
        pendingStartPosition = 0.0
        mpvSurface = null
        appliedVo = ""
        observed.clear()
        controlsVisibleForPerf = false
        resetPositionTracking(0.0)
        resetPerformance()
        firstVideoFramePresented = false
        _state.value = PlayerState()
    }

    fun togglePause() {
        // [2026-12-29 起播闪烁第二次修复] 门控期间 mpv 处于内部暂停；toggle 视为恢复播放意图
        if (awaitingFirstGeometry || awaitingSurfaceLayout || !_state.value.firstFrameReady) {
            autoResumeAfterGeometry = true
            return
        }
        val cur = runCatching { mpvCore.getPropertyBoolean("pause") }.getOrNull() ?: false
        setPause(!cur)
    }

    fun setPause(paused: Boolean) {
        // [2026-12-29 起播闪烁第二次修复] 门控放行前：手动暂停则取消自动恢复；播放意图保持底层暂停，
        // 等几何与布局都就绪后由 maybeReleaseFirstFrameGate 统一恢复，避免幕布期间进度提前推进。
        if (awaitingFirstGeometry || awaitingSurfaceLayout || !_state.value.firstFrameReady) {
            if (paused) {
                autoResumeAfterGeometry = false
                runCatching { mpvCore.setPropertyBoolean("pause", true) }
            } else {
                autoResumeAfterGeometry = true
            }
            return
        }
        runCatching { mpvCore.setPropertyBoolean("pause", paused) }
    }

    fun seekBy(seconds: Double) {
        if (fgEnabled) suspendSmoothing()
        runCatching { mpvCore.command(arrayOf("seek", seconds.toString(), "relative")) }
        if (fgEnabled && !_state.value.paused) scheduleRestoreSmoothing(450)
    }

    fun seekTo(seconds: Double) {
        if (fgEnabled) suspendSmoothing()
        runCatching {
            mpvCore.command(arrayOf("seek", seconds.toString(), "absolute", "exact"))
        }
        if (fgEnabled && !_state.value.paused) scheduleRestoreSmoothing(450)
    }

    // [2026-12-29] 自定义播放速度范围：0.25× ~ 4×
    const val MIN_PLAYBACK_SPEED = 0.25
    const val MAX_PLAYBACK_SPEED = 4.0

    fun setSpeed(speed: Double) {
        val clamped = speed.coerceIn(MIN_PLAYBACK_SPEED, MAX_PLAYBACK_SPEED)
        runCatching { mpvCore.setPropertyDouble("speed", clamped) }
    }

    fun setVolume(volume: Double) {
        runCatching { mpvCore.setPropertyDouble("volume", volume.coerceIn(0.0, 130.0)) }
    }

    fun setSubtitle(id: String) {
        runCatching { mpvCore.setPropertyString("sid", id) }
    }

    fun setAudio(id: String) {
        runCatching { mpvCore.setPropertyString("aid", id) }
    }

    fun screenshot(context: Context, onResult: (String) -> Unit) {
        if (!initialized) {
            onResult("播放器未初始化")
            return
        }
        val ctx = context.applicationContext
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val tmp = File(ctx.cacheDir, "fxfg-shot-$stamp.png")
        val hwdecCurrent = safeMpvProperty("hwdec-current").lowercase(Locale.US)
        val isOpaqueMediaCodec = hwdecCurrent.startsWith("mediacodec") && !hwdecCurrent.endsWith("-copy")
        val surface = displaySurface?.takeIf { it.isValid }
        DiagLog.log(
            "screenshot",
            "开始截图 hwdec-current=$hwdecCurrent vo=$effectiveVo fg=$fgEnabled " +
                "surfaceValid=${surface != null} size=${displayWidth}x$displayHeight",
        )
        // Android 上 hwdec=mediacodec（零拷贝不透明 Surface）时，libmpv 的
        // screenshot-to-file video 无法回读帧缓冲，会静默失败导致超时。
        // 优先使用 PixelCopy 直接抓取当前显示 Surface；若为软解/copy 模式则优先走 mpv 截图，超时再回退 PixelCopy。
        if (isOpaqueMediaCodec && surface != null) {
            screenshotViaPixelCopy(ctx, surface, tmp, stamp, onResult)
            return
        }
        screenshotViaMpv(ctx, tmp, stamp, fallbackSurface = surface, onResult = onResult)
    }

    private fun screenshotViaMpv(
        ctx: Context,
        tmp: File,
        stamp: String,
        fallbackSurface: Surface?,
        onResult: (String) -> Unit,
    ) {
        runCatching {
            mpvCore.command(arrayOf("screenshot-to-file", tmp.absolutePath, "video"))
        }.onFailure {
            DiagLog.log("screenshot", "mpv screenshot-to-file 请求失败: ${it.message}")
            if (fallbackSurface != null && fallbackSurface.isValid) {
                screenshotViaPixelCopy(ctx, fallbackSurface, tmp, stamp, onResult)
            } else {
                onResult("截图失败：${it.message}")
            }
            return
        }
        var attempts = 0
        fun poll() {
            if (tmp.exists() && tmp.length() > 0) {
                saveScreenshotToGallery(ctx, tmp, stamp, onResult)
                return
            }
            attempts++
            if (attempts > 20) {
                tmp.delete()
                DiagLog.log("screenshot", "mpv screenshot-to-file 未生成文件，尝试回退 PixelCopy")
                if (fallbackSurface != null && fallbackSurface.isValid) {
                    screenshotViaPixelCopy(ctx, fallbackSurface, tmp, stamp, onResult)
                } else {
                    onResult("截图失败：当前渲染表面不可用")
                }
                return
            }
            mainHandler.postDelayed({ poll() }, 100L)
        }
        mainHandler.postDelayed({ poll() }, 100L)
    }

    private fun screenshotViaPixelCopy(
        ctx: Context,
        surface: Surface,
        tmp: File,
        stamp: String,
        onResult: (String) -> Unit,
    ) {
        val w = displayWidth.takeIf { it > 0 } ?: _state.value.videoWidth
        val h = displayHeight.takeIf { it > 0 } ?: _state.value.videoHeight
        if (w <= 0 || h <= 0) {
            DiagLog.log("screenshot", "PixelCopy 失败：无效尺寸 ${w}x$h")
            onResult("截图失败：尚未获取视频画面尺寸")
            return
        }
        val bitmap = runCatching { Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888) }
            .getOrElse {
                DiagLog.log("screenshot", "创建 Bitmap 失败: ${it.message}")
                onResult("截图失败：${it.message}")
                return
            }
        runCatching {
            PixelCopy.request(
                surface,
                bitmap,
                { result ->
                    if (result != PixelCopy.SUCCESS) {
                        bitmap.recycle()
                        DiagLog.log("screenshot", "PixelCopy 失败 code=$result")
                        onResult("截图失败（错误码 $result）")
                        return@request
                    }
                    Thread {
                        val saved = runCatching {
                            tmp.outputStream().use { out ->
                                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                            }
                        }
                        bitmap.recycle()
                        if (saved.isSuccess && tmp.exists() && tmp.length() > 0) {
                            saveScreenshotToGallery(ctx, tmp, stamp, onResult)
                        } else {
                            val err = saved.exceptionOrNull()?.message ?: "写入临时文件失败"
                            DiagLog.log("screenshot", "PixelCopy 编码 PNG 失败: $err")
                            runCatching { tmp.delete() }
                            mainHandler.post { onResult("截图失败：$err") }
                        }
                    }.start()
                },
                mainHandler,
            )
        }.onFailure {
            bitmap.recycle()
            DiagLog.log("screenshot", "PixelCopy 请求异常: ${it.message}")
            onResult("截图失败：${it.message}")
        }
    }

    private fun saveScreenshotToGallery(
        ctx: Context,
        file: File,
        stamp: String,
        onResult: (String) -> Unit,
    ) {
        Thread {
            val name = "BB-fgplayer_$stamp.png"
            val msg = runCatching {
                val resolver = ctx.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, name)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put(
                            MediaStore.Images.Media.RELATIVE_PATH,
                            "Pictures/BB-fgplayer",
                        )
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                }
                val uri = resolver.insert(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    values,
                ) ?: error("无法写入相册")
                try {
                    val out = resolver.openOutputStream(uri) ?: error("无法打开输出流")
                    out.use { stream -> file.inputStream().use { it.copyTo(stream) } }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        val done = ContentValues().apply {
                            put(MediaStore.Images.Media.IS_PENDING, 0)
                        }
                        resolver.update(uri, done, null, null)
                    }
                } catch (t: Throwable) {
                    runCatching { resolver.delete(uri, null, null) }
                    throw t
                }
                "截图已保存到相册"
            }.getOrElse {
                DiagLog.log("screenshot", "保存失败: ${it.message}")
                "截图保存失败：${it.message}"
            }
            runCatching { file.delete() }
            mainHandler.post { onResult(msg) }
        }.start()
    }

    fun setSubDelay(seconds: Double) {
        runCatching {
            mpvCore.setPropertyDouble("sub-delay", seconds.coerceIn(-60.0, 60.0))
        }
    }

    fun setSubFontSize(size: Double) {
        runCatching {
            mpvCore.setPropertyString(
                "sub-font-size",
                size.roundToInt().coerceIn(20, 120).toString(),
            )
        }
    }

    // ---------------- [T05] 画面比例 / 外挂字幕音轨 / 音量增益 / 字幕进阶 / AB 循环 / 逐帧 / 章节 ----------------
    fun setAspectMode(mode: String) {
        val m = when (mode) {
            "fill", "stretch", "16:9", "4:3" -> mode
            else -> "fit"
        }
        _state.update { it.copy(aspectMode = m) }
        val st = _state.value
        DiagLog.log(
            "aspect",
            "mode=$m video=${st.videoWidth}x${st.videoHeight} rot=${st.videoRotation} " +
                "display=${displayWidth}x$displayHeight",
        )
        if (!initialized) return
        val captureSurface = runCatching { captureReader?.surface }.getOrNull()
        val onCapture = captureSurface != null && mpvSurface === captureSurface
        applyAspectProperties(capture = onCapture)
    }

    /**
     * Unified aspect policy:
     * - capture=true (FXFG ImageReader): mpv is always pure raw aspect
     *   (keepaspect=yes, panscan=0, video-aspect-override=-1). The SurfaceView
     *   container + FXFG output own fit/fill/stretch/16:9/4:3.
     * - capture=false (direct/display SurfaceView): mpv applies the same
     *   mode inside the container: fit/fill/16:9/4:3 use keepaspect=yes and
     *   stretch uses keepaspect=no; 16:9 / 4:3 override inside the matching
     *   container box. panscan is never raised above 0 (panscan=1.0 amplifies
     *   optical-flow tearing).
     */
    private fun applyAspectProperties(capture: Boolean) {
        if (!initialized) return
        runCatching {
            mpvCore.setPropertyDouble("panscan", 0.0)
            if (capture) {
                // [2027-01-01 插帧复用] 复用了旧捕获尺寸时需保持拉伸填满，不能改回留黑边
                mpvCore.setPropertyString(
                    "keepaspect",
                    if (lsfgReuseCaptureHold) "no" else "yes",
                )
                mpvCore.setPropertyString("video-aspect-override", "-1")
                return@runCatching
            }
            when (_state.value.aspectMode) {
                "stretch" -> {
                    mpvCore.setPropertyString("keepaspect", "no")
                    mpvCore.setPropertyString("video-aspect-override", "-1")
                }
                "16:9" -> {
                    mpvCore.setPropertyString("keepaspect", "yes")
                    mpvCore.setPropertyString("video-aspect-override", "16:9")
                }
                "4:3" -> {
                    mpvCore.setPropertyString("keepaspect", "yes")
                    mpvCore.setPropertyString("video-aspect-override", "4:3")
                }
                else -> {
                    mpvCore.setPropertyString("keepaspect", "yes")
                    mpvCore.setPropertyString("video-aspect-override", "-1")
                }
            }
        }.onFailure {
            Log.e(TAG, "applyAspectProperties failed capture=$capture", it)
            DiagLog.log("aspect", "apply failed capture=$capture: ${it.message}")
        }
    }

    fun addExternalSubtitle(pathOrUri: String): Boolean {
        if (!initialized) return false
        return runCatching {
            mpvCore.command(arrayOf("sub-add", pathOrUri, "select"))
            refreshTracks()
            true
        }.onFailure { Log.e(TAG, "sub-add failed", it) }.getOrDefault(false)
    }

    fun addExternalAudio(pathOrUri: String): Boolean {
        if (!initialized) return false
        return runCatching {
            mpvCore.command(arrayOf("audio-add", pathOrUri, "select"))
            refreshTracks()
            true
        }.onFailure { Log.e(TAG, "audio-add failed", it) }.getOrDefault(false)
    }

    fun setVolumeGain(percent: Int) {
        _state.update { it.copy(volume = percent.coerceIn(100, 200).toDouble()) }
        if (!initialized) return
        runCatching {
            // mpv 默认 volume-max=130，先放宽上限才能做到 200% 软件增益
            mpvCore.setPropertyDouble("volume-max", 200.0)
            mpvCore.setPropertyDouble("volume", percent.coerceIn(100, 200).toDouble())
        }.onFailure { Log.e(TAG, "setVolumeGain failed", it) }
    }

    fun setSubPos(pos: Int) {
        val v = pos.coerceIn(0, 100)
        _state.update { it.copy(subPos = v) }
        if (!initialized) return
        runCatching { mpvCore.setPropertyInt("sub-pos", v) }
            .onFailure { Log.e(TAG, "setSubPos failed", it) }
    }

    fun setSubCodepage(codepage: String) {
        val v = codepage.ifBlank { "auto" }
        _state.update { it.copy(subCodepage = v) }
        if (!initialized) return
        runCatching { mpvCore.setPropertyString("sub-codepage", v) }
            .onFailure { Log.e(TAG, "setSubCodepage failed", it) }
    }

    fun setSecondarySubtitle(sid: String) {
        val v = sid.ifBlank { "no" }
        _state.update { it.copy(secondarySubId = v) }
        if (!initialized) return
        runCatching { mpvCore.setPropertyString("secondary-sid", v) }
            .onFailure { Log.e(TAG, "setSecondarySubtitle failed", it) }
    }

    fun setAbLoopA() {
        val pos = lastPositionSec
        _state.update { it.copy(abLoopA = pos) }
        if (!initialized) return
        runCatching { mpvCore.setPropertyString("ab-loop-a", pos.toString()) }
            .onFailure { Log.e(TAG, "setAbLoopA failed", it) }
    }

    fun setAbLoopB() {
        val pos = lastPositionSec
        _state.update { it.copy(abLoopB = pos) }
        if (!initialized) return
        runCatching { mpvCore.setPropertyString("ab-loop-b", pos.toString()) }
            .onFailure { Log.e(TAG, "setAbLoopB failed", it) }
    }

    fun clearAbLoop() {
        _state.update { it.copy(abLoopA = null, abLoopB = null) }
        if (!initialized) return
        runCatching {
            mpvCore.setPropertyString("ab-loop-a", "no")
            mpvCore.setPropertyString("ab-loop-b", "no")
        }.onFailure { Log.e(TAG, "clearAbLoop failed", it) }
    }

    fun frameStepForward() {
        if (!initialized) return
        runCatching { mpvCore.command(arrayOf("frame-step")) }
            .onFailure { Log.e(TAG, "frame-step failed", it) }
    }

    fun frameStepBackward() {
        if (!initialized) return
        runCatching { mpvCore.command(arrayOf("frame-back-step")) }
            .onFailure { Log.e(TAG, "frame-back-step failed", it) }
    }

    fun refreshChapters() {
        if (!initialized) return
        runCatching {
            val count = propInt("chapter-list/count") ?: 0
            val list = ArrayList<ChapterItem>(count)
            for (i in 0 until count) {
                val time = propStr("chapter-list/$i/time")?.toDoubleOrNull() ?: 0.0
                val title = propStr("chapter-list/$i/title").orEmpty().ifBlank { "章节 ${i + 1}" }
                list.add(ChapterItem(index = i, title = title, timeSec = time))
            }
            val current = propInt("chapter") ?: -1
            _state.update {
                if (it.chapters == list && it.currentChapter == current) it
                else it.copy(chapters = list, currentChapter = current)
            }
        }.onFailure { Log.e(TAG, "refreshChapters failed", it) }
    }

    fun seekToChapter(index: Int) {
        if (!initialized) return
        runCatching { mpvCore.setPropertyInt("chapter", index) }
            .onFailure { Log.e(TAG, "seekToChapter failed", it) }
    }

    fun runCommand(line: String) {
        val argv = MpvCommandParser.parse(line)
        if (argv.isNotEmpty()) {
            runCatching { mpvCore.command(argv.toTypedArray()) }
                .onFailure { Log.e(TAG, "command failed: $line", it) }
        }
    }

    fun runMultiLine(text: String) {
        text.split('\n').map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
            .forEach { runCommand(it) }
    }

    fun executeMacro(macro: CustomMacro) {
        val active = isMacroActive(macro)
        if (macro.isToggle && active) {
            if (macro.toggleProperty == "glsl-shaders") {
                runCommand("change-list glsl-shaders clr \"\"")
            }
            return
        }
        runMultiLine(macro.command)
    }

    fun currentShaders(): String = propStr("glsl-shaders") ?: _state.value.shaders

    fun isMacroActive(macro: CustomMacro): Boolean = isMacroActive(macro, currentShaders())

    fun isMacroActive(macro: CustomMacro, shaders: String): Boolean {
        if (!macro.isToggle || macro.toggleProperty != "glsl-shaders") return false
        val markers = shaderMarkers(macro.command)
        return markers.isNotEmpty() && markers.all { shaders.contains(it) }
    }

    private fun shaderMarkers(command: String): List<String> =
        Regex("""([^\s"';]+\.glsl)""").findAll(command)
            .map { it.groupValues[1].substringAfterLast('/') }
            .distinct()
            .toList()

    private fun cancelFileLoadedCommit() {
        fileLoadedCommitRunnable?.let { mainHandler.removeCallbacks(it) }
        fileLoadedCommitRunnable = null
    }

    /**
     * [2027-01-01 切集提速] 绑定 loadGeneration 在几何稳定提交后再切换 FXFG 输出。
     * 原来的固定 900ms 是从 FILE_LOADED 起算；现在几何提交已包含防抖稳定判定。
     * [2027-01-02 方案A第二步] 热重建已在真机确认跳过 attachDirect 稳定，不再固定等待 100ms，
     * 几何提交后立即放行并等 FXFG 初始化完成直接提交；冷启动仍保留 140ms 缓冲。
     */
    private fun scheduleFileLoadedCommit(delayMs: Long) {
        val generation = loadGeneration
        cancelFileLoadedCommit()
        DiagLog.log(
            "switch-perf",
            "gen=$generation phase=commit-arm delayMs=$delayMs",
        )
        val runnable = Runnable {
            fileLoadedCommitRunnable = null
            if (!initialized || generation != loadGeneration) return@Runnable
            videoLoaded = true
            val commit = pendingLsfgCommit
            pendingLsfgCommit = null
            commit?.invoke()
        }
        fileLoadedCommitRunnable = runnable
        mainHandler.postDelayed(runnable, delayMs)
    }

    private fun scheduleRefreshTracks(delayMs: Long = 100L) {
        mainHandler.removeCallbacks(refreshTracksRunnable)
        mainHandler.postDelayed(refreshTracksRunnable, delayMs)
    }

    /** mpv 回调线程只负责投递到主线程，避免在 mpv 事件线程里同步读属性/JNI 与主线程状态竞争。 */
    private fun onEvent(eventId: Int) {
        mainHandler.post {
            if (!initialized) return@post
            handleEvent(eventId)
        }
    }

    private fun handleEvent(eventId: Int) {
        when (eventId) {
            MPVLib.MpvEvent.MPV_EVENT_FILE_LOADED -> {
                DiagLog.log("event", "FILE_LOADED")
                switchFileLoadedAtMs = SystemClock.elapsedRealtime()
                _state.update { it.copy(ready = true, playing = true, error = null) }
                // [2026-12-29] 同步读取一次视频几何，配合防抖原子提交
                syncVideoParamsFromMpv()
                refreshTracks()
                refreshChapters()
                addPendingSubtitles()
                val resumeAt = pendingStartPosition
                pendingStartPosition = 0.0
                if (resumeAt > 0.0) {
                    mainHandler.post {
                        runCatching {
                            mpvCore.command(
                                arrayOf("seek", resumeAt.toString(), "absolute", "exact"),
                            )
                        }
                    }
                }
                // [2027-01-01 切集提速] 不再从 FILE_LOADED 固定等待 900ms；
                // 几何稳定提交后由 scheduleFileLoadedCommit(140/200ms) 与 FXFG 初始化并行收尾。
                videoFileLoaded = true
                // [2027-01-01 冷启动形变修复] 首次播放的 4000ms 安全兜底从 FILE_LOADED 后计时，
                // 不在 libmpv/FXFG 冷初始化阶段提前触发。
                if (!firstVideoFramePresented) {
                    scheduleFirstFrameGateTimeout(loadGeneration, 4000L)
                }
            }
            MPVLib.MpvEvent.MPV_EVENT_END_FILE -> {
                onEndFile(reason = -1, error = 0)
            }
            MPVLib.MpvEvent.MPV_EVENT_VIDEO_RECONFIG -> {
                DiagLog.log("event", "VIDEO_RECONFIG")
                syncVideoParamsFromMpv()
                scheduleRefreshTracks(120L)
            }
            MPVLib.MpvEvent.MPV_EVENT_PLAYBACK_RESTART -> {
                DiagLog.log("event", "PLAYBACK_RESTART")
                scheduleRefreshTracks(120L)
                // [2027-01-01 冷启动修复] 首次播放等待首帧实际渲染期间的几何/旋转再次校准
                if (!firstVideoFramePresented) syncVideoParamsFromMpv()
            }
        }
    }

    private fun onEndFile(reason: Int, error: Int) {
        DiagLog.log("event", "END_FILE reason=$reason error=$error")
        _state.update { it.copy(playing = false, paused = false) }
    }

    private fun addPendingSubtitles() {
        val subs = pendingSubtitles
        pendingSubtitles = emptyList()
        subs.forEachIndexed { index, sub ->
            DiagLog.log("subtitle", "sub-add ${safeUrl(sub.url)} title=${sub.title}")
            runCatching {
                mpvCore.command(
                    arrayOf(
                        "sub-add",
                        playableUrl(sub.url),
                        if (index == 0) "select" else "auto",
                        sub.title,
                    ),
                )
            }
        }
    }

    /** Routes SAF content:// URIs through mpv's lavf stream (FFmpeg android_content). */
    private fun playableUrl(url: String): String =
        if (url.startsWith("content://")) "lavf://$url" else url

    private fun safeUrl(url: String): String = runCatching {
        val u = java.net.URI(url)
        val base = buildString {
            if (u.scheme != null) append(u.scheme).append("://")
            if (u.host != null) append(u.host)
            if (u.port > 0) append(':').append(u.port)
            append(u.path ?: "")
        }
        if (base.isBlank()) url.substringBefore('?') else base
    }.getOrDefault(url.substringBefore('?'))

    fun refreshTracks() {
        val parsed = runCatching {
            val count = propInt("track-list/count") ?: 0
            val subs = ArrayList<SubtitleTrack>()
            val auds = ArrayList<AudioTrack>()
            for (i in 0 until count) {
                val type = propStr("track-list/$i/type") ?: continue
                val id = propStr("track-list/$i/id") ?: continue
                val lang = propStr("track-list/$i/lang") ?: ""
                val title = propStr("track-list/$i/title") ?: ""
                when (type) {
                    "sub" -> {
                        val ext = propStr("track-list/$i/external") == "yes"
                        subs.add(
                            SubtitleTrack(
                                id = id,
                                title = title.ifBlank { if (ext) "外挂字幕 $id" else "字幕 $id" },
                                lang = lang,
                                external = ext,
                            ),
                        )
                    }
                    "audio" -> auds.add(AudioTrack(id, title.ifBlank { "音轨 $id" }, lang))
                }
            }
            subs to auds
        }.getOrNull() ?: return
        val (subs, auds) = parsed
        _state.update {
            if (it.subtitles == subs && it.audios == auds) it
            else it.copy(subtitles = subs, audios = auds)
        }
    }

    private fun onProp(name: String, value: Any) {
        when (name) {
            "time-pos" -> (value as? Double)?.let { v ->
                // [2027-01-01 优化 04] 精确记录最新进度与内部精确流；仅按可见性节流轻量 positionFlow。
                // 不再写入 PlayerState.position，避免整个 PlayerScreen 随进度重组。
                lastPositionSec = v
                if (_precisePositionFlow.value != v) _precisePositionFlow.value = v
                val now = SystemClock.elapsedRealtime()
                val flowInterval = if (controlsVisibleForPerf) 200L else 1000L
                if (lastPositionFlowEmitAt == 0L ||
                    now - lastPositionFlowEmitAt >= flowInterval ||
                    now < lastPositionFlowEmitAt
                ) {
                    lastPositionFlowEmitAt = now
                    if (_positionFlow.value != v) _positionFlow.value = v
                }
            }
            "duration" -> (value as? Double)?.let { v -> _state.update { it.copy(duration = v) } }
            "pause" -> (value as? Boolean)?.let { v ->
                _state.update { it.copy(paused = v) }
                if (fgEnabled) {
                    if (v) {
                        suspendSmoothing()
                    } else if (smoothingSuspended) {
                        scheduleRestoreSmoothing(180)
                    } else {
                        applyRuntimeBypass()
                    }
                }
            }
            "speed" -> (value as? Double)?.let { v ->
                _state.update { it.copy(speed = v) }
                if (fgEnabled) {
                    if (abs(v - 1.0) > 0.01) {
                        suspendSmoothing()
                    } else if (!_state.value.paused) {
                        scheduleRestoreSmoothing(150)
                    }
                }
            }
            "volume" -> (value as? Double)?.let { v -> _state.update { it.copy(volume = v) } }
            "media-title" -> (value as? String)?.let { v -> _state.update { it.copy(title = v) } }
            "eof-reached" -> (value as? Boolean)?.let { v -> _state.update { it.copy(eof = v) } }
            "container-fps" -> (value as? Double)?.let { v ->
                if (v > 0.5 && v < 240.0) {
                    _state.update { it.copy(containerFps = v) }
                    if (fgEnabled) {
                        // Debounce: mpv emits several estimates while probing
                        // a file; restarting FXFG on every sample caused
                        // flicker and repeated capture rebuilds.
                        mainHandler.removeCallbacks(containerFpsCheck)
                        mainHandler.postDelayed(containerFpsCheck, 800L)
                    }
                }
            }
            "estimated-vf-fps" -> (value as? Double)?.let { v ->
                _performance.update { if (it.estimatedFps == v) it else it.copy(estimatedFps = v) }
            }
            "display-fps" -> (value as? Double)?.let { v ->
                if (v > 0 && v < 300) {
                    _performance.update { if (it.displayFps == v) it else it.copy(displayFps = v) }
                }
            }
            "estimated-display-fps" -> (value as? Double)?.let { v ->
                if (v > 0 && v < 300) {
                    _performance.update {
                        if (it.estimatedDisplayFps == v) it else it.copy(estimatedDisplayFps = v)
                    }
                }
            }
            "decoder-frame-drop-count" -> (value as? Long)?.let { v ->
                _performance.update { if (it.droppedFrames == v) it else it.copy(droppedFrames = v) }
            }
            "frame-drop-count" -> (value as? Long)?.let { v ->
                _performance.update { if (it.voDropFrames == v) it else it.copy(voDropFrames = v) }
            }
            "mistimed-frame-count" -> (value as? Long)?.let { v ->
                _performance.update {
                    if (it.mistimedFrames == v) it else it.copy(mistimedFrames = v)
                }
            }
            "sid" -> (value as? String)?.let { v -> _state.update { it.copy(activeSubId = v) } }
            "aid" -> (value as? String)?.let { v -> _state.update { it.copy(activeAudioId = v) } }
            "sub-delay" -> (value as? Double)?.let { v -> _state.update { it.copy(subDelay = v) } }
            "sub-font-size" -> (value as? Long)?.let { v ->
                _state.update { it.copy(subFontSize = v.toDouble()) }
            }
            "glsl-shaders" -> (value as? String)?.let { v -> _state.update { it.copy(shaders = v) } }
            // [2026-12-29 起播闪烁修复] w/h/rotate 不再各自立即 update _state；先写入 pending，
            // 60ms 防抖后仅当 w>0 && h>0 时一次性原子提交并只触发一次 applyFrameGenOutput。
            "video-params/w" -> (value as? Long)?.let { v ->
                pendingVideoW = v.toInt()
                scheduleVideoParamsCommit()
            }
            "video-params/h" -> (value as? Long)?.let { v ->
                pendingVideoH = v.toInt()
                scheduleVideoParamsCommit()
            }
            "video-params/rotate" -> (value as? Long)?.let { v ->
                pendingVideoRotation = v.toInt()
                scheduleVideoParamsCommit()
            }
            "chapter" -> (value as? Long)?.let { v ->
                _state.update { it.copy(currentChapter = v.toInt()) }
            }
            else -> Unit
        }
    }

    private fun normalizeVideoRotation(raw: Int): Int {
        val m = ((raw % 360) + 360) % 360
        return when (m) {
            90, 180, 270 -> m
            else -> 0
        }
    }

    private fun scheduleVideoParamsCommit() {
        mainHandler.removeCallbacks(videoParamsCommitRunnable)
        // [2027-01-01 冷启动修复] 首次播放等待几何/旋转连续 180ms 稳定再提交，热启动仍用 60ms
        // [2027-01-01 插帧提速] 热切集属性事件通常同一批次到达，缩短到 24ms 以早于 VIDEO_RECONFIG 提交几何
        val delayMs = if (firstVideoFramePresented) 24L else 180L
        mainHandler.postDelayed(videoParamsCommitRunnable, delayMs)
    }

    /** [2026-12-29] 仅当 w>0 && h>0 时原子提交视频几何，并只调用一次 applyFrameGenOutput。 */
    private fun commitPendingVideoParams() {
        mainHandler.removeCallbacks(videoParamsCommitRunnable)
        val w = pendingVideoW
        val h = pendingVideoH
        if (w <= 0 || h <= 0) return
        val rot = normalizeVideoRotation(pendingVideoRotation)
        val cur = _state.value
        val changed = cur.videoWidth != w || cur.videoHeight != h || cur.videoRotation != rot
        val newFileGeom = awaitingFirstGeometry && geometrySyncSeenForLoad
        if (changed) {
            DiagLog.log(
                "video-geom",
                "commit ${cur.videoWidth}x${cur.videoHeight}@${cur.videoRotation} -> ${w}x${h}@${rot}",
            )
            _state.update { it.copy(videoWidth = w, videoHeight = h, videoRotation = rot) }
        }
        // [2026-12-29 起播闪烁第二次修复] 仅当新文件已触发 FILE_LOADED / VIDEO_RECONFIG 同步后，
        // 首组有效几何提交才解除几何等待；再检查 SurfaceView 尺寸是否匹配目标比例，未匹配则等 relayout。
        if (newFileGeom) {
            switchGeomAtMs = SystemClock.elapsedRealtime()
            awaitingFirstGeometry = false
            DiagLog.log(
                "first-frame-gate",
                "geom-commit gen=$loadGeneration ${w}x${h}@${rot} changed=$changed",
            )
            var reused = false
            if (fgEnabled) {
               // [2027-01-01 同规格切集复用] 新文件几何稳定后统一决定复用旧 FXFG 管线或重建
                reused = trySelectReusePipeline()
                if (!reused) {
                    if (reusePipelineEligible) {
                        if (switchDecisionAtMs < 0L) {
                            markReuseRejected(switchReason.ifBlank { "not-selected" })
                        }
                        lsfgReuseCaptureHold = false
                        lsfgAttemptKey = ""
                        applyFrameGenOutput(force = true)
                    } else {
                        if (switchDecisionAtMs < 0L) {
                            switchDecisionAtMs = SystemClock.elapsedRealtime()
                            val m = effectiveMultiplier().coerceAtLeast(2)
                            val (cw, ch) = captureSize()
                            switchKey = reuseConfigKey(m) + "|${cw}x$ch"
                        }
                        // 冷启动预热命中时 key 相同且 lsfgStarting 复用现有初始化，不会重复重建
                        applyFrameGenOutput(force = false)
                    }
                }
            }
            if (!fgEnabled) {
                if (switchDecisionAtMs < 0L) {
                    switchDecisionAtMs = SystemClock.elapsedRealtime()
                    switchMode = "rebuild"
                    switchReason = "fg-disabled"
                }
            }
            if (!reused && fgEnabled) {
                // 复用命中时无需等待输出提交；热重建在几何防抖提交后立即放行，
                // 新捕获面初始化完成即提交（不再固定多等 100ms）；冷启动仍保留 140ms 缓冲。
                scheduleFileLoadedCommit(if (firstVideoFramePresented) 0L else 140L)
            }
            speculativeCaptureW = 0
            speculativeCaptureH = 0
            maybeCompleteSurfaceLayout()
            maybeReleaseFirstFrameGate("geom-commit")
        } else if (changed && fgEnabled) {
            applyFrameGenOutput(force = false)
        }
    }

    // ---------------- [2026-12-29 起播闪烁第二次修复] 起播几何门控 ----------------

    /** [2026-12-29 起播闪烁第三次修复] FXFG 已就绪（或直通/回退/用户关闭），解除 FXFG 等待并尝试放行。 */
    private fun clearAwaitingLsfgReady(reason: String) {
        if (!awaitingLsfgReady) return
        awaitingLsfgReady = false
        DiagLog.log(
            "first-frame-gate",
            "lsfg-ready gen=$loadGeneration reason=$reason fg=$fgEnabled lsfgActive=$lsfgActive",
        )
        maybeReleaseFirstFrameGate(reason)
    }

    private fun cancelFirstFrameGateTimeout() {
        firstFrameGateTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        firstFrameGateTimeoutRunnable = null
    }

    private fun cancelFirstFrameReveal() {
        revealFirstFrameRunnable?.let { mainHandler.removeCallbacks(it) }
        revealFirstFrameRunnable = null
        revealFallbackRunnable?.let { mainHandler.removeCallbacks(it) }
        revealFallbackRunnable = null
        cancelRevealVsync()
    }

    private fun scheduleRevealFirstFrame(delayMs: Long, reason: String) {
        if (!awaitingVisibleFrame || !firstFrameGateReleased) return
        revealFirstFrameRunnable?.let { mainHandler.removeCallbacks(it) }
        val generation = loadGeneration
        val runnable = Runnable {
            revealFirstFrameRunnable = null
            if (generation != loadGeneration || !awaitingVisibleFrame) return@Runnable
            revealFirstFrame(reason)
        }
        revealFirstFrameRunnable = runnable
        mainHandler.postDelayed(runnable, delayMs)
    }

    private fun scheduleRevealFallback(delayMs: Long = 900L) {
        if (!awaitingVisibleFrame || !firstFrameGateReleased) return
        revealFallbackRunnable?.let { mainHandler.removeCallbacks(it) }
        val generation = loadGeneration
        val runnable = Runnable {
            revealFallbackRunnable = null
            if (generation != loadGeneration || !awaitingVisibleFrame) return@Runnable
            DiagLog.log("first-frame-gate", "reveal-fallback gen=$generation lsfgActive=$lsfgActive pushOk=${pushOkCount.get()}")
            revealFirstFrame("fallback")
        }
        revealFallbackRunnable = runnable
        mainHandler.postDelayed(runnable, delayMs)
    }

    private fun onCaptureFrameAvailable() {
        if (!awaitingVisibleFrame || !firstFrameGateReleased) return
        // [2027-01-01 闪烁修复] 等 FXFG 拿到首个真实捕获帧后再留 120ms 稳定时间，避免直出帧闪现后切捕获黑一下
        scheduleRevealFirstFrame(120L, "capture-frame")
    }

    private fun revealFirstFrame(reason: String) {
        if (!awaitingVisibleFrame) return
        val now = SystemClock.elapsedRealtime()
        val wasReuse = reusePipelineSelected
        awaitingVisibleFrame = false
        firstFrameGateReleased = false
        cancelFirstFrameReveal()
        cancelFirstFrameGateTimeout()
        clearReuseState()
        _state.update { if (it.firstFrameReady) it else it.copy(firstFrameReady = true) }
        firstVideoFramePresented = true
        DiagLog.log(
            "first-frame-gate",
            "visible gen=$loadGeneration reason=$reason fg=$fgEnabled lsfgActive=$lsfgActive " +
                "pushOk=${pushOkCount.get()} reuse=$wasReuse",
        )
        fun delta(from: Long, to: Long): Long =
            if (from >= 0L && to >= from) to - from else -1L
        DiagLog.log(
            "switch-perf",
            "gen=$loadGeneration mode=${switchMode} reason=${switchReason} " +
                "prefetchKnownSize=${knownSizeForLog()} " +
                "lsfgInitStartToReadyMs=${delta(switchLsfgInitStartAtMs, switchLsfgInitReadyAtMs)} " +
                "stopDestroyMs=$switchStopDestroyMs attachDirectMs=$switchAttachDirectMs " +
                "cleanupMs=$switchCleanupMs commitWaitMs=$switchCommitWaitMs " +
                "attachCaptureMs=$switchAttachCaptureMs commitTotalMs=$switchCommitTotalMs " +
                "loadToFileLoadedMs=${delta(switchStartAtMs, switchFileLoadedAtMs)} " +
                "fileLoadedToGeomMs=${delta(switchFileLoadedAtMs, switchGeomAtMs)} " +
                "geomToDecisionMs=${delta(switchGeomAtMs, switchDecisionAtMs)} " +
                "geomToSurfaceReadyMs=${delta(switchGeomAtMs, switchSurfaceReadyAtMs)} " +
                "geomToGateReleaseMs=${delta(switchGeomAtMs, switchGateReleaseAtMs)} " +
                "decisionToFirstNewFrameMs=${delta(switchDecisionAtMs, switchFirstNewFrameAtMs)} " +
                "gateReleaseToRevealMs=${delta(switchGateReleaseAtMs, now)} " +
                "firstNewFrameToRevealMs=${delta(switchFirstNewFrameAtMs, now)} " +
                "totalMs=${delta(switchStartAtMs, now)} key=$switchKey revealReason=$reason",
        )
    }

    private fun scheduleFirstFrameGateTimeout(generation: Int, delayMs: Long) {
        cancelFirstFrameGateTimeout()
        val runnable = Runnable {
            if (generation != loadGeneration) return@Runnable
            firstFrameGateTimeoutRunnable = null
            onFirstFrameGateTimeout(generation)
        }
        firstFrameGateTimeoutRunnable = runnable
        mainHandler.postDelayed(runnable, delayMs)
    }

    /** [2027-01-01 冷启动形变修复] 超时只做安全回退，不再无条件 forceRelease 露出未对齐画面。 */
    private fun onFirstFrameGateTimeout(generation: Int) {
        if (generation != loadGeneration || !awaitingVisibleFrame) return
        if (_state.value.firstFrameReady && !awaitingFirstGeometry && !awaitingSurfaceLayout && !awaitingLsfgReady) {
            return
        }
        if (awaitingFirstGeometry) syncVideoParamsFromMpv()
        val st = _state.value
        val hasGeometry = st.videoWidth > 0 && st.videoHeight > 0
        if (!hasGeometry) {
            if (!hasVideoTrack()) {
                DiagLog.log(
                    "first-frame-gate",
                    "timeout gen=$generation audio-only geometryTime out -> release",
                )
                awaitingFirstGeometry = false
                awaitingSurfaceLayout = false
                awaitingLsfgReady = false
                maybeReleaseFirstFrameGate("timeout-audio-only", force = true)
            } else {
                DiagLog.log(
                    "first-frame-gate",
                    "timeout gen=$generation geometry-missing waiting layout/geometry (no force release)",
                )
                scheduleFirstFrameGateTimeout(generation, 1500L)
            }
            return
        }
        if (awaitingFirstGeometry) {
            DiagLog.log(
                "first-frame-gate",
                "timeout gen=$generation geometry-pending retry",
            )
            scheduleFirstFrameGateTimeout(generation, 800L)
            return
        }
        maybeCompleteSurfaceLayout()
        if (awaitingSurfaceLayout) {
            DiagLog.log(
                "first-frame-gate",
                "timeout gen=$generation layout-pending measured=${measuredSurfaceWidth}x$measuredSurfaceHeight " +
                    "targetAspect=${gateTargetAspect()} (no force release)",
            )
            scheduleFirstFrameGateTimeout(generation, 1000L)
            return
        }
        // 几何与真实布局已对齐，但 FXFG 仍在启动/未就绪：安全回退直出，继续由过渡层遮盖。
        if (fgEnabled && (awaitingLsfgReady || lsfgStarting || pendingLsfgCommit != null || !lsfgActive)) {
            DiagLog.log(
                "first-frame-gate",
                "timeout gen=$generation fg-fallback direct " +
                    "awaitingLsfg=$awaitingLsfgReady starting=$lsfgStarting active=$lsfgActive",
            )
            lsfgAttemptKey = ""
            stopLsfgInternal(detachMpv = false)
            attachDirect()
            cleanupCapture()
            applySmoothing(false, force = true)
            _state.update {
                it.copy(
                    lsfgActive = false,
                    lsfgStarting = false,
                    lsfgAutoPassthrough = false,
                    lsfgMultiplier = 0,
                    lsfgError = null,
                )
            }
            clearAwaitingLsfgReady("timeout-direct-fallback")
            awaitingLsfgReady = false
            maybeReleaseFirstFrameGate("timeout-direct")
            return
        }
        if (awaitingLsfgReady) awaitingLsfgReady = false
        DiagLog.log(
            "first-frame-gate",
            "timeout gen=$generation geometry=${st.videoWidth}x${st.videoHeight}@${st.videoRotation} " +
                "layout=${measuredSurfaceWidth}x$measuredSurfaceHeight -> release",
        )
        maybeReleaseFirstFrameGate("timeout-ready", force = true)
    }

    private fun hasVideoTrack(): Boolean = runCatching {
        val count = propInt("track-list/count") ?: 0
        for (i in 0 until count) {
            if (propStr("track-list/$i/type") == "video") return@runCatching true
        }
        false
    }.getOrDefault(false)

    private fun gateTargetAspect(): Float? {
        val st = _state.value
        return when (st.aspectMode) {
            "stretch" -> null
            "16:9" -> 16f / 9f
            "4:3" -> 4f / 3f
            else -> {
                val vw0 = st.videoWidth
                val vh0 = st.videoHeight
                if (vw0 <= 0 || vh0 <= 0) return null
                val rotated = ((st.videoRotation % 180) + 180) % 180 != 0
                val vw = if (rotated) vh0 else vw0
                val vh = if (rotated) vw0 else vh0
                vw.toFloat() / vh.toFloat()
            }
        }
    }

    private fun surfaceLayoutMatchesGateTarget(width: Int, height: Int): Boolean {
        if (width <= 0 || height <= 0) return false
        if (_state.value.aspectMode == "stretch") return true
        val target = gateTargetAspect() ?: return false
        if (!target.isFinite() || target <= 0f) return false
        val actual = width.toFloat() / height.toFloat()
        val relErr = kotlin.math.abs(actual - target) / target
        return relErr <= 0.03f
    }

    /** 当几何已提交且当前 SurfaceView 尺寸与目标比例匹配（相对误差 ≤3%）时解除布局等待。 */
    private fun maybeCompleteSurfaceLayout() {
        if (awaitingFirstGeometry || !awaitingSurfaceLayout) return
        val width = measuredSurfaceWidth
        val height = measuredSurfaceHeight
        if (width <= 0 || height <= 0) return
        if (!surfaceLayoutMatchesGateTarget(width, height)) return
        awaitingSurfaceLayout = false
        switchSurfaceReadyAtMs = SystemClock.elapsedRealtime()
        DiagLog.log(
            "first-frame-gate",
            "surface-ready gen=$loadGeneration size=${width}x$height aspect=${_state.value.aspectMode}",
        )
        maybeReleaseFirstFrameGate("surface-ready")
    }

    /** 仅当几何、布局与 FXFG（若开启）均就绪时恢复播放并等待真实首帧揭幕。 */
    private fun maybeReleaseFirstFrameGate(reason: String, force: Boolean = false) {
        if (!force && (awaitingFirstGeometry || awaitingSurfaceLayout || awaitingLsfgReady)) return
        // [2027-01-01 冷启动形变修复] FXFG 正在启动/待提交时绝不允许按直出路径提前揭幕。
        if (fgEnabled && (lsfgStarting || pendingLsfgCommit != null)) return
        if (firstFrameGateReleased || reuseGateReleasePending) return
        if (_state.value.firstFrameReady && !awaitingFirstGeometry && !awaitingSurfaceLayout && !awaitingLsfgReady) {
            return
        }
        if (reusePipelineSelected) {
            // [2027-01-01 切集提速] load 时已临时解绑输出，旧 present 队列立即失效；
            // 仅给解绑生效留极短确认窗口（正常 load+FILE_LOADED 已远超该窗口），随后直接恢复新集。
            if (reuseGateReleasePending) return
            val elapsed = SystemClock.elapsedRealtime() - switchStartAtMs
            val waitMs = 30L - elapsed
            if (waitMs > 0L) {
                reuseGateReleasePending = true
                mainHandler.postDelayed({
                    reuseGateReleasePending = false
                    if (initialized && awaitingVisibleFrame && !firstFrameGateReleased) {
                        maybeReleaseFirstFrameGate(reason)
                    }
                }, waitMs)
                return
            }
            performFirstFrameGateRelease(reason, baselinePosted = -1L)
            return
        }
        performFirstFrameGateRelease(reason, baselinePosted = -1L)
    }

    private fun performFirstFrameGateRelease(reason: String, baselinePosted: Long) {
        if (firstFrameGateReleased) return
        cancelFirstFrameGateTimeout()
        firstFrameGateReleased = true
        switchGateReleaseAtMs = SystemClock.elapsedRealtime()
        val resume = autoResumeAfterGeometry
        autoResumeAfterGeometry = false
        if (!awaitingVisibleFrame) {
            // Gate 可能由用户操作提前放行且未经过 load 的 waiting 标记，兜底直接显示
            awaitingVisibleFrame = true
        }
        if (reusePipelineSelected && resume) {
            // 重新绑定当前显示 Surface（新比例热重绑）；旧集输出已在解绑期间被丢弃
            val display = displaySurface
            if (display != null && display.isValid) {
                hotRebindOutputSurface(
                    display,
                    max(displayWidth, 1),
                    max(displayHeight, 1),
                    sameSurface = true,
                    capW = lsfgWidth,
                    capH = lsfgHeight,
                )
            }
            reuseOutputDetached = false
            val baseline = if (baselinePosted >= 0L) {
                baselinePosted
            } else {
                LsfgFramegen.stats()?.posted ?: 0L
            }
            reuseBaselinePosted = baseline
            reuseNewFrameCount.set(0)
            reuseNeedsReset = true
            reuseRevealScheduled = false
            reuseRevealPending = true
            // 先恢复 mpv 播放，再放开捕获帧（暂停期间旧帧被 drop），首帧合成时间戳强制 >500ms 以触发原生光流 reset
            runCatching { mpvCore.setPropertyBoolean("pause", false) }
            _state.update { it.copy(paused = false, playing = true) }
            // [2027-01-01 插帧提速] 切集恢复后立即解除 bypass，不等 180ms 延迟，新集首帧即带插帧
            restoreSmoothingImmediately()
            dropCaptureFrames = false
            scheduleReuseWatchdog(loadGeneration, 900L)
            DiagLog.log(
                "first-frame-gate",
                "release gen=$loadGeneration reason=$reason fg=$fgEnabled lsfgActive=$lsfgActive " +
                    "reuse=true baselinePosted=$baseline newFrames=0",
            )
            return
        }
        if (reusePipelineSelected && !resume) {
            // 门控期间用户明确暂停：复用等待新帧会卡住，安全回退直出并保持暂停画面
            DiagLog.log(
                "switch-perf",
                "gen=$loadGeneration mode=abort reason=manual-pause-fallback-direct",
            )
            reusePipelineSelected = false
            reuseRevealPending = false
            reusePipelineEligible = false
            dropCaptureFrames = false
            lsfgAttemptKey = ""
            awaitingLsfgReady = false
            stopLsfgInternal(detachMpv = false)
            attachDirect()
            cleanupCapture()
            applySmoothing(false, force = true)
            _state.update {
                it.copy(
                    lsfgActive = false,
                    lsfgStarting = false,
                    lsfgAutoPassthrough = false,
                    lsfgMultiplier = 0,
                    lsfgError = null,
                )
            }
            switchMode = "rebuild"
            switchReason = "manual-pause-fallback-direct"
        }
        if (resume) {
            runCatching { mpvCore.setPropertyBoolean("pause", false) }
            _state.update { it.copy(paused = false, playing = true) }
            if (fgEnabled) restoreSmoothingImmediately()
        } else {
            // 门控期间用户明确暂停：撤除幕布但保持暂停，避免错误显示为播放中
            runCatching { mpvCore.setPropertyBoolean("pause", true) }
            _state.update { it.copy(paused = true) }
        }
        // [2027-01-01 闪烁修复] 先恢复解码/FXFG 首帧但仍保持黑幕：
        // - FXFG 路径：等待首个真实捕获帧（pushOk）后 120ms 再揭幕；
        // - 直出路径：留 120ms 让首帧先渲染；均有 fallback 防止卡死。
        if (fgEnabled && lsfgActive) {
            // [2027-01-01 稳定优先] 恢复经过验证的 120ms 首帧稳定窗口：
            // 不同比例切换时布局/输出 swapchain 重绑刚完成，过早揭幕会露出变形过渡帧。
            if (pushOkCount.get() > 0) scheduleRevealFirstFrame(120L, "capture-ready")
            scheduleRevealFallback(900L)
        } else {
            scheduleRevealFirstFrame(120L, "direct-frame")
            scheduleRevealFallback(600L)
        }
        DiagLog.log(
            "first-frame-gate",
            "release gen=$loadGeneration reason=$reason fg=$fgEnabled lsfgActive=$lsfgActive " +
                "reuse=false autoResume=$resume waitingVisible=$awaitingVisibleFrame",
        )
    }

    /** 在 FILE_LOADED / VIDEO_RECONFIG 时同步读取一次视频几何，再走同一防抖/原子提交。 */
    private fun syncVideoParamsFromMpv() {
        // FILE_LOADED 会先把 ready 置 true；新 load() 已置 ready=false，因此加载完成前的旧 VIDEO_RECONFIG 不会解除门控
        if (awaitingFirstGeometry && _state.value.ready) geometrySyncSeenForLoad = true
        val w = propInt("video-params/w") ?: 0
        val h = propInt("video-params/h") ?: 0
        val rot = propInt("video-params/rotate") ?: 0
        // [2026-12-29 起播闪烁第二次修复] 门控期间的新文件事件以本次读取结果为准（缺失值置 0），
        // 不沿用 load() 前遗留的 pending 宽高；w/h 都有效时直接原子提交，不等 60ms。
        if (awaitingFirstGeometry) {
            pendingVideoW = if (w > 0) w else 0
            pendingVideoH = if (h > 0) h else 0
        } else {
            if (w > 0) pendingVideoW = w
            if (h > 0) pendingVideoH = h
        }
        pendingVideoRotation = rot
        if (pendingVideoW > 0 && pendingVideoH > 0) {
            if (firstVideoFramePresented) {
                mainHandler.removeCallbacks(videoParamsCommitRunnable)
                commitPendingVideoParams()
            } else {
                // [2027-01-01 冷启动提速] 首次播放 180ms 几何稳定防抖期间提前预热 FXFG，
                // 若后续几何/旋转变化则按新尺寸重启预热，最终 commit 仍只使用稳定几何。
                maybePrewarmColdLsfg()
                // 首次播放：重置稳定计时，连续 180ms 无新几何/旋转信号后才原子提交
                scheduleVideoParamsCommit()
            }
        } else {
            scheduleVideoParamsCommit()
        }
    }

    private fun maybePrewarmColdLsfg() {
        if (firstVideoFramePresented || !awaitingFirstGeometry || !geometrySyncSeenForLoad) return
        if (!fgEnabled || fgFillDisplay || lsfgActive) return
        if (pendingVideoW <= 0 || pendingVideoH <= 0) return
        val multiplier = effectiveMultiplier()
        if (multiplier < 2) return
        val rot = normalizeVideoRotation(pendingVideoRotation)
        val (cw, ch) = computeCaptureSize(pendingVideoW, pendingVideoH, rot)
        if (speculativeCaptureW == cw && speculativeCaptureH == ch && lsfgStarting) return
        DiagLog.log(
            "switch-perf",
            "gen=$loadGeneration phase=prewarm capture=${cw}x$ch mult=${multiplier}x " +
                "prev=${speculativeCaptureW}x$speculativeCaptureH",
        )
        lsfgAttemptKey = framegenKey(multiplier, cw, ch)
        startLsfg(multiplier, cw, ch)
        speculativeCaptureW = cw
        speculativeCaptureH = ch
    }

    private fun propInt(name: String): Int? = runCatching { mpvCore.getPropertyInt(name) }.getOrNull()
    private fun propStr(name: String): String? =
        runCatching { mpvCore.getPropertyString(name) }.getOrNull()

    fun setFrameGenRuntime(config: FrameGenConfig) {
        val normalized = config.copy(multiplier = config.multiplier.coerceIn(2, 6))
        // [2027-01-01 冷启动形变修复] 若配置在首次 load/门控期间才生效，开启 FXFG 时必须重新拉齐等待标记，
        // 防止 awaitingLsfgReady=false 导致直出画面提前揭幕。
        if (normalized.enabled && awaitingVisibleFrame && !firstFrameGateReleased) {
            awaitingLsfgReady = true
        }
        fgEnabled = normalized.enabled
        fgMultiplier = normalized.multiplier
        fgFillDisplay = normalized.fillDisplay
        fgHalfFlow = normalized.halfFlow
        fgPerformance = normalized.performanceMode
        fgWideMotion = normalized.wideMotion
        fgGpuTiming = normalized.gpuTiming
        fgConfig = normalized
        appContext?.let(::ensureThermalMonitor)
        refreshThermalState()
        deviceRefreshRate = readRefreshRate()
        mainHandler.removeCallbacks(restoreSmoothing)
        mainHandler.removeCallbacks(containerFpsCheck)
        smoothingSuspended = false
        applyRuntimeBypass()
        applyFrameGenOutput(force = true)
    }

    /**
     * [2026-12-29 S4] 平滑/插值策略：
     * - FXFG 关闭且启用「无伪影（mpv原生）」：video-sync=display-resample + interpolation=yes + tscale=oversample；
     * - FXFG 开启或未启用原生插值时：保持 audio-sync + interpolation=no，避免两条插帧路径叠加浪费 GPU。
     * FXFG 活跃时由 LsfgFramegen 接管呈现，同时请求面板刷新率。
     */
    private fun applySmoothing(enabled: Boolean, force: Boolean = false) {
        if (!initialized) return
        deviceRefreshRate = readRefreshRate()
        val native = !fgEnabled && enabled && mpvNativeInterpolation
        val target = if (enabled || native) deviceRefreshRate else 0.0
        applySurfaceFrameRate(target)
        val key = "$enabled|$native|$deviceRefreshRate"
        if (!force && key == lastSmoothingKey) return

        runCatching {
            if (native) {
                mpvCore.setPropertyString("video-sync", "display-resample")
                mpvCore.setPropertyString("interpolation", "yes")
                mpvCore.setPropertyString("tscale", "oversample")
            } else {
                mpvCore.setPropertyString("video-sync", "audio")
                mpvCore.setPropertyString("interpolation", "no")
                mpvCore.setPropertyString("tscale", "oversample")
            }
        }.onFailure { DiagLog.log("player", "applySmoothing failed: ${it.message}") }

        runCatching {
            mpvCore.command(arrayOf("set", "options/display-fps-override", "0"))
        }.onFailure { DiagLog.log("player", "display-fps-override=0 失败: ${it.message}") }
        applyRuntimeBypass()
        lastSmoothingKey = key
        DiagLog.log(
            "player",
            "output enabled=$enabled native=$native refresh=$deviceRefreshRate lsfg=$lsfgActive",
        )
    }

    /** [2026-12-29 S4] 切换「无伪影（mpv原生）」档位，立即刷新 mpv 插值选项。 */
    fun setMpvNativeInterpolation(enabled: Boolean) {
        mpvNativeInterpolation = enabled
        DiagLog.log("player", "setMpvNativeInterpolation enabled=$enabled fg=$fgEnabled")
        applySmoothing(enabled = !fgEnabled && enabled, force = true)
    }

    private fun suspendSmoothing() {
        if (!initialized || !fgEnabled) return
        mainHandler.removeCallbacks(restoreSmoothing)
        smoothingSuspended = true
        lastSmoothingKey = ""
        runCatching {
            mpvCore.setPropertyString("interpolation", "no")
            mpvCore.setPropertyString("video-sync", "audio")
        }.onFailure { DiagLog.log("player", "suspendSmoothing failed: ${it.message}") }
        applyRuntimeBypass()
    }

    private fun scheduleRestoreSmoothing(delayMs: Long) {
        if (!initialized || !fgEnabled) return
        mainHandler.removeCallbacks(restoreSmoothing)
        mainHandler.postDelayed(restoreSmoothing, delayMs)
    }

    /** [2027-01-01 插帧提速] 首帧门控放行后立即结束暂停态的 bypass，不必等待 180ms 延迟。 */
    private fun restoreSmoothingImmediately() {
        if (!initialized || !fgEnabled) return
        mainHandler.removeCallbacks(restoreSmoothing)
        smoothingSuspended = false
        applySmoothing(true, force = true)
    }

    /**
     * Ask the compositor to switch the panel to the requested frame rate.
     * Without this, the Surface is always composited at the panel's maximum
     * refresh rate even if mpv only presents 60/90 unique frames per second.
     */
    private fun applySurfaceFrameRate(fps: Double) {
        if (Build.VERSION.SDK_INT < 30) return
        val surface = currentSurface ?: return
        if (fps == lastSurfaceFrameRate) return
        runCatching {
            if (fps > 0) {
                surface.setFrameRate(
                    fps.toFloat(),
                    Surface.FRAME_RATE_COMPATIBILITY_DEFAULT,
                )
            } else {
                surface.setFrameRate(0f, Surface.FRAME_RATE_COMPATIBILITY_DEFAULT)
            }
            lastSurfaceFrameRate = fps
            DiagLog.log("player", "surface.setFrameRate(${fps.toFloat()})")
        }.onFailure { DiagLog.log("player", "setFrameRate 失败: ${it.message}") }
    }

    private fun readRefreshRate(): Double {
        val ctx = appContext ?: return 0.0
        return runCatching {
            val dm = ctx.getSystemService(Context.DISPLAY_SERVICE)
                as android.hardware.display.DisplayManager
            val display = dm.getDisplay(android.view.Display.DEFAULT_DISPLAY)
            val modes = display?.supportedModes.orEmpty()
            val max = modes.maxOfOrNull { it.refreshRate.toDouble() } ?: 0.0
            if (max > 1.0) max else (display?.refreshRate ?: 0f).toDouble()
        }.getOrDefault(0.0)
    }
}
