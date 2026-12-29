# BB-fgplayer 功能扩展 TODO 进度

> 工作区：`BB-fgplayer`（BB-fgplayer v1.2.4 / `com.bbfg.player`）
> 规则：每完成 1 个小任务立即更新本文件；文本统一 UTF-8（无 BOM）。

- [x] T01 修复播放页侧边面板黑底黑字（PlayerSidePanel + Speed/Subtitle/Audio/More/TrackRow/InfoLine 白字）
  - 备注：PlayerSidePanel 固定 `Color(0xE6121717)` + `contentColor = Color.White`，内层包 `MaterialTheme(darkColorScheme(...))` 与 `CompositionLocalProvider(LocalContentColor provides Color.White)`；Speed/Subtitle/Audio/More/TrackRow/InfoLine 文字全部显式白色 / `0xFFD0D8D8` / 78% 白。
- [x] T02 数据模型与持久化（PlaybackMode + Playlist + 时长字段 + PlayerRequest playlistId/fromAllVideos）
  - 备注：`Models.kt` 新增 `MediaEntry.durationMs`、`PlaybackMode`（含中文 label 与 `next()`）、`PlaylistItem`、`Playlist`、`ChapterItem`；`SettingsStore` 新增 `playback_mode/playlists/volume_gain/sub_pos/sub_codepage/skip_intro_sec` 与完整播放列表 CRUD（空列表自动创建 default，删除最后保留 default）；`PlayerRequest` 与 `PlayerRequestSaver` 尾部兼容旧记录保存/恢复 `playlistId`、`fromAllVideos`。
- [x] T03 整机视频「所有视频」视图 + 时长扫描
  - 备注：`LocalRepository` 新增 `DEVICE_VIDEOS_ALL_URI`，`scanDeviceVideosByUrl` 支持 all 分支，bucket/all 扫描 projection 增加 `DURATION` 并填入 `durationMs`；`LibraryViewModel.switchDeviceVideoMode` 仅替换 crumbs 根节点；`LibraryScreen` 根视图加入「按文件夹 / 所有视频」FilterChip 切换、目标列表选择 + 「全部加入播放列表」/「随机播放全部」；所有视频点击带 `fromAllVideos`；网格/列表元信息追加时长。`assembleDebug` 编译通过（T01~T03）。
- [x] T04 新增「播放列表」Tab 页面 + 媒体库进度条/角标/长按菜单
  - 备注：新增 `PlaylistScreen.kt`（切换/新建/重命名/删除列表，顺序播放全部、随机播放全部、清空二次确认，单项移除与点击起播带 `playlistId`）；`AppRoot` Tab 顺序改为 媒体库/播放列表/历史/设置；`LibraryScreen` 网格按 history 画底部进度条与「已看完」角标；本地视频长按弹出操作菜单（加入播放列表可选目标、查看详情、二次确认删除，Android 10 捕获 `RecoverableSecurityException`、Android 11+ MediaStore 走 `createDeleteRequest`，SAF 走 `DocumentsContract.deleteDocument`）；「按文件夹」根目录长按排除确认弹窗保持不变。`assembleDebug` 编译通过。
- [x] T05 播放器内核封装（MpvController + PlayerState）
  - 备注：`PlayerState` 新增 `chapters/currentChapter/abLoopA/abLoopB/subPos/secondarySubId/subCodepage/aspectMode`；`MpvController` 新增 `setAspectMode`（fit/fill/stretch/16:9/4:3）、`addExternalSubtitle`、`addExternalAudio`、`setVolumeGain`（同时把 `volume-max` 放宽到 200）、`setSubPos`、`setSubCodepage`、`setSecondarySubtitle`、`setAbLoopA/B/clearAbLoop`、`frameStepForward/Backward`、`refreshChapters`（`chapter-list/count|i/time|i/title` + `chapter` 索引并监听 chapter 属性）、`seekToChapter`，全部带初始化判空与 runCatching；`FILE_LOADED` 时刷新章节。`assembleDebug` 编译通过。
- [x] T06 PlayerScreen 播放模式按钮 + 队列切换 + 播放列表侧边面板
  - 备注：`PlayerScreen` 从设置读取 `PlaybackMode`；`loadPlayableSiblings` 支持 `playlistId` 队列与 `fromAllVideos` 整机扫描队列；`state.eof` 连播与上一集/下一集按 单个循环/随机/顺序/列表循环 执行；`playEpisode` 保留 `playlistId/fromAllVideos`；倍速右侧新增播放模式循环按钮（图标+showHint+poke+持久化）；控制栏新增队列图标与 `PlaylistSheet`（高亮当前项、点击切集、X 移除并同步 `removeFromPlaylist`）；`ChaptersSheet` 已接入章节跳转。`assembleDebug` 编译通过。
- [x] T07 PlayerScreen 防误触锁屏 + 画面比例切换 + PiP 小窗
  - 备注：Manifest 为 `MainActivity` 加 `supportsPictureInPicture="true"`；`PlayerScreen` 新增 `screenLocked/unlockButtonVisible/pipActive`，锁屏遮罩拦截点击/拖动并屏蔽双击、长按与手势，点击屏幕显示解锁按钮且 5 秒自动隐藏，解锁后恢复控制栏；控制栏锁图标切锁屏；MoreSheet 新增「画面比例」Chip 组（fit/fill/stretch/16:9/4:3 → `setAspectMode`）；顶部新增 PiP 图标按 `pipRational`（钳制 0.4184~2.39）构建 `PictureInPictureParams` 并进入小窗，进入时隐藏控制栏/侧边面板，`ON_RESUME` 退出小窗后恢复 UI。`assembleDebug` 编译通过。
- [x] T08 PlayerScreen 外挂字幕/音轨手动加载 + 字幕进阶（位置/编码/双字幕）
  - 备注：`PlayerScreen` 增加 `OpenDocument` 字幕/音轨选择器，`resolveExternalMediaPath` 对 `content://` 用 `takePersistableUriPermission`（runCatching）并复制到 `cacheDir/external_media` 临时文件后传路径；SubtitleSheet 顶部「加载本地字幕」，新增位置（上移 -5 / 下移 +5 / 重置 100，持久化）、字幕编码 Chip（自动/UTF-8/GB18030/GBK/Big5，持久化）、次字幕（无 + 各字幕轨，调 `setSecondarySubtitle`）；AudioSheet 顶部「加载外部音轨」；进入播放器及 `state.ready` 后应用持久化的 `subPos/subCodepage`。`assembleDebug` 编译通过。
- [x] T09 PlayerScreen 音量增益 + 睡眠定时 + 章节/跳过片头 + AB 循环/逐帧
  - 备注：进入播放器及 `state.ready` 后按 `settings.volumeGain()` 恢复音量（不再写死 100）；MoreSheet 新增软件音量增益（100/125/150/175/200%）、定时关闭（关闭/15/30/60 分钟/播完本集，切换取消旧 `sleepTimerJob`，倒计时结束 `setPause(true)`+提示，「播完本集」在 `state.eof` 最前拦截暂停）、片头跳过（`跳过片头 (+Ns)` → `seekTo(position + skipIntroSec)`，+15s/-15s/重置 85s 持久化）、A-B 循环（设 A/设 B/清除 AB，显示 A/B 时间）与逐帧（上一帧/下一帧）；控制栏在 `state.chapters` 非空时显示章节图标打开 `ChaptersSheet`，点击 `seekToChapter` 并关闭面板。`assembleDebug` 编译通过。
