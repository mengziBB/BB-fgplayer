package com.bbfg.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bbfg.player.LsfgApp
import com.bbfg.player.data.HistoryEntry
import com.bbfg.player.player.PlayerRequest
import com.bbfg.player.ui.theme.BrandActionPill
import com.bbfg.player.ui.theme.BrandColors
import com.bbfg.player.ui.theme.contentSolidSurface
import com.bbfg.player.ui.theme.liquidGlassSurface
import com.bbfg.player.ui.theme.rememberLiquidGlassPalette
import com.bbfg.player.util.formatTime
import com.bbfg.player.webdav.LocalRepository
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    onPlay: (PlayerRequest) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val context = LocalContext.current
    val store = remember { (context.applicationContext as LsfgApp).settings }
    val scope = rememberCoroutineScope()
    var entries by remember { mutableStateOf(store.history()) }
    var query by remember { mutableStateOf("") }
    var confirmClear by remember { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    val palette = rememberLiquidGlassPalette()

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("播放历史", fontWeight = FontWeight.Bold) },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent,
                scrolledContainerColor = Color.Transparent,
            ),
            actions = {
                if (entries.isNotEmpty()) {
                    TextButton(onClick = { confirmClear = true }) { Text("清空") }
                }
            },
        )

        if (entries.isEmpty()) {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box(
                    Modifier.size(84.dp).clip(CircleShape).background(scheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.History,
                        contentDescription = null,
                        modifier = Modifier.size(40.dp),
                        tint = scheme.primary,
                    )
                }
                Spacer(Modifier.height(18.dp))
                Text(
                    "还没有播放记录",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "播放过的视频会按时间显示在这里",
                    color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(18.dp))
                BrandActionPill(
                    text = "去设置添加媒体源",
                    onClick = onOpenSettings,
                    containerColor = scheme.primary,
                    contentColor = scheme.onPrimary,
                )
            }
            return@Column
        }

        // 搜索栏属于功能层：保留液态玻璃材质
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp)
                .liquidGlassSurface(
                    shape = RoundedCornerShape(50),
                    palette = palette,
                    borderWidth = 1.dp,
                ),
            singleLine = true,
            shape = RoundedCornerShape(50),
            placeholder = { Text("搜索标题") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = scheme.primary) },
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent,
                disabledContainerColor = Color.Transparent,
                focusedBorderColor = palette.activeBase,
                unfocusedBorderColor = Color.Transparent,
                disabledBorderColor = Color.Transparent,
                focusedLeadingIconColor = palette.activeBase,
                unfocusedLeadingIconColor = palette.textSecondary,
                cursorColor = palette.activeBase,
            ),
        )

        val filtered = entries.filter {
            query.isBlank() || it.title.contains(query, ignoreCase = true)
        }
        if (filtered.isEmpty()) {
            Column(
                Modifier.fillMaxSize().padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box(
                    Modifier.size(64.dp).clip(CircleShape).background(scheme.surfaceContainerHigh),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.Search,
                        contentDescription = null,
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(28.dp),
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    "没有匹配的历史记录",
                    color = scheme.onSurfaceVariant,
                )
            }
            return@Column
        }

        val grouped = filtered.groupBy { dayLabel(it.updatedAt) }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 28.dp),
        ) {
            listOf("今天", "昨天", "更早").forEach { label ->
                val list = grouped[label] ?: return@forEach
                item(key = "header:$label") {
                    Row(
                        Modifier.padding(start = 20.dp, end = 16.dp, top = 14.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(6.dp).clip(CircleShape).background(scheme.primary))
                        Spacer(Modifier.size(7.dp))
                        Text(
                            label,
                            style = MaterialTheme.typography.labelLarge,
                            color = scheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.size(8.dp))
                        Text(
                            "${list.size} 条",
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }
                items(list, key = { it.url }) { entry ->
                    HistoryRow(
                        entry = entry,
                        onPlay = {
                            val resumePosition = if (
                                entry.duration > 0.0 &&
                                entry.position >= entry.duration - 5.0
                            ) {
                                0.0
                            } else {
                                entry.position
                            }
                            scope.launch {
                                val headers = store.headersForSourceKeyAsync(entry.sourceKey)
                                onPlay(
                                    PlayerRequest(
                                        title = entry.title,
                                        url = entry.url,
                                        headers = headers,
                                        subtitles = emptyList(),
                                        sourceKey = entry.sourceKey,
                                        startPosition = resumePosition,
                                    ),
                                )
                            }
                        },
                        onDelete = {
                            store.removeHistory(entry.url)
                            entries = store.history()
                        },
                    )
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("清空播放历史？") },
            text = { Text("将删除全部历史记录和续播进度，此操作无法撤销。") },
            confirmButton = {
                TextButton(onClick = {
                    store.clearHistory()
                    entries = emptyList()
                    confirmClear = false
                }) { Text("清空") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("取消") }
            },
        )
    }
}

private val historyDateFormat = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue(): SimpleDateFormat =
        SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())
}

@Composable
private fun HistoryRow(
    entry: HistoryEntry,
    onPlay: () -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    var folderName by remember(entry.url) { mutableStateOf<String?>(null) }
    LaunchedEffect(entry.url) {
        folderName = LocalRepository.findFolderNameForVideo(context, entry.url)
    }
    val percent = if (entry.duration > 0) {
        (entry.position / entry.duration * 100).toInt().coerceIn(0, 100)
    } else {
        0
    }
    // [2027-01-01 优化 05] 复用 ThreadLocal 日期格式器，避免每行/每次重组新建
    val date = (historyDateFormat.get() ?: SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()))
        .format(Date(entry.updatedAt))
    val palette = rememberLiquidGlassPalette()
    val detail = buildString {
        if (entry.duration > 0) {
            append("${formatTime(entry.position)} / ${formatTime(entry.duration)}")
            append(" · $percent%")
        } else {
            append("未记录进度")
        }
        append(" · $date")
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .contentSolidSurface(shape = RoundedCornerShape(18.dp), palette = palette)
            .clickable(onClick = onPlay),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(BrandColors.PlayGradient)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(26.dp),
                )
            }
            Spacer(Modifier.size(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    entry.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                folderName?.let { folder ->
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "目录：$folder",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    detail,
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (entry.duration > 0) {
                    Spacer(Modifier.height(6.dp))
                    androidx.compose.material3.LinearProgressIndicator(
                        progress = { (entry.position / entry.duration).toFloat().coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp)),
                        color = scheme.primary,
                        trackColor = scheme.surfaceVariant,
                    )
                }
            }
            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Filled.Delete,
                    contentDescription = "删除记录",
                    tint = scheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun dayLabel(timestamp: Long): String {
    val cal = Calendar.getInstance()
    cal.set(Calendar.HOUR_OF_DAY, 0)
    cal.set(Calendar.MINUTE, 0)
    cal.set(Calendar.SECOND, 0)
    cal.set(Calendar.MILLISECOND, 0)
    val today = cal.timeInMillis
    val yesterday = today - 24L * 60L * 60L * 1000L
    return when {
        timestamp >= today -> "今天"
        timestamp >= yesterday -> "昨天"
        else -> "更早"
    }
}
