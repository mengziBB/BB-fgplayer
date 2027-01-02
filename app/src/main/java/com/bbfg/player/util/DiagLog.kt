package com.bbfg.player.util

import android.app.ActivityManager
import android.app.Application
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.util.Log
import java.io.BufferedWriter
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * Persistent diagnostic log used to capture crashes (including native mpv
 * aborts that never reach the Java uncaught handler) so the user can export the
 * report and share it for analysis.
 */
object DiagLog {
    private const val MAX_FILE_BYTES = 1024L * 1024L
    private const val MAX_FILES = 12
    private const val CLEAN_MARKER = "=== CLEAN_EXIT ==="

    private val lock = Any()
    private var logDir: File? = null
    @Volatile private var currentFile: File? = null
    private var sessionMarker: File? = null
    private var previousRunCrashed = false
    private var installed = false
    private var cleanMarked = false
    private var truncated = false
    // [2027-01-02 优化] 常驻日志输出流：避免每条日志 stat + open + write + close；
    // 每条日志写入后立即 flush，保持崩溃/强杀场景下的落盘安全性。
    private var fileWriter: BufferedWriter? = null
    private var writerFile: File? = null
    private var currentBytes: Long = 0L

    // [2027-01-01 优化 05] 日志异步落盘：热路径只做入队，由单后台线程顺序写入，队列满时丢弃最旧任务避免内存膨胀
    private val writer: ThreadPoolExecutor = ThreadPoolExecutor(
        1,
        1,
        0L,
        TimeUnit.MILLISECONDS,
        ArrayBlockingQueue(4096),
        { r -> Thread(r, "diag-log-writer").apply { isDaemon = true } },
        ThreadPoolExecutor.DiscardOldestPolicy(),
    )