- [x] T10 外部 Intent 打开（系统播放器）+ 最终全量编译验收
  - 备注：Manifest 为 `MainActivity` 增加 `ACTION_VIEW` + `DEFAULT` + `BROWSABLE` + `mimeType="video/*"` intent-filter；`MainActivity` 维护 `externalRequest` 状态，`onCreate`（仅 `savedInstanceState == null`）/`onNewIntent` 解析 `intent.data`（优先 `OpenableColumns.DISPLAY_NAME`，否则 `lastPathSegment`，兜底「外部视频」）；`AppRoot` 新增 `externalRequest/onExternalRequestConsumed`，`LaunchedEffect(externalRequest)` 赋值 `player` 并清空，避免旋转重复起播。最终 `assembleDebug` 零错误通过。
- [x] 补充：PlayerScreen UI 自动隐藏延时 3s → 5s（含解锁按钮 5s，解锁按钮 5 秒自动隐藏）

## 2026-12-28 插帧 P1 优化 + 跳过片头片尾重构

- [x] A1 默认光流分辨率改为全分辨率
  - 备注：`FrameGenConfig.halfFlow` 默认 `false`；`SettingsStore.frameGen()` 读取 `KEY_FG_FLOW` 默认值 `1f`，已有用户保存值保持不变。
- [x] A2 captureSize 对齐视频真实分辨率/旋转并自动重建捕获器
  - 备注：`MpvController.captureSize()` 优先使用 `videoWidth/videoHeight`（旋转 90/270 交换），无效时回退 `normalizeOrientation(displayW,H)`；长边上限 `min(屏幕长边, 1920)` 保持比例，最小 2，宽高向下偶数化；`video-params/rotate` 变化也会 `applyFrameGenOutput(force=false)`；`[lsfg] start/active` 日志补充 `video=WxH rot=R`。
- [x] A3 温控降级可控并显示「温控降级中」
  - 备注：`FrameGenConfig.thermalThrottleEnabled` 默认 `true`，新增 `SettingsStore` key `fg_thermal_throttle_enabled`，设置页与播放器插帧面板均可切换；关闭后不强制降级；开启时仅 `THERMAL_SEVERE` 或省电模式降级（性能着色器 + 半分辨率光流 + 2×），MODERATE 仅日志提示。`PlayerState.lsfgThermalThrottled` 在顶部 FXFG 状态（运行中时）与更多面板显示「温控降级中」/「温控降级」；导出/导入配置兼容该字段。
- [x] A4 捕获丢帧诊断日志补充
  - 备注：`[lsfg-cap]` 汇总追加 `mpvEstFrames=estimated-frame-count`、`mpvDropped`（解码丢帧）、`mpvVoDropped`（渲染丢帧）；保持 RGBA_8888、maxImages=5、usage=0x303 不变。
- [x] B1 跳过片头/片尾入口调整
  - 备注：`MoreSheet` 中原「片头跳过」整段 UI 与 `skipIntroSec/onSkipIntro*/onSkipIntroAdjust/onSkipIntroReset` 参数全部移除；`PlayerControls` 在播放模式按钮旁新增独立「跳片头尾」按钮（`Icons.Filled.SkipNext` + 文本），任一开关开启时按钮以主题色 + 粗体高亮，点击打开 `PlayerSheet.SkipMarkers` 面板。
- [x] B2 跳过配置持久化（默认关闭、片头/片尾独立）
  - 备注：`SettingsStore` 新增 `skip_intro_enabled`（默认 false）、`skip_outro_enabled`（默认 false）、`skip_outro_sec`（默认 90，0..600）；`skip_intro_sec` 保留原 key，默认 85，范围改为 0..600；旧版升级后片头/片尾均保持关闭。
- [x] B3 跳过设置面板 + 拖动预览图
  - 备注：新增 `ui/SkipMarkerPanel.kt`（由 `PlayerSidePanel` 提供固定深色半透明底 + 白字）：两个独立 Switch、编辑模式 Chip（设置片头/设置片尾）、深色 Slider、清除全部（关闭）与完成；片头滑块 0..min(duration,600)，片尾滑块在已知时长时选择触发位置（范围最后 600 秒）并换算 `skipOutroSec=(duration-targetPos).coerceIn(0,600)`，未知时长时直接选择距结尾秒数；面板内实时显示 `距结尾 mm:ss / 触发位置 mm:ss`；「设为当前播放位置」辅助定位；开关/时长变化后短暂显示「✓ 已保存并实时生效」反馈。滑块上方预览卡片：本地 `file://`/`content://` 在 IO 线程用 `MediaMetadataRetriever.getFrameAtTime(timeUs, OPTION_CLOSEST_SYNC)` 抽帧，120ms 防抖、LruCache（12MB，缩到长边 384px），Fit + 暗底边框；网络流/失败/时长未知显示带时间标签的占位卡片；`DisposableEffect` 退出面板或切换视频时清空缓存，Retriever 在 `finally` 中 release。
- [x] B4 自动跳过片头/片尾（每个视频每轮仅触发一次）
  - 备注：`MpvController` 在 `FILE_LOADED` 将 `PlayerState.ready=true`、`load()` 重置为 false；`PlayerScreen` 以 `remember(activeRequest.url, state.ready)` 维护 `introSkipHandled/outroSkipHandled`。片头：仅当 `skipIntroEnabled && skipIntroSec>0 && duration>skipIntroSec+10 && position<skipIntroSec` 时 `seekTo(skipIntroSec)` 并提示「已跳过片头 mm:ss」。片尾：仅当 `skipOutroEnabled && skipOutroSec>0 && duration>skipOutroSec+10 && position>=duration-skipOutroSec-0.15` 时触发一次；若「定时关闭=播完本集」则标记后让本集自然结束；否则通过 `nextEntryForMode()`（SINGLE_LOOP/SHUFFLE/SEQUENTIAL 且 autoNextEnabled/LIST_LOOP）切下一集并提示「已跳过片尾，播放下一集」，无下一集时 `seekTo(duration)`+暂停并提示「已跳过片尾」；EOF 自然连播复用同一 `nextEntryForMode()`。
- [x] C 全量编译验证
  - 备注：`pwsh -NoProfile -File scripts\build-apk.ps1 -Task assembleDebug` 通过（BUILD SUCCESSFUL，0 编译错误）；APK `app/build/outputs/apk/debug/app-debug.apk`，77,388,431 字节（73.80 MB），SHA-256 `B0494CAD4E0276DB0C675F6A7CFC9A237DA64768FAE1127B3F032C74AEBE105B`；已复制到桌面并清理工作区 APK；未改动 `libfxfg-android.so`、`libc++_shared.so`、`egl-output-format=rgba8` 兜底与包名 `com.bbfg.player`。

## 2026-12-28 画面拉伸修复 + 播放器 UI 优化 + More 面板重排

- [x] P0 修复视频被拉伸与画面比例切换失效
  - 备注：`PlayerScreen` 播放区外层改为纯黑 + `clipToBounds()` 容器，新增 `Modifier.aspectControlledFrame(mode, videoWidth, videoHeight, videoRotation)` 按 5 种比例计算 SurfaceView 几何：`fit` 按视频真实比例居中适配（黑底填充）；`fill` 按视频比例等比放大覆盖整屏并裁掉超出部分；`stretch` 铺满全屏；`16:9`/`4:3` 按固定比例居中适配；旋转 90/270 时交换宽高。`MpvController` 在 FXFG 抓帧 Surface 上强制 `keepaspect=yes`、`panscan=0`、`video-aspect-override=-1`；直通显示 Surface 按模式应用同等效果（`stretch` 用 `keepaspect=no`，`16:9`/`4:3` 用对应 override），`setAspectMode` 不再设置 `panscan=1.0`；移除表面尺寸的屏幕方向二次转置，避免竖屏视频在横屏内被错误拉伸；`captureSize()` 仍按视频原始宽高比抓帧（长边 ≤1920、偶数对齐）。
