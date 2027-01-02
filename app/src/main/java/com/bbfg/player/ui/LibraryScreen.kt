package com.bbfg.player.ui

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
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
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SortByAlpha
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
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
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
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
import com.bbfg.player.ui.theme.BrandActionPill
import com.bbfg.player.ui.theme.BrandColors
import com.bbfg.player.ui.theme.contentSolidSurface
import com.bbfg.player.ui.theme.liquidGlassSelectedNeutral
import com.bbfg.player.ui.theme.liquidGlassSurface
import com.bbfg.player.ui.theme.rememberLiquidGlassPalette
import com.bbfg.player.util.fileExt
import com.bbfg.player.util.findSubtitlesFor
import com.bbfg.player.util.formatSize
import com.bbfg.player.util.formatTime
import com.bbfg.player.util.isAudioFile
import com.bbfg.player.util.isPlayableMedia
import com.bbfg.player.util.isVideoFile
import com.bbfg.player.webdav.LocalRepository
import kotlinx.coroutines.delay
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
    // [2027-01-01 优化 10] 网格状态提升到页面级，切换目录/视图时保留滚动位置
    val gridState = rememberLazyGridState()
    val windowLayout = rememberWindowLayout()
    var showUrlDialog by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var pendingExcludeFolder by remember { mutableStateOf<MediaEntry?>(null) }
    val store = remember { (context.applicationContext as LsfgApp).settings }
    var history by remember { mutableStateOf(store.history()) }
    // [2027-01-01 优化 10] 历史按 URL 建索引，卡片进度/已看完查询 O(1)
    val historyByUrl = remember(history) { history.associateBy { it.url } }
    val fallbackLocation = remember(state.crumbTitles) {
        state.crumbTitles.joinToString(" / ").takeIf { it.isNotBlank() }
    }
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

    // 仅在目录/视图切换时恢复滚动位置，避免滚动过程中 scrollIndex 变化反向打断用户滑动
    LaunchedEffect(state.currentUrl, state.gridMode) {
        val target = state.scrollIndex.coerceAtLeast(0)
        if (state.gridMode) gridState.scrollToItem(target)
        else listState.scrollToItem(target)
    }
    LaunchedEffect(listState, gridState, state.gridMode) {
        val usingGrid = state.gridMode
        snapshotFlow {
            if (usingGrid) gridState.firstVisibleItemIndex else listState.firstVisibleItemIndex
        }.collect { vm.onScroll(it) }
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
            navigationIcon = {
                // [2027-01-01 优化 02] 固定顶栏返回箭头：长列表滚动后返回按钮始终可见
                if (!multiSelectMode && state.crumbTitles.size > 1) {
                    IconButton(onClick = { vm.goBack() }) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "返回上级目录",
                        )
                    }
                }
            },
            title = {
                Text(
                    if (multiSelectMode) "已选 ${selectedUrls.size} 项" else "媒体库",
                    fontWeight = FontWeight.Bold,
                )
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent,
                scrolledContainerColor = Color.Transparent,
            ),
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

        val resumable = history
            .filter { it.position > 5.0 && (it.duration <= 0.0 || it.position < it.duration - 5.0) }
            .take(3)

        // [2026-12-28] 源选择/分类切换/搜索/路径/继续观看全部作为列表头部项，随内容一起滚动，
        // 解决横竖屏下顶部固定区域过高、只剩下方小窗口可滑动的问题。
        val header: @Composable () -> Unit = {
            LibraryHeader(
                state = state,
                atFolderRoot = atFolderRoot,
                atAllVideosRoot = atAllVideosRoot,
                inAllVideos = inAllVideos,
                resumable = resumable,
                playlists = playlists,
                addTargetId = addTargetId,
                showPlaylistTargets = showPlaylistTargets,
                onShowPlaylistTargets = { showPlaylistTargets = it },
                onAddTargetChange = { addTargetId = it },
                onSelectSource = { vm.selectSource(it) },
                onSwitchDeviceVideoMode = { vm.switchDeviceVideoMode(it) },
                onQueryChange = { vm.setQuery(it) },
                onBack = { vm.goBack() },
                onPlayResume = { h ->
                    scope.launch {
                        val headers = store.headersForSourceKeyAsync(h.sourceKey)
                        onPlay(
                            PlayerRequest(
                                title = h.title,
                                url = h.url,
                                headers = headers,
                                subtitles = emptyList(),
                                sourceKey = h.sourceKey,
                                startPosition = h.position,
                            ),
                        )
                    }
                },
                onAddAllToPlaylist = {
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
                        store.addToPlaylist(addTargetId, items)
                        playlists = store.playlists()
                        val targetName = playlistTargetName(playlists, addTargetId)
                        Toast.makeText(
                            context,
                            "已加入 ${items.size} 个视频到「$targetName」",
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                },
                onShuffleAll = {
                    val pick = state.entries.filter { !it.isDirectory }.randomOrNull()
                    if (pick == null) {
                        Toast.makeText(context, "当前没有可播放的视频", Toast.LENGTH_SHORT).show()
                    } else {
                        store.setPlaybackMode(PlaybackMode.SHUFFLE)
                        scope.launch {
                            val headers = vm.headersForCurrentAsync()
                            onPlay(
                                PlayerRequest(
                                    title = pick.name,
                                    url = pick.url,
                                    headers = headers,
                                    subtitles = findSubtitlesFor(pick, state.rawEntries),
                                    sourceKey = state.selectedKey.orEmpty(),
                                    fromAllVideos = true,
                                ),
                            )
                        }
                    }
                },
                onRetry = { vm.refresh() },
            )
        }

        val onEntryClick: (MediaEntry) -> Unit = { entry ->
            if (multiSelectMode) {
                toggleSelect(entry)
            } else if (entry.isDirectory) {
                vm.openDirectory(entry)
            } else if (isPlayableMedia(entry.name)) {
                scope.launch {
                    val headers = vm.headersForCurrentAsync()
                    onPlay(
                        PlayerRequest(
                            title = entry.name,
                            url = entry.url,
                            headers = headers,
                            subtitles = findSubtitlesFor(entry, state.rawEntries),
                            sourceKey = state.selectedKey ?: "",
                            fromAllVideos = inAllVideos,
                            knownVideoWidth = entry.width,
                            knownVideoHeight = entry.height,
                            knownVideoRotation = entry.rotation,
                        ),
                    )
                }
            }
        }
        val longPressFor: (MediaEntry) -> (() -> Unit)? = { entry ->
            if (multiSelectMode) {
                null
            } else if (
                (atFolderRoot && entry.isDeviceVideoFolder()) ||
                (!entry.isDirectory && state.isLocal && entry.url.startsWith("content://"))
            ) {
                { longPressAction(entry) }
            } else {
                null
            }
        }

        if (state.gridMode) {
            // [2026-12-29 手机适配] 手机竖屏固定 2 列（小屏也稳定 2 列），间距收紧；平板/横屏保持自适应多列
            val gridEdge = if (windowLayout.isCompactWidth) 8.dp else 12.dp
            val gridGap = if (windowLayout.isCompactWidth) 8.dp else 10.dp
            LazyVerticalGrid(
                columns = if (windowLayout.isCompactWidth) {
                    GridCells.Fixed(2)
                } else {
                    GridCells.Adaptive(minSize = 150.dp)
                },
                state = gridState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = gridEdge, end = gridEdge, top = 4.dp, bottom = 28.dp),
                horizontalArrangement = Arrangement.spacedBy(gridGap),
                verticalArrangement = Arrangement.spacedBy(gridGap),
            ) {
                item(key = "library-header", span = { GridItemSpan(maxLineSpan) }) { header() }
                if (state.entries.isEmpty() || (state.loading && state.entries.isEmpty())) {
                    item(key = "library-status", span = { GridItemSpan(maxLineSpan) }) {
                        LibraryStatus(state = state, onRetry = { vm.refresh() })
                    }
                } else {
                    gridItems(state.entries, key = { it.url }) { entry ->
                        MediaGridCard(
                            entry = entry,
                            historyByUrl = historyByUrl,
                            multiSelectMode = multiSelectMode,
                            selected = entry.url in selectedUrls,
                            compact = windowLayout.isCompactWidth,
                            onClick = { onEntryClick(entry) },
                            onLongClick = longPressFor(entry),
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 28.dp),
            ) {
                item(key = "library-header") { header() }
                if (state.entries.isEmpty() || (state.loading && state.entries.isEmpty())) {
                    item(key = "library-status") {
                        LibraryStatus(state = state, onRetry = { vm.refresh() })
                    }
                } else {
                    items(state.entries, key = { it.url }) { entry ->
                        MediaRow(
                            entry = entry,
                            fallbackLocation = fallbackLocation,
                            resolveFolderFromUri = inAllVideos,
                            multiSelectMode = multiSelectMode,
                            selected = entry.url in selectedUrls,
                            onClick = { onEntryClick(entry) },
                            onLongClick = longPressFor(entry),
                        )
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

/**
 * [2026-12-28] 媒体库滚动头部：源选择、按文件夹/所有视频切换、批量操作、搜索、路径与继续观看。
 * 作为 LazyGrid/LazyColumn 的头部 item，随列表整体滚动，不再固定占据半屏。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LibraryHeader(
    state: LibraryUiState,
    atFolderRoot: Boolean,
    atAllVideosRoot: Boolean,
    inAllVideos: Boolean,
    resumable: List<HistoryEntry>,
    playlists: List<Playlist>,
    addTargetId: String,
    showPlaylistTargets: Boolean,
    onShowPlaylistTargets: (Boolean) -> Unit,
    onAddTargetChange: (String) -> Unit,
    onSelectSource: (String) -> Unit,
    onSwitchDeviceVideoMode: (Boolean) -> Unit,
    onQueryChange: (String) -> Unit,
    onBack: () -> Unit,
    onPlayResume: (HistoryEntry) -> Unit,
    onAddAllToPlaylist: () -> Unit,
    onShuffleAll: () -> Unit,
    onRetry: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val palette = rememberLiquidGlassPalette()
    Column(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SourceSelector(
                state = state,
                onSelect = onSelectSource,
                modifier = Modifier.weight(1f),
            )
            // [2027-01-01] 进入子目录后显示返回按钮，替代只能依赖屏幕边缘滑动返回
            if (state.crumbTitles.size > 1) {
                BrandActionPill(
                    text = "返回",
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    onClick = onBack,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }

        // [T03] 整机视频根视图切换：按文件夹（默认）/ 所有视频，内容层实色分段控件（选中态中性单色）
        if (atFolderRoot || atAllVideosRoot) {
            val trackShape = RoundedCornerShape(50)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .contentSolidSurface(shape = trackShape, palette = palette)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                listOf(false to "按文件夹", true to "所有视频").forEach { (all, label) ->
                    val selected = if (all) atAllVideosRoot else atFolderRoot
                    Row(
                        Modifier
                            .weight(1f)
                            .then(
                                if (selected) {
                                    Modifier.liquidGlassSelectedNeutral(
                                        shape = RoundedCornerShape(50),
                                        palette = palette,
                                    )
                                } else {
                                    Modifier
                                },
                            )
                            .clickable { onSwitchDeviceVideoMode(all) }
                            .padding(vertical = 9.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            if (all) Icons.Outlined.Movie else Icons.Filled.Folder,
                            contentDescription = null,
                            tint = if (selected) palette.textPrimary else palette.textSecondary,
                            modifier = Modifier.size(17.dp),
                        )
                        Spacer(Modifier.size(6.dp))
                        Text(
                            label,
                            color = if (selected) palette.textPrimary else palette.textSecondary,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        )
                    }
                }
            }
        }

        if (inAllVideos) {
            FlowRow(
                Modifier.fillMaxWidth().padding(top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box {
                    val targetName = playlistTargetName(playlists, addTargetId)
                    BrandActionPill(
                        text = "目标列表：$targetName",
                        icon = Icons.Filled.ArrowDropDown,
                        onClick = { onShowPlaylistTargets(true) },
                    )
                    DropdownMenu(
                        expanded = showPlaylistTargets,
                        onDismissRequest = { onShowPlaylistTargets(false) },
                    ) {
                        playlists.forEach { p ->
                            DropdownMenuItem(
                                text = { Text(p.name) },
                                onClick = {
                                    onAddTargetChange(p.id)
                                    onShowPlaylistTargets(false)
                                },
                            )
                        }
                    }
                }
                BrandActionPill(
                    text = "全部加入播放列表",
                    icon = Icons.Filled.Add,
                    onClick = onAddAllToPlaylist,
                )
                BrandActionPill(
                    text = "随机播放全部",
                    icon = Icons.Filled.Shuffle,
                    onClick = onShuffleAll,
                    enabled = state.entries.any { !it.isDirectory },
                )
            }
        }

        // 搜索栏属于功能层：保留液态玻璃材质
        // [2027-01-01 优化 10] 搜索输入本地即时回显，180ms 防抖后再过滤/排序，避免大目录逐键卡顿
        var queryInput by remember { mutableStateOf(state.query) }
        LaunchedEffect(state.query) {
            if (state.query != queryInput) queryInput = state.query
        }
        LaunchedEffect(queryInput) {
            if (queryInput != state.query) {
                delay(180)
                onQueryChange(queryInput)
            }
        }
        OutlinedTextField(
            value = queryInput,
            onValueChange = { queryInput = it },
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp)
                .liquidGlassSurface(
                    shape = RoundedCornerShape(50),
                    palette = palette,
                    borderWidth = 1.dp,
                ),
            singleLine = true,
            shape = RoundedCornerShape(50),
            placeholder = {
                Text("搜索当前目录", color = scheme.onSurfaceVariant.copy(alpha = 0.8f))
            },
            leadingIcon = {
                Icon(Icons.Filled.Search, contentDescription = null, tint = scheme.primary)
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = {}),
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

        if (state.crumbTitles.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().padding(top = 10.dp, start = 4.dp, end = 4.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Icon(
                    Icons.Filled.FolderOpen,
                    contentDescription = null,
                    tint = scheme.primary,
                    modifier = Modifier.padding(top = 2.dp).size(16.dp),
                )
                Spacer(Modifier.size(6.dp))
                Text(
                    state.crumbTitles.joinToString(" / "),
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant,
                )
            }
        }

        val showResume = resumable.isNotEmpty() && state.crumbTitles.size <= 1 && state.query.isBlank()
        if (showResume) {
            Row(
                Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 6.dp, start = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(scheme.primary))
                Spacer(Modifier.size(6.dp))
                Text("继续观看", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.size(8.dp))
                Text(
                    "${resumable.size} 个未看完",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                resumable.forEach { h ->
                    val progress = if (h.duration > 0) {
                        (h.position / h.duration).toFloat().coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .contentSolidSurface(shape = RoundedCornerShape(18.dp), palette = palette)
                            .clickable { onPlayResume(h) },
                    ) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier
                                    .size(44.dp)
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
                                    h.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.size(6.dp))
                                LinearProgressIndicator(
                                    progress = { progress },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(4.dp)
                                        .clip(RoundedCornerShape(2.dp)),
                                    color = scheme.primary,
                                    trackColor = scheme.surfaceVariant,
                                )
                                Spacer(Modifier.size(4.dp))
                                Text(
                                    if (h.duration > 0) {
                                        "${formatTime(h.position)} / ${formatTime(h.duration)} · ${(progress * 100).toInt()}%"
                                    } else {
                                        "继续播放"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        if (state.error != null && state.entries.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = scheme.errorContainer,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        state.error.orEmpty(),
                        color = scheme.onErrorContainer,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onRetry) { Text("重试") }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun LibraryStatus(state: LibraryUiState, onRetry: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val error = state.error
    when {
        state.loading && state.entries.isEmpty() -> Box(
            Modifier.fillMaxWidth().height(240.dp),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator(color = scheme.primary)
        }
        error != null && state.entries.isEmpty() -> Box(Modifier.fillMaxWidth().height(240.dp)) {
            ErrorState(error, onRetry)
        }
        else -> Column(
            Modifier.fillMaxWidth().padding(top = 48.dp, bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier.size(64.dp).clip(CircleShape).background(scheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (state.query.isNotBlank()) Icons.Filled.Search else Icons.Filled.FolderOpen,
                    contentDescription = null,
                    tint = scheme.primary,
                    modifier = Modifier.size(30.dp),
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                if (state.query.isNotBlank()) "没有匹配项" else "此目录为空",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                if (state.query.isNotBlank()) "换个关键词试试" else "返回上一级或切换媒体源看看",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SourceSelector(
    state: LibraryUiState,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val current = state.sources.firstOrNull { it.key == state.selectedKey }
    val scheme = MaterialTheme.colorScheme
    val palette = rememberLiquidGlassPalette()
    Box(modifier) {
        Row(
            Modifier
                .contentSolidSurface(shape = RoundedCornerShape(50), palette = palette)
                .clickable { expanded = true }
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                if (current?.kind == SOURCE_LOCAL) Icons.Filled.Folder else Icons.Filled.Cloud,
                contentDescription = null,
                tint = scheme.primary,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.size(8.dp))
            Text(
                current?.name ?: "选择媒体源",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Spacer(Modifier.size(4.dp))
            Icon(
                Icons.Filled.ArrowDropDown,
                contentDescription = null,
                tint = scheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            state.sources.forEach { s ->
                DropdownMenuItem(
                    leadingIcon = {
                        Icon(
                            if (s.kind == SOURCE_LOCAL) Icons.Filled.Folder else Icons.Filled.Cloud,
                            contentDescription = null,
                            tint = if (s.key == state.selectedKey) scheme.primary else scheme.onSurfaceVariant,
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
    // [2027-01-01 优化 10] 低内存设备/旧系统跳过 RenderEffect 模糊填充，降低列表滚动 GPU 压力
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val allowBlur = remember(screenWidthDp) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || screenWidthDp < 600) {
            false
        } else {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            am?.isLowRamDevice != true
        }
    }
    val thumb by produceState<Bitmap?>(initialValue = null, entry.url) {
        value = if (!entry.isDirectory && isVideoFile(entry.name) && entry.url.startsWith("content://")) {
            LocalRepository.loadVideoThumbnail(context.applicationContext, entry.url)
        } else {
            null
        }
    }
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.linearGradient(
                    listOf(
                        scheme.primaryContainer.copy(alpha = 0.6f),
                        scheme.surfaceVariant,
                    ),
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        val bmp = thumb
        if (bmp != null) {
            val imageBitmap = bmp.asImageBitmap()
            // [PATCH-09][优化 10] 仅非低内存设备保留轻量毛玻璃填充（半径 18→10dp），顶层保持完整 Fit 画面
            if (allowBlur) {
                Image(
                    bitmap = imageBitmap,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .blur(10.dp, edgeTreatment = BlurredEdgeTreatment.Rectangle),
                )
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.25f)),
                )
            }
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
                tint = if (entry.isDirectory) scheme.primary else scheme.primary.copy(alpha = 0.72f),
                modifier = Modifier.size(if (entry.isDirectory) 42.dp else 36.dp),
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

private fun entryProgress(entry: MediaEntry, h: HistoryEntry?): Float {
    if (entry.isDirectory || h == null) return 0f
    val dur = entryDurationSeconds(entry, h)
    if (dur <= 0.0) return 0f
    return (h.position / dur).coerceIn(0.0, 1.0).toFloat()
}

private fun entryFinished(entry: MediaEntry, h: HistoryEntry?): Boolean {
    if (entry.isDirectory || h == null) return false
    val dur = entryDurationSeconds(entry, h)
    if (h.duration > 0.0 && h.position >= h.duration - 5.0) return true
    return dur > 0.0 && h.position / dur >= 0.95
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MediaGridCard(
    entry: MediaEntry,
    historyByUrl: Map<String, HistoryEntry> = emptyMap(),
    multiSelectMode: Boolean = false,
    selected: Boolean = false,
    compact: Boolean = false,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val palette = rememberLiquidGlassPalette()
    val cardPadding = if (compact) 6.dp else 8.dp
    val historyEntry = historyByUrl[entry.url]
    val progress = entryProgress(entry, historyEntry)
    val finished = entryFinished(entry, historyEntry)
    val cardShape = RoundedCornerShape(20.dp)
    // [2026-12-30] 内容层去玻璃化：媒体库卡片使用实色表面（浅色纯白 / 深色 #151922）+ 极淡 0.5dp 轮廓
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .contentSolidSurface(shape = cardShape, palette = palette)
            .then(
                if (multiSelectMode && selected) {
                    Modifier.border(1.dp, palette.activeBase.copy(alpha = 0.75f), cardShape)
                } else {
                    Modifier
                },
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        if (entry.isDirectory) {
            // [2026-12-28] 文件夹改为与视频卡片一致的 1:1 预览区 + 两行标题 + 元信息，
            // 所有卡片高度统一；渐变底色让媒体库更清新有活力。
            val folderGradient = remember(entry.url) {
                Brush.linearGradient(BrandColors.folderGradient(entry.url))
            }
            Column(Modifier.padding(cardPadding)) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(folderGradient),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier.size(92.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.14f)),
                    )
                    Box(
                        Modifier.size(60.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.18f)),
                    )
                    Icon(
                        Icons.Filled.Folder,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(46.dp),
                    )
                    if (multiSelectMode) {
                        Checkbox(
                            checked = selected,
                            onCheckedChange = { onClick() },
                            colors = CheckboxDefaults.colors(
                                checkedColor = Color.White,
                                uncheckedColor = Color.White,
                                checkmarkColor = BrandColors.Teal,
                            ),
                            modifier = Modifier.align(Alignment.TopStart).padding(4.dp),
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    entry.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    minLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    if (entry.size > 0) formatSize(entry.size) else " ",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else {
            Column(Modifier.padding(cardPadding)) {
                // [PATCH-09] 视频缩略图保持 1:1 毛玻璃完整预览；[T04] 底部进度条 + 右上角「已看完」角标
                Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(14.dp)),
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
                                .height(4.dp)
                                .clip(RoundedCornerShape(bottomStart = 14.dp, bottomEnd = 14.dp)),
                            trackColor = Color.Black.copy(alpha = 0.35f),
                            color = scheme.primary,
                        )
                    }
                    if (multiSelectMode) {
                        Box(
                            Modifier
                                .align(Alignment.TopStart)
                                .padding(6.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.92f)),
                        ) {
                            Checkbox(
                                checked = selected,
                                onCheckedChange = { onClick() },
                                colors = CheckboxDefaults.colors(
                                    checkedColor = scheme.primary,
                                    uncheckedColor = scheme.onSurfaceVariant.copy(alpha = 0.6f),
                                    checkmarkColor = Color.White,
                                ),
                            )
                        }
                    }
                    if (finished) {
                        Box(
                            Modifier
                                .align(Alignment.TopEnd)
                                .padding(6.dp)
                                .clip(RoundedCornerShape(50))
                                .background(Color.Black.copy(alpha = 0.72f))
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        ) {
                            Text(
                                "已看完",
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    entry.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    minLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                val sub = listOfNotNull(
                    fileExt(entry.name).uppercase().ifBlank { null },
                    formatSize(entry.size).ifBlank { null },
                    if (entry.durationMs > 0L) formatTime(entry.durationMs / 1000.0) else null,
                ).joinToString(" · ")
                Text(
                    sub.ifBlank { " " },
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}


// [PATCH-08] 列表模式改为纯文字展示（名称 + 目录地址 + 类型/大小/日期），不显示缩略图
// [2027-01-01 优化 10] 复用线程本地日期格式器，避免每行每次重组新建 SimpleDateFormat
private val entryDateFormat = object : ThreadLocal<java.text.SimpleDateFormat>() {
    override fun initialValue(): java.text.SimpleDateFormat =
        java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.getDefault())
}

private fun formatEntryDate(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return ""
    val millis = trimmed.toLongOrNull() ?: return trimmed
    if (millis <= 0L) return ""
    return runCatching {
        (entryDateFormat.get() ?: java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.getDefault()))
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
    val scheme = MaterialTheme.colorScheme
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
    val shape = RoundedCornerShape(18.dp)
    val isSelected = multiSelectMode && selected
    val palette = rememberLiquidGlassPalette()
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .contentSolidSurface(shape = shape, palette = palette)
            .then(if (isSelected) Modifier.border(1.dp, palette.activeBase.copy(alpha = 0.75f), shape) else Modifier)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (multiSelectMode) {
                Checkbox(
                    checked = selected,
                    onCheckedChange = { onClick() },
                    colors = CheckboxDefaults.colors(
                        checkedColor = scheme.primary,
                        checkmarkColor = scheme.onPrimary,
                    ),
                )
                Spacer(Modifier.size(6.dp))
            } else {
                Box(
                    Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (entry.isDirectory) {
                                Brush.linearGradient(BrandColors.folderGradient(entry.url))
                            } else {
                                Brush.linearGradient(BrandColors.videoGradient(entry.url))
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        when {
                            entry.isDirectory -> Icons.Filled.Folder
                            isVideoFile(entry.name) -> Icons.Outlined.Movie
                            isAudioFile(entry.name) -> Icons.Filled.MusicNote
                            else -> Icons.Filled.InsertDriveFile
                        },
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Spacer(Modifier.size(10.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    entry.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                locationLabel?.let { dir ->
                    Spacer(Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(
                            Icons.Filled.FolderOpen,
                            contentDescription = null,
                            tint = scheme.primary,
                            modifier = Modifier.padding(top = 2.dp).size(13.dp),
                        )
                        Spacer(Modifier.size(4.dp))
                        Text(
                            "目录：$dir",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }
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
                if (sub.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        sub,
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.size(4.dp))
            Icon(
                if (entry.isDirectory) Icons.Filled.ChevronRight else Icons.Filled.PlayArrow,
                contentDescription = null,
                tint = if (entry.isDirectory) scheme.onSurfaceVariant else scheme.primary,
                modifier = Modifier.size(if (entry.isDirectory) 24.dp else 26.dp),
            )
        }
    }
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
