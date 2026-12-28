# BB-fgplayer 功能扩展 TODO 进度

> 工作区：`MPV-FXFG-Standalone`（BB-fgplayer v1.1.0 / `com.bbfg.player`）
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