- [x] P1 播放器 UI 布局优化 + 截图按钮外移
  - 备注：新增居中 `PrimaryPlaybackRow`：播放/暂停 68dp 圆形按钮，上一集/下一集 52dp，间距 32dp，位于进度条下方独立成行；`SeekBarRow` 移除小号主控按钮，改为 `fillMaxWidth(0.92f)` + `widthIn(max=720.dp)` 居中；控制栏功能按钮改为 `FlowRow` 自动换行，所有文字按钮 `heightIn(min=48.dp)`、`CircleIconButton` 默认 48dp、图标按钮 48dp 触控区。`MoreSheet` 移除「截图到相册」按钮及 `onScreenshot` 参数，在进度条上方快捷栏新增相机图标 +「截图」按钮，直接调用原 `MpvController.screenshot` 并通过 `showHint` 显示成功/失败。
- [x] P1 More 面板 Chip 高亮统一与内容重排
  - 备注：新增 `ui/PanelChips.kt` 的 `PanelFilterChip`：选中态 `Color(0xFF00A896)` 填充 + 纯白粗体 + `Color(0xFF66FFF2)` 描边；未选中态 8% 白底 + `Color(0xFFD0D8D8)` 文字 + 22% 白描边；覆盖 MoreSheet（画面比例/音量/定时/输出倍率/着色器/光流）、SpeedSheet、SubtitleSheet 及 SkipMarkerPanel（同侧边面板体系）。MoreSheet 顺序调整为：画面比例 → 软件音量增益 → 定时关闭 → A-B 循环与逐帧 → Frayxel 插帧 → 导出日志 → 播放信息（分辨率/帧率/解码/FXFG 状态等只读信息整体置底）。
- [x] P2 3840x1634 @ 25fps 抓帧与诊断优化
  - 备注：P0 后 FXFG 抓帧不再使用 `panscan=1.0`，`captureSize()` 对 3840x1634 输出 `1920x816`；`[lsfg] start/active` 日志新增 `aspect`、`hwdec`、`hwdecCurrent`、`scale`、`deband`、`ditherDepth`，并保留 `video/rot/capture/mult/flow/perf/wide/timing/thermal` 字段；`[mpv-geom]` 增加 `video-aspect-override` 对照。`MpvConfManager` 默认 mpv.conf 注释补充画面比例策略及 panscan 说明；MoreSheet 与设置页插帧说明新增「高分辨率片源建议优先使用 2× + 全分辨率 + 标准着色器；高倍率可能因原生库算法限制出现残影」提示。
- [x] 验证与构建（2026-12-28 画面拉伸修复 + UI 优化）
  - 备注：`pwsh -NoProfile -File scripts\build-apk.ps1 -Task assembleDebug` 通过（BUILD SUCCESSFUL，0 编译错误）；APK `app/build/outputs/apk/debug/app-debug.apk`，76,135,479 字节（72.61 MB），SHA-256 `2B5506D0EF3264EC6480C8A586D178F11EBC5E0D860ADC8B9DFC8A322FC11C2C`；已复制到桌面 `BB-fgplayer_1.2.0_vc11_debug_arm64-v8a.apk` 并清理工作区 APK；未改动 `libfxfg-android.so`、`libc++_shared.so`、`egl-output-format=rgba8` 兜底与包名 `com.bbfg.player`。

### 2026-12-28 追加：快捷栏文字说明 + 自动隐藏 8 秒 + 画中画/更多入口调整

- [x] 快捷栏按钮全部补充文字说明
  - 备注：`PlayerScreen` 进度条上方快捷栏的章节、播放列表、字幕、音轨、旋转、锁屏全部由纯 `IconButton` 改为 `TextButton`（图标 20dp + 文字，最小高度 48dp，`FlowRow` 自动换行）；播放列表文案与入口统一为「播放列表」，旋转显示「旋转」，锁屏显示「锁屏」。
- [x] 控制栏自动隐藏延长至 8 秒
  - 备注：`controlsVisible` 自动隐藏 `LaunchedEffect` 的 `delay` 由 5,000ms 改为 8,000ms（仅控制栏；解锁按钮与提示仍为 5 秒）；交互计数 `poke()` 仍会重置 8 秒倒计时。
- [x] 画中画入口移至快捷栏
  - 备注：移除右上角标题栏的 `CircleIconButton(PictureInPictureAlt)`，在进度条上方快捷栏新增「画中画」`TextButton`（图标 + 文字，最小高度 48dp），沿用原 `onEnterPip` 逻辑。
- [x] 「更多选项面板」入口增强显眼度
  - 备注：右上角入口改为圆角边框按钮（1.5dp 85% 白描边 + 半透明黑底 + 最小高度 48dp），三点图标由 22dp 放大到 32dp，并在右侧标注「更多选项面板」。
- [x] 验证与构建（追加改动）
  - 备注：`pwsh -NoProfile -File scripts\build-apk.ps1 -Task assembleDebug` 通过（BUILD SUCCESSFUL，0 编译错误）；APK `app/build/outputs/apk/debug/app-debug.apk`，77,384,051 字节（73.80 MB），SHA-256 `C6BABEB4DC25D43A46E3714B2BED8078485E9D72227FF3E19BBD169A845C64BE`；已复制到桌面 `BB-fgplayer_1.2.0_vc11_debug_arm64-v8a.apk` 并清理工作区 APK；未改动 `libfxfg-android.so`、`libc++_shared.so`、`egl-output-format=rgba8` 兜底与包名 `com.bbfg.player`。

### 2026-12-28 追加：统一 Chip 风格 + 插帧选项上移 + 操作按钮放大分两行

- [x] 进度条上方操作按钮统一为插帧选项同款 Chip
  - 备注：`PanelChips.kt` 新增 `PanelActionChip`（基于 `FilterChip`，与 `PanelFilterChip` 共用胶囊圆角、未选中 8% 白底 + 22% 白描边、选中 `#00A896` 填充 + `#66FFF2` 描边及纯白粗体）；新增工具栏统一尺寸 `PanelToolbarChipHeight = 52.dp`、`PanelToolbarChipFontSize = 15.sp`，`PanelFilterChip` 支持 `height/fontSize` 参数（侧边面板默认仍为 44dp/14sp）。`PlayerScreen` 中倍速、播放模式、跳片头尾、截图、画中画、章节、播放列表、字幕、音轨、旋转、锁屏全部改用 `PanelActionChip`（图标 22dp + 文字），跳片头尾在启用时保持高亮选中态。
- [x] 「插帧选项」整行移至屏幕顶部
  - 备注：原位于进度条上方的 FXFG 插帧 FlowRow（插帧开关/自动/2×–6×/着色器标准与性能/光流全分辨率与半分辨率）移动到顶部标题栏与「更多选项面板」按钮下方，居中换行排列，尺寸同步为 52dp/15sp。
- [x] 操作按钮放大并支持两行居中排布
  - 备注：进度条上方操作按钮 FlowRow 使用 `widthIn(max = 980.dp).fillMaxWidth()` 限制在 980dp 内居中，水平/垂直间距 8dp；即使宽屏也自然分成两行，不再挤成一行小按钮。
- [x] 验证与构建（统一 Chip 风格改动）
  - 备注：`pwsh -NoProfile -File scripts\build-apk.ps1 -Task assembleDebug` 通过（BUILD SUCCESSFUL，0 编译错误）；APK `app/build/outputs/apk/debug/app-debug.apk`，75,976,523 字节（72.46 MB），SHA-256 `3391C8F9DFB6EB517DB4AE6EC2EBE5ACACC89D4ABFAC1C1DEC7C0B2A35E2E221`；已复制到桌面 `BB-fgplayer_1.2.0_vc11_debug_arm64-v8a.apk` 并清理工作区 APK；未改动 `libfxfg-android.so`、`libc++_shared.so`、`egl-output-format=rgba8` 兜底与包名 `com.bbfg.player`。

