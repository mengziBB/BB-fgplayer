package com.bbfg.player.ui

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bbfg.player.ui.theme.PlayerGlassVariant
import com.bbfg.player.ui.theme.liquidGlassSurface
import com.bbfg.player.ui.theme.rememberLiquidGlassPalette
import com.bbfg.player.util.formatTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.roundToLong

private enum class SkipMarkerMode { INTRO, OUTRO }

/**
 * 跳过片头/片尾面板内容（由 PlayerSidePanel 提供固定深色半透明底 + 白字）。
 * 开关与拖动均实时持久化；拖动 Slider 时在上方预览卡片中异步提取本地视频帧。
 */
@Composable
internal fun SkipMarkerSheet(
    context: Context,
    videoUrl: String,
    position: Double,
    duration: Double,
    introEnabled: Boolean,
    introSec: Int,
    outroEnabled: Boolean,
    outroSec: Int,
    onIntroEnabledChange: (Boolean) -> Unit,
    onIntroSecChange: (Int) -> Unit,
    onOutroEnabledChange: (Boolean) -> Unit,
    onOutroSecChange: (Int) -> Unit,
    onDisableAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    var mode by remember { mutableStateOf(SkipMarkerMode.INTRO) }
    val durationKnown = duration.isFinite() && duration > 0.5
    val introMax = if (durationKnown) minOf(duration, 600.0) else 600.0
    val outroMin = if (durationKnown) max(0.0, duration - 600.0) else 0.0
    val outroMax = if (durationKnown) duration else 600.0
    val rawMin = if (mode == SkipMarkerMode.INTRO) 0.0 else outroMin
    val rawMax = if (mode == SkipMarkerMode.INTRO) introMax else outroMax
    val sliderMin = if (rawMax > rawMin + 0.001) rawMin else 0.0
    val sliderMax = if (rawMax > rawMin + 0.001) rawMax else 1.0
    val sliderValue = when (mode) {
        SkipMarkerMode.INTRO ->
            introSec.toDouble().coerceIn(sliderMin, sliderMax)
        SkipMarkerMode.OUTRO ->
            if (durationKnown) {
                (duration - outroSec).coerceIn(sliderMin, sliderMax)
            } else {
                outroSec.toDouble().coerceIn(sliderMin, sliderMax)
            }
    }
    val outroEffectiveSec = if (mode == SkipMarkerMode.OUTRO) {
        if (durationKnown) {
            (duration - sliderValue).roundToInt().coerceIn(0, 600)
        } else {
            outroSec
        }
    } else {
        outroSec
    }
    val previewTargetSec: Double? = when (mode) {
        SkipMarkerMode.INTRO -> sliderValue
        SkipMarkerMode.OUTRO -> if (durationKnown) sliderValue else null
    }
    val previewTimeLabel = when {
        previewTargetSec != null -> formatTime(previewTargetSec)
        mode == SkipMarkerMode.OUTRO -> "距结尾 ${formatTime(outroEffectiveSec.toDouble())}"
        else -> "—"
    }
    val localPreview = remember(videoUrl) { isLocalPreviewUrl(videoUrl) }
    val loader = remember(videoUrl) { SkipPreviewLoader(context.applicationContext) }
    DisposableEffect(loader) {
        onDispose { loader.clear() }
    }
    var previewBitmap by remember(videoUrl) { mutableStateOf<Bitmap?>(null) }
    var previewLoading by remember(videoUrl) { mutableStateOf(false) }
    var previewFailed by remember(videoUrl) { mutableStateOf(false) }

    // 每次开关/时长变化后给出短暂的「已保存并实时生效」反馈
    val savedSnapshot = "$introEnabled|$introSec|$outroEnabled|$outroSec"
    var savedSnapshotReady by remember { mutableStateOf(false) }
    var savedFlash by remember { mutableStateOf(false) }
    LaunchedEffect(savedSnapshot) {
        if (!savedSnapshotReady) {
            savedSnapshotReady = true
            return@LaunchedEffect
        }
        savedFlash = true
        delay(1400L)
        savedFlash = false
    }

    LaunchedEffect(videoUrl, previewTargetSec, localPreview) {
        if (!localPreview || previewTargetSec == null) {
            previewBitmap = null
            previewLoading = false
            previewFailed = false
            return@LaunchedEffect
        }
        val target = previewTargetSec.coerceAtLeast(0.0)
        val cached = loader.cached(videoUrl, target)
        if (cached != null) {
            previewBitmap = cached
            previewLoading = false
            previewFailed = false
            return@LaunchedEffect
        }
        previewBitmap = null
        previewLoading = true
        previewFailed = false
        // 节流/防抖：连续拖动期间不排队抽帧，停稳 >=120ms 后再提取。
        delay(120L)
        val bitmap = loader.load(videoUrl, target)
        previewBitmap = bitmap
        previewLoading = false
        previewFailed = bitmap == null
    }

    val rowPalette = rememberLiquidGlassPalette(
        player = true,
        playerVariant = PlayerGlassVariant.Clear,
    )
    Column(
        Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "跳过片头和片尾",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    if (savedFlash) "✓ 已保存并实时生效" else "开关与拖动更改会实时保存并生效",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (savedFlash) Color(0xFF9CF1F0) else Color.White.copy(alpha = 0.7f),
                    fontWeight = if (savedFlash) FontWeight.SemiBold else FontWeight.Normal,
                )
            }
            PanelFilterChip(selected = false, onClick = onDismiss, text = "完成")
        }
        Spacer(Modifier.height(8.dp))

        // [2027-01-01 优化 14] 开关行使用胶囊边框包裹，强化可点击边界
        Box(
            Modifier.fillMaxWidth().liquidGlassSurface(
                shape = RoundedCornerShape(18.dp),
                palette = rowPalette,
                borderWidth = 1.dp,
            ).padding(horizontal = 14.dp, vertical = 8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("跳过片头", color = Color.White, fontWeight = FontWeight.Medium)
                    Text(
                        if (introEnabled) {
                            "已开启 · ${formatTime(introSec.toDouble())}"
                        } else {
                            "未开启 · 预设 ${formatTime(introSec.toDouble())}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (introEnabled) Color(0xFF9CF1F0) else Color.White.copy(alpha = 0.68f),
                    )
                }
                Switch(
                    checked = introEnabled,
                    onCheckedChange = { checked ->
                        mode = SkipMarkerMode.INTRO
                        if (checked && introSec <= 0) onIntroSecChange(85)
                        onIntroEnabledChange(checked)
                    },
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier.fillMaxWidth().liquidGlassSurface(
                shape = RoundedCornerShape(18.dp),
                palette = rowPalette,
                borderWidth = 1.dp,
            ).padding(horizontal = 14.dp, vertical = 8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("跳过片尾", color = Color.White, fontWeight = FontWeight.Medium)
                    val outroStatus = if (durationKnown) {
                        "距结尾 ${formatTime(outroSec.toDouble())} · 触发位置 " +
                            formatTime((duration - outroSec).coerceAtLeast(0.0))
                    } else {
                        "距结尾 ${formatTime(outroSec.toDouble())} · 触发位置未知"
                    }
                    Text(
                        if (outroEnabled) "已开启 · $outroStatus" else "未开启 · 预设 $outroStatus",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (outroEnabled) Color(0xFF9CF1F0) else Color.White.copy(alpha = 0.68f),
                    )
                }
                Switch(
                    checked = outroEnabled,
                    onCheckedChange = { checked ->
                        mode = SkipMarkerMode.OUTRO
                        if (checked && outroSec <= 0) onOutroSecChange(90)
                        onOutroEnabledChange(checked)
                    },
                )
            }
        }
        Spacer(Modifier.height(8.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PanelFilterChip(
                selected = mode == SkipMarkerMode.INTRO,
                onClick = { mode = SkipMarkerMode.INTRO },
                text = "设置片头",
            )
            PanelFilterChip(
                selected = mode == SkipMarkerMode.OUTRO,
                onClick = { mode = SkipMarkerMode.OUTRO },
                text = "设置片尾",
            )
        }
        Spacer(Modifier.height(6.dp))

        SkipPreviewCard(
            bitmap = previewBitmap,
            targetTimeSec = previewTargetSec,
            timeLabel = previewTimeLabel,
            localPreview = localPreview,
            loading = previewLoading,
            failed = previewFailed,
        )
        Spacer(Modifier.height(6.dp))

        Text(
            when (mode) {
                SkipMarkerMode.INTRO ->
                    "片头跳过时间点：${formatTime(sliderValue)}"
                SkipMarkerMode.OUTRO ->
                    if (durationKnown) {
                        "距结尾 ${formatTime(outroEffectiveSec.toDouble())} / " +
                            "触发位置 ${formatTime(sliderValue)}"
                    } else {
                        "距结尾 ${formatTime(outroSec.toDouble())} / 触发位置：时长未知"
                    }
            },
            color = Color(0xFF9CF1F0),
            style = MaterialTheme.typography.labelLarge,
        )
        Slider(
            value = sliderValue.toFloat(),
            onValueChange = { value ->
                if (mode == SkipMarkerMode.INTRO) {
                    onIntroSecChange(value.roundToInt().coerceIn(0, 600))
                } else if (durationKnown) {
                    // 片尾模式：滑块直接表示触发位置，内部换算为距结尾秒数。
                    val skip = (duration - value).roundToInt().coerceIn(0, 600)
                    onOutroSecChange(skip)
                } else {
                    onOutroSecChange(value.roundToInt().coerceIn(0, 600))
                }
            },
            valueRange = sliderMin.toFloat()..sliderMax.toFloat(),
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = Color.White.copy(alpha = 0.3f),
                activeTickColor = Color.Transparent,
                inactiveTickColor = Color.Transparent,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            when (mode) {
                SkipMarkerMode.INTRO ->
                    "拖动范围 00:00 – ${formatTime(introMax)}（最多 600 秒）"
                SkipMarkerMode.OUTRO ->
                    if (durationKnown) {
                        "拖动选择触发位置，距结尾最多提前 600 秒；到点自动切下一集或结束"
                    } else {
                        "视频总时长未知：拖动选择距结尾的秒数（最多 600 秒）"
                    }
            },
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.65f),
        )
        Spacer(Modifier.height(4.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PanelWideCapsule(
                text = "设为当前播放位置",
                onClick = {
                    if (mode == SkipMarkerMode.INTRO) {
                        onIntroSecChange(position.roundToInt().coerceIn(0, 600))
                    } else if (durationKnown) {
                        onOutroSecChange(
                            (duration - position).roundToInt().coerceIn(0, 600),
                        )
                    }
                },
                modifier = Modifier.weight(1f),
                enabled = mode == SkipMarkerMode.INTRO || durationKnown,
                minHeight = 48.dp,
                fontSize = 13.sp,
            )
            PanelWideCapsule(
                text = "清除全部",
                onClick = onDisableAll,
                modifier = Modifier.weight(1f),
                minHeight = 48.dp,
                fontSize = 13.sp,
            )
        }
        Text(
            "开启后：片头在起播时自动跳到设定时间；片尾在到达触发位置时按播放模式切下一集，无法继续时停在结尾并提示。每个视频每轮播放仅自动触发一次。",
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.65f),
        )
    }
}

