package com.bbfg.player

import android.app.Application
import com.lsfg.android.session.NativeBridge
import com.bbfg.player.data.SettingsStore
import com.bbfg.player.player.MpvConfManager
import com.bbfg.player.player.MpvFontConfig
import com.bbfg.player.util.DiagLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File

class LsfgApp : Application() {

    val settings: SettingsStore by lazy { SettingsStore(this) }

    override fun onCreate() {
        super.onCreate()
        DiagLog.init(this)
        DiagLog.log("app", "应用启动，上次异常退出=${DiagLog.previousRunCrashed()}")
        // The Vulkan FXFG library has its own ring-buffer log/crash reporter.
        // Without this call its LOGI/W/E output only reaches logcat, which is
        // not available on non-rooted devices when the user exports a report.
        runCatching {
            val logDir = File(filesDir, "logs").apply { mkdirs() }
            NativeBridge.initCrashReporter(
                File(logDir, "native-lsfg-crash.txt").absolutePath,
                File(logDir, "native-lsfg.log").absolutePath,
            )
        }.onFailure {
            DiagLog.log("app", "native FXFG crash reporter 初始化失败: ${it.message}")
        }
        // Seed default macros on first run.
        runCatching { settings.macros() }
        // Publish initial theme state for the Compose tree.
        runCatching {
            com.bbfg.player.ui.ThemeState.dynamic.value = settings.dynamicColor()
            com.bbfg.player.ui.ThemeState.darkMode.value = settings.darkMode()
        }
        // Make sure an editable mpv.conf exists before the core starts.
        runCatching { MpvConfManager.ensureDefault(this) }
        // libass needs an explicit fontconfig file on Android; otherwise all
        // OSD text (show-text, stats, macro output) renders without glyphs.
        MpvFontConfig.ensure(this)
        // [2027-01-01 优化 12] 解压 Anime4K 着色器放后台执行，避免 Application.onCreate 阻塞主线程
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runCatching { extractShaders() }.onFailure {
                DiagLog.log("shader", "Anime4K 着色器准备失败: ${it.message}")
            }
        }
    }

    private fun extractShaders() {
        val dest = File(filesDir, "mpv/shaders/Anime4K")
        val marker = File(dest, ".v4")
        if (marker.exists() && runCatching { marker.readText().trim() }.getOrNull() == SHADER_VERSION) {
            return
        }
        dest.mkdirs()
        val names = assets.list("shaders/Anime4K")?.filter { it.isNotBlank() }.orEmpty()
        if (names.isEmpty()) {
            DiagLog.log("shader", "未找到内置 Anime4K 着色器资源")
            return
        }
        var failed = 0
        names.forEach { name ->
            runCatching {
                assets.open("shaders/Anime4K/$name").use { input ->
                    File(dest, name).outputStream().use { output -> input.copyTo(output) }
                }
            }.onFailure {
                failed++
                DiagLog.log("shader", "复制着色器 $name 失败: ${it.message}")
            }
        }
        if (failed == 0) {
            // [2027-01-01 优化 12] 仅全部复制成功才写版本标记，避免不完整目录被永久跳过
            marker.writeText(SHADER_VERSION)
            DiagLog.log("shader", "Anime4K 着色器准备完成: ${names.size} 个")
        } else {
            runCatching { marker.delete() }
            DiagLog.log("shader", "Anime4K 着色器复制失败 ${failed} 个，下次启动重试")
        }
    }

    companion object {
        private const val SHADER_VERSION = "4.0"
    }
}