## 2026-12-28 v1.2.1（versionCode 12）发布前收尾

- [x] 版本号与文档更新
  - 备注：`app/build.gradle.kts` 升至 `versionName = 1.2.1`、`versionCode = 12`；`README.md` 顶部更新摘要与 Release 下载指引改为 v1.2.1 / `BB-fgplayer_1.2.1_vc12_debug_arm64-v8a.apk`，覆盖画面比例与插帧、跳过片头片尾、播放器 UI、媒体库/播放列表/历史等本轮全部改动；历史版本说明保留。
- [x] 播放页 UI 细节调整
  - 备注：顶部插帧选项缩小为 `PanelTopChipHeight = 40.dp` / `PanelTopChipFontSize = 13.sp`；进度条上方操作按钮放入带底色（`0xFF10282A` 86%）与描边的圆角面板并固定均衡拆成两行（第一行 6/5 个，第二行 5 个），「锁屏」文案改为「防误触锁屏」；`PlaybackModeSheet` 弹出选项面板取代循环切换；`MoreSheet` 的设 A/设 B/清除 AB/上一帧/下一帧改用 `PanelFilterChip`；UI 自动隐藏改为播放中 5 秒、暂停时 10 秒；移除「继续播放」`resumePrompt` 提示条；切集关闭侧边面板、跳过片头面板仅手动入口打开。
- [x] 截图「截图超时」修复
  - 备注：`MpvController.screenshot` 对 `hwdec-current` 为零拷贝 `mediacodec`（非 `-copy`）直接 `PixelCopy` 抓取当前显示 Surface 并编码 PNG 保存相册；软解/copy 模式优先 mpv `screenshot-to-file`（超时 2 秒），失败/超时自动回退 `PixelCopy`；补充 `[screenshot]` 诊断日志与错误码提示，复用原 `saveScreenshotToGallery`。
- [x] 媒体库 / 播放列表 / 历史优化
  - 备注：`MediaEntry` 新增 `localPath`；`LocalRepository` 补查 `DATA/RELATIVE_PATH/BUCKET_DISPLAY_NAME` 与 SAF `documentId` 解析完整目录地址，新增 `findFolderNameForVideo()`；`LibraryScreen` 缩略图模式下文件夹改为紧凑小图标（40dp 底框 + 22dp 图标）并去掉「文件夹」文字，列表模式在名称下方显示「目录：完整路径」，顶部新增多选（全选/取消全选/批量加入播放列表/退出），彻底移除长按删除本地文件与删除确认弹窗；`PlaylistScreen` 新增多选批量移出并保留单项移出；`HistoryScreen` 在视频名下方显示「目录：完整路径」，长路径完整换行不截断。
- [x] 发布前验证与构建
  - 备注：`pwsh -NoProfile -File scripts\build-apk.ps1 -Task assembleDebug` 通过（BUILD SUCCESSFUL，0 编译错误）；APK `app/build/outputs/apk/debug/app-debug.apk`，76,209,195 字节（72.68 MB），SHA-256 `80C549EA98AAAB8A22794C47DAE98D240E49D904114377F190DEA75669F66F74`；已复制到桌面 `BB-fgplayer_1.2.1_vc12_debug_arm64-v8a.apk` 并清理工作区 APK；未改动 `libfxfg-android.so`、`libc++_shared.so`、`egl-output-format=rgba8` 兜底与包名 `com.bbfg.player`。

### 2026-12-28 追加：媒体库等高文件夹卡片 + 整页滚动 + 清新活力 UI 改版

- [x] 媒体库缩略图模式文件夹与视频卡片等高
  - 备注：`MediaGridCard` 重写为 18dp 大圆角卡片：文件夹预览区改为与视频一致的 1:1 正方形（彩色渐变 + 双层半透明圆 + 46dp 文件夹图标），标题统一 `minLines=2 / maxLines=2`、元信息固定一行，使所有文件夹卡片及视频卡片高度完全一致；新增 `BrandColors.folderGradient(seed)` 按路径稳定取 5 套渐变。
- [x] 媒体库整页滚动（横竖屏一致）
  - 备注：`LibraryScreen` 原固定在列表上方的源选择、按文件夹/所有视频分段切换、所有视频批量操作、搜索框、当前路径、继续观看、错误提示全部抽为 `LibraryHeader`，作为 `LazyVerticalGrid` 全宽头部项 / `LazyColumn` 头部项随列表一起滚动；`TopAppBar` 保持固定；空/加载/错误状态抽为 `LibraryStatus` 并由列表项承载。
- [x] 界面整体改版（参考 Infuse / VidHub / Nova 的圆角卡片 + 柔和渐变 + 高对比强调色）
  - 备注：新增 `ui/theme/Brand.kt`（青绿/天蓝/琥珀/珊瑚品牌色、`brandScreenBrush()` 顶部光晕渐变、`BrandActionPill` 胶囊按钮）；`Theme.kt` 重写浅色/深色完整 Material 3 色板并补齐 `surfaceContainer*`；`SettingsStore.dynamicColor()` 默认改为 `false`、`ThemeState` 与重置默认同步为 `false`（设置页仍可手动开启动态取色）；`AppRoot` 全屏渐变背景 + 半透明底部导航 + 胶囊选中态；`LibraryScreen` 源选择/分类切换/搜索/继续观看/列表项全部改为圆角卡片与胶囊按钮；`HistoryScreen` 改为顶部渐变标题 + 圆角搜索框 + 日期分组圆点 + 渐变播放按钮卡片的播放历史列表（含进度条、目录、删除）；`PlaylistScreen` 改为胶囊播放列表选择器 + 彩色胶囊工具栏 + 渐变播放按钮卡片列表 + 空状态插画。
- [x] 验证与构建（UI 改版）
  - 备注：`pwsh -NoProfile -File scripts\build-apk.ps1 -Task assembleDebug` 通过（BUILD SUCCESSFUL，0 编译错误）；APK `app/build/outputs/apk/debug/app-debug.apk`，76,096,635 字节（72.57 MB），SHA-256 `09CDD955B6FDF754A17B2AF9EA14390155B3720F459D4179D25E4D574779AB3C`；已复制到桌面 `BB-fgplayer_1.2.1_vc12_debug_arm64-v8a.apk` 并清理工作区 APK；未改动 `libfxfg-android.so`、`libc++_shared.so`、`egl-output-format=rgba8` 兜底与包名 `com.bbfg.player`。

### 2026-12-28 修复：深色模式文字颜色 + 取消全屏渐变背景 + 动态色彩默认开启

- [x] 修复设置页等深色模式下大量文字仍为黑色
  - 备注：根因是 `AppRoot` 使用透明 `Scaffold` 且根 `Box` 只设置背景未提供内容色，`MaterialTheme` 不会自动设置 `LocalContentColor`，未显式写 `color` 的 `Text`（设置页大量使用）回落到默认黑色。修复：`AppRoot` 最外层 `CompositionLocalProvider(LocalContentColor provides scheme.onBackground)`，同时 `Scaffold(contentColor = scheme.onBackground, containerColor = Color.Transparent)`；浅色/深色切换时默认文字自动跟随 `onBackground`。
- [x] 取消全屏渐变背景
  - 备注：`AppRoot` 根背景改为 `MaterialTheme.colorScheme.background` 纯色，移除 `brandScreenBrush()` 函数及引用；保留卡片渐变、渐变播放按钮、胶囊按钮等局部设计。
- [x] 动态色彩默认恢复开启
  - 备注：`SettingsStore.dynamicColor()` 默认恢复 `true`，`ThemeState.dynamic`、`LsfgTheme(dynamicColor = true)`、`SettingsViewModel` 重置默认同步恢复为 `true`；Android 12+ 默认跟随壁纸取色，用户关闭后使用内置青绿/深色配色；`README.md` 已同步更新。
