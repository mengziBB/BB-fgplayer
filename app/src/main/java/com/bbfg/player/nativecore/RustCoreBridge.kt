package com.bbfg.player.nativecore

import com.bbfg.player.util.DiagLog
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * [2027-01-01 路线 A 第 1 期] Rust 核心库 libbbfg_core.so 的安全桥接层。
 * - 懒加载 System.loadLibrary("bbfg_core") 并记录状态到 DiagLog；
 * - 所有 native 调用包在 runCatching 中，加载失败或返回异常时返回 null，
 *   由调用方无感回退到原有 Kotlin 实现。
 */
object RustCoreBridge {
    // [2027-01-01 优化 06] 显式 volatile 可用性缓存：热路径只需一次 volatile 读取，避免 lazy 每次同步检查
    @Volatile
    private var loadState: Boolean? = null

    private fun ensureLoaded(): Boolean {
        loadState?.let { return it }
        synchronized(this) {
            loadState?.let { return it }
            val ok = runCatching {
                System.loadLibrary("bbfg_core")
            }.onSuccess {
                DiagLog.log("rust-core", "libbbfg_core.so loaded")
            }.onFailure { t ->
                DiagLog.log(
                    "rust-core",
                    "libbbfg_core.so unavailable, fallback to Kotlin: ${t.javaClass.simpleName}: ${t.message}",
                )
            }.isSuccess
            loadState = ok
            return ok
        }
    }

    val isAvailable: Boolean
        get() = ensureLoaded()

    @JvmStatic
    private external fun nativeParseMpvCommand(line: String): Array<String>?

    @JvmStatic
    private external fun nativeFormatTime(seconds: Double): String?

    @JvmStatic
    private external fun nativeNaturalCompare(a: String, b: String): Int

    @JvmStatic
    private external fun nativeNormalizePath(path: String): String?

    @JvmStatic
    private external fun nativeParentPath(path: String): String?

    @JvmStatic
    private external fun nativeParseWebDavXml(xml: String): Array<String>?

    // [2027-01-01 优化 13] 每种操作各自限次记录（最多 3 次），避免一次失败后其他操作无声失败
    private val opErrorCounts = ConcurrentHashMap<String, AtomicInteger>()

    private fun logNativeError(op: String, t: Throwable) {
        val count = opErrorCounts.computeIfAbsent(op) { AtomicInteger() }.incrementAndGet()
        if (count <= 3) {
            DiagLog.log(
                "rust-core",
                "$op failed (#$count), fallback to Kotlin: ${t.javaClass.simpleName}: ${t.message}",
            )
        }
    }

    fun parseMpvCommand(line: String): List<String>? {
        if (!isAvailable) return null
        return try {
            nativeParseMpvCommand(line)?.toList()
        } catch (t: Throwable) {
            logNativeError("parseMpvCommand", t)
            null
        }
    }

    fun formatTime(seconds: Double): String? {
        if (!isAvailable) return null
        return try {
            nativeFormatTime(seconds)
        } catch (t: Throwable) {
            logNativeError("formatTime", t)
            null
        }
    }

    fun naturalCompare(a: String, b: String): Int? {
        if (!isAvailable) return null
        return try {
            val result = nativeNaturalCompare(a, b)
            if (result == Int.MIN_VALUE) null else result
        } catch (t: Throwable) {
            logNativeError("naturalCompare", t)
            null
        }
    }

    fun normalizePath(path: String): String? {
        if (!isAvailable) return null
        return try {
            nativeNormalizePath(path)
        } catch (t: Throwable) {
            logNativeError("normalizePath", t)
            null
        }
    }

    fun parentPath(path: String): String? {
        if (!isAvailable) return null
        return try {
            nativeParentPath(path)
        } catch (t: Throwable) {
            logNativeError("parentPath", t)
            null
        }
    }

    data class WebDavRustEntry(
        val href: String,
        val displayName: String?,
        val size: Long,
        val isDirectory: Boolean,
        val lastModified: String,
    )

    fun parseWebDavXml(xml: String): List<WebDavRustEntry>? {
        if (!isAvailable) return null
        val rows = try {
            nativeParseWebDavXml(xml) ?: return null
        } catch (t: Throwable) {
            logNativeError("parseWebDavXml", t)
            return null
        }
        // [2027-01-01 优化 07] Rust 直接返回 NUL 分隔字段数组，避免 JSON 二次解析
        return runCatching {
            rows.map { row ->
                val parts = row.split('\u0000', limit = 5)
                WebDavRustEntry(
                    href = parts.getOrElse(0) { "" },
                    displayName = parts.getOrNull(1)?.takeIf { it.isNotEmpty() },
                    size = parts.getOrNull(2)?.toLongOrNull() ?: 0L,
                    isDirectory = parts.getOrNull(3) == "1",
                    lastModified = parts.getOrElse(4) { "" },
                )
            }
        }.onFailure { logNativeError("parseWebDavXml.decode", it) }.getOrNull()
    }
}
