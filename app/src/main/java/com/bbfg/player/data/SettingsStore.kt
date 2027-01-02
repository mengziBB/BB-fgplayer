package com.bbfg.player.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** [2026-12-29] 跳过片头/片尾配置按「当前目录 / 当前播放列表」作用域独立保存，新作用域默认关闭。 */
data class SkipScopeConfig(
    val introEnabled: Boolean = false,
    val introSec: Int = 85,
    val outroEnabled: Boolean = false,
    val outroSec: Int = 90,
)

class SettingsStore(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("lsfg_prefs", Context.MODE_PRIVATE)

    // [2027-01-01 优化 06/04] 常用集合内存缓存：避免每次读取都全量解析 JSON，写入后同步更新缓存
    private var historyCache: List<HistoryEntry>? = null
    private var playlistsCache: List<Playlist>? = null
    private var connectionsCache: List<WebDavConnection>? = null
    private var localRootsCache: List<LocalRoot>? = null
    private var macrosCache: List<CustomMacro>? = null
    private var excludedFoldersCache: List<ExcludedVideoFolder>? = null
    private var skipScopesCache: JSONObject? = null
    private val authHeaderCache = HashMap<String, String>()

    // ---------------- WebDAV connections ----------------
    @Synchronized
    fun connections(): List<WebDavConnection> {
        connectionsCache?.let { return it }
        val raw = prefs.getString(KEY_CONNECTIONS, null)
        if (raw.isNullOrBlank()) {
            connectionsCache = emptyList()
            return emptyList()
        }
        val parsed = runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                WebDavConnection(
                    id = o.optString("id"),
                    name = o.optString("name"),
                    baseUrl = o.optString("baseUrl"),
                    username = o.optString("username"),
                    encryptedPassword = o.optString("encryptedPassword"),
                    anonymous = o.optBoolean("anonymous", false),
                )
            }
        }.getOrDefault(emptyList())
        connectionsCache = parsed
        return parsed
    }

    @Synchronized
    fun saveConnections(list: List<WebDavConnection>) {
        connectionsCache = list
        authHeaderCache.clear()
        val arr = JSONArray()
        list.forEach { c ->
            arr.put(
                JSONObject().apply {
                    put("id", c.id)
                    put("name", c.name)
                    put("baseUrl", c.baseUrl)
                    put("username", c.username)
                    put("encryptedPassword", c.encryptedPassword)
                    put("anonymous", c.anonymous)
                },
            )
        }
        prefs.edit().putString(KEY_CONNECTIONS, arr.toString()).apply()
    }

    @Synchronized
    fun upsertConnection(conn: WebDavConnection) {
        val list = connections().toMutableList()
        val idx = list.indexOfFirst { it.id == conn.id }
        if (idx >= 0) list[idx] = conn else list.add(conn)
        saveConnections(list)
    }

    @Synchronized
    fun deleteConnection(id: String) {
        saveConnections(connections().filterNot { it.id == id })
        if (lastConnectionId() == id) setLastConnectionId(null)
    }

    fun lastConnectionId(): String? = prefs.getString(KEY_LAST_CONN, null)
    fun setLastConnectionId(id: String?) {
        prefs.edit().putString(KEY_LAST_CONN, id).apply()
    }

    fun passwordOf(conn: WebDavConnection): String = Crypto.decrypt(conn.encryptedPassword)

    fun lastSourceKey(): String? = prefs.getString(KEY_LAST_SOURCE, null)
    fun setLastSourceKey(key: String?) {
        prefs.edit().putString(KEY_LAST_SOURCE, key).apply()
    }

    // ---------------- Local media roots (SAF) ----------------
    @Synchronized
    fun localRoots(): List<LocalRoot> {
        localRootsCache?.let { return it }
        val raw = prefs.getString(KEY_LOCAL_ROOTS, null)
        if (raw.isNullOrBlank()) {
            localRootsCache = emptyList()
            return emptyList()
        }
        val parsed = runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                LocalRoot(
                    id = o.optString("id"),
                    name = o.optString("name"),
                    treeUri = o.optString("treeUri"),
                )
            }
        }.getOrDefault(emptyList())
        localRootsCache = parsed
        return parsed
    }

    @Synchronized
    fun saveLocalRoots(list: List<LocalRoot>) {
        localRootsCache = list
        val arr = JSONArray()
        list.forEach { r ->
            arr.put(
                JSONObject().apply {
                    put("id", r.id)
                    put("name", r.name)
                    put("treeUri", r.treeUri)
                },
            )
        }
        prefs.edit().putString(KEY_LOCAL_ROOTS, arr.toString()).apply()
    }

    @Synchronized
    fun upsertLocalRoot(root: LocalRoot) {
        val list = localRoots().toMutableList()
        val idx = list.indexOfFirst { it.id == root.id || it.treeUri == root.treeUri }
        if (idx >= 0) list[idx] = root else list.add(root)
        saveLocalRoots(list)
    }

    @Synchronized
    fun deleteLocalRoot(id: String) {
        saveLocalRoots(localRoots().filterNot { it.id == id })
        if (lastSourceKey() == "l:$id") setLastSourceKey(null)
    }

    // ---------------- Excluded device-video folders (PATCH-11) ----------------
    @Synchronized
    fun excludedVideoFolders(): List<ExcludedVideoFolder> {
        excludedFoldersCache?.let { return it }
        val raw = prefs.getString(KEY_EXCLUDED_VIDEO_FOLDERS, null)
        if (raw.isNullOrBlank()) {
            excludedFoldersCache = emptyList()
            return emptyList()
        }
        val parsed = runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val id = o.optString("id").trim()
                if (id.isEmpty()) return@mapNotNull null
                ExcludedVideoFolder(
                    id = id,
                    name = o.optString("name").trim().ifBlank { id },
                )
            }
        }.getOrDefault(emptyList())
        excludedFoldersCache = parsed
        return parsed
    }

    @Synchronized
    private fun saveExcludedVideoFolders(list: List<ExcludedVideoFolder>) {
        excludedFoldersCache = list
        val arr = JSONArray()
        list.forEach { f ->
            arr.put(
                JSONObject().apply {
                    put("id", f.id)
                    put("name", f.name)
                },
            )
        }
        prefs.edit().putString(KEY_EXCLUDED_VIDEO_FOLDERS, arr.toString()).apply()
    }

    fun excludeVideoFolder(id: String, name: String) {
        val cleanId = id.trim()
        if (cleanId.isEmpty()) return
        val list = excludedVideoFolders().filterNot { it.id == cleanId }.toMutableList()
        list.add(ExcludedVideoFolder(id = cleanId, name = name.trim().ifBlank { cleanId }))
        saveExcludedVideoFolders(list)
    }

    fun restoreVideoFolder(id: String) {
        saveExcludedVideoFolders(excludedVideoFolders().filterNot { it.id == id })
    }

    fun excludedVideoFolderIds(): Set<String> = excludedVideoFolders().map { it.id }.toSet()

    // ---------------- Custom macros ----------------
    @Synchronized
    fun macros(): List<CustomMacro> {
        macrosCache?.let { return it }
        val raw = prefs.getString(KEY_MACROS, null)
        if (raw == null) {
            val defaults = defaultMacros()
            saveMacros(defaults)
            prefs.edit().putInt(KEY_MACROS_PRESET_VERSION, MACROS_PRESET_VERSION).apply()
            return defaults
        }
        val list = runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                CustomMacro(
                    id = o.optInt("id"),
                    label = o.optString("label"),
                    command = o.optString("command"),
                    isToggle = o.optBoolean("isToggle", false),
                    toggleProperty = o.optString("toggleProperty").ifBlank { null },
                    sortOrder = o.optInt("sortOrder", i),
                )
            }.sortedBy { it.sortOrder }
        }.getOrDefault(defaultMacros())
        return ensureMacroPresets(list)
    }

    private fun ensureMacroPresets(list: List<CustomMacro>): List<CustomMacro> {
        val version = prefs.getInt(KEY_MACROS_PRESET_VERSION, 0)
        if (version >= MACROS_PRESET_VERSION) return list
        val merged = list.toMutableList()
        var nextId = (merged.maxOfOrNull { it.id } ?: 0) + 1

        fun addIfMissing(preset: CustomMacro) {
            val labels = merged.map { it.label }.toSet()
            val commands = merged.map { normalizeMacroCommand(it.command) }.toSet()
            if (preset.label !in labels &&
                normalizeMacroCommand(preset.command) !in commands
            ) {
                merged.add(preset.copy(id = nextId++, sortOrder = merged.size))
            }
        }

        if (version < 1) {
            defaultMacros()
                .filter { it.label == "查看着色器" || it.label == "mpv 信息" }
                .forEach(::addIfMissing)
        }
        if (version < 2) {
            val oldLabels = setOf("Anime4K 快速", "Anime4K 清晰")
            val oldCommands = setOf(
                normalizeMacroCommand(
                    """
                    change-list glsl-shaders add "~~/shaders/Anime4K/Anime4K_Clamp_Highlights.glsl"
                    change-list glsl-shaders add "~~/shaders/Anime4K/Anime4K_Upscale_CNN_x2_S.glsl"
                    """.trimIndent(),
                ),
                normalizeMacroCommand(
                    """
                    change-list glsl-shaders add "~~/shaders/Anime4K/Anime4K_Clamp_Highlights.glsl"
                    change-list glsl-shaders add "~~/shaders/Anime4K/Anime4K_Restore_CNN_S.glsl"
                    change-list glsl-shaders add "~~/shaders/Anime4K/Anime4K_Upscale_CNN_x2_S.glsl"
                    """.trimIndent(),
                ),
            )
            merged.removeAll {
                it.label in oldLabels && normalizeMacroCommand(it.command) in oldCommands
            }
            defaultMacros().firstOrNull { it.label == "Anime4K" }?.let { anime ->
                val labels = merged.map { it.label }.toSet()
                val commands = merged.map { normalizeMacroCommand(it.command) }.toSet()
                if (anime.label !in labels &&
                    normalizeMacroCommand(anime.command) !in commands
                ) {
                    merged.add(0, anime.copy(id = nextId++, sortOrder = 0))
                }
            }
        }
        val normalized = merged.mapIndexed { i, m -> m.copy(sortOrder = i) }
        saveMacros(normalized)
        prefs.edit().putInt(KEY_MACROS_PRESET_VERSION, MACROS_PRESET_VERSION).apply()
        return normalized
    }

    private fun normalizeMacroCommand(command: String): String =
        command.lines().map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n")

    @Synchronized
    fun saveMacros(list: List<CustomMacro>) {
        macrosCache = list
        val arr = JSONArray()
        list.forEach { m ->
            arr.put(
                JSONObject().apply {
                    put("id", m.id)
                    put("label", m.label)
                    put("command", m.command)
                    put("isToggle", m.isToggle)
                    put("toggleProperty", m.toggleProperty ?: "")
                    put("sortOrder", m.sortOrder)
                },
            )
        }
        prefs.edit().putString(KEY_MACROS, arr.toString()).apply()
    }

    fun nextMacroId(): Int = (macros().maxOfOrNull { it.id } ?: 0) + 1

    // [PATCH-06] 默认开启插帧，默认固定 2 倍率
    fun frameGen(): FrameGenConfig = FrameGenConfig(
        enabled = prefs.getBoolean(KEY_FG_ENABLED, true),
        multiplier = prefs.getInt(KEY_FG_MULT, 2).coerceIn(2, 6),
        fillDisplay = prefs.getBoolean(KEY_FG_FILL, false),
        halfFlow = prefs.getFloat(KEY_FG_FLOW, 1f) <= 0.5f,
        performanceMode = prefs.getBoolean(KEY_FG_PERF, false),
        // [2026-12-29] 默认组合：2× 固定 + 标准着色器 + 全分辨率光流 + 宽域运动
        wideMotion = prefs.getBoolean(KEY_FG_WIDE, true),
        gpuTiming = prefs.getBoolean(KEY_FG_GPU_TIMING, false),
        bypass = prefs.getBoolean(KEY_FG_BYPASS, false),
        thermalThrottleEnabled = prefs.getBoolean(KEY_FG_THERMAL_THROTTLE, true),
    )

    // [2026-12-29 S4] 无伪影（mpv 原生插值）持久化开关，默认关闭；与 FXFG 插帧互斥
    fun mpvNativeInterpolation(): Boolean =
        prefs.getBoolean(KEY_MPV_NATIVE_INTERPOLATION, false)

    fun setMpvNativeInterpolation(v: Boolean) {
        prefs.edit().putBoolean(KEY_MPV_NATIVE_INTERPOLATION, v).apply()
    }

    fun saveFrameGen(cfg: FrameGenConfig) {
        prefs.edit()
            .putBoolean(KEY_FG_ENABLED, cfg.enabled)
            .putInt(KEY_FG_MULT, cfg.multiplier.coerceIn(2, 6))
            .putBoolean(KEY_FG_FILL, cfg.fillDisplay)
            .putFloat(KEY_FG_FLOW, if (cfg.halfFlow) 0.5f else 1f)
            .putBoolean(KEY_FG_PERF, cfg.performanceMode)
            .putBoolean(KEY_FG_WIDE, cfg.wideMotion)
            .putBoolean(KEY_FG_GPU_TIMING, cfg.gpuTiming)
            .putBoolean(KEY_FG_BYPASS, cfg.bypass)
            .putBoolean(KEY_FG_THERMAL_THROTTLE, cfg.thermalThrottleEnabled)
            .apply()
    }

    // ---------------- Playback history ----------------
    @Synchronized
    fun history(): List<HistoryEntry> {
        historyCache?.let { return it }
        val raw = prefs.getString(KEY_HISTORY, null)
        if (raw.isNullOrBlank()) {
            historyCache = emptyList()
            return emptyList()
        }
        val parsed = runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val url = o.optString("url")
                if (url.isBlank()) return@mapNotNull null
                HistoryEntry(
                    title = o.optString("title"),
                    url = url,
                    sourceKey = o.optString("sourceKey"),
                    position = o.optDouble("position", 0.0),
                    duration = o.optDouble("duration", 0.0),
                    updatedAt = o.optLong("updatedAt", 0L),
                )
            }.sortedByDescending { it.updatedAt }
        }.getOrDefault(emptyList())
        historyCache = parsed
        return parsed
    }

    @Synchronized
    private fun saveHistory(list: List<HistoryEntry>, flush: Boolean = false) {
        val limited = list.take(120)
        historyCache = limited
        val arr = JSONArray()
        limited.forEach { e ->
            arr.put(
                JSONObject().apply {
                    put("title", e.title)
                    put("url", e.url)
                    put("sourceKey", e.sourceKey)
                    put("position", e.position)
                    put("duration", e.duration)
                    put("updatedAt", e.updatedAt)
                },
            )
        }
        val editor = prefs.edit().putString(KEY_HISTORY, arr.toString())
        if (flush) editor.commit() else editor.apply()
    }

    @Synchronized
    fun recordHistory(entry: HistoryEntry) {
        val list = history()
        val existing = list.firstOrNull { it.url == entry.url }
        val merged = entry.copy(
            position = if (entry.position > 0.0) entry.position else (existing?.position ?: 0.0),
            duration = if (entry.duration > 0.0) entry.duration else (existing?.duration ?: 0.0),
            updatedAt = System.currentTimeMillis(),
        )
        val updated = list.filterNot { it.url == entry.url }.toMutableList()
        updated.add(0, merged)
        saveHistory(updated)
    }

    @Synchronized
    fun updateHistoryPosition(
        url: String,
        position: Double,
        duration: Double,
        allowZero: Boolean = false,
        flush: Boolean = false,
    ) {
        val list = history()
        val idx = list.indexOfFirst { it.url == url }
        if (idx < 0) return
        val existing = list[idx]
        val updated = list.toMutableList()
        updated[idx] = existing.copy(
            position = resolveHistoryPosition(existing.position, position, allowZero),
            duration = if (duration > 0) duration else existing.duration,
            updatedAt = System.currentTimeMillis(),
        )
        saveHistory(updated, flush)
    }

    @Synchronized
    fun removeHistory(url: String) {
        saveHistory(history().filterNot { it.url == url })
    }

    @Synchronized
    fun clearHistory() {
        historyCache = emptyList()
        prefs.edit().remove(KEY_HISTORY).apply()
    }

    @Synchronized
    fun headersForSourceKey(key: String?): Map<String, String> {
        if (key.isNullOrBlank() || !key.startsWith("w:")) return emptyMap()
        val id = key.removePrefix("w:")
        val conn = connections().firstOrNull { it.id == id } ?: return emptyMap()
        if (conn.anonymous || conn.username.isBlank()) return emptyMap()
        val cached = authHeaderCache[id]
        if (cached != null) return mapOf("Authorization" to cached)
        val header = Credentials.basic(
            conn.username,
            passwordOf(conn),
            Charsets.UTF_8,
        )
        authHeaderCache[id] = header
        return mapOf("Authorization" to header)
    }

    /** [2027-01-01 优化 04] 供 UI 点击/起播路径调用，把 Keystore 解密与 Basic 生成放到 IO 线程。 */
    suspend fun headersForSourceKeyAsync(key: String?): Map<String, String> =
        withContext(Dispatchers.IO) { headersForSourceKey(key) }

    // ---------------- Frame rate overlay ----------------
    fun fpsOverlayEnabled(): Boolean = prefs.getBoolean(KEY_FPS_OVERLAY, true)

    fun setFpsOverlayEnabled(v: Boolean) {
        prefs.edit().putBoolean(KEY_FPS_OVERLAY, v).apply()
    }

    fun fpsOverlayPosition(): String =
        prefs.getString(KEY_FPS_OVERLAY_POS, FPS_POSITION_TOP_RIGHT) ?: FPS_POSITION_TOP_RIGHT

    fun setFpsOverlayPosition(v: String) {
        prefs.edit().putString(KEY_FPS_OVERLAY_POS, v).apply()
    }

    // ---------------- Playback behaviour ----------------
    fun autoNextEnabled(): Boolean = prefs.getBoolean(KEY_AUTO_NEXT, true)
    fun setAutoNextEnabled(v: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_NEXT, v).apply()
    }

    // [PATCH-06] 屏幕方向默认改为跟随系统
    fun orientationMode(): String =
        prefs.getString(KEY_ORIENTATION, ORIENTATION_SYSTEM) ?: ORIENTATION_SYSTEM
    fun setOrientationMode(v: String) {
        prefs.edit().putString(KEY_ORIENTATION, v).apply()
    }

    // [PATCH-07] 媒体库目录视图模式，默认缩略图模式
    fun libraryGridMode(): Boolean = prefs.getBoolean(KEY_LIBRARY_GRID_MODE, true)
    fun setLibraryGridMode(grid: Boolean) {
        prefs.edit().putBoolean(KEY_LIBRARY_GRID_MODE, grid).apply()
    }

    fun backgroundPlayMode(): String =
        prefs.getString(KEY_BACKGROUND_PLAY, BACKGROUND_PAUSE) ?: BACKGROUND_PAUSE
    fun setBackgroundPlayMode(v: String) {
        prefs.edit().putString(KEY_BACKGROUND_PLAY, v).apply()
    }

    fun subDelay(): Double = prefs.getFloat(KEY_SUB_DELAY, 0f).toDouble()
    fun setSubDelay(v: Double) {
        prefs.edit().putFloat(KEY_SUB_DELAY, v.toFloat()).apply()
    }

    fun subFontSize(): Double = prefs.getFloat(KEY_SUB_FONT_SIZE, -1f).toDouble()
    fun setSubFontSize(v: Double) {
        prefs.edit().putFloat(KEY_SUB_FONT_SIZE, v.toFloat()).apply()
    }

    fun savedTracks(url: String): TrackMemory? {
        val raw = prefs.getString(KEY_TRACK_MEMORY, null) ?: return null
        return runCatching {
            val o = JSONObject(raw).optJSONObject(url) ?: return null
            TrackMemory(
                sid = o.optString("sid").takeIf { it.isNotEmpty() },
                aid = o.optString("aid").takeIf { it.isNotEmpty() },
            )
        }.getOrNull()
    }

    fun setSavedSubtitle(url: String, sid: String?) {
        updateSavedTracks(url) { it.copy(sid = sid) }
    }

    fun setSavedAudio(url: String, aid: String?) {
        updateSavedTracks(url) { it.copy(aid = aid) }
    }

    private fun updateSavedTracks(url: String, transform: (TrackMemory) -> TrackMemory) {
        val raw = prefs.getString(KEY_TRACK_MEMORY, null)
        val root = runCatching { JSONObject(raw ?: "{}") }.getOrElse { JSONObject() }
        val prevObj = root.optJSONObject(url)
        val prev = TrackMemory(
            sid = prevObj?.optString("sid")?.takeIf { it.isNotEmpty() },
            aid = prevObj?.optString("aid")?.takeIf { it.isNotEmpty() },
        )
        val next = transform(prev)
        if (next.sid == null && next.aid == null) {
            root.remove(url)
        } else {
            val out = JSONObject()
            next.sid?.let { out.put("sid", it) }
            next.aid?.let { out.put("aid", it) }
            root.put(url, out)
        }
        prefs.edit().putString(KEY_TRACK_MEMORY, root.toString()).apply()
    }

    // ---------------- [PLAYLIST] 播放模式 / 播放列表 ----------------
    fun playbackMode(): PlaybackMode {
        val raw = prefs.getString(KEY_PLAYBACK_MODE, PlaybackMode.SEQUENTIAL.name)
        return runCatching { PlaybackMode.valueOf(raw ?: "") }.getOrDefault(PlaybackMode.SEQUENTIAL)
    }

    fun setPlaybackMode(mode: PlaybackMode) {
        prefs.edit().putString(KEY_PLAYBACK_MODE, mode.name).apply()
    }

    @Synchronized
    fun playlists(): List<Playlist> {
        playlistsCache?.let { return it }
        val raw = prefs.getString(KEY_PLAYLISTS, null)
        val parsed = if (raw.isNullOrBlank()) {
            emptyList()
        } else {
            runCatching {
                val arr = JSONArray(raw)
                (0 until arr.length()).mapNotNull { i ->
                    val o = arr.optJSONObject(i) ?: return@mapNotNull null
                    val itemsArr = o.optJSONArray("items") ?: JSONArray()
                    val items = (0 until itemsArr.length()).mapNotNull { j ->
                        val io = itemsArr.optJSONObject(j) ?: return@mapNotNull null
                        PlaylistItem(
                            title = io.optString("title"),
                            url = io.optString("url"),
                            sourceKey = io.optString("sourceKey"),
                            size = io.optLong("size", 0L),
                            lastModified = io.optString("lastModified"),
                            durationMs = io.optLong("durationMs", 0L),
                        )
                    }
                    Playlist(
                        id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
                        name = o.optString("name").ifBlank { DEFAULT_PLAYLIST_NAME },
                        items = dedupePlaylistItems(items),
                        updatedAt = o.optLong("updatedAt", 0L),
                    )
                }
            }.getOrDefault(emptyList())
        }
        if (parsed.isNotEmpty()) {
            playlistsCache = parsed
            return parsed
        }
        val fallback = Playlist(id = DEFAULT_PLAYLIST_ID, name = DEFAULT_PLAYLIST_NAME)
        savePlaylists(listOf(fallback))
        return listOf(fallback)
    }

    @Synchronized
    fun savePlaylists(list: List<Playlist>) {
        // [2027-01-02 防护] 统一按 URL 去重，避免异常/旧数据/导入数据出现重复 key 导致 LazyColumn 崩溃
        val normalized = list.map { p -> p.copy(items = dedupePlaylistItems(p.items)) }
        playlistsCache = normalized
        val arr = JSONArray()
        normalized.forEach { p ->
            val itemsArr = JSONArray()
            p.items.forEach { item ->
                itemsArr.put(
                    JSONObject().apply {
                        put("title", item.title)
                        put("url", item.url)
                        put("sourceKey", item.sourceKey)
                        put("size", item.size)
                        put("lastModified", item.lastModified)
                        put("durationMs", item.durationMs)
                    },
                )
            }
            arr.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("name", p.name)
                    put("updatedAt", p.updatedAt)
                    put("items", itemsArr)
                },
            )
        }
        prefs.edit().putString(KEY_PLAYLISTS, arr.toString()).apply()
    }

    fun createPlaylist(name: String): Playlist {
        val list = playlists().toMutableList()
        val clean = name.trim().ifBlank { "播放列表 ${list.size + 1}" }
        val created = Playlist(
            id = UUID.randomUUID().toString(),
            name = clean,
            items = emptyList(),
            updatedAt = System.currentTimeMillis(),
        )
        list += created
        savePlaylists(list)
        return created
    }

    fun renamePlaylist(id: String, name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        savePlaylists(
            playlists().map {
                if (it.id == id) it.copy(name = clean, updatedAt = System.currentTimeMillis()) else it
            },
        )
    }

    fun deletePlaylist(id: String) {
        val list = playlists()
        if (list.size <= 1) {
            // 禁止删到 0 个：删除最后一个时保留/恢复 default 列表
            if (list.firstOrNull()?.id != DEFAULT_PLAYLIST_ID) {
                savePlaylists(listOf(Playlist(id = DEFAULT_PLAYLIST_ID, name = DEFAULT_PLAYLIST_NAME)))
            }
            return
        }
        val remaining = list.filterNot { it.id == id }
        savePlaylists(
            if (remaining.isEmpty()) {
                listOf(Playlist(id = DEFAULT_PLAYLIST_ID, name = DEFAULT_PLAYLIST_NAME))
            } else {
                remaining
            },
        )
    }

    fun addToPlaylist(playlistId: String?, items: List<PlaylistItem>) {
        if (items.isEmpty()) return
        val list = playlists().toMutableList()
        val targetId = playlistId?.takeIf { id -> list.any { it.id == id } } ?: list.first().id
        val idx = list.indexOfFirst { it.id == targetId }
        if (idx < 0) return
        val existing = list[idx].items.toMutableList()
        val known = existing.map { it.url }.toMutableSet()
        items.forEach { item ->
            if (item.url.isNotBlank() && known.add(item.url)) existing += item
        }
        list[idx] = list[idx].copy(items = existing, updatedAt = System.currentTimeMillis())
        savePlaylists(list)
    }

    fun removeFromPlaylist(playlistId: String, url: String) =
        removeFromPlaylist(playlistId, listOf(url))

    /** [2027-01-01 优化 06] 批量移除只做一次加载/序列化/写入，避免 N 项触发 N 次全量 JSON 写出。 */
    @Synchronized
    fun removeFromPlaylist(playlistId: String, urls: Collection<String>) {
        if (urls.isEmpty()) return
        val removeSet = urls.toSet()
        savePlaylists(
            playlists().map { p ->
                if (p.id == playlistId) {
                    p.copy(
                        items = p.items.filterNot { it.url in removeSet },
                        updatedAt = System.currentTimeMillis(),
                    )
                } else {
                    p
                }
            },
        )
    }

    fun clearPlaylist(playlistId: String) {
        savePlaylists(
            playlists().map { p ->
                if (p.id == playlistId) {
                    p.copy(items = emptyList(), updatedAt = System.currentTimeMillis())
                } else {
                    p
                }
            },
        )
    }

    // ---------------- [PLAYER-GAINS] 软件音量增益 / 字幕位置与编码 / 跳过片头 ----------------
    fun volumeGain(): Int = prefs.getInt(KEY_DEFAULT_VOLUME_GAIN, 100).coerceIn(100, 200)
    fun setVolumeGain(v: Int) {
        prefs.edit().putInt(KEY_DEFAULT_VOLUME_GAIN, v.coerceIn(100, 200)).apply()
    }

    fun subPos(): Int = prefs.getInt(KEY_SUB_POS, 100).coerceIn(0, 100)
    fun setSubPos(v: Int) {
        prefs.edit().putInt(KEY_SUB_POS, v.coerceIn(0, 100)).apply()
    }

    fun subCodepage(): String = prefs.getString(KEY_SUB_CODEPAGE, "auto") ?: "auto"
    fun setSubCodepage(v: String) {
        prefs.edit().putString(KEY_SUB_CODEPAGE, v.ifBlank { "auto" }).apply()
    }

    // 跳过片头/片尾：默认均关闭，旧版本升级后不会自动开启
    fun skipIntroEnabled(): Boolean = prefs.getBoolean(KEY_SKIP_INTRO_ENABLED, false)
    fun setSkipIntroEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SKIP_INTRO_ENABLED, enabled).apply()
    }

    fun skipIntroSec(): Int = prefs.getInt(KEY_SKIP_INTRO_SEC, 85).coerceIn(0, 600)
    fun setSkipIntroSec(v: Int) {
        prefs.edit().putInt(KEY_SKIP_INTRO_SEC, v.coerceIn(0, 600)).apply()
    }

    fun skipOutroEnabled(): Boolean = prefs.getBoolean(KEY_SKIP_OUTRO_ENABLED, false)
    fun setSkipOutroEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SKIP_OUTRO_ENABLED, enabled).apply()
    }

    fun skipOutroSec(): Int = prefs.getInt(KEY_SKIP_OUTRO_SEC, 90).coerceIn(0, 600)
    fun setSkipOutroSec(v: Int) {
        prefs.edit().putInt(KEY_SKIP_OUTRO_SEC, v.coerceIn(0, 600)).apply()
    }

    // [2026-12-29] 作用域版跳过配置：仅对当前目录 / 当前播放列表生效，其他作用域默认关闭且使用默认时长
    @Synchronized
    private fun loadSkipScopes(): JSONObject {
        skipScopesCache?.let { return it }
        val parsed = runCatching {
            JSONObject(prefs.getString(KEY_SKIP_SCOPES, "{}") ?: "{}")
        }.getOrElse { JSONObject() }
        skipScopesCache = parsed
        return parsed
    }

    fun skipScopeConfig(scopeKey: String): SkipScopeConfig {
        if (scopeKey.isBlank()) return SkipScopeConfig()
        val o = loadSkipScopes().optJSONObject(scopeKey) ?: return SkipScopeConfig()
        return SkipScopeConfig(
            introEnabled = o.optBoolean("introEnabled", false),
            introSec = o.optInt("introSec", 85).coerceIn(0, 600),
            outroEnabled = o.optBoolean("outroEnabled", false),
            outroSec = o.optInt("outroSec", 90).coerceIn(0, 600),
        )
    }

    fun saveSkipScopeConfig(scopeKey: String, config: SkipScopeConfig) {
        if (scopeKey.isBlank()) return
        val root = loadSkipScopes()
        root.put(
            scopeKey,
            JSONObject().apply {
                put("introEnabled", config.introEnabled)
                put("introSec", config.introSec.coerceIn(0, 600))
                put("outroEnabled", config.outroEnabled)
                put("outroSec", config.outroSec.coerceIn(0, 600))
            },
        )
        skipScopesCache = root
        prefs.edit().putString(KEY_SKIP_SCOPES, root.toString()).apply()
    }

    // ---------------- Theme ----------------
    fun dynamicColor(): Boolean = prefs.getBoolean(KEY_DYNAMIC, false)
    fun setDynamicColor(v: Boolean) = prefs.edit().putBoolean(KEY_DYNAMIC, v).apply()
    fun darkMode(): Int = prefs.getInt(KEY_DARK, 0)
    fun setDarkMode(v: Int) = prefs.edit().putInt(KEY_DARK, v).apply()

    companion object {
        private const val KEY_CONNECTIONS = "connections"
        private const val KEY_LAST_CONN = "last_conn"
        private const val KEY_LOCAL_ROOTS = "local_roots"
        private const val KEY_EXCLUDED_VIDEO_FOLDERS = "excluded_video_folders"
        private const val KEY_LAST_SOURCE = "last_source"
        private const val KEY_MACROS = "macros"
        private const val KEY_MACROS_PRESET_VERSION = "macros_preset_version"
        private const val MACROS_PRESET_VERSION = 2
        private const val KEY_FG_ENABLED = "fg_enabled"
        private const val KEY_FG_BACKEND = "fg_backend"
        private const val KEY_FG_MULT = "fg_mult"
        private const val KEY_FG_FLOW = "fg_flow"
        private const val KEY_FG_PERF = "fg_perf"
        private const val KEY_FG_FILL = "fg_fill"
        private const val KEY_FG_HDR = "fg_hdr"
        private const val KEY_FG_ANTI = "fg_anti"
        private const val KEY_FG_FP16 = "fg_fp16"
        private const val KEY_FG_NPU = "fg_npu"
        private const val KEY_FG_NPU_PRESET = "fg_npu_preset"
        private const val KEY_FG_NPU_UPSCALE = "fg_npu_upscale"
        private const val KEY_FG_NPU_AMOUNT = "fg_npu_amount"
        private const val KEY_FG_NPU_RADIUS = "fg_npu_radius"
        private const val KEY_FG_NPU_THRESHOLD = "fg_npu_threshold"
        private const val KEY_FG_NPU_FP16 = "fg_npu_fp16"
        private const val KEY_FG_CPU = "fg_cpu"
        private const val KEY_FG_CPU_PRESET = "fg_cpu_preset"
        private const val KEY_FG_CPU_STRENGTH = "fg_cpu_strength"
        private const val KEY_FG_CPU_SATURATION = "fg_cpu_saturation"
        private const val KEY_FG_CPU_VIBRANCE = "fg_cpu_vibrance"
        private const val KEY_FG_CPU_VIGNETTE = "fg_cpu_vignette"
        private const val KEY_FG_GPU = "fg_gpu"
        private const val KEY_FG_GPU_STAGE = "fg_gpu_stage"
        private const val KEY_FG_GPU_METHOD = "fg_gpu_method"
        private const val KEY_FG_GPU_UPSCALE = "fg_gpu_upscale"
        private const val KEY_FG_GPU_SHARPNESS = "fg_gpu_sharpness"
        private const val KEY_FG_GPU_STRENGTH = "fg_gpu_strength"
        private const val KEY_FG_TARGET_FPS = "fg_target_fps"
        private const val KEY_FG_EMA = "fg_ema"
        private const val KEY_FG_OUTLIER = "fg_outlier"
        private const val KEY_FG_SLACK = "fg_slack"
        private const val KEY_FG_QUEUE = "fg_queue"
        private const val KEY_FG_BYPASS = "fg_bypass"
        private const val KEY_FG_SHIZUKU = "fg_shizuku"
        private const val KEY_FG_WIDE = "fg_wide_motion"
        private const val KEY_FG_GPU_TIMING = "fg_gpu_timing"
        private const val KEY_FG_THERMAL_THROTTLE = "fg_thermal_throttle_enabled"
        private const val KEY_MPV_NATIVE_INTERPOLATION = "mpv_native_interpolation"
        private const val KEY_HISTORY = "history"
        private const val KEY_FPS_OVERLAY = "fps_overlay"
        private const val KEY_FPS_OVERLAY_POS = "fps_overlay_pos"

        const val FPS_POSITION_TOP_LEFT = "top_left"
        const val FPS_POSITION_TOP_CENTER = "top_center"
        const val FPS_POSITION_TOP_RIGHT = "top_right"
        const val FPS_POSITION_BOTTOM_LEFT = "bottom_left"
        const val FPS_POSITION_BOTTOM_CENTER = "bottom_center"
        const val FPS_POSITION_BOTTOM_RIGHT = "bottom_right"
        private const val KEY_AUTO_NEXT = "auto_next"
        private const val KEY_ORIENTATION = "orientation_mode"
        private const val KEY_LIBRARY_GRID_MODE = "library_grid_mode"
        private const val KEY_BACKGROUND_PLAY = "background_play"
        const val BACKGROUND_PAUSE = "pause"
        const val BACKGROUND_CONTINUE = "continue_audio"
        private const val KEY_SUB_DELAY = "sub_delay"
        private const val KEY_SUB_FONT_SIZE = "sub_font_size"
        private const val KEY_TRACK_MEMORY = "track_memory"
        const val ORIENTATION_AUTO = "auto"
        const val ORIENTATION_SYSTEM = "system"
        const val ORIENTATION_LANDSCAPE = "landscape"
        const val ORIENTATION_PORTRAIT = "portrait"
        private const val KEY_DYNAMIC = "dynamic_color"
        private const val KEY_DARK = "dark_mode"
        private const val KEY_PLAYBACK_MODE = "playback_mode"
        private const val KEY_PLAYLISTS = "playlists"
        private const val KEY_DEFAULT_VOLUME_GAIN = "volume_gain"
        private const val KEY_SUB_POS = "sub_pos"
        private const val KEY_SUB_CODEPAGE = "sub_codepage"
        private const val KEY_SKIP_INTRO_ENABLED = "skip_intro_enabled"
        private const val KEY_SKIP_INTRO_SEC = "skip_intro_sec"
        private const val KEY_SKIP_OUTRO_ENABLED = "skip_outro_enabled"
        private const val KEY_SKIP_OUTRO_SEC = "skip_outro_sec"
        private const val KEY_SKIP_SCOPES = "skip_scopes_v1"
        const val DEFAULT_PLAYLIST_ID = "default"
        const val DEFAULT_PLAYLIST_NAME = "默认播放列表"

        fun defaultMacros(): List<CustomMacro> = listOf(
            CustomMacro(
                id = 1,
                label = "Anime4K",
                isToggle = true,
                toggleProperty = "glsl-shaders",
                sortOrder = 0,
                command = """
                    change-list glsl-shaders add "~~/shaders/Anime4K/Anime4K_Clamp_Highlights.glsl"
                    change-list glsl-shaders add "~~/shaders/Anime4K/Anime4K_Restore_CNN_S.glsl"
                    change-list glsl-shaders add "~~/shaders/Anime4K/Anime4K_Upscale_Denoise_CNN_x2_S.glsl"
                    change-list glsl-shaders add "~~/shaders/Anime4K/Anime4K_AutoDownscalePre_x2.glsl"
                    change-list glsl-shaders add "~~/shaders/Anime4K/Anime4K_Deblur_DoG.glsl"
                    show-text "Anime4K已开启"
                """.trimIndent(),
            ),
            CustomMacro(
                id = 3,
                label = "降噪",
                isToggle = true,
                toggleProperty = "glsl-shaders",
                sortOrder = 2,
                command = """
                    change-list glsl-shaders add "~~/shaders/Anime4K/Anime4K_Clamp_Highlights.glsl"
                    change-list glsl-shaders add "~~/shaders/Anime4K/Anime4K_Denoise_Bilateral_Median.glsl"
                """.trimIndent(),
            ),
            CustomMacro(
                id = 4,
                label = "清除滤镜",
                sortOrder = 3,
                command = "change-list glsl-shaders clr \"\"",
            ),
            CustomMacro(
                id = 5,
                label = "截图",
                sortOrder = 4,
                command = "screenshot",
            ),
            CustomMacro(
                id = 6,
                label = "循环当前",
                sortOrder = 5,
                command = "cycle loop-file",
            ),
            CustomMacro(
                id = 7,
                label = "查看着色器",
                sortOrder = 6,
                command = """expand-properties show-text "着色器: ${'$'}{glsl-shaders}" 5000""",
            ),
            CustomMacro(
                id = 8,
                label = "mpv 信息",
                sortOrder = 7,
                command = "script-binding stats/display-stats-toggle",
            ),
        ).mapIndexed { i, m -> m.copy(sortOrder = i) }
    }
}
/** 防止 MpvController 重置进度后异步 finally 将已有有效历史进度误覆盖为 0.0。 */
internal fun resolveHistoryPosition(
    existingPosition: Double,
    incomingPosition: Double,
    allowZero: Boolean,
): Double {
    val incoming = incomingPosition.coerceAtLeast(0.0)
    if (!allowZero && incoming <= 0.0 && existingPosition > 0.0) {
        return existingPosition
    }
    return incoming
}
/** 播放列表项按 URL 去重（保留首次出现、丢弃空 URL），防止重复 Compose key 导致崩溃。 */
internal fun dedupePlaylistItems(items: List<PlaylistItem>): List<PlaylistItem> {
    if (items.size <= 1) return items.filter { it.url.isNotBlank() }
    val seen = HashSet<String>(items.size)
    val out = ArrayList<PlaylistItem>(items.size)
    for (item in items) {
        if (item.url.isNotBlank() && seen.add(item.url)) out += item
    }
    return out
}