- [x] 验证与构建（修复后）
  - 备注：`pwsh -NoProfile -File scripts\build-apk.ps1 -Task assembleDebug` 通过（BUILD SUCCESSFUL，0 编译错误）；APK `app/build/outputs/apk/debug/app-debug.apk`，76,097,779 字节（72.57 MB），SHA-256 `48C9588B6D776F99E304FA88F97D756960FE2B4727FA3F25C620337B97A2C930`；已覆盖复制到桌面 `BB-fgplayer_1.2.1_vc12_debug_arm64-v8a.apk` 并清理工作区 APK；未改动 `libfxfg-android.so`、`libc++_shared.so`、`egl-output-format=rgba8` 兜底与包名 `com.bbfg.player`。

### 2026-12-28 收尾：播放页操作区偏蓝色调 + 按钮间距放宽

- [x] 进度条上方操作按钮间距放宽
  - 备注：`PlayerScreen` 操作面板两行 `FlowRow` 水平间距由 8dp 增至 12dp、垂直间距由 8dp 增至 11dp，面板内边距 14dp/11dp、面板最大宽度 1040dp，按钮不再拥挤。
- [x] 操作区整体色调偏蓝
  - 备注：面板底色由 `0xFF10282A` 深绿改为 `0xFF101F30` 深蓝（90%）、描边改为天蓝 `0xFF8FD6FF`（34%）；`PanelActionChip` 新增未选中/选中容器与描边颜色参数，`PlayerActionChip` 统一传入蓝调（未选中 `0xB8D9F2` 10% 底/30% 边，选中 `0xFF1E6FA8` 底 + `0xFF8FD6FF` 边）；顶部插帧栏保持青绿不变。
- [x] 验证与构建（收尾）
  - 备注：`pwsh -NoProfile -File scripts\build-apk.ps1 -Task assembleDebug` 通过（BUILD SUCCESSFUL，0 编译错误）；APK `app/build/outputs/apk/debug/app-debug.apk`，76,098,247 字节（72.57 MB），SHA-256 `B8F8759312CE4BDCF617F78BC72F2BB3E90FC41455FB9E80063DAB86C46F5083`；已覆盖复制到桌面 `BB-fgplayer_1.2.1_vc12_debug_arm64-v8a.apk` 并清理工作区 APK；未改动 `libfxfg-android.so`、`libc++_shared.so`、`egl-output-format=rgba8` 兜底与包名 `com.bbfg.player`。

### 2026-12-28 新增：GitHub Releases 应用内检查更新 / 下载 / 安装

- [x] 更新检查（GitHub Releases API）
  - 备注：新增 `update/AppUpdater.kt`：请求 `https://api.github.com/repos/mengziBB/BB-fgplayer/releases/latest`，解析 `tag_name/name/body/html_url/published_at/assets`，优先选择含 `arm64-v8a` 的 `.apk` 附件；版本号归一化后与 `BuildConfig.VERSION_NAME` 逐段比较；自动检查 24 小时冷却（`app_updater` SharedPreferences 记录 `last_check_ms`），网络失败静默不打扰；支持「跳过此版本」持久化与恢复。
- [x] 更新弹窗（Compose）
  - 备注：新增 `ui/UpdateDialog.kt`：发现新版本显示版本号、更新说明（可滚动）、安装包名与大小，按钮「立即更新 / 稍后再说 / 跳过此版本 / 浏览器打开」；下载中显示进度条、百分比、已下载/总大小，可取消；下载完成提示安装；失败显示原因并支持重试/重新下载；通过 `UpdateDialogHostConnected` 独立订阅状态，下载进度刷新不引起主界面重组。
- [x] 应用内下载、SHA-256 校验与系统安装器
  - 备注：OkHttp 流式下载 APK 到 `cacheDir/updates`（64KB 缓冲、100ms 节流刷新进度，启动/下载前清理旧缓存）；SHA-256 依次取 Release Asset `digest`（`sha256:`）、更新说明 `SHA-256:` 或 APK 文件名行内 64 位十六进制，校验失败删除临时包并提示；下载完成通过 `FileProvider`（authority `${applicationId}.fileprovider`）转 `content://` + `ACTION_VIEW` 调起系统安装器；Android 8+ 检查 `canRequestPackageInstalls()`，未授权时跳转「安装未知应用」设置，AppRoot `ON_RESUME` 自动继续安装。
- [x] Manifest / 资源 / 设置页入口
  - 备注：`AndroidManifest.xml` 新增 `REQUEST_INSTALL_PACKAGES` 权限与 `androidx.core.content.FileProvider`（仅暴露 `cacheDir/updates/`）；新增 `res/xml/file_paths.xml`；`AppRoot` 启动后台静默检查 + 挂载更新弹窗 + 生命周期回调解处理授权返回；`SettingsScreen` 新增「更新」卡片：显示当前 `BuildConfig.VERSION_NAME/VERSION_CODE`、手动「检查更新」按钮（检查中状态）、已跳过版本及「取消跳过」；「关于」版本文案改为从 `BuildConfig` 读取（修正原来硬编码 1.1.0）；`README.md` 同步并提示覆盖安装需固定签名。
- [x] 验证与构建（应用内更新）
  - 备注：已用代理访问 GitHub API 确认真实返回包含 `tag_name=v1.2.0`、`assets[].digest=sha256:...`，与解析/校验逻辑一致；`pwsh -NoProfile -File scripts\build-apk.ps1 -Task assembleDebug` 通过（BUILD SUCCESSFUL，0 编译错误）；APK `app/build/outputs/apk/debug/app-debug.apk`，77,813,990 字节（74.21 MB），SHA-256 `026EDCF2D8B138CEC6CC5E051BDA53FBF235A188EE53C3710E2DADE1FF3B7C91`；已覆盖复制到桌面 `BB-fgplayer_1.2.1_vc12_debug_arm64-v8a.apk` 并清理工作区 APK；未改动 `libfxfg-android.so`、`libc++_shared.so`、`egl-output-format=rgba8` 兜底与包名 `com.bbfg.player`。

#### 2026-12-28 修复：检查更新遇到 GitHub API 403 限流

- [x] API 403/429 自动回退到 GitHub Releases 网页（不消耗 API 配额）
  - 备注：真机手动检查触发 `GitHub API 请求过于频繁（HTTP 403）`（VPN/共享出口 IP 未认证 API 60 次/小时耗尽）。`AppUpdater.fetchLatestRelease(context)` 改为 API 优先、失败自动回退：① `GET https://github.com/mengziBB/BB-fgplayer/releases/latest` 跟随重定向取 tag；② `GET /releases.atom` 取对应条目标题与更新说明（`Html.fromHtml` 转纯文本，失败用占位说明）；③ `GET /releases/expanded_assets/<tag>` 解析 APK 链接、文件名与页面上的 `sha256:` 摘要，仍可做完整性校验；解析失败才抛错，错误信息合并 API 与网页回退原因。
  - 备注：API 返回 403/429 时按 `X-RateLimit-Reset`（至少 5 分钟、默认 30 分钟）记录 `api_blocked_until_ms`，冷却期内直接走网页回退，避免每次重复撞限流。
  - 备注：已用代理实测 `releases/latest` 重定向至 `/releases/tag/v1.2.0`、`expanded_assets/v1.2.0` 含 APK 链接与 `sha256:dbefb53c...`、`releases.atom` 可读取标题与说明，正则解析结果一致。
- [x] 验证与构建（403 回退修复）
  - 备注：`pwsh -NoProfile -File scripts\build-apk.ps1 -Task assembleDebug` 通过（BUILD SUCCESSFUL，0 编译错误）；APK `app/build/outputs/apk/debug/app-debug.apk`，76,244,734 字节（72.71 MB），SHA-256 `9BDC20C5B1E92CCF8C4A61231553B7E5C9A7A5B7377D5DA7EAFAF26294F060D0`；已覆盖复制到桌面 `BB-fgplayer_1.2.1_vc12_debug_arm64-v8a.apk` 并清理工作区 APK。

