package com.bbfg.player.share

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File

/**
 * [2027-01-01 分享功能] 当前视频分享入口。
 *
 * 统一调用 Android 系统分享面板，不接入微信 SDK、不新增权限：
 * - 网络 / WebDAV 视频：分享标题 + 脱敏链接（剥离 URL userinfo，永不包含 headers/Authorization）；
 * - 本地 content:// / file:// 视频：通过 SharedVideoProvider 只读流式分享视频文件本身，不复制大文件。
 */
object VideoShare {
    enum class Outcome { STARTED, COPIED, FAILED }

    data class Result(val outcome: Outcome, val message: String? = null)

    fun share(
        context: Context,
        title: String,
        rawUrl: String,
        requiresAuth: Boolean = false,
    ): Result {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) {
            return Result(Outcome.FAILED, "当前视频没有可分享的地址")
        }
        val parsed = runCatching { Uri.parse(trimmed) }.getOrNull()
        val scheme = parsed?.scheme?.lowercase().orEmpty()
        val isRemote = scheme == "http" || scheme == "https" || scheme == "ftp" ||
            scheme == "rtsp" || scheme == "rtmp" || scheme == "mms"
        val isLocal = scheme == "content" || scheme == "file" ||
            (scheme.isEmpty() && trimmed.startsWith("/"))

