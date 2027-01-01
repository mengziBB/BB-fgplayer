package com.bbfg.player.webdav

import android.util.Xml
import com.bbfg.player.data.MediaEntry
import com.bbfg.player.data.WebDavConnection
import com.bbfg.player.nativecore.RustCoreBridge
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Credentials
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.xmlpull.v1.XmlPullParser
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class WebDavException(val code: Int, message: String) : IOException(message)

/** Minimal, UTF-8-safe WebDAV PROPFIND client built on OkHttp. */
class WebDavClient(
    private val conn: WebDavConnection,
    password: String,
    private val http: OkHttpClient,
) {
    private val authHeader: String? =
        if (!conn.anonymous && conn.username.isNotBlank()) {
            Credentials.basic(conn.username, password, Charsets.UTF_8)
        } else null

    fun list(url: String): List<MediaEntry> {
        val reqUrl = normalize(url)
        http.newCall(buildListRequest(reqUrl)).execute().use { resp ->
            return parseAndFilter(resp, reqUrl)
        }
    }

    /** [2027-01-01 优化 13] 协程可取消版本：离开页面/切换目录时真正 cancel OkHttp 请求。 */
    suspend fun listCancellable(url: String): List<MediaEntry> = suspendCancellableCoroutine { cont ->
        val reqUrl = normalize(url)
        val call = http.newCall(buildListRequest(reqUrl))
        cont.invokeOnCancellation { runCatching { call.cancel() } }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (cont.isActive) cont.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                try {
                    response.use { resp ->
                        val result = parseAndFilter(resp, reqUrl)
                        if (cont.isActive) cont.resume(result)
                    }
                } catch (t: Throwable) {
                    if (cont.isActive) cont.resumeWithException(t)
                }
            }
        })
    }

    private fun buildListRequest(reqUrl: String): Request {
        val body = """
            <?xml version="1.0" encoding="utf-8"?>
            <d:propfind xmlns:d="DAV:">
              <d:prop>
                <d:displayname/>
                <d:resourcetype/>
                <d:getcontentlength/>
                <d:getlastmodified/>
                <d:getcontenttype/>
              </d:prop>
            </d:propfind>
        """.trimIndent()
        return Request.Builder()
            .url(reqUrl)
            .method("PROPFIND", body.toRequestBody("application/xml; charset=utf-8".toMediaType()))
            .header("Depth", "1")
            .header("Accept", "application/xml, text/xml, */*")
            .apply { authHeader?.let { header("Authorization", it) } }
            .build()
    }

    private fun parseAndFilter(resp: Response, reqUrl: String): List<MediaEntry> {
        if (!resp.isSuccessful) {
            throw WebDavException(resp.code, "WebDAV ${resp.code} ${resp.message}")
        }
        val stream = resp.body?.byteStream() ?: throw IOException("empty response")
        val entries = parse(stream, reqUrl)
        val reqPath = reqUrl.toHttpUrlOrNull()?.encodedPath?.trimEnd('/')
        return entries.filter { e ->
            val p = e.url.toHttpUrlOrNull()?.encodedPath?.trimEnd('/')
            !(e.isDirectory && p == reqPath)
        }
    }

    private fun normalize(url: String): String {
        val raw = url.trim()
        if (raw.isEmpty()) return conn.baseUrl
        conn.baseUrl.toHttpUrlOrNull()?.let { base ->
            val resolved = base.resolve(raw) ?: return@let
            var s = resolved.toString()
            if (!s.endsWith("/")) {
                val last = s.substringAfterLast('/')
                if (!last.contains('.')) s = "$s/"
            }
            return s
        }
        var u = raw
        if (!u.contains("://")) {
            u = (if (conn.baseUrl.startsWith("https://")) "https://" else "http://") + u
        }
        if (!u.endsWith("/")) {
            val last = u.substringAfterLast('/')
            if (!last.contains('.')) u = "$u/"
        }
        return u
    }

    private fun parse(stream: java.io.InputStream, reqUrl: String): List<MediaEntry> {
        // [2027-01-01 优化 13] 限制 PROPFIND 响应体积，避免异常超大 XML 导致内存峰值
        val bytes = readLimited(stream, MAX_XML_BYTES)
        // [2027-01-01 路线 A] 纯 XML 解析优先走 Rust 核心库；失败/未加载时回退原 Kotlin PullParser
        val rustEntries = RustCoreBridge.parseWebDavXml(bytes.toString(Charsets.UTF_8))
        if (rustEntries != null) {
            val out = ArrayList<MediaEntry>(rustEntries.size)
            for (entry in rustEntries) {
                val h = entry.href.trim()
                if (h.isEmpty()) continue
                val base = reqUrl.toHttpUrlOrNull()
                val resolved = base?.resolve(h)?.toString() ?: h
                val segmentName = resolved.toHttpUrlOrNull()?.pathSegments?.lastOrNull()
                val title = entry.displayName?.takeIf { it.isNotBlank() } ?: segmentName ?: h
                out.add(
                    MediaEntry(
                        name = title,
                        url = resolved,
                        isDirectory = entry.isDirectory,
                        size = entry.size,
                        lastModified = entry.lastModified,
                    ),
                )
            }
            return out
        }
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(java.io.ByteArrayInputStream(bytes), null)

        val out = ArrayList<MediaEntry>()
        var href: String? = null
        var displayName: String? = null
        var size = 0L
        var isDir = false
        var lastModified = ""
        var inResponse = false

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            val name = parser.name ?: ""
            val local = name.substringAfter(':')
            when (event) {
                XmlPullParser.START_TAG -> when (local) {
                    "response" -> {
                        inResponse = true
                        href = null; displayName = null; size = 0L; isDir = false; lastModified = ""
                    }
                    "collection" -> isDir = true
                    "href" -> if (inResponse) href = parser.nextText()
                    "displayname" -> if (inResponse) displayName = parser.nextText()
                    "getcontentlength" -> if (inResponse) {
                        size = parser.nextText().trim().toLongOrNull() ?: 0L
                    }
                    "getlastmodified" -> if (inResponse) lastModified = parser.nextText()
                }
                XmlPullParser.END_TAG -> if (local == "response" && inResponse) {
                    inResponse = false
                    val h = href?.trim()
                    if (!h.isNullOrEmpty()) {
                        val base = reqUrl.toHttpUrlOrNull()
                        val resolved = base?.resolve(h)?.toString() ?: h
                        val segmentName = resolved.toHttpUrlOrNull()?.pathSegments?.lastOrNull()
                        val title = displayName?.takeIf { it.isNotBlank() } ?: segmentName ?: h
                        out.add(
                            MediaEntry(
                                name = title,
                                url = resolved,
                                isDirectory = isDir,
                                size = size,
                                lastModified = lastModified,
                            ),
                        )
                    }
                }
            }
            event = parser.next()
        }
        return out
    }

    private fun readLimited(stream: java.io.InputStream, maxBytes: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0
        while (true) {
            val n = stream.read(buf)
            if (n <= 0) break
            total += n
            if (total > maxBytes) throw IOException("WebDAV 响应超过上限（$maxBytes 字节）")
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    companion object {
        private const val MAX_XML_BYTES = 8 * 1024 * 1024
    }
}