### 2026-12-28 发布：v1.2.1（versionCode 12）

- [x] Git 推送与标签
  - 备注：分支 `fix/imagereader-rgbx-compat-20261224` 已推送至 `origin`（`258476e..0db8c3f`）；附注标签 `v1.2.1` 已创建并推送至 `0db8c3f79f40670c0bbb9cb178d33f275f241ee7`。
- [x] GitHub Release 发布
  - 备注：Release `BB-fgplayer v1.2.1` 已发布（非 draft / 非 prerelease，GitHub 最新 Release 为 `v1.2.1`）：https://github.com/mengziBB/BB-fgplayer/releases/tag/v1.2.1
  - 附件：`BB-fgplayer_1.2.1_vc12_debug_arm64-v8a.apk`，76,244,734 字节，GitHub digest `sha256:9bdc20c5b1e92ccf8c4a61231553b7e5c9a7a5b7377d5da7eafaf26294f060d0`（与本地/桌面 APK SHA-256 一致）。
  - 发布说明：完整列出画面比例与插帧、跳过片头片尾、播放器 UI、媒体库/播放列表/历史、界面改版、应用内更新（含 403 网页回退）、兼容性与签名提醒。
- [x] 发布后校验
  - 备注：本机 `apksigner` 对比确认 v1.2.1 与 v1.2.0 的签名证书 SHA-256 均为 `0da9553ea7082954aaa4d4d1c398f1457537fdd6f8920a98d8e555140ab11360`，可覆盖安装并保持后续应用内更新签名一致；实测 GitHub 未认证 API 正好返回 403 限流时，`expanded_assets/v1.2.1` 与 `releases.atom` 网页回退均可获取 v1.2.1 的 APK 链接、说明与 `sha256:9bdc20c5...` 摘要；`gh api releases/latest` 确认最新 Release 为 `v1.2.1`，当前 1.2.1 客户端检查更新返回「已是最新版本」，后续发布 `> 1.2.1` 即可触发应用内更新。

## 2026-12-29 修改（基线 6ffbfbd）

- [x] S1 防误触锁屏期间锁定屏幕方向
  - 备注：`PlayerScreen` 新增 `lockedOrientation` 状态与 `currentFixedOrientation(context)`（参考 `currentDisplayRotation` + `Configuration.orientation` 映射四向固定常量，异常兜底 `SCREEN_ORIENTATION_LOCKED`）；`targetOrientation` 最顶部加入 `screenLocked && lockedOrientation != null -> lockedOrientation!!` 最高优先级分支；开启锁屏时先记录当前实际方向，再 `screenLocked = true`；解锁按钮与 `onToggleLock` 解锁分支同步 `lockedOrientation = null`，恢复原有手动/重力感应方向。
- [x] S2 每次开始播放先隐藏 UI 再播放（含双击恢复）
  - 备注：`controlsVisible` 初始值改为 `false`；新增 `pendingResumeJob` 并在主 `DisposableEffect(Unit)` 的 `onDispose` 中取消；新增 `hideUiThenPlay()`（取消旧任务、关闭面板、隐藏 UI 与解锁按钮，`delay(160)` 后若仍暂停则 `setPause(false)`）；`AnimatedVisibility` 退出动画改为 `fadeOut(tween(150))`；双击与主控播放/暂停按钮恢复播放走 `hideUiThenPlay()`，暂停时 `pendingResumeJob?.cancel() + setPause(true) + poke()`；`surfaceCreated` 首次加载、`playEpisode` 切集、错误条「重试」「软件解码重试」「2× 重试」前均先关闭面板并隐藏 UI；单击屏幕逻辑保持不变。
- [x] S3 右上角电量胶囊 + 24 小时制时间（补充需求）
  - 备注：`DisposableEffect(context)` 注册 `ACTION_BATTERY_CHANGED` 广播（sticky 初始化 + 实时更新，`ContextCompat.registerReceiver(... NOT_EXPORTED)`，`onDispose` 注销），维护 `batteryPercent` 与 `charging`（CHARGING / FULL）；新增同款胶囊 `BatteryBadge`（充电 `⚡xx%` 浅绿 `#69F0AE`，未充电 `<=20%` 橙色 `#FFB74D`，其余白色）与 `ClockBadge`（`HH:mm` 24 小时制、Locale.US、每整分钟刷新）；原 FpsBadge 单胶囊改为 `Row(spacedBy(6.dp))`：按原 `fpsOverlayAlignment` 与 top/bottom 避让 padding 排布「FpsBadge（条件显示）→ BatteryBadge → ClockBadge」，`pipActive` 时不显示电量/时间。
- [x] S4 插帧优化：「无伪影（mpv 原生插值）」档位 + 调参指引
  - 备注：`SettingsStore` 新增 `KEY_MPV_NATIVE_INTERPOLATION = "mpv_native_interpolation"`（默认 false）与 `mpvNativeInterpolation()` / `setMpvNativeInterpolation()`；`MpvController` 新增运行时 `mpvNativeInterpolation` 与 `setMpvNativeInterpolation(enabled)`（立即 `applySmoothing(enabled = !fgEnabled && enabled, force = true)`）；`applySmoothing(enabled, force)` 在 FXFG 关闭且启用原生时设置 `video-sync=display-resample`、`interpolation=yes`、`tscale=oversample`，FXFG 开启或未启用时保持 `video-sync=audio`、`interpolation=no`、`tscale=oversample`；`applyFrameGenOutput` 的 `!fgEnabled` 直通分支改为按 `mpvNativeInterpolation` 应用平滑，避免切分辨率/尺寸变化覆盖该档位；日志新增 `native=`。
  - 备注：`PlayerScreen` 进入播放时从设置同步并归一化互斥（两者同时为真时保留 FXFG）；顶部插帧快捷区与 `MoreSheet` 的「Frayxel 插帧」区均新增 `PanelFilterChip("无伪影（mpv原生）")`；统一 `applyFgChange()` / `setNativeInterpolation()`：开启 FXFG 自动关闭原生插值并持久化，开启原生插值自动关闭 `fg.enabled` 并持久化，二者互斥并 `showHint`；顶部插帧/More/错误重试入口全部走互斥逻辑；MoreSheet 增加说明「关闭 FXFG 后启用 mpv display-resample 原生插值…」与调参提示「窗户/栅栏高速移动撕裂明显时：建议 2× + 标准 + 全分辨率 + 宽域运动，或切至无伪影（mpv原生）。」
  - FXRT_RESET_BEFORE 检查结论：`app/src/main/cpp/fxfg_jni.cpp` 的 `pushFrame` 原生呈现路径已维护 `bool resetBefore`，首帧、时间戳 `delta <= 0` 或 `delta > 500ms` 时 `in.flags = FXRT_RESET_BEFORE`；关闭再重开插帧/切流时 Java 侧 `stopLsfgInternal()` 会 `LsfgFramegen.destroy()` 并在重开后 `initContext` 重置 `g.haveSourceTs`，首帧必然带 resetBefore；seek/切集产生的回退或大跨度时间戳跳变由 `delta <= 0 || delta > 500ms` 触发。`NativeBridge` 未暴露额外 reset 接口，且 Gradle 不重编 `fxfg_jni.cpp`（使用预编译 `libfxfg-android.so`），按约束未修改任何 native 源码/二进制。
