# BB-fgplayer 未发布更新记录（自 v1.2.5 起）

> 约定说明：从本次开始，后续每次修改完成后都在本文件追加一条记录，直到用户明确说「发布」为止；发布后再统一整理进 README / Release 说明并归档或重置本文件。
>
> APK 存放约定：构建完成后**不在工作区保留任何 APK**，统一复制到桌面（`C:\Users\26951\Desktop\`）方便用户验收，并清理工作区内的 `.apk` 文件。
>
> 汇报约定：每次回复的汇报结果同时生成 Markdown 文档保存到桌面（`C:\Users\26951\Desktop\`）。
>
> 上次发布基线：`e24d12a`（`release: BB-fgplayer v1.2.5 起播闪烁加修 (versionCode 16)`，tag `v1.2.5` 指向包含本次文档整理的最终提交）；上一轮 `v1.2.4` 基线为 `4a43dd0`（`release: BB-fgplayer v1.2.4 紧急加修 (versionCode 15)`），此前记录已整理进 `README.md` 与 `v1.2.4` Release 说明。

当前有 1 条未发布修改；后续每次修改请在下方按序号追加记录（第 1 次、第 2 次……），发布时再统一整理并重置基线。

## 第 1 次修改：OriginOS 7 HD 风格「深空液态玻璃（Liquid Glass）」全站 UI 升级 + 修复顶部状态徽标遮挡（2026-12-29）

- **范围**：纯 Compose 视觉升级（渐变、高光细边、半透明层次、圆角、按压反馈），未改动 `MpvController.kt` / `LsfgFramegen.kt` / `fxfg_jni.cpp` / SurfaceView 挂载与旋转热重绑 / `aspectControlledFrame` / `firstFrameReady` 纯黑幕布 / `SkipScopeConfig` 等播放核心；零新增依赖，无 PixelCopy / 实时模糊库。
- **新建 `ui/theme/GlassModifiers.kt`**：
  - `LocalLiquidGlassDark` / `LocalLiquidGlassDynamic`（由 `Theme.kt` 的 `LsfgTheme` 按实际解析的 darkTheme 与动态色彩可用性提供）。
  - `LiquidGlassPalette` + `rememberLiquidGlassPalette(player)`：严格区分四套材质——浅色（页底 `#F3F5F9`、白玻璃 `0.88→0.72`、顶部白 `0.95` → 底部黑 `0.08` 细轮廓、深墨字 `#14181F` / 次 `#525B6B`）、深色（页底 `#0B0E14`、`#1B212E 0.78 → #10141C 0.68`、顶部白 `0.26 → 底部白 0.05`、字 `#F2F5FA` / 次 `#A4AEBE`）、播放器强制深色（烟熏 `0x1D2433 0.74 → #0E121A 0.82`、白字，不受浅色模式影响）、动态色彩（激活态基色取 `MaterialTheme.colorScheme.primary` 生成竖向冰蓝/主题渐变；播放器未启用动态色彩时回落 `#3B9BFF`；浅色下过亮 primary 用 `onPrimary`）。
  - `Modifier.liquidGlassSurface(shape, palette, darkTint, topHighlightAlpha, borderWidth = 0.75.dp, shadowElevation)`：竖向 sheen 半透明渐变 + 竖向 Brush 高光细边 + 可选柔和阴影。
  - `Modifier.liquidGlassActivePill(shape, palette)`：通透冰蓝/主题色竖向渐变 + 顶部 `white 0.45 → 0.10` 高光边。
  - `Modifier.liquidGlassCircle(...)`、`Modifier.liquidGlassPressScale(interaction, 0.92f)`（`animateFloatAsState` + spring 按压回弹）。