    private val timeFormat = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat =
            SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)
    }
    private val redactKeyValue =
        Regex("(?i)(authorization|cookie|token|password|passwd|secret|sign)\\s*[:=]\\s*\\S+")
    private val redactQuery = Regex("\\?[^\\s\"']+")

    fun init(context: Context) {
        if (logDir != null) return
        val base = File(context.filesDir, "logs").apply { mkdirs() }
        logDir = base

        val marker = File(base, "session.open")
        val hadMarker = marker.exists()
        // [2027-01-01 优化 08] API 30+ 使用系统进程退出原因区分真正崩溃与后台正常回收，避免误报/漏报
        previousRunCrashed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            detectPreviousCrash(context) ?: hadMarker
        } else {
            hadMarker
        }
        runCatching { marker.writeText(timestamp()) }
        sessionMarker = marker

        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val file = File(base, "log-$stamp.txt")
        synchronized(lock) {
            runCatching { fileWriter?.close() }
            fileWriter = null
            writerFile = null
            currentBytes = 0L
            truncated = false
        }
        runCatching { file.writeText(header(context)) }
        currentFile = file
        synchronized(lock) {
            ensureWriterLocked(file)
        }
        trimOld(base)
        installUncaughtHandler()
    }

    val isLoggingEnabled: Boolean
        get() = currentFile != null

    /**
     * [2027-01-01 P1-1] 惰性诊断日志：仅在日志系统已初始化（会真正写入）时才执行 msg() 拼接字符串，
     * 用于抓帧回调、属性回调、mpv 日志回调等高频热路径。
     */
    inline fun logLazy(tag: String, msg: () -> String) {
        if (!isLoggingEnabled) return
        log(tag, msg())
    }

    fun log(tag: String, message: String) {
        val file = currentFile ?: return
        // [2027-01-01 切集提速诊断] 仅低频率链路日志同步镜像到 logcat，便于 USB 抓取精确时序；
        // 仍按既有脱敏规则处理，不输出高频抓帧日志。
        // [2027-01-02 优化] 镜像日志只脱敏一次，并把结果直接交回异步落盘复用。
        var redactedForMirror: String? = null
        when (tag) {
            "switch-perf" -> {
                val redacted = redact(message)
                redactedForMirror = redacted
                runCatching { Log.i("bbfg-switch-perf", redacted) }
            }
            "first-frame-gate", "lsfg", "video-geom" -> {
                val redacted = redact(message)
                redactedForMirror = redacted
                runCatching { Log.i("bbfg-flow", "${tag}: $redacted") }
            }
        }
        val mirroredText = redactedForMirror
        runCatching {
            writer.execute {
                if (mirroredText != null) {
                    appendLine(file, tag, mirroredText, alreadyRedacted = true)
                } else {
                    appendLine(file, tag, message)
                }
            }
        }
    }

    /** 同步写入（仅用于崩溃处理器/启动阶段等必须落盘的场景）。 */
    private fun logSync(tag: String, message: String) {
        val file = currentFile ?: return
        appendLine(file, tag, message)
        flushWriterNow()
    }

    private fun appendLine(
        file: File,
        tag: String,
        message: String,
        alreadyRedacted: Boolean = false,
    ) {
        val text = if (alreadyRedacted) message else redact(message)
        val line = "${timestamp()} [$tag] $text\n"
        synchronized(lock) {
            if (truncated) return
            runCatching {
                val out = ensureWriterLocked(file) ?: return
                val lineBytes = line.toByteArray(Charsets.UTF_8).size
                if (currentBytes + lineBytes > MAX_FILE_BYTES) {
                    truncated = true
                    out.write("${timestamp()} [diag] 日志已达大小上限，停止写入本会话\n")
                    out.flush()
                    return
                }
                out.write(line)
                currentBytes += lineBytes
                // 每条立即 flush：保持崩溃/强杀后的日志尾部可见；仍省去逐条 stat + open + close
                out.flush()
            }
        }
    }

    private fun ensureWriterLocked(file: File): BufferedWriter? {
        val existing = fileWriter
        if (existing != null && writerFile == file) return existing
        runCatching { existing?.close() }
        fileWriter = null
        writerFile = null
        val opened = FileOutputStream(file, true).let { fos ->
            BufferedWriter(OutputStreamWriter(fos, Charsets.UTF_8), 8192)
        }
        fileWriter = opened
        writerFile = file
        currentBytes = file.length()
        return opened
    }

    private fun flushWriterNow() {
        synchronized(lock) {
            runCatching { fileWriter?.flush() }
        }
    }

    private fun flush() {
        runCatching {
            writer.submit { flushWriterNow() }.get(1500L, TimeUnit.MILLISECONDS)
        }
    }

    fun log(tag: String, error: Throwable) {
        log(tag, error.stackTraceToString())
    }

    /** API 30+ 查询最近一次进程退出原因；仅将 Java/native 崩溃、ANR、信号终止视为异常退出。 */
    private fun detectPreviousCrash(context: Context): Boolean? = runCatching {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return null
        val processName = context.applicationInfo.processName
        val info = am.getHistoricalProcessExitReasons(context.packageName, 0, 5)
            .firstOrNull { it.processName == processName }
            ?: return false
        info.reason == ApplicationExitInfo.REASON_CRASH ||
            info.reason == ApplicationExitInfo.REASON_CRASH_NATIVE ||
            info.reason == ApplicationExitInfo.REASON_ANR ||
            info.reason == ApplicationExitInfo.REASON_SIGNALED
    }.getOrNull()

    fun markClean() {
        if (cleanMarked) return
        cleanMarked = true
        flush()
        synchronized(lock) {
            runCatching { sessionMarker?.delete() }
            currentFile?.let { file ->
                runCatching {
                    val out = ensureWriterLocked(file)
                    out?.write("\n$CLEAN_MARKER\n")
                    out?.flush()
                }
            }
        }
    }

    fun onForeground() {
        cleanMarked = false
        synchronized(lock) {
            runCatching { sessionMarker?.writeText(timestamp()) }
        }
    }

    fun previousRunCrashed(): Boolean = previousRunCrashed

    fun currentPath(): String? = currentFile?.absolutePath

    fun files(): List<File> =
        logDir?.listFiles { f -> f.isFile && f.name.startsWith("log-") }
            ?.sortedByDescending { it.lastModified() }
            .orEmpty()

    fun latest(): File? = files().firstOrNull()

    fun read(file: File): String = runCatching { file.readText() }.getOrDefault("读取日志失败")

    fun exportReport(context: Context): String {
        flush()
        val sb = StringBuilder()
        sb.append(header(context))
        sb.append("previous_run_unclean=").append(previousRunCrashed).append('\n')
        sb.append("\n--- mpv.conf（已隐藏请求头值）---\n")
        sb.append(redactConf(readMpvConf(context)))
        sb.append("\n--- 日志文件 ---\n")
        val all = files()
        if (all.isEmpty()) {
            sb.append("（无日志）\n")
        } else {
            all.forEach { f ->
                sb.append("\n===== ${f.name} (${f.length()} bytes) =====\n")
                sb.append(read(f))
                if (!sb.endsWith("\n")) sb.append('\n')
            }
        }
        val nativeLog = logDir?.let { File(it, "native-lsfg.log") }
        if (nativeLog != null && nativeLog.isFile) {
            sb.append("\n--- 原生 FXFG 日志（末尾 256 KB）---\n")
            sb.append(readTail(nativeLog, 256 * 1024))
            if (!sb.endsWith("\n")) sb.append('\n')
        }
        val nativeCrash = logDir?.let { File(it, "native-lsfg-crash.txt") }
        if (nativeCrash != null && nativeCrash.isFile) {
            sb.append("\n--- 原生 FXFG 崩溃报告 ---\n")
            sb.append(read(nativeCrash))
            if (!sb.endsWith("\n")) sb.append('\n')
        }
        sb.append("\n--- 自动分析 ---\n")
        sb.append(analyze()).append('\n')
        return sb.toString()
    }

    private fun readTail(file: File, maxBytes: Int): String = runCatching {
        val length = file.length()
        val start = (length - maxBytes).coerceAtLeast(0L)
        java.io.RandomAccessFile(file, "r").use { raf ->
            raf.seek(start)
            val bytes = ByteArray((length - start).toInt())
            raf.readFully(bytes)
            String(bytes, Charsets.UTF_8)
        }
    }.getOrDefault("读取原生日志失败")

    /**
     * Smaller payload for ACTION_SEND. Binder transactions are limited to
     * ~1 MB, so the full report (several files) cannot be shared as text.
     */
    fun exportShareReport(context: Context): String {
        flush()
        val sb = StringBuilder()
        sb.append(header(context))
        sb.append("previous_run_unclean=").append(previousRunCrashed).append('\n')
        val latest = latest()
        if (latest != null) {
            sb.append("\n--- 最新 Kotlin 日志（末尾 120 KB）---\n")
            sb.append(readTail(latest, 120 * 1024))
            if (!sb.endsWith("\n")) sb.append('\n')
        }
        val nativeLog = logDir?.let { File(it, "native-lsfg.log") }
        if (nativeLog != null && nativeLog.isFile) {
            sb.append("\n--- 原生 FXFG 日志（末尾 80 KB）---\n")
            sb.append(readTail(nativeLog, 80 * 1024))
            if (!sb.endsWith("\n")) sb.append('\n')
        }
        sb.append("\n--- 自动分析 ---\n")
        sb.append(analyze()).append('\n')
        // Binder 事务安全上限：字符串按 UTF-16 打包，控制在 ~300k 字符以内（约 600KB）
        return if (sb.length > 300_000) sb.substring(sb.length - 300_000) else sb.toString()
    }

    fun analyze(): String {
        flush()
        val nativeLog = logDir?.let { File(it, "native-lsfg.log") }
        val nativeCrash = logDir?.let { File(it, "native-lsfg-crash.txt") }
        val text = buildString {
            files().take(3).forEach { append(read(it)).append('\n') }
            if (nativeCrash != null && nativeCrash.isFile) append(read(nativeCrash)).append('\n')
            if (nativeLog != null && nativeLog.isFile) append(readTail(nativeLog, 128 * 1024))
        }
        if (text.isBlank()) return "暂无日志可分析。"
        val lines = text.lineSequence().toList()
        val errorWord = Regex("(?i)(fail|error|unsupported|unable|abort|fatal|denied|refused)")
        fun hasErrorLine(vararg needles: String): Boolean = lines.any { line ->
            needles.any { line.contains(it, ignoreCase = true) } && errorWord.containsMatchIn(line)
        }
        val findings = ArrayList<String>()
        if (Regex("(?i)sigsegv|sigabrt|abort message|fatal signal|tombstone").containsMatchIn(text)) {
            findings.add("检测到原生崩溃信号（SIGSEGV/SIGABRT 等），通常发生在 libmpv/FFmpeg 渲染或解码阶段。")
        }
        if (text.contains("mpv is not initialized") || text.contains("mpv is not created")) {
            findings.add("libmpv 生命周期错误：内核在未初始化/已销毁时被调用。")
        }
        // 仅当同一行同时出现 EGL/gpu-context/opengl 与错误词时才判定失败，避免正常选项日志误报
        if (hasErrorLine("egl", "opengl", "gpu-context", "context init", "failed to acquire")) {
            findings.add("视频输出/EGL 上下文初始化失败，疑似 vo=gpu / gpu-context=android 不兼容。")
        }
        if (hasErrorLine("mediacodec", "hwdec")) {
            findings.add("硬件解码（mediacodec/hwdec）报错，可尝试在 mpv.conf 改为 hwdec=no。")
        }
        if (hasErrorLine("vo=", "gpu-next", "libplacebo")) {
            findings.add("渲染器选项报错，可在 mpv.conf 里尝试 vo=gpu 或 vo=gpu-next。")
        }
        if (Regex("(?i)createSwapchain|vkCreateAndroidSurfaceKHR|NATIVE_WINDOW_IN_USE").containsMatchIn(text)) {
            findings.add("FXFG 输出 Surface/交换链创建异常，常见于旋转或 Surface 重建时序竞争。")
        }
        if (Regex("(?i)lsfg resize|Output surface attached").containsMatchIn(text)) {
            findings.add("日志中包含旋转/尺寸重建记录，请结合前后帧率计数判断是否重新初始化成功。")
        }
        if (findings.isEmpty()) findings.add("未匹配到已知错误特征，请把完整报告发给开发者分析。")
        return findings.joinToString("\n")
    }

    fun clearHistory() {
        flush()
        val current = currentFile
        files().forEach { f -> if (f != current) runCatching { f.delete() } }
    }

    fun statusLine(): String = when {
        previousRunCrashed -> "上次运行可能异常退出"
        else -> "上次运行正常结束"
    }

    private fun installUncaughtHandler() {
        if (installed) return
        installed = true
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                // 崩溃路径同步落盘，确保日志不会因进程退出而丢失
                flush()
                logSync("crash", "未捕获异常，线程=${thread.name}")
                logSync("crash", throwable.stackTraceToString())
            }
            if (previous != null) {
                previous.uncaughtException(thread, throwable)
            } else {
                android.os.Process.killProcess(android.os.Process.myPid())
            }
        }
    }

    private fun header(context: Context): String {
        val pkg = runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            "${info.versionName} (${info.longVersionCode})"
        }.getOrDefault("unknown")
        return buildString {
            append("=== BB-fgplayer 诊断日志 ===\n")
            append("time=").append(timestamp()).append('\n')
            append("app=").append(pkg).append('\n')
            append("device=").append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append('\n')
            append("android=").append(Build.VERSION.RELEASE)
                .append(" (SDK ").append(Build.VERSION.SDK_INT).append(")\n")
            append("abi=").append(Build.SUPPORTED_ABIS.joinToString(",")).append('\n')
            append("====================\n\n")
        }
    }

    private fun readMpvConf(context: Context): String = runCatching {
        val app = context.applicationContext as Application
        File(app.filesDir, "mpv/mpv.conf").readText()
    }.getOrDefault("")

    private fun redactConf(text: String): String =
        text.lineSequence().joinToString("\n") { line ->
            val l = line.trimStart()
            if (l.startsWith("http-header-fields") || l.startsWith("--http-header-fields")) {
                "http-header-fields=<已隐藏>"
            } else {
                line
            }
        }

    private fun redact(text: String): String {
        val hasAssign = text.indexOf('=') >= 0 || text.indexOf(':') >= 0
        val hasQuery = text.indexOf('?') >= 0
        if (!hasAssign && !hasQuery) return text
        // [2027-01-01 优化 08] 按实际分隔符快速路径，只执行命中的正则
        var out = text
        if (hasAssign) out = redactKeyValue.replace(out, "\$1=***")
        if (out.indexOf('?') >= 0) out = redactQuery.replace(out, "?<redacted>")
        return out
    }

    private fun trimOld(base: File) {
        val all = base.listFiles { f -> f.isFile && f.name.startsWith("log-") }
            ?.sortedByDescending { it.lastModified() }
            .orEmpty()
        all.drop(MAX_FILES).forEach { runCatching { it.delete() } }
    }

    private fun timestamp(): String =
        (timeFormat.get() ?: SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)).format(Date())
}
