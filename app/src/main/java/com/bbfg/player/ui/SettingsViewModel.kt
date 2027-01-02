package com.bbfg.player.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.bbfg.player.LsfgApp
import com.bbfg.player.data.Crypto
import com.bbfg.player.data.CustomMacro
import com.bbfg.player.data.ExcludedVideoFolder
import com.bbfg.player.data.FrameGenConfig
import com.bbfg.player.data.LocalRoot
import com.bbfg.player.data.SettingsStore
import com.bbfg.player.data.WebDavConnection
import com.bbfg.player.lsfg.LsfgFramegen
import com.bbfg.player.player.MpvConfManager
import com.bbfg.player.player.MpvController
import com.bbfg.player.util.DiagLog
import com.bbfg.player.webdav.WebDavRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class SettingsUiState(
    val connections: List<WebDavConnection> = emptyList(),
    val localRoots: List<LocalRoot> = emptyList(),
    val excludedVideoFolders: List<ExcludedVideoFolder> = emptyList(),
    val macros: List<CustomMacro> = emptyList(),
    val frameGen: FrameGenConfig = FrameGenConfig(),
    val fpsOverlayEnabled: Boolean = true,
    val fpsOverlayPosition: String = SettingsStore.FPS_POSITION_TOP_RIGHT,
    val autoNextEnabled: Boolean = true,
    val orientationMode: String = SettingsStore.ORIENTATION_SYSTEM,
    val backgroundPlayMode: String = SettingsStore.BACKGROUND_PAUSE,
    val dynamicColor: Boolean = false,
    val darkMode: Int = 0,
    val framegenAvailable: Boolean = false,
    val framegenVersion: String = "",
    val testing: Boolean = false,
    val testMessage: String? = null,
)

class SettingsViewModel(app: Application) : AndroidViewModel(app) {
    private val settings: SettingsStore = (app as LsfgApp).settings
    private val _state = MutableStateFlow(load())
    val state: StateFlow<SettingsUiState> = _state.asStateFlow()

    private fun load(): SettingsUiState {
        val s = settings
        return SettingsUiState(
            connections = s.connections(),
            localRoots = s.localRoots(),
            excludedVideoFolders = s.excludedVideoFolders(),
            macros = s.macros(),
            frameGen = s.frameGen(),
            fpsOverlayEnabled = s.fpsOverlayEnabled(),
            fpsOverlayPosition = s.fpsOverlayPosition(),
            autoNextEnabled = s.autoNextEnabled(),
            orientationMode = s.orientationMode(),
            backgroundPlayMode = s.backgroundPlayMode(),
            dynamicColor = s.dynamicColor(),
            darkMode = s.darkMode(),
            framegenAvailable = LsfgFramegen.isAvailable,
            framegenVersion = LsfgFramegen.version(),
        )
    }

    fun reload() {
        _state.value = load()
    }

    fun saveConnection(
        existing: WebDavConnection?,
        name: String,
        baseUrl: String,
        username: String,
        passwordPlain: String?,
        anonymous: Boolean,
    ): Boolean {
        val encrypted = try {
            when {
                anonymous -> ""
                passwordPlain.isNullOrEmpty() -> existing?.encryptedPassword ?: ""
                else -> Crypto.encrypt(passwordPlain)
            }
        } catch (t: Throwable) {
            DiagLog.log("settings", "保存 WebDAV 连接失败：${t.message}")
            return false
        }
        val conn = WebDavConnection(
            id = existing?.id ?: java.util.UUID.randomUUID().toString(),
            name = name.trim(),
            baseUrl = normalizeBaseUrl(baseUrl.trim()),
            username = if (anonymous) "" else username.trim(),
            encryptedPassword = if (anonymous) "" else encrypted,
            anonymous = anonymous,
        )
        settings.upsertConnection(conn)
        _state.update { it.copy(connections = settings.connections()) }
        return true
    }

    private fun normalizeBaseUrl(url: String): String {
        var u = url
        if (u.isNotEmpty() && !u.contains("://")) u = "https://$u"
        if (u.isNotEmpty() && !u.endsWith("/")) u = "$u/"
        return u
    }

