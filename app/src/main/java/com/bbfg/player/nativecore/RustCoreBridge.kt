package com.bbfg.player.nativecore

import com.bbfg.player.util.DiagLog
import org.json.JSONArray
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * [2027-01-01 路线 A 第 1 期] Rust 核心库 libbbfg_core.so 的安全桥接层。
 * - 懒加载 System.loadLibrary("bbfg_core") 并记录状态到 DiagLog；
 * - 所有 native 调用包在 runCatching 中，加载失败或返回异常时返回 null，
 *   由调用方无感回退到原有 Kotlin 实现。
 */
object RustCoreBridge {
    private val loaded: Boolean by lazy {
        runCatching {
            System.loadLibrary("bbfg_core")
        }.onSuccess {
            DiagLog.log("rust-core", "libbbfg_core.so loaded")
        }.onFailure { t ->
            DiagLog.log(
                "rust-core",
                "libbbfg_core.so unavailable, fallback to Kotlin: ${t.javaClass.simpleName}: ${t.message}",
            )
        }.isSuccess
    }

    val isAvailable: Boolean
        get() = loaded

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
    private external fun nativeParseWebDavXml(xml: String): String?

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
        if (!loaded) return null
        return try {
            nativeParseMpvCommand(line)?.toList()
        } catch (t: Throwable) {
            logNativeError("parseMpvCommand", t)
            null
        }
    }

    fun formatTime(seconds: Double): String? {
        if (!loaded) return null
        return try {
            nativeFormatTime(seconds)
        } catch (t: Throwable) {
            logNativeError("formatTime", t)
            null
        }
    }

    fun naturalCompare(a: String, b: String): Int? {
        if (!loaded) return null
        return try {
            val result = nativeNaturalCompare(a, b)
            if (result == Int.MIN_VALUE) null else result
        } catch (t: Throwable) {
            logNativeError("naturalCompare", t)
            null
        }
    }

    fun normalizePath(path: String): String? {
        if (!loaded) return null
        return try {
            nativeNormalizePath(path)
        } catch (t: Throwable) {
            logNativeError("normalizePath", t)
            null
        }
    }

    fun parentPath(path: String): String? {
        if (!loaded) return null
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
        if (!loaded) return null
        val json = try {
            nativeParseWebDavXml(xml) ?: return null
        } catch (t: Throwable) {
            logNativeError("parseWebDavXml", t)
            return null
        }
        return runCatching {
            val arr = JSONArray(json)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                WebDavRustEntry(
                    href = o.optString("href", ""),
                    displayName = if (o.has("displayName") && !o.isNull("displayName")) {
                        o.optString("displayName", "")
                    } else {
                        null
                    },
                    size = o.optLong("size", 0L),
                    isDirectory = o.optBoolean("isDirectory", false),
                    lastModified = o.optString("lastModified", ""),
                )
            }
        }.onFailure { logNativeError("parseWebDavXml.json", it) }.getOrNull()
    }
}
