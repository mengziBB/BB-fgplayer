package com.bbfg.player.share

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.provider.OpenableColumns
import java.io.File
import java.io.FileNotFoundException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * [2027-01-01 分享功能] 只读流式临时视频分享注册表。
 *
 * 不复制大视频文件：分享时生成一次性随机 token，接收应用通过 grant 的
 * content:// URI 访问 SharedVideoProvider，provider 再以只读方式打开原始
 * content:// / file 源并直接返回 ParcelFileDescriptor。
 *
 * 安全约束：
 * - token 128bit 随机，仅一个当前有效 token；再次分享会使旧 token 失效；
 * - 默认 5 分钟过期，过期或主动撤销后立即失效；
 * - 只允许 read 模式，不能写入、插入、删除或遍历其他路径；
 * - provider exported=false，仅通过 Intent FLAG_GRANT_READ_URI_PERMISSION 临时授权。
 */
internal object SharedVideoRegistry {
    private const val TTL_MS = 5 * 60_000L
    private val entries = ConcurrentHashMap<String, Entry>()

    data class Entry(
        val sourceUri: Uri?,
        val filePath: String?,
        val mime: String,
        val displayName: String,
        val size: Long?,
        val expiresAtElapsedMs: Long,
    )

    fun register(
        sourceUri: Uri?,
        filePath: String?,
        mime: String,
        displayName: String,
        size: Long?,
    ): String {
        val token = UUID.randomUUID().toString().replace("-", "")
        val now = SystemClock.elapsedRealtime()
        // 一次性短时 token：新的分享撤销旧 token，避免长期暴露历史视频。
        entries.clear()
        entries[token] = Entry(
            sourceUri = sourceUri,
            filePath = filePath,
            mime = mime,
            displayName = displayName,
            size = size,
            expiresAtElapsedMs = now + TTL_MS,
        )
        val main = Handler(Looper.getMainLooper())
        main.postDelayed({
            val current = entries[token]
            if (current != null && current.expiresAtElapsedMs <= SystemClock.elapsedRealtime()) {
                entries.remove(token, current)
            }
        }, TTL_MS + 1000L)
        return token
    }

    fun find(token: String): Entry? {
        val entry = entries[token] ?: return null
        if (SystemClock.elapsedRealtime() >= entry.expiresAtElapsedMs) {
            entries.remove(token, entry)
            return null
        }
        return entry
    }

    fun revoke(token: String) {
        entries.remove(token)
    }
}

/**
 * [2027-01-01 分享功能] 只读流式代理 Provider：接收应用读取视频时直接从底层 URI/文件
 * 打开只读文件描述符，不落盘复制，适合大体积本地/SAF 视频。
 */
class SharedVideoProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    private fun entryFor(uri: Uri): SharedVideoRegistry.Entry? {
        val token = uri.pathSegments?.firstOrNull() ?: return null
        if (token.length != 32) return null
        return SharedVideoRegistry.find(token)
    }

    override fun getType(uri: Uri): String? = entryFor(uri)?.mime

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (mode != "r") {
            throw SecurityException("SharedVideoProvider is read-only")
        }
        val entry = entryFor(uri) ?: throw FileNotFoundException("分享链接已失效")
        val ctx = context ?: throw FileNotFoundException("provider context unavailable")
        entry.sourceUri?.let { source ->
            return ctx.contentResolver.openFileDescriptor(source, "r")
                ?: throw FileNotFoundException("无法打开视频源")
        }
        val path = entry.filePath ?: throw FileNotFoundException("视频源不存在")
        val file = File(path)
        if (!file.exists() || !file.canRead()) {
            throw FileNotFoundException("无法读取本地视频")
        }
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? {
        val entry = entryFor(uri) ?: return null
        val cols = projection?.takeIf { it.isNotEmpty() }
            ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        val cursor = MatrixCursor(cols)
        cursor.addRow(
            Array<Any?>(cols.size) { index ->
                when (cols[index]) {
                    OpenableColumns.DISPLAY_NAME -> entry.displayName
                    OpenableColumns.SIZE -> entry.size ?: -1L
                    else -> null
                }
            },
        )
        return cursor
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? =
        throw UnsupportedOperationException("read-only provider")

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException("read-only provider")

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = throw UnsupportedOperationException("read-only provider")
}

internal fun sharedVideoAuthority(context: Context): String = "${context.packageName}.sharevideo"
