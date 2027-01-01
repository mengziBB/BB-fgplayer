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
    @Volatile private var videoLoaded = false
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
                        it.copy(
                            lsfgActive = true,
                            lsfgStarting = false,
                            lsfgMultiplier = lsfgMultiplier,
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
            val (capW, capH) = captureSize()
            if (capW == lsfgWidth && capH == lsfgHeight) {
                if (hotRebindOutputSurface(surface, newW, newH, sameSurface = false, capW = capW, capH = capH)) {
                    maybeCompleteSurfaceLayout(newW, newH)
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
        maybeCompleteSurfaceLayout(newW, newH)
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
                DiagLog.log(
                    "surface",
                    "hotRebind=false lsfgStarting resize display=${oldW}x$oldH->${width}x$height " +
                        "capture=${lsfgWidth}x$lsfgHeight (skip restart)",
                )
            }
            maybeCompleteSurfaceLayout(width, height)
            return
        }

        // [2026-12-29 旋转黑屏修复] FXFG 已运行：显示尺寸变化但捕获尺寸未变时只热更新输出 swapchain，
        // 绝不 stopLsfgInternal / scheduleLsfgRestart / attachDirect。
        if (lsfgActive) {
            if (!sizeChanged) {
                DiagLog.log("surface", "skip duplicate FXFG resize (same size)")
                // [2026-12-29 起播闪烁第二次修复] 输出配置已匹配目标尺寸，检查是否可以撤除幕布
                maybeCompleteSurfaceLayout(width, height)
                return
            }
            displayWidth = width
            displayHeight = height
            deviceRefreshRate = readRefreshRate()
            lastSurfaceFrameRate = -1.0
            val surface = displaySurface
            val (capW, capH) = captureSize()
            val captureUnchanged = capW == lsfgWidth && capH == lsfgHeight
            if (surface != null && surface.isValid && captureUnchanged) {
                if (hotRebindOutputSurface(surface, width, height, sameSurface = true, capW = capW, capH = capH)) {
                    maybeCompleteSurfaceLayout(width, height)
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
            maybeCompleteSurfaceLayout(width, height)
            return
        }

        displayWidth = width
        displayHeight = height
        if (!surfaceAttached) {
            maybeCompleteSurfaceLayout(width, height)
            return
        }
        if (width == lastSurfaceWidth && height == lastSurfaceHeight) {
            maybeCompleteSurfaceLayout(width, height)
            return
        }
        lastSurfaceWidth = width
        lastSurfaceHeight = height
        DiagLog.log("surface", "size=${width}x$height")
        runCatching { mpvCore.setPropertyString("android-surface-size", "${width}x$height") }
            .onFailure { DiagLog.log("surface", "设置 android-surface-size 失败: ${it.message}") }
        // [2026-12-29 起播闪烁第二次修复] 输出管道已按新尺寸配置，若比例匹配目标则撤除幕布并恢复播放
        maybeCompleteSurfaceLayout(width, height)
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

    fun detachSurface() {
        lsfgToken++
        pendingLsfgCommit = null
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
                lsfgInputFps = 0.0,
                lsfgGeneratedFps = 0.0,
                lsfgOutputFps = 0.0,
            )
        }
    }

    private fun attachMpvTo(surface: Surface, width: Int, height: Int) {
        val changed = mpvSurface !== surface
        val surfaceHash = System.identityHashCode(surface)
        val captureSurface = runCatching { captureReader?.surface }.getOrNull()
        val isCaptureSurface = captureSurface != null && captureSurface === surface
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
                surfaceAttached = true
                mpvSurface = surface
                lastSurfaceWidth = width
                lastSurfaceHeight = height
                runCatching { mpvCore.setPropertyString("android-surface-size", "${width}x$height") }
                if (changed || appliedVo.isBlank()) {
                    val nextVo = if (changed && appliedVo.isNotBlank()) {
                        if (appliedVo == "gpu,lavfi") "gpu" else "gpu,lavfi"
                    } else {
                        "gpu"
                    }
                    runCatching { mpvCore.setPropertyString("vo", nextVo) }
                    appliedVo = nextVo
                    DiagLog.log("surface", "mpv VO switch -> $nextVo")
                }
                // Capture path (FXFG ImageReader) always receives the pure,
                // unmodified source frame: keepaspect=yes + panscan=0 +
                // aspect-override=-1. All fit/fill/stretch/16:9/4:3 geometry
                // is handled once by the SurfaceView container + FXFG output,
                // so mpv and the display never double-transform the picture.
                // On the direct display Surface we apply the same mode via mpv
                // so FXFG-off behaves identically to FXFG-on.
                applyAspectProperties(capture = isCaptureSurface)
                runCatching { mpvCore.setPropertyString("force-window", "yes") }
                DiagLog.log(
                    "surface",
                    "attachMpvTo props hash=$surfaceHash " +
                        "current-vo=${safeMpvProperty("current-vo")} " +
                        "vo-configured=${safeMpvProperty("vo-configured")} " +
                        "estimated-frame-count=${safeMpvProperty("estimated-frame-count")} " +
                        "vo-delayed-frame-count=${safeMpvProperty("vo-delayed-frame-count")} " +
                        "hwdec=${safeMpvProperty("hwdec")} " +
                        "hwdec-current=${safeMpvProperty("hwdec-current")}",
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

    private fun captureSize(): Pair<Int, Int> {
        val st = _state.value
        val videoW = st.videoWidth
        val videoH = st.videoHeight
        val swapped = ((st.videoRotation % 180) + 180) % 180 != 0
        var w: Int
        var h: Int
        if (videoW > 0 && videoH > 0) {
            // Prefer the real video geometry so small sources are not upscaled
            // and letterbox bars never enter the optical-flow capture.
            w = if (swapped) videoH else videoW
            h = if (swapped) videoW else videoH
        } else {
            val (orientedW, orientedH) = normalizeOrientation(displayWidth, displayHeight)
            w = orientedW
            h = orientedH
        }
        w = max(w, 2)
        h = max(h, 2)
        // Cap the long edge by the display's long edge (when known) and 1920,
        // keeping the source aspect ratio.
        val displayLong = max(displayWidth, displayHeight)
        val longCap = if (displayLong > 0) minOf(displayLong, 1920) else 1920
        val longEdge = max(w, h)
        if (longEdge > longCap) {
            val scale = longCap.toFloat() / longEdge
            w = (w * scale).roundToInt().coerceAtLeast(2)
            h = (h * scale).roundToInt().coerceAtLeast(2)
        }
        if (w % 2 != 0) w--
        if (h % 2 != 0) h--
        return max(w, 2) to max(h, 2)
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
        val refresh = if (deviceRefreshRate > 1.0) deviceRefreshRate else _state.value.displayFps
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
        val (captureW, captureH) = captureSize()
        val key = framegenKey(multiplier, captureW, captureH)
        val running = lsfgActive || lsfgStarting
        if (key == lsfgAttemptKey && (!force || running)) return
        lsfgAttemptKey = key
        startLsfg(multiplier, captureW, captureH)
    }

    private fun startLsfg(multiplier: Int, captureW: Int, captureH: Int) {
        val ctx = appContext ?: return
        // Keep mpv on a real GPU output while the offscreen reader is rebuilt.
        // If we leave it on vo=null, mpv cannot apply the container rotation
        // (its lavfi rotate filter is not in this libmpv build), and the
        // video stays sideways even after the gpu VO is reattached.
        stopLsfgInternal(detachMpv = false)
        attachDirect()
        cleanupCapture()
        val token = ++lsfgToken
        val activeConfig = activeFgConfig()
        lsfgStarting = true
        lsfgActive = false
        lsfgMultiplier = multiplier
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
                lsfgInputFps = 0.0,
                lsfgGeneratedFps = 0.0,
                lsfgOutputFps = 0.0,
                lsfgError = null,
            )
        }
        val periodNs = if (deviceRefreshRate > 1.0) {
            (1_000_000_000.0 / deviceRefreshRate).roundToLong()
        } else {
            0L
        }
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
                                        ts = if (image.timestamp > 0L) {
                                            image.timestamp
                                        } else {
                                            System.nanoTime()
                                        }
                                        if (LsfgFramegen.pushFrame(buffer, ts)) {
                                            pushOkCount.incrementAndGet()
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
            captureReader = reader
            captureThread = thread
            // Native init/destroy must be strictly serialized. A rotation
            // can request a restart while the previous init is still running;
            // destroying that context underneath it leaves the output
            // surface frozen or black until the app is restarted.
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
        attachMpvTo(reader.surface, captureW, captureH)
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
        // [2026-12-29 起播闪烁第三次修复] FXFG 已接管输出（lsfgActive=true），解除 FXFG 等待
        clearAwaitingLsfgReady("lsfg-active")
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
                lsfgInputFps = 0.0,
                lsfgGeneratedFps = 0.0,
                lsfgOutputFps = 0.0,
                lsfgError = null,
            )
        }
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
            val st = _state.value
            "cb=$cb nullImg=${nullImgCount.get()} nullBuf=${nullBufCount.get()} " +
                "pushOk=${pushOkCount.get()} pushErr=${pushErrCount.get()} " +
                "fmt=$fmt size=${w}x${h} ts=$ts " +
                "mpvEstFrames=${safeMpvProperty("estimated-frame-count")} " +
                "mpvDropped=${st.droppedFrames} mpvVoDropped=${st.voDropFrames}"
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

    private fun stopLsfgInternal(detachMpv: Boolean = true) {
        cancelScheduledLsfgRestart()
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
    ) {
        if (!initialized) {
            DiagLog.log("load", "拒绝播放：libmpv 未初始化")
            _state.update { it.copy(error = "播放器内核初始化失败，请在 设置 → 诊断与崩溃日志 导出日志") }
            return
        }
        pendingSubtitles = subtitles
        videoLoaded = false
        pendingLsfgCommit = null
        pendingStartPosition = startPosition.coerceAtLeast(0.0)
        // [2026-12-29 起播闪烁第二次修复] 起播几何门控：新文件 geometry + SurfaceView 布局都就绪前不推进播放
        // [2026-12-29 起播闪烁第三次修复] 开启 FXFG 时还需等 FXFG 接管输出/直通/回退，避免先露 mpv 直出帧再闪黑
        loadGeneration++
        cancelFirstFrameGateTimeout()
        cancelFileLoadedCommit()
        mainHandler.removeCallbacks(refreshTracksRunnable)
        mainHandler.removeCallbacks(videoParamsCommitRunnable)
        awaitingFirstGeometry = true
        awaitingSurfaceLayout = true
        awaitingLsfgReady = fgEnabled
        autoResumeAfterGeometry = true
        geometrySyncSeenForLoad = false
        lsfgAttemptKey = ""
        DiagLog.log(
            "load",
            "gen=$loadGeneration title=$title url=${safeUrl(url)} headers=${headers.keys.joinToString(",")} subs=${subtitles.size}",
        )
        val userHeaders = appContext?.let { MpvConfManager.userHeaderFields(it) }.orEmpty()
        val headerString = (listOf(userHeaders) + headers.entries.map { "${it.key}: ${it.value}" })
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
                containerFps = 0.0,
                estimatedFps = 0.0,
                // [2026-12-29 起播闪烁修复] 不再清零 videoWidth/videoHeight/videoRotation：
                // 保留上一有效几何作为过渡，避免 aspectControlledFrame 瞬间退回 screenAspect 比例；
                // 新视频的 w/h/rotate 会经防抖/同步读取一次性原子提交并覆盖。
                lsfgAutoPassthrough = false,
                lsfgInputFps = 0.0,
                lsfgGeneratedFps = 0.0,
                lsfgOutputFps = 0.0,
                lsfgError = null,
            )
        }
        // [2026-12-29 起播闪烁第二次修复] pending 从 0 开始：_state 仍保留上一部几何用于过渡布局，
        // 但门控只能由新文件到达后的几何解除，避免旧视频的 pending 值在 60ms 防抖回调里误放行。
        pendingVideoW = 0
        pendingVideoH = 0
        pendingVideoRotation = 0
        // loadfile 前将 mpv 置为暂停，直到几何门控放行（maybeReleaseFirstFrameGate）再恢复播放
        runCatching { mpvCore.setPropertyBoolean("pause", true) }
        // [2026-12-29 起播闪烁第三次修复] 旧 FXFG 若仍在运行/启动中，立刻停止其向显示 Surface 推送旧比例帧，
        // 并切回直出让新文件重新初始化；lsfgAttemptKey 已清空，几何提交后会重新启动 FXFG。
        if (lsfgActive || lsfgStarting) {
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
        scheduleFirstFrameGateTimeout(loadGeneration)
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
        pendingVideoW = 0
        pendingVideoH = 0
        pendingVideoRotation = 0
        smoothingSuspended = false
        lastSmoothingKey = ""
        runCatching { mpvCore.command(arrayOf("stop")) }
        pendingSubtitles = emptyList()
        videoLoaded = false
        pendingLsfgCommit = null
        pendingStartPosition = 0.0
        controlsVisibleForPerf = false
        resetPositionTracking(0.0)
        _state.update { PlayerState() }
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
        pendingLsfgCommit = null
        pendingStartPosition = 0.0
        mpvSurface = null
        appliedVo = ""
        observed.clear()
        controlsVisibleForPerf = false
        resetPositionTracking(0.0)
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
                mpvCore.setPropertyString("keepaspect", "yes")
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
            _state.update { it.copy(chapters = list, currentChapter = current) }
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
                // [2027-01-01 优化 07] 延迟提交绑定 loadGeneration 并在切集/停止时取消，避免旧文件任务提前提交新视频
                val generation = loadGeneration
                cancelFileLoadedCommit()
                val runnable = Runnable {
                    fileLoadedCommitRunnable = null
                    if (!initialized || generation != loadGeneration) return@Runnable
                    videoLoaded = true
                    val commit = pendingLsfgCommit
                    pendingLsfgCommit = null
                    // Let the initial VO finish VIDEO_RECONFIG and apply the
                    // container rotation before we move it to the reader.
                    // Committing straight from FILE_LOADED made autorotate
                    // create the missing lavfi rotate filter.
                    commit?.invoke()
                }
                fileLoadedCommitRunnable = runnable
                mainHandler.postDelayed(runnable, 900L)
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
                    } else {
                        scheduleRestoreSmoothing(180)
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
                _state.update { it.copy(estimatedFps = v) }
            }
            "display-fps" -> (value as? Double)?.let { v ->
                if (v > 0 && v < 300) _state.update { it.copy(displayFps = v) }
            }
            "estimated-display-fps" -> (value as? Double)?.let { v ->
                if (v > 0 && v < 300) {
                    _state.update { it.copy(estimatedDisplayFps = v) }
                }
            }
            "decoder-frame-drop-count" -> (value as? Long)?.let { v ->
                _state.update { it.copy(droppedFrames = v) }
            }
            "frame-drop-count" -> (value as? Long)?.let { v ->
                _state.update { it.copy(voDropFrames = v) }
            }
            "mistimed-frame-count" -> (value as? Long)?.let { v ->
                _state.update { it.copy(mistimedFrames = v) }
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
        mainHandler.postDelayed(videoParamsCommitRunnable, 60L)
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
        if (changed) {
            DiagLog.log(
                "video-geom",
                "commit ${cur.videoWidth}x${cur.videoHeight}@${cur.videoRotation} -> ${w}x${h}@${rot}",
            )
            _state.update { it.copy(videoWidth = w, videoHeight = h, videoRotation = rot) }
            if (fgEnabled) applyFrameGenOutput(force = false)
        }
        // [2026-12-29 起播闪烁第二次修复] 仅当新文件已触发 FILE_LOADED / VIDEO_RECONFIG 同步后，
        // 首组有效几何提交才解除几何等待；再检查 SurfaceView 尺寸是否匹配目标比例，未匹配则等 relayout。
        if (awaitingFirstGeometry && geometrySyncSeenForLoad) {
            awaitingFirstGeometry = false
            DiagLog.log(
                "first-frame-gate",
                "geom-commit gen=$loadGeneration ${w}x${h}@${rot} changed=$changed",
            )
            // [2026-12-29 起播闪烁第三次修复] 旧 FXFG 已在 load() 停止：即使新视频几何与上一部相同
            // （changed=false 未触发上面的启动），也要按新文件重新发起 FXFG 启动/直通/回退判定。
            if (fgEnabled && awaitingLsfgReady && !lsfgActive && !lsfgStarting) {
                applyFrameGenOutput(force = false)
            }
            maybeCompleteSurfaceLayout(displayWidth, displayHeight)
            maybeReleaseFirstFrameGate("geom-commit")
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

    private fun scheduleFirstFrameGateTimeout(generation: Int) {
        cancelFirstFrameGateTimeout()
        val runnable = Runnable {
            if (generation != loadGeneration) return@Runnable
            firstFrameGateTimeoutRunnable = null
            if (_state.value.firstFrameReady && !awaitingFirstGeometry && !awaitingSurfaceLayout && !awaitingLsfgReady) {
                return@Runnable
            }
            DiagLog.log(
                "first-frame-gate",
                "timeout gen=$generation geometryDone=${!awaitingFirstGeometry} layoutDone=${!awaitingSurfaceLayout} " +
                    "lsfgDone=${!awaitingLsfgReady} forceRelease=true",
            )
            awaitingFirstGeometry = false
            awaitingSurfaceLayout = false
            awaitingLsfgReady = false
            maybeReleaseFirstFrameGate("timeout", force = true)
        }
        firstFrameGateTimeoutRunnable = runnable
        // [2026-12-29 起播闪烁第三次修复] 800ms -> 1800ms：覆盖 FXFG 冷启动与输出切换耗时
        mainHandler.postDelayed(runnable, 1800L)
    }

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
    private fun maybeCompleteSurfaceLayout(width: Int, height: Int) {
        if (awaitingFirstGeometry || !awaitingSurfaceLayout) return
        if (width <= 0 || height <= 0) return
        if (!surfaceLayoutMatchesGateTarget(width, height)) return
        awaitingSurfaceLayout = false
        DiagLog.log(
            "first-frame-gate",
            "surface-ready gen=$loadGeneration size=${width}x$height aspect=${_state.value.aspectMode}",
        )
        maybeReleaseFirstFrameGate("surface-ready")
    }

    /** 仅当几何、布局与 FXFG（若开启）均就绪（或超时强制放行）时撤除黑幕并恢复播放。 */
    private fun maybeReleaseFirstFrameGate(reason: String, force: Boolean = false) {
        if (!force && (awaitingFirstGeometry || awaitingSurfaceLayout || awaitingLsfgReady)) return
        if (_state.value.firstFrameReady && !awaitingFirstGeometry && !awaitingSurfaceLayout && !awaitingLsfgReady) {
            return
        }
        cancelFirstFrameGateTimeout()
        val resume = autoResumeAfterGeometry
        autoResumeAfterGeometry = false
        if (resume) {
            runCatching { mpvCore.setPropertyBoolean("pause", false) }
            _state.update { it.copy(firstFrameReady = true, paused = false, playing = true) }
        } else {
            // 门控期间用户明确暂停：撤除幕布但保持暂停，避免错误显示为播放中
            runCatching { mpvCore.setPropertyBoolean("pause", true) }
            _state.update { it.copy(firstFrameReady = true, paused = true) }
        }
        DiagLog.log(
            "first-frame-gate",
            "release gen=$loadGeneration reason=$reason fg=$fgEnabled lsfgActive=$lsfgActive " +
                "force=$force autoResume=$resume",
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
            mainHandler.removeCallbacks(videoParamsCommitRunnable)
            commitPendingVideoParams()
        } else {
            scheduleVideoParamsCommit()
        }
    }

    private fun propInt(name: String): Int? = runCatching { mpvCore.getPropertyInt(name) }.getOrNull()
    private fun propStr(name: String): String? =
        runCatching { mpvCore.getPropertyString(name) }.getOrNull()

    fun setFrameGenRuntime(config: FrameGenConfig) {
        val normalized = config.copy(multiplier = config.multiplier.coerceIn(2, 6))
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
