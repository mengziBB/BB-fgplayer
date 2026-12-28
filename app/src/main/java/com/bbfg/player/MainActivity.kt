package com.bbfg.player

import android.content.Intent
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import com.bbfg.player.player.PlayerRequest
import com.bbfg.player.ui.AppRoot
import com.bbfg.player.ui.ThemeState
import com.bbfg.player.ui.theme.LsfgTheme
import com.bbfg.player.util.DiagLog

class MainActivity : ComponentActivity() {
    // [T10] 外部 ACTION_VIEW 视频请求（由 AppRoot 消费后清空，避免旋转重复起播）
    private val externalRequest = mutableStateOf<PlayerRequest?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) handleExternalIntent(intent)
        enableEdgeToEdge()
        setContent {
            val dynamic by ThemeState.dynamic.collectAsState()
            val darkMode by ThemeState.darkMode.collectAsState()
            val dark = when (darkMode) {
                1 -> true
                2 -> false
                else -> isSystemInDarkTheme()
            }
            val external by externalRequest
            LsfgTheme(darkTheme = dark, dynamicColor = dynamic) {
                AppRoot(
                    externalRequest = external,
                    onExternalRequestConsumed = { externalRequest.value = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleExternalIntent(intent)
    }

    private fun handleExternalIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_VIEW) return
        val uri = intent.data ?: return
        var title: String? = null
        runCatching {
            contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) title = cursor.getString(idx)
                }
            }
        }
        val resolvedTitle = title?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: "外部视频"
        externalRequest.value = PlayerRequest(
            title = resolvedTitle,
            url = uri.toString(),
            headers = emptyMap(),
            subtitles = emptyList(),
            sourceKey = "",
        )
    }

    override fun onStart() {
        super.onStart()
        DiagLog.onForeground()
    }

    override fun onStop() {
        DiagLog.markClean()
        super.onStop()
    }
}