- **`ui/theme/Theme.kt`**：默认主色改为柔和冰蓝 `#3B9BFF`，浅色页底 `#F3F5F9` / 深色页底 `#0B0E14`，重排 surface 层次；`LsfgTheme` 提供两个 CompositionLocal。
- **`ui/theme/Brand.kt`**：`BrandActionPill` 改为浅/深自适应液态玻璃胶囊，传 `containerColor` 时使用主题色激活玻璃，其余半透明玻璃 + 细高光边，统一按压 0.92f 反馈。
- **`PanelChips.kt`**：`PanelFilterChip` / `PanelActionChip` 重写为播放器强制深色液态玻璃 Chip（未选中 white 0.07 底 + 0.5dp 渐变高光边 + white 0.88 字；选中 `liquidGlassActivePill`），顶部插帧胶囊高度调整为 36dp / 13sp；旧蓝色常量更新为柔和冰蓝 `#389BFF→#1E73E8` / `#9BDCFF`。
- **`PlayerScreen.kt`**：
  - 状态徽标重叠修复：`fpsOverlayPosition` 为顶部且控制条显示时，帧率/电量/时间胶囊整体下移至 `104dp`（紧凑）/ `112dp` 安全区（标题栏 + 插帧胶囊行以下），不再遮挡右上角「光流: 半分辨率」等按钮；胶囊本身改为烟熏玻璃。
  - 标题栏：返回键改为 40dp 圆形液态玻璃按钮（`Icons.Rounded.ArrowBackIosNew`）；更多入口精简为玻璃胶囊「更多」（`Icons.Rounded.MoreVert`）。
  - 顶部插帧胶囊单行横滑保留全部开关/档位，间距 8dp、高 36dp；未选中/选中均用新玻璃 Chip。
  - 中央主控：播放/暂停 68dp 通透烟熏玻璃圆（白 36dp Rounded 图标）+ 上一集/下一集 48dp 玻璃圆（24dp Rounded 图标），全部带 0.92f 按压反馈；去掉实心蓝圆。
  - 防误触锁屏：右侧中部改为 64~72dp 圆润烟熏玻璃竖向胶囊（`Icons.Rounded.Lock` + 防误触锁屏），轻按缩放；去掉实心蓝块。
  - 底部快捷栏：外层改为整条悬浮液态玻璃岛（`RoundedCornerShape(32dp)` + `liquidGlassSurface` + 8dp 柔和阴影），内部 10 个按钮全部无边框透明融于岛内，仅「跳片头尾」激活时显示柔和冰蓝胶囊高亮，顺序仍为 倍速 → 播放列表 → 播放模式 → 旋转 → 跳片头尾 → 章节 → 字幕 → 音轨 → 画中画 → 截图；全部 Rounded 图标。
  - 进度条：滑轨 5dp 圆润、活跃轨道冰蓝→浅青渐变、白色微光圆点；时间保持等宽字体。
  - 侧边面板 `PlayerSidePanel`：24dp 圆角深空烟熏玻璃（`rgba(14,18,26,0.82)` 底 + 0.75dp 顶部高光细边 + 12dp 阴影），强制播放器深色令牌；内部 Material 主色同步 `palette.activeBase`。
- **主界面与导航**：
  - `AppRoot.kt`：底部导航改为居中悬浮液态玻璃 Dock（`RoundedCornerShape(32dp)` + `liquidGlassSurface` + 8dp 柔和阴影 + 轻微底部边距/最大宽 480dp）；选中项平滑过渡的柔和主题色高亮底 + 细高光边；图标统一 `Icons.Rounded.*`；页底使用 `palette.pageBackground`（浅 `#F3F5F9` / 深 `#0B0E14`）。
  - `LibraryScreen.kt` / `PlaylistScreen.kt` / `HistoryScreen.kt` / `SettingsScreen.kt`：网格/列表卡片、当前列表胶囊、搜索框、源选择胶囊、「按文件夹/所有视频」分段控件、设置卡片与 ChoiceChips 统一为 16~20dp 圆角/半透明玻璃卡片；设置页 12 区块排序与动态色彩/主题合并结构保持不变；`UpdateDialog.kt` 四个弹窗改为 24dp 液态玻璃圆角弹窗；`SkipMarkerPanel.kt` 预览卡与时间角标同步烟熏玻璃。
- **验证**：
  - `pwsh -NoProfile -File scripts\build-apk.ps1 -Task compileDebugKotlin` → `BUILD SUCCESSFUL in 1m 7s`，0 编译错误。
  - 按用户追加要求生成审核 APK：`scripts\build-apk.ps1 -Task assembleDebug` → `BUILD SUCCESSFUL in 13s`，APK `76,364,366` 字节，SHA-256 `337476586CAE62A44BEE58710B5344B95E815AB3971FAB6A48619DF0720B299E`，versionName 1.2.5 / versionCode 16 / arm64-v8a / Android Debug 证书一致；桌面副本 `BB-fgplayer_1.2.5_vc16_debug_arm64-v8a_UI液态玻璃.apk`，仓库工作区 APK 数量 0。
  - 未修改 `README.md`，未推送、未打 tag；`CHANGELOG_DRAFT.md` 追加本条记录。

---

## 已发布归档：v1.2.5 起播闪烁加修（versionCode 16，2026-12-29）

以下内容已于 v1.2.5 发布（tag `v1.2.5` / Release `BB-fgplayer v1.2.5 起播闪烁加修`）：