        if (isLocal) {
            return shareLocalFile(context, title, rawUrl = trimmed, parsed = parsed)
        }
        if (isRemote || scheme.isNotEmpty()) {
            val cleanUrl = sanitizeShareUrl(trimmed)
            val text = buildString {
                if (title.isNotBlank()) append(title).append('\n')
                append(cleanUrl)
            }
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, title)
                putExtra(Intent.EXTRA_TITLE, title)
                putExtra(Intent.EXTRA_TEXT, text)
            }
            val chooser = Intent.createChooser(send, "分享当前视频")
            val started = startChooser(context, chooser)
            return if (started) {
                Result(
                    Outcome.STARTED,
                    if (requiresAuth) "该链接可能需要登录后访问，分享内容不含账号密码" else null,
                )
            } else {
                copyToClipboard(context, "视频链接", text)
                Result(Outcome.COPIED, "分享面板不可用，链接已复制")
            }
        }
        // 兜底按文本分享，不包含任何请求头/凭据
        val text = buildString {
            if (title.isNotBlank()) append(title).append('\n')
            append(trimmed)
        }.trim()
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        val chooser = Intent.createChooser(send, "分享当前视频")
        return if (startChooser(context, chooser)) {
            Result(Outcome.STARTED, if (requiresAuth) "该链接可能需要登录后访问，分享内容不含账号密码" else null)
        } else {
            copyToClipboard(context, "视频链接", text)
            Result(Outcome.COPIED, "分享面板不可用，链接已复制")
        }
    }

    private fun shareLocalFile(context: Context, title: String, rawUrl: String, parsed: Uri?): Result {
        val resolver = context.contentResolver
        val sourceUri: Uri?
        val filePath: String?
        when (parsed?.scheme?.lowercase()) {
            "content" -> {
                sourceUri = parsed
                filePath = null
            }
            "file" -> {
                sourceUri = null
                filePath = parsed.path
            }
            else -> {
                sourceUri = null
                filePath = rawUrl
            }
        }
        if (filePath != null) {
            val file = File(filePath)
            if (!file.exists() || !file.canRead()) {
                return Result(Outcome.FAILED, "无法读取该视频文件")
            }
        }
        val mime = when {
            sourceUri != null -> runCatching { resolver.getType(sourceUri) }.getOrNull()
            else -> null
        }?.takeIf { it.isNotBlank() } ?: guessVideoMime(title, rawUrl)
        val displayName = queryDisplayName(context, sourceUri, title, rawUrl)
        val size = querySize(context, sourceUri, filePath)
        val token = SharedVideoRegistry.register(
            sourceUri = sourceUri,
            filePath = filePath,
            mime = mime,
            displayName = displayName,
            size = size,
        )
        val shareUri = Uri.Builder()
            .scheme("content")
            .authority(sharedVideoAuthority(context))
            .appendPath(token)
            .appendPath(displayName.ifBlank { "video" })
            .build()
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, shareUri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TITLE, title)
            clipData = ClipData.newUri(resolver, title.ifBlank { displayName }, shareUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(send, "分享当前视频").apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        if (startChooser(context, chooser)) {
            return Result(Outcome.STARTED)
        }
        SharedVideoRegistry.revoke(token)
        return Result(Outcome.FAILED, "没有可用于分享视频的应用")
    }

    private fun startChooser(context: Context, chooser: Intent): Boolean = runCatching {
        if (context !is Activity) {
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }.isSuccess

    private fun copyToClipboard(context: Context, label: String, text: String) {
        runCatching {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText(label, text))
        }
    }

    private fun queryDisplayName(
        context: Context,
        sourceUri: Uri?,
        title: String,
        rawUrl: String,
    ): String {
        if (sourceUri != null) {
            runCatching {
                context.contentResolver.query(
                    sourceUri,
                    arrayOf(OpenableColumns.DISPLAY_NAME),
                    null,
                    null,
                    null,
                )?.use { c ->
                    if (c.moveToFirst()) {
                        val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0 && !c.isNull(idx)) {
                            val value = c.getString(idx)
                            if (!value.isNullOrBlank()) return value
                        }
                    }
                }
            }
        }
        val fromUrl = runCatching { Uri.parse(rawUrl).lastPathSegment }.getOrNull()
        return title.ifBlank { fromUrl.orEmpty() }.ifBlank { "video" }
    }

    private fun querySize(context: Context, sourceUri: Uri?, filePath: String?): Long? {
        if (sourceUri != null) {
            runCatching {
                context.contentResolver.query(
                    sourceUri,
                    arrayOf(OpenableColumns.SIZE),
                    null,
                    null,
                    null,
                )?.use { c ->
                    if (c.moveToFirst()) {
                        val idx = c.getColumnIndex(OpenableColumns.SIZE)
                        if (idx >= 0 && !c.isNull(idx)) {
                            val value = c.getLong(idx)
                            if (value >= 0L) return value
                        }
                    }
                }
            }
        }
        if (filePath != null) {
            runCatching { File(filePath).length().takeIf { it > 0L } }.getOrNull()?.let { return it }
        }
        return null
    }

    private fun guessVideoMime(title: String, rawUrl: String): String {
        val name = (title.ifBlank { rawUrl.substringBefore('?').substringAfterLast('/') }).lowercase()
        return when {
            name.endsWith(".mp4") || name.endsWith(".m4v") -> "video/mp4"
            name.endsWith(".mkv") -> "video/x-matroska"
            name.endsWith(".webm") -> "video/webm"
            name.endsWith(".mov") -> "video/quicktime"
            name.endsWith(".avi") -> "video/x-msvideo"
            name.endsWith(".ts") -> "video/mp2t"
            name.endsWith(".flv") -> "video/x-flv"
            name.endsWith(".3gp") -> "video/3gpp"
            else -> "video/*"
        }
    }

    /**
     * 脱敏分享链接：只剥离 URL authority 中的 user:pass@ 凭据信息，
     * 保留 scheme/host/port/path/query/fragment 以确保链接仍可使用；
     * 不触碰也不携带任何 HTTP headers / Authorization。
     */
    fun sanitizeShareUrl(raw: String): String {
        val trimmed = raw.trim()
        val schemeIdx = trimmed.indexOf("://")
        if (schemeIdx <= 0) return trimmed
        val scheme = trimmed.substring(0, schemeIdx)
        val rest = trimmed.substring(schemeIdx + 3)
        val authEnd = rest.indexOfAny(charArrayOf('/', '?', '#')).let { if (it < 0) rest.length else it }
        val authority = rest.substring(0, authEnd)
        val tail = rest.substring(authEnd)
        val cleanAuthority = if (authority.contains('@')) authority.substringAfterLast('@') else authority
        return "$scheme://$cleanAuthority$tail"
    }
}