- [x] 验证与构建（2026-12-29）
  - 备注：`pwsh -NoProfile -File scripts\build-apk.ps1 -Task assembleDebug` 通过（BUILD SUCCESSFUL，0 编译错误）；APK `app/build/outputs/apk/debug/app-debug.apk`，77,891,538 字节（74.28 MB），SHA-256 `5EDFFB1429E6BF1DB4AF26F1C98AC8D927B0BF0F52A247BEFE7C146B060F239E`；已复制到桌面 `BB-fgplayer_1.2.1_vc12_debug_arm64-v8a_20261229.apk` 并清理工作区 APK；版本号仍为 1.2.1（versionCode 12），未改动 `libfxfg-android.so`、`libc++_shared.so`、`egl-output-format=rgba8` 兜底与包名 `com.bbfg.player`。

#### 2026-12-29 追加：帧率 / 电量 / 时间胶囊统一开关与位置

- [x] 合并到设置页「实时帧率胶囊」开关与位置选择
  - 备注：`PlayerScreen` 右上角信息行改为 `if (fpsOverlayEnabled && (state.playing || !pipActive))` 才渲染：播放中显示 `FpsBadge`，非画中画显示 `BatteryBadge + ClockBadge`；关闭该开关后帧率、电量、时间一起隐藏；位置选择统一使用 `fpsOverlayPosition` → `fpsOverlayAlignment()` 与原有 top/bottom 避让 padding，整个 Row 一起移动。
  - 备注：`SettingsScreen` 文案更新为「实时信息胶囊（帧率 / 电量 / 时间）」并说明统一开关与三者同显、关闭全隐；位置标题改为「显示位置（帧率 / 电量 / 时间统一调整）」；`MoreSheet` 对应开关文案同步为「实时信息胶囊（帧率/电量/时间）」。
- [x] 验证与构建（统一胶囊）
  - 备注：`pwsh -NoProfile -File scripts\build-apk.ps1 -Task assembleDebug` 通过（BUILD SUCCESSFUL，0 编译错误）；APK `app/build/outputs/apk/debug/app-debug.apk`，76,277,098 字节（72.74 MB），SHA-256 `10A53DDB7ECD5E6E21334B92DF0A704AEC02A030724328B58245A195EEB6261B`；已覆盖复制到桌面 `BB-fgplayer_1.2.1_vc12_debug_arm64-v8a_20261229.apk` 并清理工作区 APK。

## 2026-12-29 发布：v1.2.2（versionCode 13）

- [x] 版本号与文档更新
  - 备注：`app/build.gradle.kts` 升至 `versionName = 1.2.2`、`versionCode = 13`；`README.md` 更新为 v1.2.2 摘要与下载指引（`BB-fgplayer_1.2.2_vc13_debug_arm64-v8a.apk`），涵盖锁屏锁定方向、起播先隐藏 UI、实时信息胶囊（帧率/电量/24h 时间）统一开关与位置、无伪影（mpv 原生插值）档位，同时保留 v1.2.1 起累计特性说明。
- [x] 构建与签名校验
  - 备注：`pwsh -NoProfile -File scripts\build-apk.ps1 -Task assembleDebug` 通过（BUILD SUCCESSFUL，0 编译错误）；APK 76,277,102 字节（72.74 MB），SHA-256 `689874F4079F68741EC45DD568C67B9AA569387262F0CA803AA9FE433F765B7C`；`apksigner` 确认与 v1.2.1/v1.2.0 使用同一证书（SHA-256 `0da9553ea7082954aaa4d4d1c398f1457537fdd6f8920a98d8e555140ab11360`），可覆盖安装并支持应用内更新。
- [x] GitHub 推送、标签与 Release
  - 备注：分支 `fix/imagereader-rgbx-compat-20261224` 推送至 `7748285`；附注标签 `v1.2.2` 指向 `7748285`；Release `BB-fgplayer v1.2.2` 已发布：https://github.com/mengziBB/BB-fgplayer/releases/tag/v1.2.2
  - 备注：附件 `BB-fgplayer_1.2.2_vc13_debug_arm64-v8a.apk`，76,277,102 字节，GitHub digest `sha256:689874f4079f68741ec45dd568c67b9aa569387262f0ca803aa9fe433f765b7c`，与本地 APK 一致；桌面保留 `BB-fgplayer_1.2.2_vc13_debug_arm64-v8a.apk`。
- [x] 发布后校验
  - 备注：`gh api releases/latest` 确认最新 Release 为 `v1.2.2`；网页回退实测 `expanded_assets/v1.2.2` 返回 APK 下载链接与相同 `sha256:689874...` 摘要，`releases.atom` 已包含 v1.2.2 条目，v1.2.1 客户端应用内更新可发现 `1.2.2 > 1.2.1` 并提示升级；工作区 APK 已清理。

## 2026-12-29 发布：v1.2.3（versionCode 14）——重点：手机端界面适配

- [x] 版本号与文档更新
  - 备注：`app/build.gradle.kts` 升至 `versionName = 1.2.3`、`versionCode = 14`；`README.md` 更新 v1.2.3 摘要并重点说明手机端适配（WindowLayout 断点、顶部插帧栏与底部快捷栏单行横向滚动且全部保留、主控三键居中放大、底部快捷栏与进度条下沉、右侧放大防误触锁屏、侧边面板/媒体库两列/播放列表/设置页防溢出），同步设置页重排、默认插帧组合与自定义速度 0.25×~4×。
  - 备注：`CHANGELOG_DRAFT.md` 已归档 v1.2.3 的 4 次修改并重置新基线，保留 APK 不落工作区、统一复制桌面验收的约定。
- [x] 构建与签名校验
  - 备注：`pwsh -NoProfile -File scripts\build-apk.ps1 -Task assembleDebug` 通过（BUILD SUCCESSFUL，0 编译错误）；APK 76,302,178 字节（约 72.77 MB），SHA-256 `84016483BB384F9BC583985F5130DA028343792D927A5BFF1E2D1354B0C7B160`；`apksigner` 确认与之前版本同一调试证书（SHA-256 `0da9553ea7082954aaa4d4d1c398f1457537fdd6f8920a98d8e555140ab11360`）。
- [x] GitHub 推送、标签与 Release
  - 备注：版本提交 `8948c8b`；分支 `fix/imagereader-rgbx-compat-20261224` 已推送；附注标签 `v1.2.3` 指向包含文档整理的最终提交；Release `BB-fgplayer v1.2.3` 已发布：https://github.com/mengziBB/BB-fgplayer/releases/tag/v1.2.3
  - 备注：附件 `BB-fgplayer_1.2.3_vc14_debug_arm64-v8a.apk`，76,302,178 字节，GitHub digest `sha256:84016483bb384f9bc583985f5130da028343792d927a5bff1e2d1354b0c7b160`，与本地/桌面 APK SHA-256 一致；桌面副本 `BB-fgplayer_1.2.3_vc14_debug_arm64-v8a.apk`。
- [x] 发布后校验
  - 备注：`gh api releases/latest` 确认最新 Release 为 `v1.2.3`；网页回退实测 `expanded_assets/v1.2.3` 返回 APK 链接与相同 SHA-256 摘要、`releases.atom` 包含 v1.2.3 条目；v1.2.2 客户端应用内更新可发现 `1.2.3 > 1.2.2` 并提示升级；工作区 APK 已清理。

## 2026-12-29 发布：v1.2.4 紧急加修（versionCode 15）——重点：修复旋转黑屏与起播/单曲循环闪烁

- [x] 版本号与文档更新
  - 备注：`app/build.gradle.kts` 升至 `versionName = 1.2.4`、`versionCode = 15`；`README.md` 置顶「BB-fgplayer v1.2.4 紧急加修」并重点写明两项紧急修复根因与方案（旋转时 `hotRebind` 热更新输出 swapchain；单曲循环不重载 + 几何保留/16:9占位/60ms 防抖原子提交）及播放器按钮统一蓝色；`CHANGELOG_DRAFT.md` 归档并重置新基线。
