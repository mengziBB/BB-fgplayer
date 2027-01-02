package com.bbfg.player.webdav

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import com.bbfg.player.data.MediaEntry
import com.bbfg.player.util.parentPath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/** Lists local media through the Storage Access Framework (DocumentsProvider) or MediaStore. */
object LocalRepository {

    // [PATCH-05] 整机视频自动扫描虚拟源标识
    const val DEVICE_VIDEOS_ID = "device-videos"
    const val DEVICE_VIDEOS_URI = "mediastore://video"
    // [PATCH-07] 整机视频按文件夹分类的虚拟目录前缀
    const val DEVICE_VIDEOS_BUCKET_PREFIX = "mediastore://video/bucket/"
    // [T03] 整机视频「所有视频」扁平视图虚拟地址
    const val DEVICE_VIDEOS_ALL_URI = "mediastore://video/all"

    // [2027-01-01 优化 10] 缩略图缓存按字节计量（24MB），并限制并发解码数量避免快速滚动 OOM/卡顿
    private val thumbCache = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = maxOf(1, value.byteCount / 1024)
    }
    private val thumbLoadSemaphore = Semaphore(permits = 4)
    // [2027-01-01 优化 05] 视频目录名 LRU 缓存：历史/媒体库列表避免每行重复查询 MediaStore/SAF
    private val folderNameCache = LruCache<String, String>(256)

    private data class BucketAgg(
        val id: String,
        val name: String,
        var count: Int,
        var totalSize: Long,
        var latestModified: Long,
        var path: String = "",
    )

    private fun resolveFullDirectoryPath(
        data: String?,
        relativePath: String?,
        fallbackName: String? = null,
    ): String {
        val fromData = data
            ?.trim()
            ?.trimEnd('/')
            ?.substringBeforeLast('/', "")
            ?.takeIf { it.isNotBlank() }
        if (fromData != null) return fromData

        val rel = relativePath?.trim()?.trim('/')?.takeIf { it.isNotBlank() }
        if (rel != null) {
            val base = runCatching { Environment.getExternalStorageDirectory().absolutePath }
                .getOrNull()
                ?.trimEnd('/')
                .orEmpty()
            return if (base.isNotBlank()) "$base/$rel" else rel
        }

        return fallbackName?.trim().orEmpty()
    }

    private fun resolveSafDirectoryPath(docId: String, isDirectory: Boolean): String {
        if (docId.isBlank()) return ""
        val volume = docId.substringBefore(':', "")
        val relRaw = docId.substringAfter(':', docId).trim('/')
        val relDir = if (isDirectory) {
            relRaw
        } else {
            relRaw.substringBeforeLast('/', "")
        }
        val base = when {
            volume.equals("primary", ignoreCase = true) ->
                runCatching { Environment.getExternalStorageDirectory().absolutePath }
                    .getOrDefault("/storage/emulated/0")
                    .trimEnd('/')
            volume.isNotBlank() -> "/storage/$volume"
            else -> ""
        }
        return when {
            base.isNotBlank() && relDir.isNotBlank() -> "$base/$relDir"
            base.isNotBlank() -> base
            else -> relDir
        }
    }

    private fun videoProjectionWithPath(includeDuration: Boolean): Array<String> = buildList {
        add(MediaStore.Video.Media._ID)
        add(MediaStore.Video.Media.DISPLAY_NAME)
        add(MediaStore.Video.Media.SIZE)
        add(MediaStore.Video.Media.DATE_MODIFIED)
        if (includeDuration) add(MediaStore.Video.Media.DURATION)
        // [2027-01-02] 预读编码宽高/旋转，供切集诊断与后续提速使用
        add(MediaStore.Video.Media.WIDTH)
        add(MediaStore.Video.Media.HEIGHT)
        add(MediaStore.Video.Media.ORIENTATION)
        add(MediaStore.Video.Media.DATA)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            add(MediaStore.Video.Media.RELATIVE_PATH)
        }
    }.toTypedArray()

    suspend fun scanDeviceVideosByUrl(context: Context, url: String): List<MediaEntry> =
        when {
            url == DEVICE_VIDEOS_ALL_URI -> scanDeviceVideos(context)
            url.startsWith(DEVICE_VIDEOS_BUCKET_PREFIX) ->
                listDeviceVideosInBucket(context, url.removePrefix(DEVICE_VIDEOS_BUCKET_PREFIX))
            else -> listDeviceVideoFolders(context)
        }

    // [PATCH-07] 按 MediaStore 所在文件夹分组显示整机视频
    suspend fun listDeviceVideoFolders(context: Context): List<MediaEntry> =
        withContext(Dispatchers.IO) {
            val collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            val projection = buildList {
                add(MediaStore.Video.Media.BUCKET_ID)
                add(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
                add(MediaStore.Video.Media.SIZE)
                add(MediaStore.Video.Media.DATE_MODIFIED)
                add(MediaStore.Video.Media.DATA)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    add(MediaStore.Video.Media.RELATIVE_PATH)
                }
            }.toTypedArray()
            val buckets = LinkedHashMap<String, BucketAgg>()
            context.contentResolver.query(
                collection,
                projection,
                null,
                null,
                "${MediaStore.Video.Media.DATE_MODIFIED} DESC",
            )?.use { c ->
                val bucketIdIdx = c.getColumnIndex(MediaStore.Video.Media.BUCKET_ID)
                val bucketNameIdx = c.getColumnIndex(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
                val sizeIdx = c.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                val modIdx = c.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_MODIFIED)
                val dataIdx = c.getColumnIndex(MediaStore.Video.Media.DATA)
                val relIdx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    c.getColumnIndex(MediaStore.Video.Media.RELATIVE_PATH)
                } else {
                    -1
                }
                while (c.moveToNext()) {
                    val bucketId = if (bucketIdIdx >= 0) {
                        c.getString(bucketIdIdx).orEmpty().ifBlank { "unknown" }
                    } else {
                        "unknown"
                    }
                    val bucketName = if (bucketNameIdx >= 0) {
                        c.getString(bucketNameIdx).orEmpty().ifBlank { "其他视频" }
                    } else {
                        "其他视频"
                    }
                    val size = c.getLong(sizeIdx)
                    val modified = c.getLong(modIdx) * 1000L
                    val data = if (dataIdx >= 0 && !c.isNull(dataIdx)) c.getString(dataIdx) else null
                    val rel = if (relIdx >= 0 && !c.isNull(relIdx)) c.getString(relIdx) else null
                    val dirPath = resolveFullDirectoryPath(data, rel, bucketName)
                    val existing = buckets[bucketId]
                    if (existing == null) {
                        buckets[bucketId] = BucketAgg(bucketId, bucketName, 1, size, modified, dirPath)
                    } else {
                        existing.count++
                        existing.totalSize += size
                        if (modified > existing.latestModified) {
                            existing.latestModified = modified
                        }
                        if (existing.path.isBlank() && dirPath.isNotBlank()) {
                            existing.path = dirPath
                        }
                    }
                }
            }
            buckets.values.map { b ->
                MediaEntry(
                    name = "${b.name} (${b.count})",
                    url = "$DEVICE_VIDEOS_BUCKET_PREFIX${b.id}",
                    isDirectory = true,
                    size = b.totalSize,
                    lastModified = b.latestModified.toString(),
                    localPath = b.path,
                )
            }
        }

    // [PATCH-07] 查询指定文件夹（bucketId）内的全部视频
    suspend fun listDeviceVideosInBucket(context: Context, bucketId: String): List<MediaEntry> =
        withContext(Dispatchers.IO) {
            val collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            val projection = videoProjectionWithPath(includeDuration = true)
            val selection = "${MediaStore.Video.Media.BUCKET_ID} = ?"
            val selectionArgs = arrayOf(bucketId)
            val out = ArrayList<MediaEntry>()
            context.contentResolver.query(
                collection,
                projection,
                selection,
                selectionArgs,
                "${MediaStore.Video.Media.DATE_MODIFIED} DESC",
            )?.use { c ->
                val idIdx = c.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameIdx = c.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val sizeIdx = c.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                val modIdx = c.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_MODIFIED)
                val durIdx = c.getColumnIndex(MediaStore.Video.Media.DURATION)
                val widthIdx = c.getColumnIndex(MediaStore.Video.Media.WIDTH)
                val heightIdx = c.getColumnIndex(MediaStore.Video.Media.HEIGHT)
                val rotationIdx = c.getColumnIndex(MediaStore.Video.Media.ORIENTATION)
                val dataIdx = c.getColumnIndex(MediaStore.Video.Media.DATA)
                val relIdx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    c.getColumnIndex(MediaStore.Video.Media.RELATIVE_PATH)
                } else {
                    -1
                }
                while (c.moveToNext()) {
                    val id = c.getLong(idIdx)
                    val name = c.getString(nameIdx) ?: "video_$id"
                    val size = c.getLong(sizeIdx)
                    val modified = c.getLong(modIdx) * 1000L
                    val duration = if (durIdx >= 0 && !c.isNull(durIdx)) c.getLong(durIdx) else 0L
                    val width = if (widthIdx >= 0 && !c.isNull(widthIdx)) c.getInt(widthIdx) else 0
                    val height = if (heightIdx >= 0 && !c.isNull(heightIdx)) c.getInt(heightIdx) else 0
                    val rotation = if (rotationIdx >= 0 && !c.isNull(rotationIdx)) c.getInt(rotationIdx) else 0
                    val data = if (dataIdx >= 0 && !c.isNull(dataIdx)) c.getString(dataIdx) else null
                    val rel = if (relIdx >= 0 && !c.isNull(relIdx)) c.getString(relIdx) else null
                    val dirPath = resolveFullDirectoryPath(data, rel)
                    val contentUri = ContentUris.withAppendedId(collection, id)
                    out.add(
                        MediaEntry(
                            name = name,
                            url = contentUri.toString(),
                            isDirectory = false,
                            size = size,
                            lastModified = modified.toString(),
                            durationMs = duration,
                            localPath = dirPath,
                            width = width,
                            height = height,
                            rotation = rotation,
                        ),
                    )
                }
            }
            out
        }

    // [PATCH-07] 根据视频 content URI 反查所属 bucketId，用于同文件夹上下集切换
    suspend fun findBucketIdForVideo(context: Context, videoUrl: String): String? =
        withContext(Dispatchers.IO) {
            if (!videoUrl.startsWith("content://")) return@withContext null
            runCatching {
                val uri = Uri.parse(videoUrl)
                context.contentResolver.query(
                    uri,
                    arrayOf(MediaStore.Video.Media.BUCKET_ID),
                    null,
                    null,
                    null,
                )?.use { c ->
                    if (c.moveToFirst()) c.getString(0)?.takeIf { it.isNotBlank() } else null
                }
            }.getOrNull()
        }

    // [2026-12-28] 解析视频所在完整设备目录地址，用于媒体库列表模式与播放历史页显示
    suspend fun findFolderNameForVideo(context: Context, videoUrl: String): String? {
        if (videoUrl.isBlank()) return null
        folderNameCache.get(videoUrl)?.let { return it }
        val resolved = withContext(Dispatchers.IO) {
            when {
                videoUrl.startsWith("content://") -> {
                    val uri = runCatching { Uri.parse(videoUrl) }.getOrNull()
                        ?: return@withContext null
                    // 优先查 MediaStore 的 DATA / RELATIVE_PATH / BUCKET_DISPLAY_NAME
                    val proj = buildList {
                        add(MediaStore.Video.Media.DATA)
                        add(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            add(MediaStore.Video.Media.RELATIVE_PATH)
                        }
                    }.toTypedArray()
                    val mediaStorePath = runCatching {
                        context.contentResolver.query(uri, proj, null, null, null)?.use { c ->
                            if (!c.moveToFirst()) return@use null
                            val dataIdx = c.getColumnIndex(MediaStore.Video.Media.DATA)
                            val bucketIdx = c.getColumnIndex(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
                            val relIdx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                c.getColumnIndex(MediaStore.Video.Media.RELATIVE_PATH)
                            } else {
                                -1
                            }
                            val data = if (dataIdx >= 0 && !c.isNull(dataIdx)) c.getString(dataIdx) else null
                            val rel = if (relIdx >= 0 && !c.isNull(relIdx)) c.getString(relIdx) else null
                            val bucket = if (bucketIdx >= 0 && !c.isNull(bucketIdx)) c.getString(bucketIdx) else null
                            resolveFullDirectoryPath(data, rel, bucket).takeIf { it.isNotBlank() }
                        }
                    }.getOrNull()
                    if (!mediaStorePath.isNullOrBlank()) return@withContext mediaStorePath
                    // 回退到 SAF documentId 解析完整设备目录地址
                    runCatching {
                        val docId = DocumentsContract.getDocumentId(uri)
                        resolveSafDirectoryPath(docId, isDirectory = false).takeIf { it.isNotBlank() }
                    }.getOrNull()
                }
                videoUrl.startsWith("file://") -> {
                    runCatching {
                        val path = Uri.parse(videoUrl).path ?: return@runCatching null
                        parentPath(path).takeIf { it.isNotBlank() }
                    }.getOrNull()
                }
                videoUrl.startsWith("http://") || videoUrl.startsWith("https://") -> {
                    runCatching {
                        val parsed = Uri.parse(videoUrl)
                        val path = parsed.path ?: return@runCatching null
                        val parent = parentPath(path)
                        val decoded = Uri.decode(parent)
                        val scheme = parsed.scheme.orEmpty()
                        val authority = parsed.authority.orEmpty()
                        if (scheme.isNotBlank() && authority.isNotBlank()) {
                            "$scheme://$authority$decoded"
                        } else {
                            decoded.takeIf { it.isNotBlank() }
                        }
                    }.getOrNull()
                }
                else -> null
            }
        }
        if (!resolved.isNullOrBlank()) folderNameCache.put(videoUrl, resolved)
        return resolved
    }

    // [PATCH-07] 异步加载视频缩略图（带内存 LruCache）
    suspend fun loadVideoThumbnail(context: Context, videoUrl: String): Bitmap? =
        withContext(Dispatchers.IO) {
            if (!videoUrl.startsWith("content://")) return@withContext null
            thumbCache.get(videoUrl)?.let { return@withContext it }
            thumbLoadSemaphore.withPermit {
                thumbCache.get(videoUrl)?.let { return@withPermit it }
                val uri = runCatching { Uri.parse(videoUrl) }.getOrNull() ?: return@withPermit null
                val bmp = runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        context.contentResolver.loadThumbnail(uri, Size(480, 270), null)
                    } else {
                        val id = ContentUris.parseId(uri)
                        @Suppress("DEPRECATION")
                        MediaStore.Video.Thumbnails.getThumbnail(
                            context.contentResolver,
                            id,
                            MediaStore.Video.Thumbnails.MINI_KIND,
                            null,
                        )
                    }
                }.getOrNull()
                if (bmp != null) {
                    thumbCache.put(videoUrl, bmp)
                }
                bmp
            }
        }

    suspend fun scanDeviceVideos(context: Context): List<MediaEntry> =
        withContext(Dispatchers.IO) {
            val collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            val projection = videoProjectionWithPath(includeDuration = true)
            val out = ArrayList<MediaEntry>()
            context.contentResolver.query(
                collection,
                projection,
                null,
                null,
                "${MediaStore.Video.Media.DATE_MODIFIED} DESC",
            )?.use { c ->
                val idIdx = c.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameIdx = c.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val sizeIdx = c.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                val modIdx = c.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_MODIFIED)
                val durIdx = c.getColumnIndex(MediaStore.Video.Media.DURATION)
                val widthIdx = c.getColumnIndex(MediaStore.Video.Media.WIDTH)
                val heightIdx = c.getColumnIndex(MediaStore.Video.Media.HEIGHT)
                val rotationIdx = c.getColumnIndex(MediaStore.Video.Media.ORIENTATION)
                val dataIdx = c.getColumnIndex(MediaStore.Video.Media.DATA)
                val relIdx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    c.getColumnIndex(MediaStore.Video.Media.RELATIVE_PATH)
                } else {
                    -1
                }
                while (c.moveToNext()) {
                    val id = c.getLong(idIdx)
                    val name = c.getString(nameIdx) ?: "video_$id"
                    val size = c.getLong(sizeIdx)
                    val modified = c.getLong(modIdx) * 1000L
                    val duration = if (durIdx >= 0 && !c.isNull(durIdx)) c.getLong(durIdx) else 0L
                    val width = if (widthIdx >= 0 && !c.isNull(widthIdx)) c.getInt(widthIdx) else 0
                    val height = if (heightIdx >= 0 && !c.isNull(heightIdx)) c.getInt(heightIdx) else 0
                    val rotation = if (rotationIdx >= 0 && !c.isNull(rotationIdx)) c.getInt(rotationIdx) else 0
                    val data = if (dataIdx >= 0 && !c.isNull(dataIdx)) c.getString(dataIdx) else null
                    val rel = if (relIdx >= 0 && !c.isNull(relIdx)) c.getString(relIdx) else null
                    val dirPath = resolveFullDirectoryPath(data, rel)
                    val contentUri = ContentUris.withAppendedId(collection, id)
                    out.add(
                        MediaEntry(
                            name = name,
                            url = contentUri.toString(),
                            isDirectory = false,
                            size = size,
                            lastModified = modified.toString(),
                            durationMs = duration,
                            localPath = dirPath,
                            width = width,
                            height = height,
                            rotation = rotation,
                        ),
                    )
                }
            }
            out
        }

    suspend fun list(context: Context, treeUriStr: String, documentUriStr: String): List<MediaEntry> =
        withContext(Dispatchers.IO) {
            val treeUri = Uri.parse(treeUriStr)
            val documentUri = Uri.parse(documentUriStr)
            val docId = if (documentUriStr == treeUriStr) {
                DocumentsContract.getTreeDocumentId(treeUri)
            } else {
                DocumentsContract.getDocumentId(documentUri)
            }
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_SIZE,
            )
            val out = ArrayList<MediaEntry>()
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { c ->
                val idIdx = c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val sizeIdx = c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_SIZE)
                while (c.moveToNext()) {
                    val id = c.getString(idIdx) ?: continue
                    val name = c.getString(nameIdx) ?: id.substringAfterLast('/')
                    val mime = c.getString(mimeIdx) ?: ""
                    val size = c.getLong(sizeIdx)
                    val childUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, id)
                    val isDir = mime == DocumentsContract.Document.MIME_TYPE_DIR
                    out.add(
                        MediaEntry(
                            name = name,
                            url = childUri.toString(),
                            isDirectory = isDir,
                            size = size,
                            localPath = resolveSafDirectoryPath(id, isDirectory = isDir),
                        ),
                    )
                }
            }
            out
        }
}
