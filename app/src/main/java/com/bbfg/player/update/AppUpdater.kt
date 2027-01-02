package com.bbfg.player.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.text.Html
import androidx.core.content.FileProvider
import com.bbfg.player.BuildConfig
import com.bbfg.player.util.DiagLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.URLDecoder
import java.net.UnknownHostException
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit

/** GitHub Release 中解析出的可用更新信息。 */
data class UpdateInfo(
    val tagName: String,
    val versionName: String,
    val releaseName: String,
    val releaseNotes: String,
    val htmlUrl: String,
    val publishedAt: String,
    val apkName: String,
    val apkUrl: String,
    val apkSize: Long,
    val sha256: String?,
)

sealed interface UpdateUiState {
    data object Idle : UpdateUiState
    data object Checking : UpdateUiState
    data class Available(val info: UpdateInfo) : UpdateUiState
    data class Downloading(
        val info: UpdateInfo,
        val downloadedBytes: Long,
        val totalBytes: Long,
    ) : UpdateUiState
    data class ReadyToInstall(val info: UpdateInfo, val filePath: String) : UpdateUiState
    data class Error(
        val message: String,
        val manual: Boolean,
        val info: UpdateInfo? = null,
    ) : UpdateUiState
}

/**
 * [2026-12-28] 基于 GitHub Releases 公开 API 的应用内更新：
 * 检查最新 Release → 语义化版本比较 → OkHttp 流式下载 APK → SHA-256 校验 → FileProvider 调起系统安装器。
 * 不依赖自建服务器；自动检查带 24 小时冷却；「跳过此版本」持久化在独立 SharedPreferences。
 */
