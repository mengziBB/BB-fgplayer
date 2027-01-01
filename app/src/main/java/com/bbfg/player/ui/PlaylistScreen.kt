package com.bbfg.player.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import com.bbfg.player.data.PlaybackMode
import com.bbfg.player.data.Playlist
import com.bbfg.player.data.PlaylistItem
import com.bbfg.player.data.SettingsStore
import com.bbfg.player.player.PlayerRequest
import com.bbfg.player.ui.theme.BrandActionPill
import com.bbfg.player.ui.theme.BrandColors
import com.bbfg.player.ui.theme.contentSolidSurface
import com.bbfg.player.ui.theme.rememberLiquidGlassPalette
import com.bbfg.player.util.formatSize
import com.bbfg.player.util.formatTime
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PlaylistScreen(onPlay: (PlayerRequest) -> Unit) {
    val context = LocalContext.current
    val windowLayout = rememberWindowLayout()
    val store = remember { (context.applicationContext as LsfgApp).settings }
    var playlists by remember { mutableStateOf(store.playlists()) }
    var selectedId by remember { mutableStateOf(playlists.firstOrNull()?.id ?: SettingsStore.DEFAULT_PLAYLIST_ID) }
    var menuExpanded by remember { mutableStateOf(false) }
    var showCreate by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<Playlist?>(null) }
    var deleteTarget by remember { mutableStateOf<Playlist?>(null) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var multiSelectMode by remember { mutableStateOf(false) }
    var selectedUrls by remember { mutableStateOf(setOf<String>()) }

    fun reload(preferId: String? = selectedId) {
        val fresh = store.playlists()
        playlists = fresh
        if (fresh.none { it.id == preferId }) {
            selectedId = fresh.firstOrNull()?.id ?: SettingsStore.DEFAULT_PLAYLIST_ID
        } else if (preferId != null) {
            selectedId = preferId
        }
    }

    val selected = playlists.firstOrNull { it.id == selectedId } ?: playlists.firstOrNull()
    LaunchedEffect(Unit) { reload() }
    // 从播放器返回或切到本页时刷新（列表可能被播放器侧删除）
    LaunchedEffect(selectedId) {
        multiSelectMode = false
        selectedUrls = emptySet()
        if (playlists.none { it.id == selectedId }) {
            reload(null)
        }
    }

    val scope = rememberCoroutineScope()
    fun launchPlay(item: PlaylistItem, playlistId: String) {
        scope.launch {
            val headers = store.headersForSourceKeyAsync(item.sourceKey)
            onPlay(
                PlayerRequest(
                    title = item.title,
                    url = item.url,
                    headers = headers,
                    subtitles = emptyList(),
                    sourceKey = item.sourceKey,
                    playlistId = playlistId,
                ),
            )
        }
    }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Text(
                    if (multiSelectMode) "已选 ${selectedUrls.size} 项" else "播放列表",
                    fontWeight = FontWeight.Bold,
                )
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent,
                scrolledContainerColor = Color.Transparent,
            ),
            actions = {
                if (multiSelectMode) {
                    val allUrls = selected?.items?.map { it.url }?.toSet().orEmpty()
                    val allSelected = allUrls.isNotEmpty() && selectedUrls.size == allUrls.size
                    // [2026-12-29 手机适配] 窄屏收紧多选操作按钮内边距并精简文案
                    TextButton(
                        enabled = allUrls.isNotEmpty(),
                        onClick = { selectedUrls = if (allSelected) emptySet() else allUrls },
                        contentPadding = PaddingValues(
                            horizontal = if (windowLayout.isCompactWidth) 6.dp else 12.dp,
                        ),
                    ) {
                        Text(
                            if (allSelected) {
                                if (windowLayout.isCompactWidth) "取消" else "取消全选"
                            } else {
                                "全选"
                            },
                        )
                    }
                    TextButton(
                        enabled = selectedUrls.isNotEmpty() && selected != null,
                        contentPadding = PaddingValues(
                            horizontal = if (windowLayout.isCompactWidth) 6.dp else 12.dp,
                        ),
                        onClick = {
                            val target = selected ?: return@TextButton
                            val count = selectedUrls.size
                            // [2027-01-01 优化 06] 批量移除单次事务写入，避免 N 次全量 JSON 序列化
                            store.removeFromPlaylist(target.id, selectedUrls)
                            selectedUrls = emptySet()
                            multiSelectMode = false
                            reload(target.id)
                            Toast.makeText(context, "已从「${target.name}」移出 $count 项", Toast.LENGTH_SHORT).show()
                        },
                    ) {
                        Text(
                            if (windowLayout.isCompactWidth) "移出" else "批量移出",
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    IconButton(onClick = {
                        multiSelectMode = false
                        selectedUrls = emptySet()
                    }) {
                        Icon(Icons.Filled.Close, contentDescription = "退出多选")
                    }
                } else {
                    IconButton(
                        onClick = {
                            multiSelectMode = true
                            selectedUrls = emptySet()
                        },
                        enabled = selected != null && selected.items.isNotEmpty(),
                    ) {
                        Icon(Icons.Filled.Checklist, contentDescription = "多选")
                    }
                    IconButton(onClick = { showCreate = true }) {
                        Icon(Icons.Filled.Add, contentDescription = "新建播放列表")
                    }
                    IconButton(onClick = { renameTarget = selected }, enabled = selected != null) {
                        Icon(Icons.Filled.DriveFileRenameOutline, contentDescription = "重命名播放列表")
                    }
                    IconButton(onClick = { deleteTarget = selected }, enabled = selected != null) {
                        Icon(Icons.Filled.Delete, contentDescription = "删除播放列表")
                    }
                }
            },
        )

        if (selected == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("暂无播放列表，点击右上角 + 新建", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            return@Column
        }

        val scheme = MaterialTheme.colorScheme
        val palette = rememberLiquidGlassPalette()
        // 当前播放列表切换（内容层实色胶囊，去玻璃化）
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f)) {
                Row(
                    Modifier
                        .contentSolidSurface(shape = RoundedCornerShape(50), palette = palette)
                        .clickable { menuExpanded = true }
                        .padding(start = 14.dp, end = 8.dp, top = 9.dp, bottom = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Filled.QueueMusic,
                        contentDescription = null,
                        tint = palette.activeBase,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.size(8.dp))
                    Text(
                        selected.name,
                        color = palette.textPrimary,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Icon(
                        Icons.Filled.ArrowDropDown,
                        contentDescription = "切换播放列表",
                        tint = palette.textSecondary,
                    )
                }
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    playlists.forEach { p ->
                        DropdownMenuItem(
                            text = { Text("${p.name}（${p.items.size}）") },
                            onClick = {
                                selectedId = p.id
                                menuExpanded = false
                            },
                        )
                    }
                }
            }
            Spacer(Modifier.size(8.dp))
            Text(
                "${selected.items.size} 个视频",
                style = MaterialTheme.typography.labelLarge,
                color = scheme.onSurfaceVariant,
                fontWeight = FontWeight.Medium,
            )
        }

        // 列表工具栏：柔和胶囊操作；[2026-12-29 手机适配] 改用 FlowRow，窄屏自动换行不溢出
        FlowRow(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(if (windowLayout.isCompactWidth) 6.dp else 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            BrandActionPill(
                text = "顺序播放",
                icon = Icons.Filled.Sort,
                enabled = selected.items.isNotEmpty(),
                onClick = {
                    val first = selected.items.firstOrNull()
                    if (first != null) {
                        store.setPlaybackMode(PlaybackMode.SEQUENTIAL)
                        launchPlay(first, selected.id)
                    }
                },
                containerColor = scheme.primary,
                contentColor = scheme.onPrimary,
            )
            BrandActionPill(
                text = "随机播放",
                icon = Icons.Filled.Shuffle,
                enabled = selected.items.isNotEmpty(),
                onClick = {
                    val pick = selected.items.randomOrNull()
                    if (pick != null) {
                        store.setPlaybackMode(PlaybackMode.SHUFFLE)
                        launchPlay(pick, selected.id)
                    }
                },
            )
            BrandActionPill(
                text = "清空",
                icon = Icons.Filled.DeleteSweep,
                enabled = selected.items.isNotEmpty(),
                onClick = { showClearConfirm = true },
                contentColor = scheme.tertiary,
            )
        }

        if (selected.items.isEmpty()) {
            Column(
                Modifier.fillMaxSize().padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box(
                    Modifier.size(84.dp).clip(CircleShape).background(scheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.QueueMusic,
                        contentDescription = null,
                        tint = scheme.primary,
                        modifier = Modifier.size(40.dp),
                    )
                }
                Spacer(Modifier.size(16.dp))
                Text(
                    "播放列表为空",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.size(6.dp))
                Text(
                    "可在媒体库使用多选批量加入，或长按本地视频选择「加入播放列表」。",
                    color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 28.dp),
            ) {
                itemsIndexed(selected.items, key = { _, item -> item.url }) { index, item ->
                    val checked = item.url in selectedUrls
                    val toggleSelect = {
                        selectedUrls = if (checked) selectedUrls - item.url else selectedUrls + item.url
                    }
                    val sub = listOfNotNull(
                        item.sourceKey.takeIf { it.isNotBlank() }?.let { "来源：$it" },
                        formatSize(item.size).ifBlank { null },
                        if (item.durationMs > 0L) formatTime(item.durationMs / 1000.0) else null,
                    ).joinToString(" · ")
                    val itemShape = RoundedCornerShape(18.dp)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .contentSolidSurface(shape = itemShape, palette = palette)
                            .then(
                                if (multiSelectMode && checked) {
                                    Modifier.border(
                                        1.dp,
                                        palette.activeBase.copy(alpha = 0.75f),
                                        itemShape,
                                    )
                                } else {
                                    Modifier
                                },
                            )
                            .clickable {
                                if (multiSelectMode) {
                                    toggleSelect()
                                } else {
                                    launchPlay(item, selected.id)
                                }
                            },
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (multiSelectMode) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { toggleSelect() },
                                )
                                Spacer(Modifier.size(6.dp))
                            } else {
                                Box(
                                    Modifier
                                        .size(42.dp)
                                        .clip(CircleShape)
                                        .background(Brush.linearGradient(BrandColors.PlayGradient)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        Icons.Filled.PlayArrow,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                                Spacer(Modifier.size(10.dp))
                            }
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "${index + 1}. ${item.title}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (sub.isNotBlank()) {
                                    Spacer(Modifier.size(2.dp))
                                    Text(
                                        sub,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            if (!multiSelectMode) {
                                IconButton(
                                    onClick = {
                                        store.removeFromPlaylist(selected.id, item.url)
                                        reload(selected.id)
                                        Toast.makeText(context, "已从「${selected.name}」移出", Toast.LENGTH_SHORT).show()
                                    },
                                ) {
                                    Icon(
                                        Icons.Filled.Delete,
                                        contentDescription = "移出播放列表",
                                        tint = scheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreate) {
        PlaylistNameDialog(
            title = "新建播放列表",
            initial = "",
            confirmLabel = "创建",
            onDismiss = { showCreate = false },
            onConfirm = { name ->
                val created = store.createPlaylist(name)
                showCreate = false
                reload(created.id)
                Toast.makeText(context, "已创建「${created.name}」", Toast.LENGTH_SHORT).show()
            },
        )
    }

    renameTarget?.let { target ->
        PlaylistNameDialog(
            title = "重命名播放列表",
            initial = target.name,
            confirmLabel = "保存",
            onDismiss = { renameTarget = null },
            onConfirm = { name ->
                store.renamePlaylist(target.id, name)
                renameTarget = null
                reload(target.id)
                Toast.makeText(context, "已重命名为「$name」", Toast.LENGTH_SHORT).show()
            },
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("删除播放列表？") },
            text = {
                Text(
                    if (playlists.size <= 1) {
                        "删除「${target.name}」后将保留一个空的「${SettingsStore.DEFAULT_PLAYLIST_NAME}」。"
                    } else {
                        "将删除播放列表「${target.name}」及其中的 ${target.items.size} 个条目（不会删除本地视频文件）。"
                    },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        store.deletePlaylist(target.id)
                        deleteTarget = null
                        reload(null)
                        Toast.makeText(context, "已删除播放列表", Toast.LENGTH_SHORT).show()
                    },
                ) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("取消") }
            },
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("清空播放列表？") },
            text = { Text("将移除「${selected?.name.orEmpty()}」中的全部 ${selected?.items?.size ?: 0} 个条目（不会删除本地视频文件）。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        selected?.let { store.clearPlaylist(it.id) }
                        showClearConfirm = false
                        reload(selected?.id)
                        Toast.makeText(context, "已清空播放列表", Toast.LENGTH_SHORT).show()
                    },
                ) { Text("清空") }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun PlaylistNameDialog(
    title: String,
    initial: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                label = { Text("播放列表名称") },
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = { onConfirm(name.trim()) },
            ) { Text(confirmLabel) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}