1. **底部快捷栏播放列表入口前移**：`PlayerScreen.kt` 底部单行快捷栏顺序调整为 倍速 → 播放列表 → 播放模式 → 旋转 → 跳片头尾 → 章节 → 字幕 → 音轨 → 画中画 → 截图，仅调整声明顺序。
2. **跳过片头片尾按当前目录 / 当前播放列表独立**：`SettingsStore.kt` 新增 `SkipScopeConfig` 与 `skip_scopes_v1` 作用域持久化；`PlayerScreen.kt` 新增 `resolveSkipScopeKey` 按播放列表 / 所有视频 / WebDAV 父目录 / MediaStore bucket / SAF 父文档 ID / 普通父目录生成 scopeKey；同一目录或播放列表内共享，切换到新目录 / 新播放列表默认关闭并使用 85s / 90s，旧全局 `skip_intro_*` / `skip_outro_*` 不再使用。
3. **起播闪烁第二次修复（起播几何门控 + 纯黑幕布）**：`PlayerState.kt` 新增 `firstFrameReady`；`MpvController.kt` 新增 `awaitingFirstGeometry`、`awaitingSurfaceLayout`、`geometrySyncSeenForLoad`、`loadGeneration`，`load()` 先暂停 mpv 并等待新文件首组有效几何（`FILE_LOADED / VIDEO_RECONFIG` 同步读取，有效即原子提交）与 SurfaceView 比例匹配（`stretch` 直接通过，其余相对误差 ≤3%）；`PlayerScreen.kt` 在 SurfaceView 之上、手势层与控制条之下绘制纯黑不透明幕布，就绪后同刻撤幕并恢复；门控期间手动暂停被尊重；`stop()/reloadCore()` 清理门控并重置。
4. **起播闪烁第三次修复（等待 FXFG 接管 + 先停旧 FXFG + 1800ms 兜底）**：`MpvController.kt` 新增 `awaitingLsfgReady`，`fgEnabled` 时起播额外等待 `lsfg-active` / `lsfg-passthrough` / `lsfg-unavailable` / `lsfg-failed` / `fg-disabled` 之一解除；`load()` 时若 `lsfgActive || lsfgStarting` 先 `stopLsfgInternal(detachMpv=false) → attachDirect() → cleanupCapture()` 并同步状态，防止旧比例帧漏出；清空 `lsfgAttemptKey`，几何与上一部相同时（`changed=false`）也在几何提交后重新触发 `applyFrameGenOutput`；兜底超时 800ms → 1800ms；新增 `first-frame-gate` 日志 `stop-old-lsfg` / `geom-commit` / `surface-ready` / `lsfg-ready` / `release` / `timeout`；单曲循环与同 URL 重播不经过 `load()`，不会重新拉黑幕。

### 发布构建信息

- 版本：`versionName = 1.2.5`，`versionCode = 16`，包名 `com.bbfg.player`，`minSdk 28`，`targetSdk/compileSdk 35`，`arm64-v8a`。
- 构建：`pwsh -NoProfile -File scripts\build-apk.ps1 -Task assembleDebug` → `BUILD SUCCESSFUL in 1m 24s`。
- APK：`BB-fgplayer_1.2.5_vc16_debug_arm64-v8a.apk`，`76,327,870` 字节，SHA-256 `86B7D00A3C53F00B9BF2A15C85416C33C38535FEA9CAE1CFD29100A0A6DFEE56`。
- 签名：Android Debug 证书（SHA-256 `0da9553ea7082954aaa4d4d1c398f1457537fdd6f8920a98d8e555140ab11360`，与之前版本一致）。
- APK 已复制到桌面，仓库工作区 `.apk` 数量 `0`；未修改 `README.md` 之外的历史章节、未改动 `libfxfg-android.so` / `libc++_shared.so` / `fxfg_jni.cpp` / `TextureView` / 包名 / `egl-output-format=rgba8` 兜底逻辑。

---

## 已发布归档：v1.2.4 紧急加修（versionCode 15，2026-12-29）

以下内容已于 v1.2.4 发布（tag `v1.2.4` / Release `BB-fgplayer v1.2.4 紧急加修`）：

1. **紧急修复重力感应旋转后黑屏闪烁**：`updateSurfaceSize()` / `attachDisplaySurface()` 在 `lsfgActive` 且捕获尺寸未变时改为热更新输出 Swapchain（`setOutputSurface + setVsyncPeriodNs + applySurfaceFrameRate`），不再 `destroy → attachDirect → init → commit` 重建整条 FXFG 流；仅捕获尺寸变化/热重绑失败才 150ms 延迟重启；新增 `hotRebind` 日志。
2. **紧急修复起播 / 单曲循环画面形变闪烁**：单曲循环及同 URL 续播改为 `seekTo(0.0)+setPause(false)` 不重载；`load()` 不再清零视频几何，w/h/rotate 改 60ms 防抖原子提交，未知几何用 16:9 占位，不完整参数不反复 `stopLsfgInternal()+attachDirect()`，`stop()/reloadCore()` 清理 pending 回调。
3. **播放器按钮统一蓝色**：采用防误触锁屏按钮蓝色渐变 `#1E6FA8→#123F68` + `#8FD6FF` 描边，统一顶部/底部/侧边 Chip 与锁屏、返回、更多、中央主控按钮。

> 详细更新内容见 `README.md` 顶部「BB-fgplayer v1.2.4 紧急加修」及 GitHub Release 说明。
