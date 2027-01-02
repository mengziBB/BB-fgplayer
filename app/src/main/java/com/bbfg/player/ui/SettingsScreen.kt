package com.bbfg.player.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.bbfg.player.BuildConfig
import com.bbfg.player.data.CustomMacro
import com.bbfg.player.data.FrameGenConfig
import com.bbfg.player.data.SettingsStore
import com.bbfg.player.data.WebDavConnection
import com.bbfg.player.player.MpvConfManager
import com.bbfg.player.ui.theme.contentSolidSurface
import com.bbfg.player.ui.theme.liquidGlassPressScale
import com.bbfg.player.ui.theme.liquidGlassSelectedNeutral
import com.bbfg.player.ui.theme.rememberLiquidGlassPalette
import com.bbfg.player.update.AppUpdater
import com.bbfg.player.util.DiagLog
import com.bbfg.player.util.formatSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val vm: SettingsViewModel = viewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    val windowLayout = rememberWindowLayout()
    val scope = rememberCoroutineScope()

    var page by remember { mutableStateOf(0) }
    var checkingUpdate by remember { mutableStateOf(false) }
    var skippedUpdateVersion by remember { mutableStateOf(AppUpdater.skippedVersion(context)) }

    BackHandler {
        if (page != 0) page = 0 else onBack()
    }

    var mpvConf by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        mpvConf = withContext(Dispatchers.IO) { vm.readMpvConf() }
    }

    var showConnDialog by remember { mutableStateOf(false) }
    var editConn by remember { mutableStateOf<WebDavConnection?>(null) }
    var showMacroDialog by remember { mutableStateOf(false) }
    var editMacro by remember { mutableStateOf<CustomMacro?>(null) }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        val text = readUriTextLimited(context, uri, MAX_IMPORT_CHARS)
                            ?: error("无法读取所选文件")
                        vm.importMacrosJson(text)
                    }
                }
                result.onSuccess { n ->
                    Toast.makeText(context, "已导入 $n 个宏", Toast.LENGTH_SHORT).show()
                }.onFailure {
                    Toast.makeText(context, "导入失败：${it.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        val json = vm.exportMacrosJson()
                        if (!writeUriText(context, uri, json)) error("无法写入所选文件")
                    }
                }
                result.onSuccess {
                    Toast.makeText(context, "已导出", Toast.LENGTH_SHORT).show()
                }.onFailure {
                    Toast.makeText(context, "导出失败：${it.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }
    val configImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        val text = readUriTextLimited(context, uri, MAX_IMPORT_CHARS)
                            ?: error("无法读取所选文件")
                        vm.importConfigJson(text)
                    }
                }
                result.onSuccess { msg ->
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }.onFailure {
                    Toast.makeText(context, "导入失败：${it.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }
    val configExportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        val json = vm.exportConfigJson()
                        if (!writeUriText(context, uri, json)) error("无法写入所选文件")
                    }
                }
                result.onSuccess {
                    Toast.makeText(context, "配置已导出（不含 WebDAV 密码）", Toast.LENGTH_SHORT).show()
                }.onFailure {
                    Toast.makeText(context, "导出失败：${it.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching { vm.addLocalRoot(uri) }.isSuccess
                }
                Toast.makeText(
                    context,
                    if (ok) "已添加本地文件夹" else "添加本地文件夹失败",
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }
    // [PATCH-05][2027-01-01 优化 08] 自动扫描整机视频媒体：按系统版本申请视频读取权限，
    // Android 14+ 同时申请 READ_MEDIA_VISUAL_USER_SELECTED 支持“选择部分视频”授权。
    val mediaPermissions: Array<String> = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
        )
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
            Manifest.permission.READ_MEDIA_VIDEO,
        )
        else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }
    val mediaPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        val fullGranted = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ->
                result[Manifest.permission.READ_MEDIA_VIDEO] == true
            else -> result[Manifest.permission.READ_EXTERNAL_STORAGE] == true
        }
        val partialGranted = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
            result[Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED] == true
        if (fullGranted || partialGranted) {
            vm.addDeviceVideosRoot()
            val msg = if (!fullGranted && partialGranted) {
                "已添加「整机视频」（当前仅可访问已选择的视频）"
            } else {
                "已添加「整机视频」媒体源"
            }
            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
        } else {
            Toast.makeText(context, "未授予读取视频权限，无法自动扫描", Toast.LENGTH_LONG).show()
        }
    }
    fun startDeviceVideoScan() {
        val fullGranted = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ->
                ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_VIDEO) ==
                    PackageManager.PERMISSION_GRANTED
            else ->
                ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) ==
                    PackageManager.PERMISSION_GRANTED
        }
        if (fullGranted) {
            vm.addDeviceVideosRoot()
            Toast.makeText(context, "已添加「整机视频」媒体源", Toast.LENGTH_SHORT).show()
        } else {
            mediaPermissionLauncher.launch(mediaPermissions)
        }
    }
    var confIssues by remember { mutableStateOf<List<String>?>(null) }
    var confPendingReload by remember { mutableStateOf(false) }
    fun saveConf(reload: Boolean) {
        val text = mpvConf
        val issues = MpvConfManager.validate(text)
        if (issues.isNotEmpty()) {
            confIssues = issues
            confPendingReload = reload
            return
        }
        scope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching { vm.saveMpvConf(text) }
            }
            if (saved.isFailure) {
                Toast.makeText(
                    context,
                    "保存失败：${saved.exceptionOrNull()?.message}",
                    Toast.LENGTH_LONG,
                ).show()
                return@launch
            }
            // mpv 内核重建依赖主线程 Handler，保存文件后再切回主线程执行
            if (reload) vm.reloadMpvCore()
            Toast.makeText(
                context,
                if (reload) "已保存并重载内核（当前播放已停止）" else "mpv.conf 已保存",
                Toast.LENGTH_SHORT,
            ).show()
        }
    }
    var diagFiles by remember { mutableStateOf(emptyList<java.io.File>()) }
    var diagView by remember { mutableStateOf<String?>(null) }
    var diagAnalysis by remember { mutableStateOf("正在分析日志…") }
    LaunchedEffect(Unit) {
        val loaded = withContext(Dispatchers.IO) {
            DiagLog.files() to DiagLog.analyze()
        }
        diagFiles = loaded.first
        diagAnalysis = loaded.second
    }
    val diagExport = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) {
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        val report = DiagLog.exportReport(context)
                        if (!writeUriText(context, uri, report)) error("无法写入所选文件")
                    }
                }
                result.onSuccess {
                    Toast.makeText(context, "诊断日志已导出", Toast.LENGTH_SHORT).show()
                }.onFailure {
                    Toast.makeText(context, "导出失败：${it.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    Column(Modifier.fillMaxWidth()) {
        TopAppBar(
            title = {
                Text(
                    when (page) {
                        1 -> "自定义宏"
                        2 -> "播放器配置"
                        3 -> "平滑插帧"
                        4 -> "已排除的文件夹目录"
                        else -> "设置"
                    },
                )
            },
            navigationIcon = {
                if (page != 0) {
                    IconButton(onClick = { page = 0 }) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "返回设置",
                        )
                    }
                }
            },
        )
        if (page == 0) LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 32.dp),
        ) {
            item { SectionHeader("更新检查") }
            item {
                SettingCard {
                    val onCheckUpdate: () -> Unit = {
                        if (!checkingUpdate) {
                            checkingUpdate = true
                            AppUpdater.checkNow(context, manual = true) { msg ->
                                checkingUpdate = false
                                skippedUpdateVersion = AppUpdater.skippedVersion(context)
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                    // [2026-12-29 手机适配] 窄屏时按钮排在版本信息下方，宽屏保持横向
                    if (windowLayout.isCompactWidth) {
                        Column(Modifier.fillMaxWidth()) {
                            Text(
                                "当前版本 v${BuildConfig.VERSION_NAME}（${BuildConfig.VERSION_CODE}）",
                                fontWeight = FontWeight.Medium,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                "通过 GitHub Releases 检查更新，应用内下载并调起系统安装器",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(8.dp))
                            UpdateCheckButton(checking = checkingUpdate, onClick = onCheckUpdate)
                        }
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "当前版本 v${BuildConfig.VERSION_NAME}（${BuildConfig.VERSION_CODE}）",
                                    fontWeight = FontWeight.Medium,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    "通过 GitHub Releases 检查更新，应用内下载并调起系统安装器",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(Modifier.size(8.dp))
                            UpdateCheckButton(checking = checkingUpdate, onClick = onCheckUpdate)
                        }
                    }
                    skippedUpdateVersion?.let { ver ->
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "已跳过版本 v$ver（启动时不再提示）",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            CapsuleButton(
                                text = "取消跳过",
                                onClick = {
                                    AppUpdater.clearSkippedVersion(context)
                                    skippedUpdateVersion = null
                                    Toast.makeText(context, "已恢复提示 v$ver", Toast.LENGTH_SHORT).show()
                                },
                            )
                        }
                    }
                }
            }

            item { SectionHeader("本地媒体") }
            items(state.localRoots, key = { it.id }) { root ->
                SettingCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Folder, contentDescription = null)
                        Spacer(Modifier.padding(6.dp))
                        Column(Modifier.weight(1f)) {
                            Text(root.name, fontWeight = FontWeight.Medium)
                            Text(
                                root.treeUri,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(onClick = { vm.deleteLocalRoot(root.id) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "移除")
                        }
                    }
                }
            }
            item {
                FlowRow(
                    Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    // [PATCH-05] 保留手动添加文件夹，并新增自动扫描整机视频媒体按钮
                    CapsuleButton(
                        text = "自动扫描整机视频",
                        onClick = { startDeviceVideoScan() },
                        accent = true,
                    )
                    CapsuleButton(
                        text = "添加文件夹",
                        onClick = { folderPicker.launch(null) },
                    )
                }
            }

            item { SectionHeader("已排除的目录") }
            // [PATCH-11/13] 设置页只保留一个入口，点击进入子页面查看/还原已排除目录，避免设置页过长
            item {
                SettingCard {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { page = 4 },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Filled.Folder, contentDescription = null)
                        Spacer(Modifier.padding(6.dp))
                        Column(Modifier.weight(1f)) {
                            Text("已排除的文件夹目录", fontWeight = FontWeight.Medium)
                            Text(
                                if (state.excludedVideoFolders.isEmpty()) {
                                    "暂无已排除的文件夹"
                                } else {
                                    "已排除 ${state.excludedVideoFolders.size} 个文件夹 · 点击查看或还原"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Icon(Icons.Filled.ChevronRight, contentDescription = null)
                    }
                }
            }

            item { SectionHeader("播放") }
            item {
                SettingCard {
                    SwitchRow(
                        title = "播完自动下一集",
                        subtitle = "同目录按名称顺序连播，仅限存在下一集时",
                        checked = state.autoNextEnabled,
                        onChange = { vm.setAutoNextEnabled(it) },
                    )
                    Spacer(Modifier.height(12.dp))
                    Text("屏幕方向", fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(6.dp))
                    ChoiceChips(
                        options = listOf(
                            SettingsStore.ORIENTATION_SYSTEM to "跟随系统",
                            SettingsStore.ORIENTATION_AUTO to "跟随视频",
                            SettingsStore.ORIENTATION_LANDSCAPE to "横屏",
                            SettingsStore.ORIENTATION_PORTRAIT to "竖屏",
                        ),
                        selected = state.orientationMode,
                        onSelect = { vm.setOrientationMode(it) },
                    )
                    Spacer(Modifier.height(12.dp))
                    SwitchRow(
                        title = "后台继续播放音频",
                        subtitle = "关闭时切到后台自动暂停",
                        checked = state.backgroundPlayMode ==
                            SettingsStore.BACKGROUND_CONTINUE,
                        onChange = {
                            vm.setBackgroundPlayMode(
                                if (it) {
                                    SettingsStore.BACKGROUND_CONTINUE
                                } else {
                                    SettingsStore.BACKGROUND_PAUSE
                                },
                            )
                        },
                    )
                    CapsuleButton(
                        text = "恢复播放默认",
                        onClick = { vm.resetPlaybackDefaults() },
                    )
                }
            }
            item { SectionHeader("实时信息胶囊") }
            item {
                SettingCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("实时信息胶囊（帧率 / 电量 / 时间）", fontWeight = FontWeight.Medium)
                            Text(
                                "统一开关：同时显示源帧率→实际帧率（播放中）、电量与 24 小时制时间；关闭后三者一起隐藏",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = state.fpsOverlayEnabled,
                            onCheckedChange = { vm.setFpsOverlayEnabled(it) },
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("显示位置（帧率 / 电量 / 时间统一调整）", fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(6.dp))
                    val positions = listOf(
                        listOf(
                            SettingsStore.FPS_POSITION_TOP_LEFT to "左上",
                            SettingsStore.FPS_POSITION_TOP_CENTER to "中上",
                            SettingsStore.FPS_POSITION_TOP_RIGHT to "右上",
                        ),
                        listOf(
                            SettingsStore.FPS_POSITION_BOTTOM_LEFT to "左下",
                            SettingsStore.FPS_POSITION_BOTTOM_CENTER to "中下",
                            SettingsStore.FPS_POSITION_BOTTOM_RIGHT to "右下",
                        ),
                    )
                    positions.forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { (value, label) ->
                                SettingGlassChip(
                                    selected = state.fpsOverlayPosition == value,
                                    onClick = { vm.setFpsOverlayPosition(value) },
                                    label = label,
                                    enabled = state.fpsOverlayEnabled,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "示例：25→100 表示真实输入 25fps、FXFG 实际呈现 100fps；" +
                            "绿色表示输出高于输入，橙色表示呈现低于输入。电量与时间与帧率同排显示、同开关控制。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            item { SectionHeader("主题") }
            item {
                SettingCard {
                    Text("主题", fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0 to "跟随系统", 1 to "深色", 2 to "浅色").forEach { (v, label) ->
                            SettingGlassChip(
                                selected = state.darkMode == v,
                                onClick = { vm.setTheme(state.dynamicColor, v) },
                                label = label,
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("动态色彩", fontWeight = FontWeight.Medium)
                            Text(
                                "Android 12+ 跟随壁纸取色",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = state.dynamicColor,
                            onCheckedChange = { vm.setTheme(it, state.darkMode) },
                        )
                    }
                    CapsuleButton(
                        text = "恢复外观默认",
                        onClick = { vm.resetAppearanceDefaults() },
                    )
                }
            }
            item { SectionHeader("插帧选项") }
            item {
                SettingCard {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { page = 3 },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("插帧与后处理", fontWeight = FontWeight.Medium)
                            Text(
                                frameGenSummary(state.frameGen),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(Icons.Filled.ChevronRight, contentDescription = null)
                    }
                    if (!state.framegenAvailable) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "FXFG 原生库未加载，插帧将回退为直通输出。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
            item { SectionHeader("高级设置") }
            item {
                SettingCard {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { page = 1 },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("自定义宏", fontWeight = FontWeight.Medium)
                            Text(
                                "Anime4K 等滤镜宏，支持导入与导出",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(Icons.Filled.ChevronRight, contentDescription = null)
                    }
                }
            }
            item {
                SettingCard {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { page = 2 },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("播放器配置 (mpv.conf)", fontWeight = FontWeight.Medium)
                            Text(
                                "编辑原始 mpv 配置并重载内核",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(Icons.Filled.ChevronRight, contentDescription = null)
                    }
                }
            }

            item { SectionHeader("内容备份与恢复") }
            item {
                SettingCard {
                    Text("导出/导入界面与播放配置", fontWeight = FontWeight.Medium)
                    Text(
                        "包含插帧、外观、播放行为与字幕偏好；不包含 WebDAV 密码。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CapsuleButton(
                            text = "导入配置",
                            onClick = {
                                configImportLauncher.launch(arrayOf("application/json", "text/plain"))
                            },
                        )
                        CapsuleButton(
                            text = "导出配置",
                            onClick = {
                                val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US)
                                    .format(Date())
                                configExportLauncher.launch("bbfg-config-$stamp.json")
                            },
                        )
                    }
                }
            }

            item { SectionHeader("诊断与崩溃日志") }
            item {
                SettingCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("运行状态", fontWeight = FontWeight.Medium)
                            Text(
                                DiagLog.statusLine(),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (DiagLog.previousRunCrashed()) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    val latest = diagFiles.firstOrNull()
                    Text(
                        if (latest != null) {
                            "最新日志：${latest.name} · ${formatSize(latest.length())}"
                        } else {
                            "暂无日志"
                        },
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Spacer(Modifier.height(8.dp))
                    // [2026-12-29 手机适配] FlowRow 自动换行，避免 4 个日志按钮在窄屏挤出屏幕
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        CapsuleButton(
                            text = "查看最新",
                            onClick = {
                                scope.launch {
                                    val loaded = withContext(Dispatchers.IO) {
                                        Triple(
                                            DiagLog.files(),
                                            DiagLog.analyze(),
                                            DiagLog.latest()?.let { DiagLog.read(it) },
                                        )
                                    }
                                    diagFiles = loaded.first
                                    diagAnalysis = loaded.second
                                    diagView = loaded.third
                                }
                            },
                            enabled = latest != null,
                        )
                        CapsuleButton(
                            text = "导出全部",
                            onClick = {
                                val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
                                diagExport.launch("bbfg-log-$stamp.txt")
                            },
                            accent = true,
                        )
                        CapsuleButton(
                            text = "复制最新",
                            onClick = {
                                scope.launch {
                                    val text = withContext(Dispatchers.IO) {
                                        DiagLog.latest()?.let { DiagLog.read(it).takeLast(200_000) }
                                    }
                                    if (text != null) {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE)
                                            as ClipboardManager
                                        cm.setPrimaryClip(
                                            ClipData.newPlainText("FXFG 日志", text),
                                        )
                                        Toast.makeText(context, "已复制最新日志", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            enabled = latest != null,
                        )
                        CapsuleButton(
                            text = "清理",
                            onClick = {
                                scope.launch {
                                    val loaded = withContext(Dispatchers.IO) {
                                        DiagLog.clearHistory()
                                        DiagLog.files() to DiagLog.analyze()
                                    }
                                    diagFiles = loaded.first
                                    diagAnalysis = loaded.second
                                    Toast.makeText(context, "已清理历史日志", Toast.LENGTH_SHORT).show()
                                }
                            },
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    if (DiagLog.previousRunCrashed()) {
                        Text(
                            "检测到上次异常退出，可导出或复制日志反馈。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    Text(
                        "设备：${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE} · " +
                            "ABI ${Build.SUPPORTED_ABIS.joinToString()}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        "闪退后打开这里，点「导出全部」保存日志文件并反馈；日志已自动隐藏密码与请求头。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        diagAnalysis,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item { SectionHeader("WebDAV 连接") }
            items(state.connections, key = { it.id }) { conn ->
                SettingCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(conn.name.ifBlank { conn.baseUrl }, fontWeight = FontWeight.Medium)
                            Text(
                                conn.baseUrl,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                if (conn.anonymous) "匿名访问" else "Basic · ${conn.username}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        IconButton(onClick = { editConn = conn; showConnDialog = true }) {
                            Icon(Icons.Filled.Edit, contentDescription = "编辑")
                        }
                        IconButton(onClick = { vm.deleteConnection(conn.id) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "删除")
                        }
                    }
                }
            }
            item {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    CapsuleButton(
                        text = "添加连接",
                        onClick = { editConn = null; showConnDialog = true },
                        accent = true,
                    )
                }
            }

            item { SectionHeader("关于") }
            item {
                SettingCard {
                    // [PATCH-14] 软件更名为 BB-fgplayer
                    Text(
                        "BB-fgplayer ${BuildConfig.VERSION_NAME}（${BuildConfig.VERSION_CODE}）",
                        fontWeight = FontWeight.Medium,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "基于 libmpv 的 Material 3 播放器，支持 WebDAV、外挂字幕、Anime4K 宏与 Frayxel (FXFG) 插帧管线。",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "第三方组件：libmpv (GPL-2.0+)、FFmpeg (GPL)、libplacebo (LGPL)、" +
                            "Anime4K (MIT/GPL)、OkHttp (Apache-2.0)、Jetpack Compose (Apache-2.0)。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            item {
                SettingCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Memory, contentDescription = null)
                        Spacer(Modifier.padding(4.dp))
                        Text("帧生成后端", fontWeight = FontWeight.Medium)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (state.framegenAvailable) {
                            "Frayxel (FXFG) Vulkan Compute 已加载（${state.framegenVersion}）"
                        } else {
                            "FXFG 原生库不可用"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (state.framegenAvailable) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                    )
                    Text(
                        "着色器：内置 SPIR-V，无需外部着色器或模型文件",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Frayxel 仅需 GPU 光流推理，模型与着色器已随原生库打包；当前为 SDR RGBA8 管线。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (page == 1) LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 32.dp),
        ) {
            items(state.macros, key = { it.id }) { macro ->
                SettingCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(macro.label, fontWeight = FontWeight.Medium)
                                if (macro.isToggle) {
                                    Text(
                                        "  开关",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                            Text(
                                macro.command.replace("\n", "  "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(onClick = { vm.moveMacro(macro.id, true) }) {
                            Icon(Icons.Filled.ArrowUpward, contentDescription = "上移")
                        }
                        IconButton(onClick = { vm.moveMacro(macro.id, false) }) {
                            Icon(Icons.Filled.ArrowDownward, contentDescription = "下移")
                        }
                        IconButton(onClick = { editMacro = macro; showMacroDialog = true }) {
                            Icon(Icons.Filled.Edit, contentDescription = "编辑")
                        }
                        IconButton(onClick = { vm.deleteMacro(macro.id) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "删除")
                        }
                    }
                }
            }
            item {
                Row(
                    Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CapsuleButton(
                        text = "添加",
                        onClick = { editMacro = null; showMacroDialog = true },
                        accent = true,
                    )
                    AssistChip(
                        onClick = {
                            importLauncher.launch(
                                arrayOf("application/json", "text/plain", "*/*"),
                            )
                        },
                        label = { Text("导入") },
                        leadingIcon = {
                            Icon(Icons.Filled.FileDownload, contentDescription = null)
                        },
                    )
                    AssistChip(
                        onClick = { exportLauncher.launch("bbfg_macros.json") },
                        label = { Text("导出") },
                        leadingIcon = {
                            Icon(Icons.Filled.FileUpload, contentDescription = null)
                        },
                    )
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }

        if (page == 2) LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 32.dp),
        ) {
            item {
                SettingCard {
                    Text("mpv.conf", fontWeight = FontWeight.Medium)
                    Text(
                        vm.mpvConfPath(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = mpvConf,
                        onValueChange = { mpvConf = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 180.dp),
                        textStyle = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                        ),
                        minLines = 8,
                        maxLines = 16,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CapsuleButton(text = "保存", onClick = { saveConf(false) }, accent = true)
                        CapsuleButton(
                            text = "恢复默认",
                            onClick = {
                                scope.launch {
                                    mpvConf = withContext(Dispatchers.IO) { vm.resetMpvConf() }
                                    Toast.makeText(context, "已恢复默认配置", Toast.LENGTH_SHORT).show()
                                }
                            },
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    CapsuleButton(text = "保存并重载内核", onClick = { saveConf(true) })
                    Text(
                        "保存后下次播放自动生效；重载内核会立即重建 mpv，并停止当前播放。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }

        if (page == 3) LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 32.dp),
        ) {
            item {
                FrameGenSettingsContent(
                    cfg = state.frameGen,
                    onChange = { vm.applyFrameGen(it) },
                )
            }
            item { Spacer(Modifier.height(24.dp)) }
        }

        // [PATCH-13] 已排除的文件夹目录子页面：完整列表仅在这里展示，支持逐个还原
        if (page == 4) LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 32.dp),
        ) {
            if (state.excludedVideoFolders.isEmpty()) {
                item {
                    SettingCard {
                        Text(
                            "暂无已排除的文件夹。\n在媒体库长按「整机视频」中的文件夹，选择「是」后即可在此查看并还原。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                item {
                    Text(
                        "以下文件夹已从媒体库的「整机视频」中隐藏。点击「还原」后，返回媒体库即可重新显示。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                    )
                }
                items(state.excludedVideoFolders, key = { it.id }) { folder ->
                    SettingCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Folder, contentDescription = null)
                            Spacer(Modifier.padding(6.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    folder.name,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    "整机视频文件夹 · 已从媒体库隐藏",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            CapsuleButton(
                                text = "还原",
                                onClick = {
                                    vm.restoreExcludedVideoFolder(folder.id)
                                    Toast.makeText(
                                        context,
                                        "已还原「${folder.name}」，返回媒体库即可重新显示",
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                },
                            )
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    if (showConnDialog) {
        ConnectionDialog(
            existing = editConn,
            testing = state.testing,
            testMessage = state.testMessage,
            onTest = { name, url, user, pass, anon ->
                val tmp = WebDavConnection(
                    id = editConn?.id ?: "tmp",
                    name = name,
                    baseUrl = if (url.contains("://")) url else "https://$url",
                    username = user,
                    anonymous = anon,
                )
                vm.testConnection(tmp, pass)
            },
            onDismiss = { showConnDialog = false; vm.clearTestMessage() },
            onSave = { name, url, user, pass, anon ->
                if (vm.saveConnection(editConn, name, url, user, pass, anon)) {
                    showConnDialog = false
                } else {
                    Toast.makeText(
                        context,
                        "保存连接失败：凭据加密失败，请重试",
                        Toast.LENGTH_LONG,
                    ).show()
                }
            },
        )
    }

    if (showMacroDialog) {
        MacroDialog(
            existing = editMacro,
            onDismiss = { showMacroDialog = false },
            onSave = { label, command, toggle, prop ->
                vm.saveMacro(editMacro, label, command, toggle, prop)
                showMacroDialog = false
            },
        )
    }

    confIssues?.let { issues ->
        AlertDialog(
            onDismissRequest = { confIssues = null },
            title = { Text("配置可能有问题") },
            text = {
                Column {
                    issues.forEach { msg -> Text("• $msg", style = MaterialTheme.typography.bodySmall) }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "仍要保存吗？危险项会在保存时自动修正。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                CapsuleButton(
                    text = "仍然保存",
                    accent = true,
                    onClick = {
                        val reload = confPendingReload
                        val text = mpvConf
                        confIssues = null
                        scope.launch {
                            val saved = withContext(Dispatchers.IO) {
                                runCatching { vm.saveMpvConf(text) }
                            }
                            if (saved.isFailure) {
                                Toast.makeText(
                                    context,
                                    "保存失败：${saved.exceptionOrNull()?.message}",
                                    Toast.LENGTH_LONG,
                                ).show()
                                return@launch
                            }
                            if (reload) vm.reloadMpvCore()
                            Toast.makeText(
                                context,
                                if (reload) "已保存并重载内核" else "mpv.conf 已保存",
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    },
                )
            },
            dismissButton = {
                CapsuleButton(text = "返回修改", onClick = { confIssues = null })
            },
        )
    }

    diagView?.let { text ->
        AlertDialog(
            onDismissRequest = { diagView = null },
            title = { Text("诊断日志") },
            text = {
                SelectionContainer {
                    Text(
                        text.takeLast(200_000),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                        ),
                        modifier = Modifier
                            .heightIn(max = 420.dp)
                            .verticalScroll(rememberScrollState()),
                    )
                }
            },
            confirmButton = {
                CapsuleButton(text = "关闭", onClick = { diagView = null })
            },
        )
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 20.dp, top = 20.dp, bottom = 6.dp),
    )
}

/**
 * [2026-12-30] 内容层去玻璃化：设置卡片改用标准实色表面（浅色纯白 / 深色 #151922）+ 0.5dp 极淡轮廓，
 * 不再使用玻璃反光边与液态玻璃。18dp 圆角，12 个区块排序保持不变。
 */
@Composable
private fun SettingCard(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val palette = rememberLiquidGlassPalette()
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .contentSolidSurface(shape = shape, palette = palette),
    ) {
        Column(Modifier.padding(16.dp), content = content)
    }
}

/** [2026-12-30] 设置页内容 Chip：中性单色选中态 + 实色未选中态，浅/深模式保持高对比清晰。 */
@Composable
private fun SettingGlassChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    enabled: Boolean = true,
) {
    val palette = rememberLiquidGlassPalette()
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(50)
    Box(
        modifier = Modifier
            // [2027-01-01 优化 14] 提升至 44dp 最小触控热区
            .heightIn(min = 44.dp)
            .liquidGlassPressScale(interaction)
            .then(
                if (selected) {
                    Modifier.liquidGlassSelectedNeutral(shape = shape, palette = palette)
                } else {
                    Modifier
                        .clip(shape)
                        .background(palette.chipFill, shape)
                        .border(1.dp, palette.contentOutline, shape)
                },
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = when {
                !enabled -> palette.chipText.copy(alpha = 0.35f)
                selected -> palette.textPrimary
                else -> palette.chipText
            },
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

/** [2026-12-29 手机适配] 设置页更新检查按钮，窄屏纵向 / 宽屏横向共用。 */
@Composable
private fun UpdateCheckButton(checking: Boolean, onClick: () -> Unit) {
    // [2027-01-01 优化 14] 更新检查按钮统一为清晰胶囊边界
    CapsuleButton(
        text = if (checking) "检查中…" else "检查更新",
        onClick = onClick,
        enabled = !checking,
        accent = true,
        minHeight = 46.dp,
    )
}

private fun frameGenSummary(cfg: FrameGenConfig): String {
    if (!cfg.enabled) return "已关闭 · 点击进入 Frayxel 设置"
    val parts = mutableListOf<String>()
    parts += if (cfg.fillDisplay) "自动倍率" else "${cfg.multiplier}×"
    parts += if (cfg.halfFlow) "半分辨率光流" else "全分辨率光流"
    if (cfg.performanceMode) parts += "性能着色器"
    if (cfg.wideMotion) parts += "宽域运动"
    if (cfg.gpuTiming) parts += "GPU 计时"
    if (cfg.bypass) parts += "直通"
    if (!cfg.thermalThrottleEnabled) parts += "温控降级关闭"
    return "已启用 · " + parts.joinToString(" · ")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SwitchRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Medium)
            if (!subtitle.isNullOrBlank()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> ChoiceChips(
    options: List<Pair<T, String>>,
    selected: T,
    enabled: Boolean = true,
    onSelect: (T) -> Unit,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEach { (value, label) ->
            SettingGlassChip(
                selected = selected == value,
                onClick = { onSelect(value) },
                label = label,
                enabled = enabled,
            )
        }
    }
}

@Composable
private fun FrameGenSettingsContent(
    cfg: FrameGenConfig,
    onChange: (FrameGenConfig) -> Unit,
) {
    Column {
        SectionHeader("Frayxel 帧生成")
        SettingCard {
            SwitchRow(
                title = "启用插帧（Frayxel FXFG）",
                subtitle = "mpv 输出到离屏 Surface，由 Frayxel Vulkan 生成过渡帧后呈现",
                checked = cfg.enabled,
                onChange = { onChange(cfg.copy(enabled = it)) },
            )
            Spacer(Modifier.height(10.dp))
            Text("输出倍率", fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(6.dp))
            ChoiceChips(
                options = listOf(
                    0 to "自动补满",
                    2 to "2×",
                    3 to "3×",
                    4 to "4×",
                    5 to "5×",
                    6 to "6×",
                ),
                selected = if (cfg.fillDisplay) 0 else cfg.multiplier,
                enabled = cfg.enabled,
                onSelect = { value ->
                    if (value == 0) {
                        onChange(cfg.copy(fillDisplay = true))
                    } else {
                        onChange(cfg.copy(fillDisplay = false, multiplier = value))
                    }
                },
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "自动补满按源帧率与屏幕刷新率选择 2×~6×；固定倍率按所选值运行。Frayxel 原生流上限为 6×。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            Text("着色器变体", fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(6.dp))
            ChoiceChips(
                options = listOf(
                    false to "标准 FXRT_STANDARD",
                    true to "性能 FXRT_PERFORMANCE",
                ),
                selected = cfg.performanceMode,
                enabled = cfg.enabled,
                onSelect = { onChange(cfg.copy(performanceMode = it)) },
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "性能变体使用轻量光流估算与融合着色器，GPU 负载更低；标准变体画质最好。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        SectionHeader("Frayxel 光流选项")
        SettingCard {
            Text("光流分辨率", fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(6.dp))
            ChoiceChips(
                options = listOf(
                    true to "半分辨率 FXRT_HALF_FLOW",
                    false to "全分辨率",
                ),
                selected = cfg.halfFlow,
                enabled = cfg.enabled,
                onSelect = { onChange(cfg.copy(halfFlow = it)) },
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "半分辨率只将运动估计减半，颜色仍按全分辨率采样，能明显降低 GPU 负载。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "提示：高分辨率片源建议优先使用 2× + 全分辨率 + 标准着色器；" +
                    "高倍率可能因原生库算法限制出现残影。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            SwitchRow(
                title = "宽域运动 FXRT_WIDE_MOTION",
                subtitle = "强制启用长距离搜索，快速平移画面更稳定；标准全分辨率 6 级金字塔已自动启用。",
                checked = cfg.wideMotion,
                enabled = cfg.enabled,
                onChange = { onChange(cfg.copy(wideMotion = it)) },
            )
            Spacer(Modifier.height(10.dp))
            SwitchRow(
                title = "GPU 计时 FXRT_TIMING",
                subtitle = "记录光流与融合阶段 GPU 耗时，用于诊断；会占用时间戳查询并略微增加开销。",
                checked = cfg.gpuTiming,
                enabled = cfg.enabled,
                onChange = { onChange(cfg.copy(gpuTiming = it)) },
            )
            Spacer(Modifier.height(10.dp))
            SwitchRow(
                title = "温控降级",
                subtitle = "严重过热或省电模式时自动降为性能着色器 + 半分辨率光流并限制 2×；关闭后始终保持用户设置。",
                checked = cfg.thermalThrottleEnabled,
                enabled = cfg.enabled,
                onChange = { onChange(cfg.copy(thermalThrottleEnabled = it)) },
            )
        }

        SectionHeader("诊断与兼容")
        SettingCard {
            SwitchRow(
                title = "直通对比（Bypass）",
                subtitle = "跳过 Frayxel 生成，只显示最新真实帧，用于 A/B 对比",
                checked = cfg.bypass,
                onChange = { onChange(cfg.copy(bypass = it)) },
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "FXFG 当前仅支持 SDR RGBA8 + FXRT_FLOW；HDR/SCRGB、FP16 着色器、" +
                    "CPU/NPU/GPU 后处理与模型 2× 均未接入。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private const val MAX_IMPORT_CHARS = 2 * 1024 * 1024

/** [2027-01-01 优化 06] 限制导入文件大小并避免在主线程读取用户选择的文档。 */
private fun readUriTextLimited(context: Context, uri: android.net.Uri, maxChars: Int): String? {
    val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
        val limit = maxChars.toLong() * 4L
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(32 * 1024)
        var total = 0L
        while (true) {
            val n = input.read(buf)
            if (n <= 0) break
            total += n
            if (total > limit) error("文件过大（上限约 ${maxChars / 1024 / 1024} MB）")
            out.write(buf, 0, n)
        }
        out.toByteArray()
    } ?: return null
    return bytes.toString(Charsets.UTF_8)
}

/** [2027-01-01 优化 06] 写入 SAF 文档；调用方需在 IO 线程执行。 */
private fun writeUriText(context: Context, uri: android.net.Uri, text: String): Boolean {
    return try {
        val out = context.contentResolver.openOutputStream(uri) ?: return false
        out.use { stream -> stream.write(text.toByteArray(Charsets.UTF_8)) }
        true
    } catch (_: Throwable) {
        false
    }
}

@Composable
private fun ConnectionDialog(
    existing: WebDavConnection?,
    testing: Boolean,
    testMessage: String?,
    onTest: (String, String, String, String, Boolean) -> Unit,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String?, Boolean) -> Unit,
) {
    var name by remember(existing?.id) { mutableStateOf(existing?.name ?: "") }
    var url by remember(existing?.id) { mutableStateOf(existing?.baseUrl ?: "") }
    var user by remember(existing?.id) { mutableStateOf(existing?.username ?: "") }
    var pass by remember(existing?.id) { mutableStateOf("") }
    var anon by remember(existing?.id) { mutableStateOf(existing?.anonymous ?: false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "添加 WebDAV 连接" else "编辑连接") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("服务器地址 (以 / 结尾)") },
                    placeholder = { Text("https://example.com/dav/") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (url.trim().startsWith("http://", ignoreCase = true)) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "注意：HTTP 为明文连接，账号密码与内容不会被加密，建议优先使用 HTTPS。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("匿名访问", modifier = Modifier.weight(1f))
                    Switch(checked = anon, onCheckedChange = { anon = it })
                }
                if (!anon) {
                    OutlinedTextField(
                        value = user,
                        onValueChange = { user = it },
                        label = { Text("用户名") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = pass,
                        onValueChange = { pass = it },
                        label = { Text("密码") },
                        placeholder = {
                            if (existing != null) Text("留空则不修改") else Text("")
                        },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (testMessage != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        testMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (testMessage.startsWith("OK")) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            CapsuleButton(
                text = "保存",
                accent = true,
                onClick = {
                    onSave(name, url, user, pass.ifBlank { null }, anon)
                },
                enabled = name.isNotBlank() && url.isNotBlank(),
            )
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CapsuleButton(
                    text = if (testing) "测试中…" else "测试",
                    onClick = { onTest(name, url, user, pass, anon) },
                    enabled = !testing,
                )
                CapsuleButton(text = "取消", onClick = onDismiss)
            }
        },
    )
}

@Composable
private fun MacroDialog(
    existing: CustomMacro?,
    onDismiss: () -> Unit,
    onSave: (String, String, Boolean, String?) -> Unit,
) {
    var label by remember(existing?.id) { mutableStateOf(existing?.label ?: "") }
    var command by remember(existing?.id) { mutableStateOf(existing?.command ?: "") }
    var toggle by remember(existing?.id) { mutableStateOf(existing?.isToggle ?: false) }
    var prop by remember(existing?.id) { mutableStateOf(existing?.toggleProperty ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "添加宏" else "编辑宏") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("按钮名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = command,
                    onValueChange = { command = it },
                    label = { Text("mpv 命令（每行一条）") },
                    placeholder = { Text("change-list glsl-shaders add \"~~/shaders/Anime4K/...\"") },
                    minLines = 4,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("开关型宏", modifier = Modifier.weight(1f))
                    Switch(checked = toggle, onCheckedChange = { toggle = it })
                }
                if (toggle) {
                    OutlinedTextField(
                        value = prop,
                        onValueChange = { prop = it },
                        label = { Text("绑定属性 (如 glsl-shaders)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            CapsuleButton(
                text = "保存",
                accent = true,
                onClick = { onSave(label, command, toggle, prop) },
                enabled = label.isNotBlank() && command.isNotBlank(),
            )
        },
        dismissButton = { CapsuleButton(text = "取消", onClick = onDismiss) },
    )
}
