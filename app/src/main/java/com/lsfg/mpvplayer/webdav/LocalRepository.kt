package com.lsfg.mpvplayer.webdav

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.MediaStore
import com.lsfg.mpvplayer.data.MediaEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Lists local media through the Storage Access Framework (DocumentsProvider) or MediaStore. */
object LocalRepository {

    // [PATCH-05] 整机视频自动扫描虚拟源标识
    const val DEVICE_VIDEOS_ID = "device-videos"
    const val DEVICE_VIDEOS_URI = "mediastore://video"

    suspend fun scanDeviceVideos(context: Context): List<MediaEntry> =
        withContext(Dispatchers.IO) {
            val collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            val projection = arrayOf(
                MediaStore.Video.Media._ID,
                MediaStore.Video.Media.DISPLAY_NAME,
                MediaStore.Video.Media.SIZE,
                MediaStore.Video.Media.DATE_MODIFIED,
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
                while (c.moveToNext()) {
                    val id = c.getLong(idIdx)
                    val name = c.getString(nameIdx) ?: "video_$id"
                    val size = c.getLong(sizeIdx)
                    val modified = c.getLong(modIdx) * 1000L
                    val contentUri = ContentUris.withAppendedId(collection, id)
                    out.add(
                        MediaEntry(
                            name = name,
                            url = contentUri.toString(),
                            isDirectory = false,
                            size = size,
                            lastModified = modified.toString(),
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