object AppUpdater {
    private const val API_URL = "https://api.github.com/repos/mengziBB/BB-fgplayer/releases/latest"
    private const val PREFS = "app_updater"
    private const val KEY_LAST_CHECK = "last_check_ms"
    private const val KEY_SKIPPED_VERSION = "skipped_version"
    private const val KEY_API_BLOCKED_UNTIL = "api_blocked_until_ms"
    private const val AUTO_CHECK_INTERVAL_MS = 24L * 60L * 60L * 1000L
    private const val FAILURE_RETRY_DELAY_MS = 5L * 60L * 1000L
    private const val MAX_NOTES_CHARS = 4000
    private const val MAX_APK_BYTES = 256L * 1024L * 1024L
    private const val MAX_TEXT_RESPONSE_BYTES = 8L * 1024L * 1024L
    private const val WEB_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; BB-fgplayer) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())

    private val apiClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .callTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    // [2027-01-02 优化] 复用 apiClient 的连接池与 Dispatcher，仅覆盖下载超时，减少重复线程池/连接池
    private val downloadClient: OkHttpClient = apiClient.newBuilder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .callTimeout(10, TimeUnit.MINUTES)
        .build()

    private val _state = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)
    val state: StateFlow<UpdateUiState> = _state.asStateFlow()

    private var checkJob: Job? = null
    private var downloadJob: Job? = null

    @Volatile
    private var downloadCall: Call? = null

    @Volatile
    private var pendingInstallFile: File? = null

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun post(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else mainHandler.post(block)
    }

    // ---------------- 跳过版本 ----------------

    fun skippedVersion(context: Context): String? =
        prefs(context).getString(KEY_SKIPPED_VERSION, null)?.takeIf { it.isNotBlank() }

    fun clearSkippedVersion(context: Context) {
        prefs(context).edit().remove(KEY_SKIPPED_VERSION).apply()
    }

    // ---------------- 自动检查（启动时，24h 冷却） ----------------

    fun autoCheck(context: Context) {
        val app = context.applicationContext
        // [2027-01-01 优化 02] 下载中/待安装/错误重试阶段绝不清理缓存，避免返回主界面时误删 .part 或已下载 APK
        if (downloadJob?.isActive == true) return
        when (_state.value) {
            is UpdateUiState.Downloading,
            is UpdateUiState.ReadyToInstall,
            -> return
            else -> Unit
        }
        cleanupOldDownloads(app)
        val p = prefs(app)
        val now = System.currentTimeMillis()
        val last = p.getLong(KEY_LAST_CHECK, 0L)
        if (last > 0L && now - last < AUTO_CHECK_INTERVAL_MS) return
        checkNow(app, manual = false)
    }

    /** 清理 cacheDir/updates 下旧的临时 APK，避免占用空间；存在活跃下载或待安装包时跳过。 */
    fun cleanupOldDownloads(context: Context) {
        if (downloadJob?.isActive == true) return
        when (_state.value) {
            is UpdateUiState.Downloading,
            is UpdateUiState.ReadyToInstall,
            -> return
            else -> Unit
        }
        val dir = File(context.applicationContext.cacheDir, "updates")
        if (!dir.exists()) return
        runCatching {
            dir.listFiles()?.forEach { f -> if (f.isFile) f.delete() }
        }
    }

    // ---------------- 检查更新 ----------------

    fun checkNow(context: Context, manual: Boolean, onResult: ((String) -> Unit)? = null) {
        val app = context.applicationContext
        val current = _state.value
        if (current is UpdateUiState.Downloading || current is UpdateUiState.ReadyToInstall) {
            post { onResult?.invoke("正在处理更新，请稍候") }
            return
        }
        if (checkJob?.isActive == true) {
            if (manual) post { onResult?.invoke("正在检查更新，请稍候…") }
            return
        }
        if (manual) _state.value = UpdateUiState.Checking
        checkJob = scope.launch {
            val outcome = runCatching { fetchLatestRelease(app) }
            withContext(Dispatchers.Main.immediate) {
                outcome.onSuccess { info ->
                    // [2027-01-01 优化 03] 仅成功完成检查后写入 24h 冷却时间，失败后 5 分钟可重试
                    prefs(app).edit().putLong(KEY_LAST_CHECK, System.currentTimeMillis()).apply()
                    if (info == null || !isNewerVersion(info.versionName, BuildConfig.VERSION_NAME)) {
                        if (manual) _state.value = UpdateUiState.Idle
                        onResult?.invoke("已是最新版本（v${BuildConfig.VERSION_NAME}）")
                        DiagLog.log("update", "检查完成：已是最新版本 v${BuildConfig.VERSION_NAME}")
                    } else {
                        DiagLog.log(
                            "update",
                            "发现新版本 v${info.versionName} · ${info.apkName} · ${info.apkSize} bytes",
                        )
                        val skipped = skippedVersion(app) == info.versionName
                        if (!manual && skipped) {
                            _state.value = UpdateUiState.Idle
                            onResult?.invoke("已跳过版本 v${info.versionName}")
                        } else {
                            _state.value = UpdateUiState.Available(info)
                            onResult?.invoke("发现新版本 v${info.versionName}")
                        }
                    }
                }.onFailure { e ->
                    // 自动检查失败不锁死 24h：把上次检查时间回拨到 5 分钟后可再次尝试
                    prefs(app).edit().putLong(
                        KEY_LAST_CHECK,
                        System.currentTimeMillis() - (AUTO_CHECK_INTERVAL_MS - FAILURE_RETRY_DELAY_MS),
                    ).apply()
                    val msg = friendlyError(e, "检查更新失败")
                    DiagLog.log("update", "检查更新失败: ${e.message}")
                    _state.value = if (manual) {
                        UpdateUiState.Error(msg, manual = true)
                    } else {
                        UpdateUiState.Idle
                    }
                    onResult?.invoke(msg)
                }
            }
        }
    }

    private fun fetchLatestRelease(context: Context): UpdateInfo? {
        val app = context.applicationContext
        val now = System.currentTimeMillis()
        val blockedUntil = prefs(app).getLong(KEY_API_BLOCKED_UNTIL, 0L)
        val apiUsable = blockedUntil <= now
        val apiOutcome: Result<UpdateInfo?> = if (apiUsable) {
            runCatching { fetchViaApi(app) }
        } else {
            Result.failure(IOException("GitHub API 冷却中"))
        }
        if (apiOutcome.isSuccess) return apiOutcome.getOrNull()
        val apiErr = apiOutcome.exceptionOrNull()
        DiagLog.log("update", "GitHub API 检查失败，尝试 Releases 网页回退: ${apiErr?.message}")
        return try {
            val info = fetchViaWeb()
            DiagLog.log("update", "Releases 网页回退成功: v${info.versionName} · ${info.apkName}")
            info
        } catch (webErr: Throwable) {
            DiagLog.log("update", "Releases 网页回退失败: ${webErr.message}")
            if (!apiUsable) throw webErr
            throw IOException(
                "${apiErr?.message ?: "GitHub API 不可用"}；网页回退失败：${webErr.message ?: "未知错误"}",
            )
        }
    }

    /** 官方 JSON API（未认证限流 60 次/小时/IP）。403/429 时记录冷却时间并改走网页回退。 */
    private fun fetchViaApi(context: Context): UpdateInfo? {
        val request = Request.Builder()
            .url(API_URL)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "BB-fgplayer/${BuildConfig.VERSION_NAME}")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .build()
        apiClient.newCall(request).execute().use { resp ->
            if (resp.code == 403 || resp.code == 429) {
                val resetSec = resp.header("X-RateLimit-Reset")?.toLongOrNull()
                val until = when {
                    resetSec != null && resetSec > 0L -> resetSec * 1000L
                    else -> System.currentTimeMillis() + 30L * 60L * 1000L
                }
                prefs(context).edit()
                    .putLong(KEY_API_BLOCKED_UNTIL, maxOf(until, System.currentTimeMillis() + 5L * 60L * 1000L))
                    .apply()
            }
            if (!resp.isSuccessful) {
                throw IOException(
                    when (resp.code) {
                        403, 429 -> "GitHub API 请求过于频繁（HTTP ${resp.code}），请稍后重试"
                        404 -> "未找到已发布的版本（HTTP 404）"
                        in 500..599 -> "GitHub 服务暂时不可用（HTTP ${resp.code}）"
                        else -> "GitHub API 请求失败（HTTP ${resp.code}）"
                    },
                )
            }
            val text = resp.body?.byteStream()?.use { readTextLimited(it, MAX_TEXT_RESPONSE_BYTES) }.orEmpty()
            if (text.isBlank()) throw IOException("GitHub 返回内容为空")
            val obj = JSONObject(text)
            if (obj.optBoolean("draft", false)) return null
            val tag = obj.optString("tag_name").trim()
            val releaseName = obj.optString("name").trim()
            val version = normalizeVersion(tag.ifBlank { releaseName })
            if (version.isBlank()) throw IOException("发布版本号无法解析")
            val notes = obj.optString("body").trim()
                .ifBlank { "暂无更新说明" }
                .take(MAX_NOTES_CHARS)
            val html = obj.optString("html_url").trim()
            val published = obj.optString("published_at").trim()

            val assets = obj.optJSONArray("assets") ?: JSONArray()
            var chosen: JSONObject? = null
            var chosenScore = -1
            for (i in 0 until assets.length()) {
                val a = assets.optJSONObject(i) ?: continue
                val name = a.optString("name").trim()
                if (!name.endsWith(".apk", ignoreCase = true)) continue
                var score = 1
                if (name.contains("arm64-v8a", ignoreCase = true)) score += 4
                if (name.contains("release", ignoreCase = true)) score += 1
                if (score > chosenScore) {
                    chosen = a
                    chosenScore = score
                }
            }
            val asset = chosen ?: throw IOException("该版本没有提供 APK 安装包附件")
            val apkUrl = asset.optString("browser_download_url").trim()
            if (apkUrl.isBlank()) throw IOException("APK 下载地址为空")
            val apkName = asset.optString("name").trim().ifBlank { "BB-fgplayer-$version.apk" }
            val sha = extractSha256(asset.optString("digest").trim(), notes, apkName)
            return UpdateInfo(
                tagName = tag,
                versionName = version,
                releaseName = releaseName.ifBlank { "v$version" },
                releaseNotes = notes,
                htmlUrl = html,
                publishedAt = published,
                apkName = apkName,
                apkUrl = apkUrl,
                apkSize = asset.optLong("size", 0L),
                sha256 = sha,
            )
        }
    }

    /**
     * 网页回退（不消耗 GitHub API 配额）：
     * 1. /releases/latest 重定向拿 tag；
     * 2. /releases.atom 取更新说明（失败则使用占位说明）；
     * 3. /releases/expanded_assets/<tag> 取 APK 文件名、下载地址与 sha256 摘要。
     */
    private fun fetchViaWeb(): UpdateInfo {
        val latestReq = Request.Builder()
            .url("https://github.com/mengziBB/BB-fgplayer/releases/latest")
            .header("User-Agent", WEB_USER_AGENT)
            .header("Accept", "text/html,application/xhtml+xml")
            .build()
        val tag = apiClient.newCall(latestReq).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
            val finalUrl = resp.request.url.toString()
            val rawTag = finalUrl
                .substringAfter("/releases/tag/", "")
                .substringBefore("?")
                .substringBefore("#")
                .trim()
            if (rawTag.isBlank()) throw IOException("无法解析最新发布版本标签")
            URLDecoder.decode(rawTag, "UTF-8")
        }
        val version = normalizeVersion(tag)
        if (version.isBlank()) throw IOException("发布版本号无法解析（$tag）")
        val htmlUrl = "https://github.com/mengziBB/BB-fgplayer/releases/tag/$tag"

        val atom = runCatching {
            httpGetText(
                "https://github.com/mengziBB/BB-fgplayer/releases.atom",
                "application/atom+xml,application/xml",
            )
        }.onFailure { DiagLog.log("update", "读取 releases.atom 失败: ${it.message}") }.getOrNull()
        val atomEntry = atom?.let { extractAtomEntry(it, tag) }
        val releaseName = atomEntry?.first?.takeIf { it.isNotBlank() } ?: "v$version"
        val releaseNotes = atomEntry?.second?.takeIf { it.isNotBlank() }
            ?.take(MAX_NOTES_CHARS)
            ?: "请前往 GitHub Release 页面查看更新说明。"
        val publishedAt = atomEntry?.third.orEmpty()

        val assetsHtml = httpGetText(
            "https://github.com/mengziBB/BB-fgplayer/releases/expanded_assets/${Uri.encode(tag)}",
            "text/html",
        )
        val assets = parseWebAssets(assetsHtml)
        if (assets.isEmpty()) throw IOException("该版本没有提供 APK 安装包附件")
        val chosen = assets.maxByOrNull { it.score }
            ?: throw IOException("该版本没有提供 APK 安装包附件")
        return UpdateInfo(
            tagName = tag,
            versionName = version,
            releaseName = releaseName,
            releaseNotes = releaseNotes,
            htmlUrl = htmlUrl,
            publishedAt = publishedAt,
            apkName = chosen.name,
            apkUrl = chosen.url,
            apkSize = 0L,
            sha256 = chosen.digest,
        )
    }

    private fun httpGetText(url: String, accept: String): String {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", WEB_USER_AGENT)
            .header("Accept", accept)
            .build()
        apiClient.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
            return resp.body?.byteStream()?.use {
                readTextLimited(it, MAX_TEXT_RESPONSE_BYTES)
            }.orEmpty()
        }
    }

    private fun readTextLimited(input: java.io.InputStream, maxBytes: Long): String {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(32 * 1024)
        var total = 0L
        while (true) {
            val n = input.read(buf)
            if (n <= 0) break
            total += n
            if (total > maxBytes) throw IOException("响应内容超过安全上限")
            out.write(buf, 0, n)
        }
        return out.toString("UTF-8")
    }

    private data class WebAsset(
        val name: String,
        val url: String,
        val digest: String?,
        val score: Int,
    )

    private fun parseWebAssets(html: String): List<WebAsset> {
        val linkRegex = Regex("href=\"([^\"]*?/releases/download/[^\"]*?\\.apk[^\"]*)\"")
        val matches = linkRegex.findAll(html).toList()
        val out = ArrayList<WebAsset>()
        matches.forEachIndexed { index, m ->
            val href = m.groupValues[1].replace("&amp;", "&")
            val cleanHref = href.substringBefore("?").substringBefore("#")
            val name = runCatching {
                URLDecoder.decode(cleanHref.substringAfterLast('/'), "UTF-8")
            }.getOrDefault(cleanHref.substringAfterLast('/'))
            val segmentStart = m.range.last
            val segmentEnd = matches.getOrNull(index + 1)?.range?.first
                ?: minOf(html.length, segmentStart + 4000)
            val segment = html.substring(segmentStart, segmentEnd.coerceAtLeast(segmentStart))
            val digest = Regex("sha256:([0-9a-fA-F]{64})")
                .find(segment)?.groupValues?.get(1)?.lowercase(Locale.US)
            val fullUrl = if (cleanHref.startsWith("http")) cleanHref else "https://github.com$cleanHref"
            var score = 1
            if (name.contains("arm64-v8a", ignoreCase = true)) score += 4
            if (name.contains("release", ignoreCase = true)) score += 1
            out.add(WebAsset(name = name, url = fullUrl, digest = digest, score = score))
        }
        return out.distinctBy { it.url }
    }

    /** 从 releases.atom 中匹配 tag 对应条目，返回（标题、纯文本说明、更新时间）。 */
    private fun extractAtomEntry(xml: String, tag: String): Triple<String, String, String>? {
        val entryRegex = Regex("<entry>([\\s\\S]*?)</entry>")
        val escapedTag = Regex.escape(tag)
        val target = entryRegex.findAll(xml)
            .map { it.groupValues[1] }
            .firstOrNull { it.contains("/releases/tag/$escapedTag") }
            ?: return null
        val title = Regex("<title>([\\s\\S]*?)</title>").find(target)
            ?.groupValues?.get(1)
            ?.let { decodeXmlText(it) }
            .orEmpty()
        val contentRaw = Regex("<content[^>]*>([\\s\\S]*?)</content>").find(target)
            ?.groupValues?.get(1)
            .orEmpty()
        val html = decodeXmlText(contentRaw)
        val notes = runCatching {
            Html.fromHtml(html, Html.FROM_HTML_MODE_LEGACY).toString()
        }.getOrNull()?.trim().orEmpty()
        val updated = Regex("<updated>([^<]*)</updated>").find(target)?.groupValues?.get(1).orEmpty()
        return Triple(title, notes, updated)
    }

    private fun decodeXmlText(raw: String): String = raw
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&#x27;", "'")
        .replace("&#34;", "\"")
        .replace("&apos;", "'")
        .replace("&amp;", "&")


    // ---------------- 下载 ----------------

    fun startDownload(context: Context, infoOverride: UpdateInfo? = null) {
        val app = context.applicationContext
        val info = infoOverride ?: when (val s = _state.value) {
            is UpdateUiState.Available -> s.info
            is UpdateUiState.Error -> s.info
            else -> null
        } ?: return
        if (downloadJob?.isActive == true) return

        // [2027-01-01 优化 03] 仅允许 HTTPS 下载地址、限制安装包体积，并强制 SHA-256 与签名一致性校验
        val apkUrl = info.apkUrl.toHttpUrlOrNull()
        if (apkUrl == null || apkUrl.scheme != "https") {
            _state.value = UpdateUiState.Error(
                message = "更新下载地址无效或不是 HTTPS，已拒绝下载",
                manual = true,
                info = info,
            )
            return
        }
        if (info.apkSize > MAX_APK_BYTES) {
            _state.value = UpdateUiState.Error(
                message = "安装包超过允许的最大体积（${MAX_APK_BYTES / 1024 / 1024} MB）",
                manual = true,
                info = info,
            )
            return
        }
        if (info.sha256.isNullOrBlank()) {
            _state.value = UpdateUiState.Error(
                message = "发布附件缺少 SHA-256 校验值，已拒绝安装",
                manual = true,
                info = info,
            )
            return
        }

        val dir = File(app.cacheDir, "updates").apply { mkdirs() }
        val safeName = info.apkName
            .replace(Regex("""[\\/:*?"<>|\s]+"""), "_")
            .ifBlank { "BB-fgplayer-${info.versionName}.apk" }
            .let { if (it.endsWith(".apk", ignoreCase = true)) it else "$it.apk" }
        val target = File(dir, safeName)
        val part = File(dir, "$safeName.part")
        // 下载新包前清理旧缓存文件
        runCatching { dir.listFiles()?.forEach { f -> if (f.isFile) f.delete() } }
        _state.value = UpdateUiState.Downloading(info, 0L, info.apkSize.coerceAtLeast(0L))

        downloadJob = scope.launch {
            try {
                val request = Request.Builder()
                    .url(apkUrl)
                    .header("User-Agent", "BB-fgplayer/${BuildConfig.VERSION_NAME}")
                    .header("Accept", "application/octet-stream")
                    .build()
                val call = downloadClient.newCall(request)
                downloadCall = call
                call.execute().use { resp ->
                    if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
                    val body = resp.body ?: throw IOException("响应内容为空")
                    val declared = body.contentLength()
                    if (declared > MAX_APK_BYTES) {
                        throw IOException("安装包超过允许的最大体积（${MAX_APK_BYTES / 1024 / 1024} MB）")
                    }
                    val total = when {
                        declared > 0L -> declared
                        info.apkSize > 0L -> info.apkSize
                        else -> 0L
                    }
                    var downloaded = 0L
                    var lastEmit = 0L
                    val buffer = ByteArray(64 * 1024)
                    body.byteStream().use { input ->
                        part.outputStream().use { output ->
                            while (true) {
                                ensureActive()
                                val n = input.read(buffer)
                                if (n <= 0) break
                                downloaded += n
                                if (downloaded > MAX_APK_BYTES) {
                                    throw IOException("安装包超过允许的最大体积（${MAX_APK_BYTES / 1024 / 1024} MB）")
                                }
                                output.write(buffer, 0, n)
                                val now = SystemClock.elapsedRealtime()
                                if (now - lastEmit >= 100L) {
                                    lastEmit = now
                                    _state.value = UpdateUiState.Downloading(info, downloaded, total)
                                }
                            }
                        }
                    }
                    _state.value = UpdateUiState.Downloading(info, downloaded, total)
                }

                val expected = info.sha256?.trim().orEmpty()
                if (expected.isBlank()) throw IOException("发布附件缺少 SHA-256 校验值，已拒绝安装")
                val actual = sha256Of(part)
                if (!actual.equals(expected, ignoreCase = true)) {
                    DiagLog.log("update", "SHA-256 不一致 expected=$expected actual=$actual")
                    throw IOException("安装包 SHA-256 校验失败，请重新下载")
                }
                DiagLog.log("update", "SHA-256 校验通过: $actual")
                if (!hasSameSigner(app, part)) {
                    DiagLog.log("update", "APK 签名证书与当前应用不一致，拒绝安装")
                    throw IOException("安装包签名校验失败：与当前应用签名不一致")
                }
                DiagLog.log("update", "APK 签名校验通过")

                if (target.exists()) target.delete()
                if (!part.renameTo(target)) {
                    part.copyTo(target, overwrite = true)
                    part.delete()
                }
                DiagLog.log("update", "下载完成: ${target.absolutePath} (${target.length()} bytes)")
                withContext(Dispatchers.Main.immediate) {
                    _state.value = UpdateUiState.ReadyToInstall(info, target.absolutePath)
                }
            } catch (e: CancellationException) {
                runCatching { part.delete() }
                withContext(NonCancellable + Dispatchers.Main.immediate) {
                    if (_state.value is UpdateUiState.Downloading) {
                        _state.value = UpdateUiState.Idle
                    }
                }
                throw e
            } catch (e: Throwable) {
                runCatching { part.delete() }
                DiagLog.log("update", "下载失败: ${e.message}")
                withContext(Dispatchers.Main.immediate) {
                    _state.value = UpdateUiState.Error(
                        message = friendlyError(e, "下载失败"),
                        manual = true,
                        info = info,
                    )
                }
            } finally {
                downloadCall = null
            }
        }
    }

    fun cancelDownload() {
        runCatching { downloadCall?.cancel() }
        downloadCall = null
        downloadJob?.cancel()
        downloadJob = null
        if (_state.value is UpdateUiState.Downloading) {
            _state.value = UpdateUiState.Idle
        }
    }

    /** 比较下载 APK 的签名证书与当前运行应用是否一致，防止替换/降级安装。 */
    private fun hasSameSigner(context: Context, apk: File): Boolean = runCatching {
        val pm = context.packageManager
        val incoming = pm.getPackageArchiveInfo(
            apk.absolutePath,
            PackageManager.GET_SIGNING_CERTIFICATES,
        )
        val current = pm.getPackageInfo(
            context.packageName,
            PackageManager.GET_SIGNING_CERTIFICATES,
        )
        val incomingDigests = incoming?.signingInfo?.apkContentsSigners
            ?.map { sha256Hex(it.toByteArray()) }?.toSet().orEmpty()
        val currentDigests = current.signingInfo?.apkContentsSigners
            ?.map { sha256Hex(it.toByteArray()) }?.toSet().orEmpty()
        incomingDigests.isNotEmpty() && incomingDigests == currentDigests
    }.getOrDefault(false)

    private fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    // ---------------- 跳过 / 关闭 / 重试 / 浏览器 ----------------

    fun skipCurrentVersion(context: Context) {
        val info = (_state.value as? UpdateUiState.Available)?.info ?: return
        prefs(context).edit().putString(KEY_SKIPPED_VERSION, info.versionName).apply()
        _state.value = UpdateUiState.Idle
        DiagLog.log("update", "已跳过版本 v${info.versionName}")
    }

    fun dismiss() {
        when (_state.value) {
            is UpdateUiState.Available,
            is UpdateUiState.ReadyToInstall,
            is UpdateUiState.Error,
            -> _state.value = UpdateUiState.Idle
            else -> Unit
        }
    }

    fun retry(context: Context) {
        val s = _state.value
        if (s is UpdateUiState.Error) {
            val info = s.info
            if (info != null) {
                startDownload(context, info)
            } else {
                checkNow(context, manual = true)
            }
        }
    }

    fun openReleasePage(context: Context, url: String) {
        if (url.isBlank()) return
        // [2027-01-01 优化 03] 仅允许打开 HTTPS 发布页，避免被异常数据引导到任意 scheme
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return
        if (!"https".equals(uri.scheme, ignoreCase = true)) {
            DiagLog.log("update", "拒绝打开非 HTTPS 发布页: ${uri.scheme}")
            return
        }
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, uri)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }.onFailure {
            DiagLog.log("update", "打开浏览器失败: ${it.message}")
        }
    }

    // ---------------- 调起系统安装器 ----------------

    private fun canRequestPackageInstalls(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    private fun openInstallPermissionSettings(context: Context): Boolean {
        val pkgUri = Uri.parse("package:${context.packageName}")
        val candidates = listOf(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, pkgUri),
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkgUri),
        )
        for (intent in candidates) {
            val ok = runCatching {
                context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.isSuccess
            if (ok) return true
        }
        return false
    }

    private fun launchInstaller(context: Context, file: File): Boolean = runCatching {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        DiagLog.log("update", "已调起系统安装器: ${file.name}")
        true
    }.getOrElse { e ->
        DiagLog.log("update", "调起安装器失败: ${e.message}")
        false
    }

    /** 下载完成后由弹窗按钮调用；缺少「安装未知应用」权限时跳转系统设置，返回后自动继续安装。 */
    fun installReady(context: Context): Boolean {
        val ready = _state.value as? UpdateUiState.ReadyToInstall ?: return false
        val app = context.applicationContext
        val file = File(ready.filePath)
        if (!file.exists() || file.length() <= 0L) {
            _state.value = UpdateUiState.Error(
                message = "安装包已不存在，请重新下载",
                manual = true,
                info = ready.info,
            )
            return false
        }
        if (!canRequestPackageInstalls(app)) {
            pendingInstallFile = file
            val opened = openInstallPermissionSettings(app)
            if (!opened) {
                _state.value = UpdateUiState.Error(
                    message = "无法打开「安装未知应用」设置，请在系统设置中手动授权",
                    manual = true,
                    info = ready.info,
                )
            }
            return false
        }
        val started = launchInstaller(app, file)
        if (started) {
            pendingInstallFile = null
            _state.value = UpdateUiState.Idle
        } else {
            _state.value = UpdateUiState.Error(
                message = "无法调起系统安装器",
                manual = true,
                info = ready.info,
            )
        }
        return started
    }

    /** AppRoot 在 ON_RESUME 调用：用户从「安装未知应用」授权页返回后自动继续调起安装器。 */
    fun onHostResume(context: Context) {
        val app = context.applicationContext
        val pending = pendingInstallFile ?: return
        if (!pending.exists()) {
            pendingInstallFile = null
            return
        }
        if (!canRequestPackageInstalls(app)) return
        pendingInstallFile = null
        val started = launchInstaller(app, pending)
        if (started) {
            _state.value = UpdateUiState.Idle
        } else {
            val info = (_state.value as? UpdateUiState.ReadyToInstall)?.info
                ?: (_state.value as? UpdateUiState.Error)?.info
            _state.value = UpdateUiState.Error(
                message = "无法调起系统安装器",
                manual = true,
                info = info,
            )
        }
    }

    // ---------------- 工具函数 ----------------

    private val versionRegex = Regex("""\d+(?:\.\d+)+|\d+""")
    private val sha256Regex = Regex("""[0-9a-fA-F]{64}""")
    private val sha256BodyRegex = Regex("""(?i)sha-?256[\s:：=`*]*([0-9a-fA-F]{64})""")

    private fun normalizeVersion(raw: String): String {
        val trimmed = raw.trim()
        val m = versionRegex.find(trimmed)
        return m?.value ?: trimmed.removePrefix("v").removePrefix("V").trim()
    }

    private fun parseVersion(raw: String): List<Int> =
        normalizeVersion(raw).split('.').map { it.toIntOrNull() ?: 0 }

    internal fun isNewerVersion(remote: String, local: String): Boolean {
        val r = parseVersion(remote)
        val l = parseVersion(local)
        val count = maxOf(r.size, l.size)
        for (i in 0 until count) {
            val rv = r.getOrElse(i) { 0 }
            val lv = l.getOrElse(i) { 0 }
            if (rv != lv) return rv > lv
        }
        return false
    }

    private fun extractSha256(digest: String, notes: String, apkName: String): String? {
        // GitHub Release asset 的 digest 字段（形如 sha256:xxxx）
        Regex("""(?i)sha256:([0-9a-f]{64})""").find(digest)?.let { m ->
            return m.groupValues[1].lowercase(Locale.US)
        }
        // 更新说明中的 "SHA-256: <hex>"
        sha256BodyRegex.find(notes)?.let { m ->
            return m.groupValues[1].lowercase(Locale.US)
        }
        // 更新说明中直接列出的 "apk 文件名  <64位hex>"
        notes.lines().firstOrNull { line ->
            line.contains(apkName, ignoreCase = true) && sha256Regex.containsMatchIn(line)
        }?.let { line ->
            sha256Regex.find(line)?.value?.let { return it.lowercase(Locale.US) }
        }
        return null
    }

    private fun sha256Of(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun friendlyError(e: Throwable, prefix: String): String {
        val base = when (e) {
            is UnknownHostException -> "网络连接失败，请检查网络后重试"
            is SocketTimeoutException -> "连接超时，请稍后重试"
            else -> e.message?.trim().orEmpty().ifBlank { "未知错误" }
        }
        return if (base.startsWith(prefix)) base else "$prefix：$base"
    }
}