@Composable
private fun SkipPreviewCard(
    bitmap: Bitmap?,
    targetTimeSec: Double?,
    timeLabel: String,
    localPreview: Boolean,
    loading: Boolean,
    failed: Boolean,
) {
    val palette = rememberLiquidGlassPalette(player = true)
    val shape = RoundedCornerShape(16.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .height(124.dp)
            .liquidGlassSurface(
                shape = shape,
                palette = palette,
                darkTint = Color(0xFF070B0B).copy(alpha = 0.90f),
                borderWidth = 1.dp,
            ),
        contentAlignment = Alignment.Center,
    ) {
        when {
            bitmap != null -> Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "跳过时间点预览图",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
            !localPreview -> PreviewPlaceholder(
                title = "非本地视频不支持缩略图预览",
                subtitle = "仍可拖动设置跳过时间点",
            )
            targetTimeSec == null -> PreviewPlaceholder(
                title = "时长未知，无法定位预览画面",
                subtitle = "仍可设置距结尾的跳过秒数",
            )
            loading -> PreviewPlaceholder(
                title = "正在提取预览…",
                subtitle = "本地视频帧异步加载",
            )
            failed -> PreviewPlaceholder(
                title = "预览提取失败",
                subtitle = "仍可正常设置跳过时间点",
            )
            else -> PreviewPlaceholder(
                title = "正在准备预览…",
                subtitle = "稍候显示目标画面",
            )
        }
        Box(
            Modifier
                .align(Alignment.BottomEnd)
                .padding(6.dp)
                .liquidGlassSurface(
                    shape = RoundedCornerShape(50),
                    palette = palette,
                    darkTint = Color(0xFF0E121A).copy(alpha = 0.82f),
                    borderWidth = 1.dp,
                )
                .padding(horizontal = 8.dp, vertical = 3.dp),
        ) {
            Text(
                timeLabel,
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@Composable
private fun PreviewPlaceholder(title: String, subtitle: String) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier.padding(horizontal = 16.dp),
    ) {
        Text(
            title,
            color = Color.White,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            subtitle,
            color = Color.White.copy(alpha = 0.62f),
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

private fun isLocalPreviewUrl(url: String): Boolean {
    if (url.isBlank()) return false
    val scheme = runCatching { Uri.parse(url).scheme?.lowercase() }.getOrNull()
    return scheme == "content" || scheme == "file" ||
        (scheme == null && File(url).isAbsolute)
}

/** 本地视频拖动预览帧加载器：IO 线程 + MediaMetadataRetriever + LruCache。 */
private class SkipPreviewLoader(context: Context) {
    private val appContext = context.applicationContext
    private val cache = object : LruCache<String, Bitmap>(12 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = max(1, value.byteCount / 1024)
    }
    // [2027-01-01 优化 11] 串行化阻塞的 MediaMetadataRetriever 取帧，避免快速拖动并发解码
    private val loadMutex = Mutex()

    fun cached(url: String, positionSec: Double): Bitmap? = cache.get(cacheKey(url, positionSec))

    fun clear() {
        cache.evictAll()
    }

    suspend fun load(url: String, positionSec: Double): Bitmap? = withContext(Dispatchers.IO) {
        val key = cacheKey(url, positionSec)
        cache.get(key)?.let { return@withContext it }
        loadMutex.withLock {
            ensureActive()
            cache.get(key)?.let { return@withLock it }
            runCatching {
                val uri = Uri.parse(url)
                val retriever = MediaMetadataRetriever()
                try {
                    when (uri.scheme?.lowercase()) {
                        "content" -> retriever.setDataSource(appContext, uri)
                        "file" -> retriever.setDataSource(uri.path ?: url)
                        null -> retriever.setDataSource(url)
                        else -> return@withLock null
                    }
                    val timeUs = (positionSec.coerceAtLeast(0.0) * 1_000_000.0).toLong()
                    val raw = retriever.getFrameAtTime(
                        timeUs,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    ) ?: return@withLock null
                    val scaled = scaleDown(raw)
                    cache.put(key, scaled)
                    scaled
                } finally {
                    runCatching { retriever.release() }
                }
            }.getOrNull()
        }
    }

    private fun cacheKey(url: String, positionSec: Double): String =
        "$url@${(positionSec.coerceAtLeast(0.0) * 10.0).roundToLong()}"

    private fun scaleDown(src: Bitmap): Bitmap {
        val longEdge = max(src.width, src.height)
        if (longEdge <= 384) return src
        val scale = 384f / longEdge
        val w = (src.width * scale).roundToInt().coerceAtLeast(1)
        val h = (src.height * scale).roundToInt().coerceAtLeast(1)
        val out = Bitmap.createScaledBitmap(src, w, h, true)
        if (out !== src) src.recycle()
        return out
    }
}
