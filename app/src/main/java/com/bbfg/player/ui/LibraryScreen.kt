package com.bbfg.player.ui

import android.app.Activity
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SortByAlpha
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.bbfg.player.LsfgApp
import com.bbfg.player.data.HistoryEntry
import com.bbfg.player.data.MediaEntry
import com.bbfg.player.data.PlaybackMode
import com.bbfg.player.data.Playlist
import com.bbfg.player.data.PlaylistItem
import com.bbfg.player.data.SettingsStore
import com.bbfg.player.player.PlayerRequest
import com.bbfg.player.util.fileExt
import com.bbfg.player.util.findSubtitlesFor
import com.bbfg.player.util.formatSize
import com.bbfg.player.util.formatTime
import com.bbfg.player.util.isAudioFile
import com.bbfg.player.util.isPlayableMedia
import com.bbfg.player.util.isVideoFile
import com.bbfg.player.webdav.LocalRepository
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LibraryScreen(
    onPlay: (PlayerRequest) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val context = LocalContext.current
    val vm: LibraryViewModel = viewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    var showUrlDialog by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var pendingExcludeFolder by remember { mutableStateOf<MediaEntry?>(null) }
    val store = remember { (context.applicationContext as LsfgApp).settings }
    var history by remember { mutableStateOf(store.history()) }
    // [T03] 整机视频根视图：按文件夹（默认）/ 所有视频（扁平列表，带时长）
    val atFolderRoot = state.isLocal && state.currentUrl == LocalRepository.DEVICE_VIDEOS_URI
    val atAllVideosRoot = state.isLocal && state.currentUrl == LocalRepository.DEVICE_VIDEOS_ALL_URI
    val atDeviceVideoRoot = atFolderRoot || atAllVideosRoot
    val inAllVideos = atAllVideosRoot
    var playlists by remember { mutableStateOf(store.playlists()) }
    var addTargetId by remember { mutableStateOf(SettingsStore.DEFAULT_PLAYLIST_ID) }
    var showPlaylistTargets by remember { mutableStateOf(false) }
    // [T04] 本地视频长按操作菜单 / 详情 / 加入播放列表（已按需求移除删除文件功能）
    var actionEntry by remember { mutableStateOf<MediaEntry?>(null) }
    var detailEntry by remember { mutableStateOf<MediaEntry?>(null) }
    var addToPlaylistEntry by remember { mutableStateOf<MediaEntry?>(null) }
    // [2026-12-28] 媒体库多选模式：支持多选多个文件夹或多选多个视频文件批量加入播放列表
    val scope = rememberCoroutineScope()
    var multiSelectMode by remember { mutableStateOf(false) }
    var selectedUrls by remember { mutableStateOf(setOf<String>()) }
    var showBatchAddDialog by remember { mutableStateOf(false) }
    var batchAdding by remember { mutableStateOf(false) }

    fun toggleSelect(entry: MediaEntry) {
        selectedUrls = if (entry.url in selectedUrls) {
            selectedUrls - entry.url
        } else {
            selectedUrls + entry.url
        }
    }

    fun exitMultiSelect() {
        multiSelectMode = false
        selectedUrls = emptySet()
    }

    fun longPressAction(entry: MediaEntry) {
        if (atFolderRoot && entry.isDeviceVideoFolder()) {
            pendingExcludeFolder = entry
        } else if (!entry.isDirectory && state.isLocal && entry.url.startsWith("content://")) {
            actionEntry = entry
        }
    }

    LaunchedEffect(Unit) {
        val keys = store.connections().map { "w:${it.id}" } +
            store.localRoots().map { "l:${it.id}" }
        if (keys != state.sources.map { it.key }) {
            vm.loadSources()
        }
        vm.syncExcludedFolders()
    }
    LaunchedEffect(state.currentUrl) {
        history = store.history()
        exitMultiSelect()
    }

    LaunchedEffect(state.scrollIndex, state.currentUrl) {
        if (state.scrollIndex > 0) listState.scrollToItem(state.scrollIndex)
    }
    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemIndex }.collect { vm.onScroll(it) }
    }

    BackHandler {
        if (multiSelectMode) {
            exitMultiSelect()
        } else if (!vm.goBack()) {
            (context as? Activity)?.finish()
        }
    }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(if (multiSelectMode) "已选 ${selectedUrls.size} 项" else "媒体库") },
            actions = {
                if (multiSelectMode) {
                    val allUrls = state.entries.map { it.url }.toSet()
                    val allSelected = allUrls.isNotEmpty() && selectedUrls.size == allUrls.size
                    TextButton(
                        enabled = allUrls.isNotEmpty() && !batchAdding,
                        onClick = { selectedUrls = if (allSelected) emptySet() else allUrls },
                    ) { Text(if (allSelected) "取消全选" else "全选") }
                    TextButton(
                        enabled = selectedUrls.isNotEmpty() && !batchAdding,
                        onClick = {
                            playlists = store.playlists()
                            showBatchAddDialog = true
                        },
                    ) { Text("加入列表") }
                    IconButton(enabled = !batchAdding, onClick = { exitMultiSelect() }) {
                        Icon(Icons.Filled.Close, contentDescription = "退出多选")
                    }
                } else {
                    IconButton(
                        enabled = state.entries.isNotEmpty(),
                        onClick = {
                            multiSelectMode = true
                            selectedUrls = emptySet()
                        },
                    ) {
                        Icon(Icons.Filled.Checklist, contentDescription = "多选")
                    }
                    IconButton(onClick = { showUrlDialog = true }) {
                        Icon(Icons.Filled.Link, contentDescription = "播放网络链接")
                    }
                    Box {
                        IconButton(onClick = { showSortMenu = true }) {
                            Icon(
                                if (state.sortMode == "name") Icons.Filled.SortByAlpha
                                else Icons.Filled.ArrowUpward,
                                contentDescription = "排序",
                            )
                        }
                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false },
                        ) {
                            listOf(
                                "name" to "按名称",
                                "time" to "按修改时间",
                                "size" to "按大小",
                            ).forEach { (mode, label) ->
                                DropdownMenuItem(
                                    text = { Text(label) },
                                    onClick = {
                                        vm.setSortMode(mode)
                                        showSortMenu = false
                                    },
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(if (state.sortAsc) "切换为降序" else "切换为升序") },
                                onClick = {
                                    vm.toggleSort()
                                    showSortMenu = false
                                },
                            )
                        }
                    }
                    // [PATCH-07] 切换缩略图网格 / 列表模式（默认缩略图模式）
                    IconButton(onClick = { vm.toggleGridMode() }) {
                        Icon(
                            if (state.gridMode) Icons.Filled.ViewList else Icons.Filled.GridView,
                            contentDescription = if (state.gridMode) "切换为列表模式" else "切换为缩略图模式",
                        )
                    }
                    IconButton(onClick = { vm.refresh() }) {
                        Icon(Icons.Filled.Refresh, contentDescription = "刷新")
                    }
                }
            },
        )

        if (state.sources.isEmpty()) {
            EmptySources(onOpenSettings) { showUrlDialog = true }
            return@Column
        }

        SourceSelector(state) { vm.selectSource(it) }

        // [T03] 整机视频根视图切换条：按文件夹（默认）/ 所有视频
        if (atDeviceVideoRoot) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 2.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(
                        selected = atFolderRoot,
                        onClick = { vm.switchDeviceVideoMode(false) },
                        label = { Text("按文件夹") },
                    )
                    Spacer(Modifier.size(8.dp))
                    FilterChip(
                        selected = atAllVideosRoot,
                        onClick = { vm.switchDeviceVideoMode(true) },
                        label = { Text("所有视频") },
                    )
                }
                if (inAllVideos) {
                    FlowRow(
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box {
                            val targetName = playlistTargetName(playlists, addTargetId)
                            TextButton(onClick = { showPlaylistTargets = true }) {
                                Text("目标列表：$targetName ▾")
                            }
                            DropdownMenu(
                                expanded = showPlaylistTargets,
                                onDismissRequest = { showPlaylistTargets = false },
                            ) {
                                playlists.forEach { p ->
                                    DropdownMenuItem(
                                        text = { Text(p.name) },
                                        onClick = {
                                            addTargetId = p.id
                                            showPlaylistTargets = false
                                        },
                                    )
                                }
                            }
                        }
                        TextButton(
                            onClick = {
                                val items = state.entries
                                    .filter { !it.isDirectory }
                                    .map { e ->
                                        PlaylistItem(
                                            title = e.name,
                                            url = e.url,
                                            sourceKey = state.selectedKey.orEmpty(),
                                            size = e.size,
                                            lastModified = e.lastModified,
                                            durationMs = e.durationMs,
                                        )
                                    }
                                if (items.isEmpty()) {
                                    Toast.makeText(context, "当前没有可加入的视频", Toast.LENGTH_SHORT).show()
                                } else {
                                    val targetBefore = playlistTargetName(playlists, addTargetId)
                                    store.addToPlaylist(addTargetId, items)
                                    playlists = store.playlists()
                                    val targetName = playlistTargetName(playlists, addTargetId)
                                    Toast.makeText(
                                        context,
                                        "已加入 ${items.size} 个视频到「$targetName」",
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                    if (targetBefore != targetName) showPlaylistTargets = false
                                }
                            },
                        ) { Text("全部加入播放列表") }
                        TextButton(
                            enabled = state.entries.any { !it.isDirectory },
                            onClick = {
                                val pick = state.entries.filter { !it.isDirectory }.randomOrNull()
                                if (pick == null) {
                                    Toast.makeText(context, "当前没有可播放的视频", Toast.LENGTH_SHORT).show()
                                } else {
                                    store.setPlaybackMode(PlaybackMode.SHUFFLE)
                                    onPlay(
                                        PlayerRequest(
                                            title = pick.name,
                                            url = pick.url,
                                            headers = vm.headersForCurrent(),
                                            subtitles = findSubtitlesFor(pick, state.rawEntries),
                                            sourceKey = state.selectedKey.orEmpty(),
                                            fromAllVideos = true,
                                        ),
                                    )
                                }
                            },
                        ) { Text("随机播放全部") }
                    }
                }
            }
        }

        OutlinedTextField(
            value = state.query,
            onValueChange = { vm.setQuery(it) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            singleLine = true,
            placeholder = { Text("在当前目录搜索") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = {}),
        )

        if (state.crumbTitles.isNotEmpty()) {
            Text(
                text = state.crumbTitles.joinToString(" / "),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }

        val resumable = history
            .filter { it.position > 5.0 && (it.duration <= 0.0 || it.position < it.duration - 5.0) }
            .take(3)
        if (
            resumable.isNotEmpty() &&
            state.crumbTitles.size <= 1 &&
            state.query.isBlank()
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
                Text(
                    "继续观看",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 4.dp, bottom = 4.dp),
                )
                resumable.forEach { h ->
                    ListItem(
                        headlineContent = {
                            Text(h.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        },
                        supportingContent = {
                            val detail = if (h.duration > 0) {
                                "${formatTime(h.position)} / ${formatTime(h.duration)}"
                            } else {
                                "继续播放"
                            }
                            Text(detail)
                        },
                        leadingContent = {
                            Icon(
                                Icons.Filled.PlayArrow,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        },
                        colors = ListItemDefaults.colors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onPlay(
                                    PlayerRequest(
                                        title = h.title,
                                        url = h.url,
                                        headers = store.headersForSourceKey(h.sourceKey),
                                        subtitles = emptyList(),
                                        sourceKey = h.sourceKey,
                                        startPosition = h.position,
                                    ),
                                )
                            },
                    )
                }
            }
        }

        if (state.error != null && state.entries.isNotEmpty()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.errorContainer)
                    .padding(start = 16.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    state.error.orEmpty(),
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { vm.refresh() }) { Text("重试") }
            }
        }

        Box(Modifier.fillMaxSize()) {
            when {
                state.loading && state.entries.isEmpty() -> Box(
                    Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
                state.error != null && state.entries.isEmpty() ->
                    ErrorState(state.error!!) { vm.refresh() }
                state.entries.isEmpty() -> Box(
                    Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (state.query.isNotBlank()) "没有匹配项" else "此目录为空",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                state.gridMode -> {
                    val gridState = rememberLazyGridState()
                    val onEntryClick: (MediaEntry) -> Unit = { entry ->
                        if (multiSelectMode) {
                            toggleSelect(entry)
                        } else if (entry.isDirectory) {
                            vm.openDirectory(entry)
                        } else if (isPlayableMedia(entry.name)) {
                            onPlay(
                                PlayerRequest(
                                    title = entry.name,
                                    url = entry.url,
                                    headers = vm.headersForCurrent(),
                                    subtitles = findSubtitlesFor(entry, state.rawEntries),
                                    sourceKey = state.selectedKey ?: "",
                                    fromAllVideos = inAllVideos,
                                ),
                            )
                        }
                    }
                    // [PATCH-07] 默认缩略图网格模式（文件夹紧凑卡片 + 视频 1:1 毛玻璃预览图）
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 150.dp),
                        state = gridState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        gridItems(state.entries, key = { it.url }) { entry ->
                            MediaGridCard(
                                entry = entry,
                                history = history,
                                multiSelectMode = multiSelectMode,
                                selected = entry.url in selectedUrls,
                                onClick = { onEntryClick(entry) },
                                onLongClick = if (multiSelectMode) {
                                    null
                                } else if (
                                    (atFolderRoot && entry.isDeviceVideoFolder()) ||
                                    (!entry.isDirectory && state.isLocal && entry.url.startsWith("content://"))
                                ) {
                                    { longPressAction(entry) }
                                } else {
                                    null
                                },
                            )
                        }
                    }
                }
                else -> {
                    val currentDirLabel = state.crumbTitles.joinToString(" / ").takeIf { it.isNotBlank() }
                    LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                        items(state.entries, key = { it.url }) { entry ->
                            MediaRow(
                                entry = entry,
                                fallbackLocation = currentDirLabel,
                                resolveFolderFromUri = inAllVideos,
                                multiSelectMode = multiSelectMode,
                                selected = entry.url in selectedUrls,
                                onClick = {
                                    if (multiSelectMode) {
                                        toggleSelect(entry)
                                    } else if (entry.isDirectory) {
                                        vm.openDirectory(entry)
                                    } else if (isPlayableMedia(entry.name)) {
                                        onPlay(
                                            PlayerRequest(
                                                title = entry.name,
                                                url = entry.url,
                                                headers = vm.headersForCurrent(),
                                                subtitles = findSubtitlesFor(entry, state.rawEntries),
                                                sourceKey = state.selectedKey ?: "",
                                                fromAllVideos = inAllVideos,
                                            ),
                                        )
                                    }
                                },
                                onLongClick = if (multiSelectMode) {
                                    null
                                } else if (
                                    (atFolderRoot && entry.isDeviceVideoFolder()) ||
                                    (!entry.isDirectory && state.isLocal && entry.url.startsWith("content://"))
                                ) {
                                    { longPressAction(entry) }
                                } else {
                                    null
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showUrlDialog) {
        UrlPlayDialog(
            onDismiss = { showUrlDialog = false },
            onPlay = { url ->
                showUrlDialog = false
                onPlay(
                    PlayerRequest(
                        title = titleFromUrl(url),
                        url = url,
                        headers = emptyMap(),
                        subtitles = emptyList(),
                    ),
                )
            },
        )
    }

    // [PATCH-13] 长按排除前先确认：仅点击「是」才隐藏文件夹
    pendingExcludeFolder?.let { entry ->
        val folderName = entry.name
            .replace(Regex("""\s*\(\d+\)$"""), "")
            .trim()
            .ifBlank { entry.name }
        AlertDialog(
            onDismissRequest = { pendingExcludeFolder = null },
            title = { Text("不在媒体库中显示此文件夹？") },
            text = {
                Text(
                    "是否不在媒体库中显示「$folderName」？\n\n" +
                        "点击「是」后将隐藏该文件夹，之后可在 设置 → 已排除的文件夹目录 中还原。",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingExcludeFolder = null
                        val excludedName = vm.excludeDeviceVideoFolder(entry)
                        if (excludedName != null) {
                            Toast.makeText(
                                context,
                                "已排除「$excludedName」，可在设置 → 已排除的文件夹目录中还原",
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    },
                ) { Text("是") }
            },
            dismissButton = {
                TextButton(onClick = { pendingExcludeFolder = null }) { Text("否") }
            },
        )
    }

    // [T04] 本地视频长按操作菜单：加入播放列表 / 查看详情（已移除删除文件功能，避免误删）
    actionEntry?.let { entry ->
        AlertDialog(
            onDismissRequest = { actionEntry = null },
            title = { Text(entry.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = {
                Column {
                    TextButton(
                        onClick = {
                            actionEntry = null
                            addToPlaylistEntry = entry
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("加入播放列表") }
                    TextButton(
                        onClick = {
                            actionEntry = null
                            detailEntry = entry
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("查看详情") }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { actionEntry = null }) { Text("取消") }
            },
        )
    }

    if (showBatchAddDialog) {
        val currentLists = store.playlists()
        val chosenEntries = state.entries.filter { it.url in selectedUrls }
        val folderCount = chosenEntries.count { it.isDirectory }
        val fileCount = chosenEntries.count { !it.isDirectory }
        AlertDialog(
            onDismissRequest = { if (!batchAdding) showBatchAddDialog = false },
            title = { Text("批量加入播放列表") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        "已选 ${chosenEntries.size} 项（${fileCount} 个文件，${folderCount} 个目录），请选择目标播放列表：",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (batchAdding) {
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                    currentLists.forEach { p ->
                        TextButton(
                            enabled = !batchAdding,
                            onClick = {
                                val srcKey = state.selectedKey.orEmpty()
                                val localRoot = store.localRoots().firstOrNull { "l:${it.id}" == srcKey }
                                batchAdding = true
                                scope.launch {
                                    val collected = mutableListOf<PlaylistItem>()
                                    chosenEntries.forEach { e ->
                                        if (!e.isDirectory) {
                                            if (isPlayableMedia(e.name)) {
                                                collected += PlaylistItem(
                                                    title = e.name,
                                                    url = e.url,
                                                    sourceKey = srcKey,
                                                    size = e.size,
                                                    lastModified = e.lastModified,
                                                    durationMs = e.durationMs,
                                                )
                                            }
                                        } else if (e.url.startsWith(LocalRepository.DEVICE_VIDEOS_BUCKET_PREFIX)) {
                                            val bucketId = e.url.removePrefix(LocalRepository.DEVICE_VIDEOS_BUCKET_PREFIX)
                                            val children = runCatching {
                                                LocalRepository.listDeviceVideosInBucket(context, bucketId)
                                            }.getOrDefault(emptyList())
                                            children.filter { !it.isDirectory && isPlayableMedia(it.name) }.forEach { c ->
                                                collected += PlaylistItem(
                                                    title = c.name,
                                                    url = c.url,
                                                    sourceKey = srcKey,
                                                    size = c.size,
                                                    lastModified = c.lastModified,
                                                    durationMs = c.durationMs,
                                                )
                                            }
                                        } else if (state.isLocal && localRoot != null) {
                                            val children = runCatching {
                                                LocalRepository.list(context, localRoot.treeUri, e.url)
                                            }.getOrDefault(emptyList())
                                            children.filter { !it.isDirectory && isPlayableMedia(it.name) }.forEach { c ->
                                                collected += PlaylistItem(
                                                    title = c.name,
                                                    url = c.url,
                                                    sourceKey = srcKey,
                                                    size = c.size,
                                                    lastModified = c.lastModified,
                                                    durationMs = c.durationMs,
                                                )
                                            }
                                        }
                                    }
                                    val deduped = collected.distinctBy { it.url }
                                    batchAdding = false
                                    showBatchAddDialog = false
                                    if (deduped.isEmpty()) {
                                        Toast.makeText(context, "所选项目中没有可加入的视频", Toast.LENGTH_SHORT).show()
                                    } else {
                                        store.addToPlaylist(p.id, deduped)
                                        playlists = store.playlists()
                                        exitMultiSelect()
                                        Toast.makeText(
                                            context,
                                            "已加入 ${deduped.size} 个视频到「${p.name}」",
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("${p.name}（${p.items.size}）", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(
                    enabled = !batchAdding,
                    onClick = { showBatchAddDialog = false },
                ) { Text("取消") }
            },
        )
    }

    addToPlaylistEntry?.let { entry ->
        val currentLists = store.playlists()
        AlertDialog(
            onDismissRequest = { addToPlaylistEntry = null },
            title = { Text("加入播放列表") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        "选择要加入的播放列表（默认「${SettingsStore.DEFAULT_PLAYLIST_NAME}」）：",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    currentLists.forEach { p ->
                        TextButton(
                            onClick = {
                                store.addToPlaylist(
                                    p.id,
                                    listOf(
                                        PlaylistItem(
                                            title = entry.name,
                                            url = entry.url,
                                            sourceKey = state.selectedKey.orEmpty(),
                                            size = entry.size,
                                            lastModified = entry.lastModified,
                                            durationMs = entry.durationMs,
                                        ),
                                    ),
                                )
                                playlists = store.playlists()
                                addToPlaylistEntry = null
                                Toast.makeText(
                                    context,
                                    "已加入「${p.name}」",
                                    Toast.LENGTH_SHORT,
                                ).show()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("${p.name}（${p.items.size}）", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { addToPlaylistEntry = null }) { Text("取消") }
            },
        )
    }

    detailEntry?.let { entry ->
        AlertDialog(
            onDismissRequest = { detailEntry = null },
            title = { Text("视频详情") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    DetailLine("标题", entry.name)
                    DetailLine("大小", formatSize(entry.size).ifBlank { "—" })
                    DetailLine(
                        "时长",
                        if (entry.durationMs > 0L) formatTime(entry.durationMs / 1000.0) else "—",
                    )
                    DetailLine("修改时间", formatEntryDate(entry.lastModified).ifBlank { "—" })
                    DetailLine("URI", entry.url)
                }
            },
            confirmButton = {
                TextButton(onClick = { detailEntry = null }) { Text("关闭") }
            },
        )
    }
}

@Composable
private fun DetailLine(label: String, value: String) {
    Column(Modifier.padding(vertical = 4.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

private fun playlistTargetName(playlists: List<Playlist>, id: String): String =
    playlists.firstOrNull { it.id == id }?.name
        ?: playlists.firstOrNull()?.name
        ?: SettingsStore.DEFAULT_PLAYLIST_NAME

private fun titleFromUrl(url: String): String {
    val trimmed = url.trim()
    val parsed = runCatching { Uri.parse(trimmed) }.getOrNull()
    val last = parsed?.lastPathSegment?.substringAfterLast('/')?.trim().orEmpty()
    return last.takeIf { it.isNotBlank() && it != "/" }
        ?: parsed?.host?.takeIf { it.isNotBlank() }
        ?: "网络视频"
}

@Composable
private fun UrlPlayDialog(onDismiss: () -> Unit, onPlay: (String) -> Unit) {
    var url by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("播放网络链接") },
        text = {
            Column {
                Text(
                    "粘贴网页视频直链（mp4/m3u8/webm 等），或 WebDAV 文件链接。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("视频链接") },
                    placeholder = { Text("https://example.com/video.mp4") },
                    minLines = 2,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Done,
                    ),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onPlay(url.trim()) },
                enabled = url.trim().isNotBlank(),
            ) { Text("播放") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun SourceSelector(state: LibraryUiState, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val current = state.sources.firstOrNull { it.key == state.selectedKey }
    Box(Modifier.padding(horizontal = 12.dp, vertical = 2.dp)) {
        TextButton(onClick = { expanded = true }) {
            Text(current?.name ?: "选择媒体源")
            Text(" ▽", style = MaterialTheme.typography.labelSmall)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            state.sources.forEach { s ->
                DropdownMenuItem(
                    leadingIcon = {
                        Icon(
                            if (s.kind == SOURCE_LOCAL) Icons.Filled.Folder else Icons.Filled.Cloud,
                            contentDescription = null,
                        )
                    },
                    text = { Text(s.name) },
                    onClick = {
                        expanded = false
                        onSelect(s.key)
                    },
                )
            }
        }
    }
}

@Composable
private fun VideoThumbnailBox(
    entry: MediaEntry,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val thumb by produceState<Bitmap?>(initialValue = null, entry.url) {
        value = if (!entry.isDirectory && isVideoFile(entry.name) && entry.url.startsWith("content://")) {
            LocalRepository.loadVideoThumbnail(context.applicationContext, entry.url)
        } else {
            null
        }
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        val bmp = thumb
        if (bmp != null) {
            val imageBitmap = bmp.asImageBitmap()
            // [PATCH-09] 底层毛玻璃模糊填充 + 顶层完整 Fit 显示（不裁切视频画面）
            Image(
                bitmap = imageBitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(18.dp, edgeTreatment = BlurredEdgeTreatment.Rectangle),
            )
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.25f)),
            )
            Image(
                bitmap = imageBitmap,
                contentDescription = entry.name,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                if (entry.isDirectory) Icons.Filled.Folder else {
                    when {
                        isVideoFile(entry.name) -> Icons.Outlined.Movie
                        isAudioFile(entry.name) -> Icons.Filled.MusicNote
                        else -> Icons.Filled.InsertDriveFile
                    }
                },
                contentDescription = null,
                tint = if (entry.isDirectory) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(if (entry.isDirectory) 42.dp else 32.dp),
            )
        }
    }
}

// [PATCH-11] 仅整机视频根目录下的文件夹支持长按排除
private fun MediaEntry.isDeviceVideoFolder(): Boolean =
    isDirectory && url.startsWith(LocalRepository.DEVICE_VIDEOS_BUCKET_PREFIX)

// [T04] 按 url 匹配历史记录：缩略图进度条与「已看完」角标
private fun entryDurationSeconds(entry: MediaEntry, h: HistoryEntry?): Double =
    when {
        h != null && h.duration > 0.0 -> h.duration
        entry.durationMs > 0L -> entry.durationMs / 1000.0
        else -> 0.0
    }

private fun entryProgress(entry: MediaEntry, history: List<HistoryEntry>): Float {
    if (entry.isDirectory) return 0f
    val h = history.firstOrNull { it.url == entry.url } ?: return 0f
    val dur = entryDurationSeconds(entry, h)
    if (dur <= 0.0) return 0f
    return (h.position / dur).coerceIn(0.0, 1.0).toFloat()
}

private fun entryFinished(entry: MediaEntry, history: List<HistoryEntry>): Boolean {
    if (entry.isDirectory) return false
    val h = history.firstOrNull { it.url == entry.url } ?: return false
    val dur = entryDurationSeconds(entry, h)
    if (h.duration > 0.0 && h.position >= h.duration - 5.0) return true
    return dur > 0.0 && h.position / dur >= 0.95
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MediaGridCard(
    entry: MediaEntry,
    history: List<HistoryEntry> = emptyList(),
    multiSelectMode: Boolean = false,
    selected: Boolean = false,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val progress = entryProgress(entry, history)
    val finished = entryFinished(entry, history)
    val cardShape = RoundedCornerShape(12.dp)
    val cardModifier = Modifier
        .fillMaxWidth()
        .then(
            if (multiSelectMode && selected) {
                Modifier.border(2.dp, MaterialTheme.colorScheme.primary, cardShape)
            } else {
                Modifier
            },
        )
        .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    Card(
        modifier = cardModifier,
        shape = cardShape,
        colors = CardDefaults.cardColors(
            containerColor = if (multiSelectMode && selected) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
            },
        ),
    ) {
        if (entry.isDirectory) {
            // [2026-12-28] 缩略图模式下的文件夹改为紧凑小图标（约原尺寸 1/4 面积），并去掉多余的「文件夹」文字
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.Folder,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        entry.name,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (entry.size > 0) {
                        Text(
                            formatSize(entry.size),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (multiSelectMode) {
                    Checkbox(
                        checked = selected,
                        onCheckedChange = { onClick() },
                    )
                }
            }
        } else {
            Column(Modifier.padding(8.dp)) {
                // [PATCH-09] 视频缩略图保持 1:1 毛玻璃完整预览；[T04] 底部进度条 + 右上角「已看完」角标
                Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f),
                ) {
                    VideoThumbnailBox(
                        entry = entry,
                        modifier = Modifier.fillMaxSize(),
                    )
                    if (progress > 0f) {
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .height(3.dp),
                            trackColor = Color.Black.copy(alpha = 0.35f),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    if (multiSelectMode) {
                        Checkbox(
                            checked = selected,
                            onCheckedChange = { onClick() },
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(2.dp),
                        )
                    }
                    if (finished) {
                        Box(
                            Modifier
                                .align(Alignment.TopEnd)
                                .padding(4.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color.Black.copy(alpha = 0.72f))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        ) {
                            Text(
                                "已看完",
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    entry.name,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val sub = listOfNotNull(
                    fileExt(entry.name).uppercase().ifBlank { null },
                    formatSize(entry.size).ifBlank { null },
                    if (entry.durationMs > 0L) formatTime(entry.durationMs / 1000.0) else null,
                ).joinToString(" · ")
                if (sub.isNotBlank()) {
                    Text(
                        sub,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

// [PATCH-08] 列表模式改为纯文字展示（名称 + 目录地址 + 类型/大小/日期），不显示缩略图
private fun formatEntryDate(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return ""
    val millis = trimmed.toLongOrNull() ?: return trimmed
    if (millis <= 0L) return ""
    return runCatching {
        java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.getDefault())
            .format(java.util.Date(millis))
    }.getOrDefault("")
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MediaRow(
    entry: MediaEntry,
    fallbackLocation: String? = null,
    resolveFolderFromUri: Boolean = false,
    multiSelectMode: Boolean = false,
    selected: Boolean = false,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    var resolvedFolder by remember(entry.url, resolveFolderFromUri) { mutableStateOf<String?>(null) }
    LaunchedEffect(entry.url, entry.localPath, resolveFolderFromUri) {
        resolvedFolder = if (entry.localPath.isBlank() && resolveFolderFromUri && !entry.isDirectory) {
            LocalRepository.findFolderNameForVideo(context, entry.url)
        } else {
            null
        }
    }
    val locationLabel = (entry.localPath.takeIf { it.isNotBlank() } ?: resolvedFolder ?: fallbackLocation)
        ?.takeIf { it.isNotBlank() }
    ListItem(
        headlineContent = {
            Text(entry.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        supportingContent = {
            val date = formatEntryDate(entry.lastModified).ifBlank { null }
            val sub = if (entry.isDirectory) {
                listOfNotNull(
                    formatSize(entry.size).ifBlank { null },
                    date,
                ).joinToString(" · ")
            } else {
                listOfNotNull(
                    fileExt(entry.name).uppercase().ifBlank { null },
                    formatSize(entry.size).ifBlank { null },
                    if (entry.durationMs > 0L) formatTime(entry.durationMs / 1000.0) else null,
                    date,
                ).joinToString(" · ")
            }
            Column {
                locationLabel?.let { dir ->
                    Text(
                        "目录：$dir",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (sub.isNotBlank()) Text(sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        },
        leadingContent = if (multiSelectMode) {
            {
                Checkbox(
                    checked = selected,
                    onCheckedChange = { onClick() },
                )
            }
        } else {
            null
        },
        colors = ListItemDefaults.colors(
            containerColor = if (multiSelectMode && selected) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
            } else {
                MaterialTheme.colorScheme.surface
            },
        ),
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    )
    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
}

@Composable
private fun EmptySources(onOpenSettings: () -> Unit, onPlayUrl: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            Icons.Filled.CloudOff,
            contentDescription = null,
            modifier = Modifier.size(56.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))
        Text("还没有媒体源", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text(
            "到设置页添加 WebDAV 服务器或本地文件夹即可开始播放",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))
        TextButton(onClick = onOpenSettings) { Text("去设置") }
        TextButton(onClick = onPlayUrl) { Text("播放网络链接") }
    }
}

@Composable
private fun ErrorState(message: String, onRetry: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("加载失败", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Text(
            message,
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall,
        )
        Spacer(Modifier.height(16.dp))
        TextButton(onClick = onRetry) { Text("重试") }
    }
}
