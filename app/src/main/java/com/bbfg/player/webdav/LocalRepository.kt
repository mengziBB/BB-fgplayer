package com.bbfg.player.webdav

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import com.bbfg.player.data.MediaEntry
import kotlinx.coroutines.Dispatchers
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

    private val thumbCache = object : LruCache<String, Bitmap>(80) {}

    private data class BucketAgg(
        val id: String,
        val name: String,
        var count: Int,
        var totalSize: Long,
        var latestModified: Long,
    )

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
            val projection = arrayOf(
                MediaStore.Video.Media.BUCKET_ID,
                MediaStore.Video.Media.BUCKET_DISPLAY_NAME,
                MediaStore.Video.Media.SIZE,
                MediaStore.Video.Media.DATE_MODIFIED,
            )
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
                    val existing = buckets[bucketId]
                    if (existing == null) {
                        buckets[bucketId] = BucketAgg(bucketId, bucketName, 1, size, modified)
                    } else {
                        existing.count++
                        existing.totalSize += size
                        if (modified > existing.latestModified) {
                            existing.latestModified = modified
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
                )
            }
        }

    // [PATCH-07] 查询指定文件夹（bucketId）内的全部视频
    suspend fun listDeviceVideosInBucket(context: Context, bucketId: String): List<MediaEntry> =
        withContext(Dispatchers.IO) {
            val collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            val projection = arrayOf(
                MediaStore.Video.Media._ID,
                MediaStore.Video.Media.DISPLAY_NAME,
                MediaStore.Video.Media.SIZE,
                MediaStore.Video.Media.DATE_MODIFIED,
                MediaStore.Video.Media.DURATION,
            )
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
                while (c.moveToNext()) {
                    val id = c.getLong(idIdx)
                    val name = c.getString(nameIdx) ?: "video_$id"
                    val size = c.getLong(sizeIdx)
                    val modified = c.getLong(modIdx) * 1000L
                    val duration = if (durIdx >= 0 && !c.isNull(durIdx)) c.getLong(durIdx) else 0L
                    val contentUri = ContentUris.withAppendedId(collection, id)
                    out.add(
                        MediaEntry(
                            name = name,
                            url = contentUri.toString(),
                            isDirectory = false,
                            size = size,
                            lastModified = modified.toString(),
                            durationMs = duration,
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

    // [PATCH-07] 异步加载视频缩略图（带内存 LruCache）
    suspend fun loadVideoThumbnail(context: Context, videoUrl: String): Bitmap? =
        withContext(Dispatchers.IO) {
            if (!videoUrl.startsWith("content://")) return@withContext null
            thumbCache.get(videoUrl)?.let { return@withContext it }
            val uri = runCatching { Uri.parse(videoUrl) }.getOrNull() ?: return@withContext null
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

    suspend fun scanDeviceVideos(context: Context): List<MediaEntry> =
        withContext(Dispatchers.IO) {
            val collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            val projection = arrayOf(
                MediaStore.Video.Media._ID,
                MediaStore.Video.Media.DISPLAY_NAME,
                MediaStore.Video.Media.SIZE,
                MediaStore.Video.Media.DATE_MODIFIED,
                MediaStore.Video.Media.DURATION,
            )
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
                while (c.moveToNext()) {
                    val id = c.getLong(idIdx)
                    val name = c.getString(nameIdx) ?: "video_$id"
                    val size = c.getLong(sizeIdx)
                    val modified = c.getLong(modIdx) * 1000L
                    val duration = if (durIdx >= 0 && !c.isNull(durIdx)) c.getLong(durIdx) else 0L
                    val contentUri = ContentUris.withAppendedId(collection, id)
                    out.add(
                        MediaEntry(
                            name = name,
                            url = contentUri.toString(),
                            isDirectory = false,
                            size = size,
                            lastModified = modified.toString(),
                            durationMs = duration,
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
                    out.add(
                        MediaEntry(
                            name = name,
                            url = childUri.toString(),
                            isDirectory = mime == DocumentsContract.Document.MIME_TYPE_DIR,
                            size = size,
                        ),
                    )
                }
            }
            out
        }
}