    fun deleteConnection(id: String) {
        settings.deleteConnection(id)
        _state.update { it.copy(connections = settings.connections()) }
    }

    fun addLocalRoot(uri: Uri) {
        val app = getApplication<Application>()
        runCatching {
            app.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
        val name = runCatching { queryTreeName(uri) }.getOrNull()
            .orEmpty()
            .ifBlank { uri.lastPathSegment?.substringAfterLast('/') ?: "本地文件夹" }
        settings.upsertLocalRoot(LocalRoot(name = name, treeUri = uri.toString()))
        _state.update { it.copy(localRoots = settings.localRoots()) }
    }

    // [PATCH-05] 添加整机视频自动扫描源
    fun addDeviceVideosRoot() {
        settings.upsertLocalRoot(
            LocalRoot(
                id = com.bbfg.player.webdav.LocalRepository.DEVICE_VIDEOS_ID,
                name = "整机视频",
                treeUri = com.bbfg.player.webdav.LocalRepository.DEVICE_VIDEOS_URI,
            ),
        )
        _state.update { it.copy(localRoots = settings.localRoots()) }
    }

    private fun queryTreeName(uri: Uri): String? {
        val app = getApplication<Application>()
        val docId = DocumentsContract.getTreeDocumentId(uri)
        val docUri = DocumentsContract.buildDocumentUriUsingTree(uri, docId)
        app.contentResolver.query(
            docUri,
            arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
            null,
            null,
            null,
        )?.use { c ->
            if (c.moveToFirst()) return c.getString(0)
        }
        return null
    }

    fun deleteLocalRoot(id: String) {
        settings.deleteLocalRoot(id)
        _state.update { it.copy(localRoots = settings.localRoots()) }
    }

    // [PATCH-11] 还原已排除的整机视频文件夹目录
    fun restoreExcludedVideoFolder(id: String) {
        settings.restoreVideoFolder(id)
        _state.update { it.copy(excludedVideoFolders = settings.excludedVideoFolders()) }
    }

    fun readMpvConf(): String = MpvConfManager.read(getApplication())
    fun mpvConfPath(): String = MpvConfManager.file(getApplication()).absolutePath

    fun saveMpvConf(text: String) {
        MpvConfManager.save(getApplication(), text)
    }

    fun resetMpvConf(): String {
        MpvConfManager.reset(getApplication())
        return MpvConfManager.read(getApplication())
    }

    fun reloadMpvCore() {
        MpvController.reloadCore()
    }

    fun testConnection(conn: WebDavConnection, passwordPlain: String?) {
        viewModelScope.launch {
            _state.update { it.copy(testing = true, testMessage = null) }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val password = when {
                        passwordPlain.isNullOrEmpty() -> settings.passwordOf(conn)
                        else -> passwordPlain
                    }
                    WebDavRepository.test(conn, password)
                }
            }
            _state.update {
                it.copy(
                    testing = false,
                    testMessage = result.getOrElse { e -> "失败：${e.message}" },
                )
            }
        }
    }

    fun clearTestMessage() = _state.update { it.copy(testMessage = null) }

    fun saveMacro(existing: CustomMacro?, label: String, command: String, isToggle: Boolean, prop: String?) {
        val list = settings.macros().toMutableList()
        val macro = if (existing != null) {
            existing.copy(
                label = label.trim(),
                command = command,
                isToggle = isToggle,
                toggleProperty = prop?.takeIf { it.isNotBlank() },
            )
        } else {
            CustomMacro(
                id = settings.nextMacroId(),
                label = label.trim(),
                command = command,
                isToggle = isToggle,
                toggleProperty = prop?.takeIf { it.isNotBlank() },
                sortOrder = list.size,
            )
        }
        val idx = list.indexOfFirst { it.id == macro.id }
        if (idx >= 0) list[idx] = macro else list.add(macro)
        val normalized = list.mapIndexed { i, m -> m.copy(sortOrder = i) }
        settings.saveMacros(normalized)
        _state.update { it.copy(macros = normalized) }
    }

    fun deleteMacro(id: Int) {
        val list = settings.macros().filterNot { it.id == id }
            .mapIndexed { i, m -> m.copy(sortOrder = i) }
        settings.saveMacros(list)
        _state.update { it.copy(macros = list) }
    }

    fun moveMacro(id: Int, up: Boolean) {
        val list = settings.macros().toMutableList()
        val idx = list.indexOfFirst { it.id == id }
        if (idx < 0) return
        val target = if (up) idx - 1 else idx + 1
        if (target !in list.indices) return
        val tmp = list[idx]
        list[idx] = list[target]
        list[target] = tmp
        val normalized = list.mapIndexed { i, m -> m.copy(sortOrder = i) }
        settings.saveMacros(normalized)
        _state.update { it.copy(macros = normalized) }
    }

    fun exportMacrosJson(): String {
        val arr = JSONArray()
        settings.macros().forEach { m ->
            arr.put(
                JSONObject().apply {
                    put("label", m.label)
                    put("command", m.command)
                    put("isToggle", m.isToggle)
                    put("toggleProperty", m.toggleProperty ?: "")
                },
            )
        }
        return arr.toString(2)
    }

    fun importMacrosJson(json: String): Int {
        val arr = JSONArray(json)
        val list = settings.macros().toMutableList()
        var nextId = settings.nextMacroId()
        var added = 0
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val label = o.optString("label").trim()
            val command = o.optString("command")
            if (label.isEmpty() || command.isEmpty()) continue
            list.add(
                CustomMacro(
                    id = nextId++,
                    label = label,
                    command = command,
                    isToggle = o.optBoolean("isToggle", false),
                    toggleProperty = o.optString("toggleProperty").ifBlank { null },
                    sortOrder = list.size,
                ),
            )
            added++
        }
        val normalized = list.mapIndexed { i, m -> m.copy(sortOrder = i) }
        settings.saveMacros(normalized)
        _state.update { it.copy(macros = normalized) }
        return added
    }

    fun applyFrameGen(cfg: FrameGenConfig) {
        val normalized = cfg.copy(multiplier = cfg.multiplier.coerceIn(2, 6))
        settings.saveFrameGen(normalized)
        _state.update { it.copy(frameGen = normalized) }
    }

    fun setFpsOverlayEnabled(enabled: Boolean) {
        settings.setFpsOverlayEnabled(enabled)
        _state.update { it.copy(fpsOverlayEnabled = enabled) }
    }

    fun setFpsOverlayPosition(position: String) {
        settings.setFpsOverlayPosition(position)
        _state.update { it.copy(fpsOverlayPosition = position) }
    }

    fun setAutoNextEnabled(enabled: Boolean) {
        settings.setAutoNextEnabled(enabled)
        _state.update { it.copy(autoNextEnabled = enabled) }
    }

    fun setOrientationMode(mode: String) {
        settings.setOrientationMode(mode)
        _state.update { it.copy(orientationMode = mode) }
    }

    fun setBackgroundPlayMode(mode: String) {
        settings.setBackgroundPlayMode(mode)
        _state.update { it.copy(backgroundPlayMode = mode) }
    }

    fun resetPlaybackDefaults() {
        settings.setAutoNextEnabled(true)
        settings.setOrientationMode(SettingsStore.ORIENTATION_SYSTEM)
        settings.setBackgroundPlayMode(SettingsStore.BACKGROUND_PAUSE)
        settings.setSubDelay(0.0)
        settings.setSubFontSize(-1.0)
        _state.update {
            it.copy(
                autoNextEnabled = true,
                orientationMode = SettingsStore.ORIENTATION_SYSTEM,
                backgroundPlayMode = SettingsStore.BACKGROUND_PAUSE,
            )
        }
    }

    fun resetAppearanceDefaults() {
        settings.setFpsOverlayEnabled(true)
        settings.setFpsOverlayPosition(SettingsStore.FPS_POSITION_TOP_RIGHT)
        settings.setDynamicColor(false)
        settings.setDarkMode(0)
        ThemeState.dynamic.value = false
        ThemeState.darkMode.value = 0
        _state.update {
            it.copy(
                fpsOverlayEnabled = true,
                fpsOverlayPosition = SettingsStore.FPS_POSITION_TOP_RIGHT,
                dynamicColor = false,
                darkMode = 0,
            )
        }
    }

    fun exportConfigJson(): String {
        val fg = settings.frameGen()
        val root = JSONObject().apply {
            put("type", "bbfg-config")
            put("version", 1)
            put(
                "frameGen",
                JSONObject().apply {
                    put("enabled", fg.enabled)
                    put("multiplier", fg.multiplier)
                    put("fillDisplay", fg.fillDisplay)
                    put("halfFlow", fg.halfFlow)
                    put("performanceMode", fg.performanceMode)
                    put("wideMotion", fg.wideMotion)
                    put("gpuTiming", fg.gpuTiming)
                    put("bypass", fg.bypass)
                    put("thermalThrottleEnabled", fg.thermalThrottleEnabled)
                },
            )
            put("fpsOverlayEnabled", settings.fpsOverlayEnabled())
            put("fpsOverlayPosition", settings.fpsOverlayPosition())
            put("dynamicColor", settings.dynamicColor())
            put("darkMode", settings.darkMode())
            put("autoNextEnabled", settings.autoNextEnabled())
            put("orientationMode", settings.orientationMode())
            put("backgroundPlayMode", settings.backgroundPlayMode())
            put("subDelay", settings.subDelay())
            put("subFontSize", settings.subFontSize())
        }
        return root.toString(2)
    }

    fun importConfigJson(json: String): String {
        val root = JSONObject(json)
        root.optJSONObject("frameGen")?.let { fg ->
            val cur = settings.frameGen()
            applyFrameGen(
                FrameGenConfig(
                    enabled = fg.optBoolean("enabled", cur.enabled),
                    multiplier = fg.optInt("multiplier", cur.multiplier),
                    fillDisplay = fg.optBoolean("fillDisplay", cur.fillDisplay),
                    halfFlow = fg.optBoolean("halfFlow", cur.halfFlow),
                    performanceMode = fg.optBoolean("performanceMode", cur.performanceMode),
                    wideMotion = fg.optBoolean("wideMotion", cur.wideMotion),
                    gpuTiming = fg.optBoolean("gpuTiming", cur.gpuTiming),
                    bypass = fg.optBoolean("bypass", cur.bypass),
                    thermalThrottleEnabled = fg.optBoolean(
                        "thermalThrottleEnabled",
                        cur.thermalThrottleEnabled,
                    ),
                ),
            )
        }
        if (root.has("fpsOverlayEnabled")) {
            setFpsOverlayEnabled(root.optBoolean("fpsOverlayEnabled"))
        }
        if (root.has("fpsOverlayPosition")) {
            setFpsOverlayPosition(
                root.optString("fpsOverlayPosition", SettingsStore.FPS_POSITION_TOP_RIGHT),
            )
        }
        if (root.has("dynamicColor") || root.has("darkMode")) {
            setTheme(
                root.optBoolean("dynamicColor", settings.dynamicColor()),
                root.optInt("darkMode", settings.darkMode()),
            )
        }
        if (root.has("autoNextEnabled")) {
            setAutoNextEnabled(root.optBoolean("autoNextEnabled", true))
        }
        if (root.has("orientationMode")) {
            setOrientationMode(
                root.optString("orientationMode", SettingsStore.ORIENTATION_SYSTEM),
            )
        }
        if (root.has("backgroundPlayMode")) {
            setBackgroundPlayMode(
                root.optString("backgroundPlayMode", SettingsStore.BACKGROUND_PAUSE),
            )
        }
        if (root.has("subDelay")) settings.setSubDelay(root.optDouble("subDelay", 0.0))
        if (root.has("subFontSize")) settings.setSubFontSize(root.optDouble("subFontSize", -1.0))
        _state.value = load()
        return "已导入配置"
    }

    fun setTheme(dynamic: Boolean, darkMode: Int) {
        settings.setDynamicColor(dynamic)
        settings.setDarkMode(darkMode)
        ThemeState.dynamic.value = dynamic
        ThemeState.darkMode.value = darkMode
        _state.update { it.copy(dynamicColor = dynamic, darkMode = darkMode) }
    }
}