- [x] 构建与签名校验
  - 备注：`pwsh -NoProfile -File scripts\build-apk.ps1 -Task assembleDebug` 通过（BUILD SUCCESSFUL，0 编译错误）；APK 76,307,874 字节（约 72.77 MB），SHA-256 `9727671CB46E8B0EE7E47DD5104C87D7B86A07994A6B9A3EC10F13C59A875109`；`apksigner` 确认与之前版本同一调试证书（SHA-256 `0da9553ea7082954aaa4d4d1c398f1457537fdd6f8920a98d8e555140ab11360`）。
- [x] GitHub 推送、标签与 Release
  - 备注：版本提交 `4a43dd0`；分支 `fix/imagereader-rgbx-compat-20261224` 已推送；附注标签 `v1.2.4` 指向包含文档整理的最终提交；Release `BB-fgplayer v1.2.4 紧急加修` 已发布：https://github.com/mengziBB/BB-fgplayer/releases/tag/v1.2.4
  - 备注：附件 `BB-fgplayer_1.2.4_vc15_debug_arm64-v8a.apk`，76,307,874 字节，GitHub digest `sha256:9727671cb46e8b0ee7e47dd5104c87d7b86a07994a6b9a3ec10f13c59a875109`；桌面副本 `BB-fgplayer_1.2.4_vc15_debug_arm64-v8a.apk`。
- [x] 发布后校验
  - 备注：`gh api releases/latest` 确认最新 Release 为 `v1.2.4`；网页回退实测 `expanded_assets/v1.2.4` 返回 APK 链接与相同 SHA-256 摘要、`releases.atom` 包含 v1.2.4 条目；v1.2.3 客户端应用内更新可发现 `1.2.4 > 1.2.3` 并提示升级；工作区 APK 已清理。

## 2026-12-29 发布：v1.2.5 起播闪烁加修（versionCode 16）——重点：起播几何门控 + FXFG 就绪等待 + 纯黑幕布

- [x] 版本号与文档更新
  - 备注：`app/build.gradle.kts` 升至 `versionName = 1.2.5`、`versionCode = 16`；`README.md` 置顶「BB-fgplayer v1.2.5 起播闪烁加修」并重点说明起播几何门控 + 纯黑幕布、等待 FXFG 接管输出 + 切视频先停旧 FXFG + 1800ms 兜底，以及跳过片头片尾按当前目录/播放列表独立、底部快捷栏播放列表入口前移；`CHANGELOG_DRAFT.md` 归档 v1.2.5 四次修改并重置基线。
- [x] 构建与签名校验
  - 备注：`pwsh -NoProfile -File scripts\build-apk.ps1 -Task assembleDebug` 通过（BUILD SUCCESSFUL in 1m 24s，0 编译错误）；APK 76,327,870 字节（约 72.79 MB），SHA-256 `86B7D00A3C53F00B9BF2A15C85416C33C38535FEA9CAE1CFD29100A0A6DFEE56`；`aapt2` 确认 `com.bbfg.player` / versionName 1.2.5 / versionCode 16 / arm64-v8a，`apksigner` 确认与之前版本同一调试证书（SHA-256 `0da9553ea7082954aaa4d4d1c398f1457537fdd6f8920a98d8e555140ab11360`）。
- [x] GitHub 推送、标签与 Release
  - 备注：版本提交 `e24d12a`；分支 `fix/imagereader-rgbx-compat-20261224` 推送，附注标签 `v1.2.5` 指向包含文档整理的最终提交；Release `BB-fgplayer v1.2.5 起播闪烁加修`：https://github.com/mengziBB/BB-fgplayer/releases/tag/v1.2.5
  - 备注：附件 `BB-fgplayer_1.2.5_vc16_debug_arm64-v8a.apk`，76,327,870 字节，SHA-256 `86B7D00A3C53F00B9BF2A15C85416C33C38535FEA9CAE1CFD29100A0A6DFEE56`；桌面副本 `C:\Users\26951\Desktop\BB-fgplayer_1.2.5_vc16_debug_arm64-v8a.apk`；工作区 APK 已清理。
- [x] 发布后校验
  - 备注：`gh api releases/latest` 确认最新 Release 为 `v1.2.5`（Latest，非 draft / prerelease），附件 `BB-fgplayer_1.2.5_vc16_debug_arm64-v8a.apk` 大小 76,327,870 字节、GitHub digest `sha256:86b7d00a3c53f00b9bf2a15c85416c33c38535fea9cae1cfd29100a0a6dfee56` 与本地一致；网页回退实测 `expanded_assets/v1.2.5` 返回 APK 链接与相同 sha256 摘要，`releases.atom` 已包含 v1.2.5 条目；v1.2.4 客户端应用内更新可发现 `1.2.5 > 1.2.4` 并提示升级；工作区 APK 已清理。


## 2026-12-29 发布：v1.2.6「深空液态玻璃」全站 UI 升级（versionCode 17）——重点：OriginOS 7 HD 风格 Liquid Glass UI

- [x] 版本号与文档更新
  - 备注：`app/build.gradle.kts` 升至 `versionName = 1.2.6`、`versionCode = 17`；`README.md` 置顶「BB-fgplayer v1.2.6『深空液态玻璃』全站 UI 升级」并重点说明四套玻璃材质（浅色/深色/播放器强制深色/动态色彩）、播放器玻璃岛与主控/锁屏/侧边面板、全局玻璃卡片与悬浮 Dock、顶部状态徽标遮挡修复；`CHANGELOG_DRAFT.md` 归档 v1.2.6 修改并重置基线。
- [x] 构建与签名校验
  - 备注：`pwsh -NoProfile -File scripts\build-apk.ps1 -Task assembleDebug` 通过（BUILD SUCCESSFUL in 38s，0 编译错误）；APK 76,364,370 字节（约 72.83 MB），SHA-256 `5CD82682E0C891861CED6AE4EF81D3FF684F59215948974F0AD97F32CEDED6BD`；`aapt2` 确认 `com.bbfg.player` / versionName 1.2.6 / versionCode 17 / arm64-v8a，`apksigner` 确认与之前版本同一调试证书（SHA-256 `0da9553ea7082954aaa4d4d1c398f1457537fdd6f8920a98d8e555140ab11360`）。
- [x] GitHub 推送、标签与 Release
  - 备注：版本提交 `67062ba`；分支 `fix/imagereader-rgbx-compat-20261224` 推送，附注标签 `v1.2.6` 指向包含文档整理的最终提交；Release `BB-fgplayer v1.2.6「深空液态玻璃」全站 UI 升级`：https://github.com/mengziBB/BB-fgplayer/releases/tag/v1.2.6
  - 备注：附件 `BB-fgplayer_1.2.6_vc17_debug_arm64-v8a.apk`，76,364,370 字节，SHA-256 `5CD82682E0C891861CED6AE4EF81D3FF684F59215948974F0AD97F32CEDED6BD`；桌面副本 `C:\Users\26951\Desktop\BB-fgplayer_1.2.6_vc17_debug_arm64-v8a.apk`；工作区 APK 已清理。
- [x] 发布后校验
  - 备注：`gh api releases/latest` 确认最新 Release 为 `v1.2.6`（Latest，非 draft / prerelease），附件 `BB-fgplayer_1.2.6_vc17_debug_arm64-v8a.apk` 大小 76,364,370 字节、GitHub digest `sha256:5cd82682e0c891861ced6ae4ef81d3ff684f59215948974f0ad97f32ceded6bd` 与本地一致；网页回退实测 `expanded_assets/v1.2.6` 返回 APK 链接与相同 sha256 摘要，`releases.atom` 已包含 v1.2.6 条目；v1.2.5 客户端应用内更新可发现 `1.2.6 > 1.2.5` 并提示升级；工作区 APK 已清理。
