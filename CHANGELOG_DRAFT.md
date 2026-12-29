# BB-fgplayer 未发布更新记录（自 v1.2.6 起）

> 约定说明：从本次开始，后续每次修改完成后都在本文件追加一条记录，直到用户明确说「发布」为止；发布后再统一整理进 README / Release 说明并归档或重置本文件。
>
> APK 存放约定：构建完成后**不在工作区保留任何 APK**，统一复制到桌面（`C:\Users\26951\Desktop\`）方便用户验收，并清理工作区内的 `.apk` 文件。
>
> 汇报约定：每次回复的汇报结果同时生成 Markdown 文档保存到桌面（`C:\Users\26951\Desktop\`）。
>
> 上次发布基线：`67062ba`（`release: BB-fgplayer v1.2.6 深空液态玻璃全站 UI 升级 (versionCode 17)`，tag `v1.2.6` 指向包含本次文档整理的最终提交）；上一轮 `v1.2.5` 基线为 `e24d12a`（`release: BB-fgplayer v1.2.5 起播闪烁加修 (versionCode 16)`），此前记录已整理进 `README.md` 与 `v1.2.5` / `v1.2.6` Release 说明。

当前**暂无未发布修改**；后续每次修改请在下方按序号追加记录（第 1 次、第 2 次……），发布时再统一整理并重置基线。

---

## 已发布归档：v1.2.6「深空液态玻璃」全站 UI 升级（versionCode 17，2026-12-29）

以下内容已于 v1.2.6 发布（tag `v1.2.6` / Release `BB-fgplayer v1.2.6「深空液态玻璃」全站 UI 升级`）：

1. **新增液态玻璃设计系统 `ui/theme/GlassModifiers.kt`**：`LiquidGlassPalette` + `rememberLiquidGlassPalette(player)` 严格区分浅色（页底 `#F3F5F9`、白玻璃 `0.88→0.72`、顶白 `0.95` → 底黑 `0.08`、深墨字）、深色（页底 `#0B0E14`、`#1B212E 0.78 → #10141C 0.68`、顶白 `0.26 → 0.05`、`#F2F5FA` / `#A4AEBE`）、播放器强制深色（`#1D2433 0.74 → #0E121A 0.82`、白字）、动态色彩（激活态基色取 `MaterialTheme.colorScheme.primary` 生成竖向渐变，播放器未启用动态色彩时回落 `#3B9BFF`；浅色过亮 primary 用 `onPrimary`）；提供 `liquidGlassSurface`、`liquidGlassActivePill`、`liquidGlassCircle`、`liquidGlassPressScale`（0.92f 按压弹簧回弹）；`Theme.kt` 默认主色改为柔和冰蓝 `#3B9BFF`，页底浅 `#F3F5F9` / 深 `#0B0E14`，`LsfgTheme` 提供 `LocalLiquidGlassDark` / `LocalLiquidGlassDynamic`。
2. **播放器界面（`PlayerScreen.kt` + `PanelChips.kt`）**：顶部帧率/电量/时间徽标在控制条显示时下移至 `104dp`（紧凑）/ `112dp` 安全区，不再遮挡右上角「光流: 半分辨率」等插帧按钮，胶囊本体改烟熏玻璃；返回键 40dp 圆形玻璃、更多精简为玻璃胶囊「更多」；顶部插帧胶囊 36dp/13sp 单行横滑玻璃样式；中央主控 68dp 烟熏玻璃播放键 + 48dp 玻璃上一集/下一集；锁屏按钮改 64~72dp 圆润烟熏玻璃竖向胶囊；底部快捷栏改整条悬浮玻璃岛（32dp 圆角 + 8dp 阴影），内部 10 个按钮无边框透明、仅激活高亮，保留单行横滑与全部入口；进度条 5dp 圆润滑轨 + 冰蓝到浅青渐变 + 微光白点；`PlayerSidePanel` / `SkipMarkerPanel` / `UpdateDialog` 改 24dp 深空烟熏玻璃面板（`rgba(14,18,26,0.82)` + 0.75dp 高光细边）。
3. **主界面与导航**：`AppRoot.kt` 底部导航改居中悬浮玻璃 Dock（32dp 圆角 + 8dp 柔和阴影 + 最大宽 480dp），选中项平滑高亮底，图标统一 `Icons.Rounded.*`，页底使用玻璃页底色；`BrandActionPill` 改浅/深自适应玻璃胶囊；`LibraryScreen` / `PlaylistScreen` / `HistoryScreen` / `SettingsScreen` 卡片、当前列表胶囊、源选择、分段控件、搜索框、筛选 Chip、更新弹窗统一为 16~24dp 圆角/半透明玻璃卡片；设置页 12 区块顺序与动态色彩/主题合并结构不变。
4. **边界**：纯 Jetpack Compose 实现，零新增依赖，无 PixelCopy / 实时模糊库；未改动 `MpvController.kt`、`LsfgFramegen.kt`、`fxfg_jni.cpp`、SurfaceView、`aspectControlledFrame`、`firstFrameReady` 纯黑幕布、`SkipScopeConfig`、`libfxfg-android.so`、`libc++_shared.so` 与 `egl-output-format=rgba8` 回退逻辑。

### 发布构建信息

- 版本：`versionName = 1.2.6`，`versionCode = 17`，包名 `com.bbfg.player`，`minSdk 28`，`targetSdk/compileSdk 35`，`arm64-v8a`。
- 构建：`pwsh -NoProfile -File scripts\build-apk.ps1 -Task assembleDebug` → `BUILD SUCCESSFUL in 38s`。
- APK：`BB-fgplayer_1.2.6_vc17_debug_arm64-v8a.apk`，`76,364,370` 字节，SHA-256 `5CD82682E0C891861CED6AE4EF81D3FF684F59215948974F0AD97F32CEDED6BD`。
- 签名：Android Debug 证书（SHA-256 `0da9553ea7082954aaa4d4d1c398f1457537fdd6f8920a98d8e555140ab11360`，与之前版本一致）。
- APK 已复制到桌面，仓库工作区 `.apk` 数量 `0`。

---

## 已发布归档：v1.2.5 起播闪烁加修（versionCode 16，2026-12-29）

以下内容已于 v1.2.5 发布（tag `v1.2.5` / Release `BB-fgplayer v1.2.5 起播闪烁加修`）：

1. **底部快捷栏播放列表入口前移**：`PlayerScreen.kt` 底部单行快捷栏顺序调整为 倍速 → 播放列表 → 播放模式 → 旋转 → 跳片头尾 → 章节 → 字幕 → 音轨 → 画中画 → 截图，仅调整声明顺序。
2. **跳过片头片尾按当前目录 / 当前播放列表独立**：`SettingsStore.kt` 新增 `SkipScopeConfig` 与 `skip_scopes_v1` 作用域持久化；`PlayerScreen.kt` 新增 `resolveSkipScopeKey` 按播放列表 / 所有视频 / WebDAV 父目录 / MediaStore bucket / SAF 父文档 ID / 普通父目录生成 scopeKey；同一目录或播放列表内共享，切换到新目录 / 新播放列表默认关闭并使用 85s / 90s，旧全局 `skip_intro_*` / `skip_outro_*` 不再使用。
3. **起播闪烁第二次修复（起播几何门控 + 纯黑幕布）**：`PlayerState.kt` 新增 `firstFrameReady`；`MpvController.kt` 新增 `awaitingFirstGeometry`、`awaitingSurfaceLayout`、`geometrySyncSeenForLoad`、`loadGeneration`，`load()` 先暂停 mpv 并等待新文件首组有效几何（`FILE_LOADED / VIDEO_RECONFIG` 同步读取，有效即原子提交）与 SurfaceView 比例匹配（`stretch` 直接通过，其余相对误差 ≤3%）；`PlayerScreen.kt` 在 SurfaceView 之上、手势层与控制条之下绘制纯黑不透明幕布，就绪后同刻撤幕并恢复；门控期间手动暂停被尊重；`stop()/reloadCore()` 清理门控并重置。
4. **起播闪烁第三次修复（等待 FXFG 接管 + 先停旧 FXFG + 1800ms 兜底）**：`MpvController.kt` 新增 `awaitingLsfgReady`，`fgEnabled` 时起播额外等待 `lsfg-active` / `lsfg-passthrough` / `lsfg-unavailable` / `lsfg-failed` / `fg-disabled` 之一解除；`load()` 时若 `lsfgActive || lsfgStarting` 先 `stopLsfgInternal(detachMpv=false) → attachDirect() → cleanupCapture()` 并同步状态，防止旧比例帧漏出；清空 `lsfgAttemptKey`，几何与上一部相同时（`changed=false`）也在几何提交后重新触发 `applyFrameGenOutput`；兜底超时 800ms → 1800ms；新增 `first-frame-gate` 日志 `stop-old-lsfg` / `geom-commit` / `surface-ready` / `lsfg-ready` / `release` / `timeout`；单曲循环与同 URL 重播不经过 `load()`，不会重新拉黑幕。

### 构建信息

- 版本：`versionName = 1.2.5`，`versionCode = 16`，包名 `com.bbfg.player`，`arm64-v8a`。
- APK：`BB-fgplayer_1.2.5_vc16_debug_arm64-v8a.apk`，`76,327,870` 字节，SHA-256 `86B7D00A3C53F00B9BF2A15C85416C33C38535FEA9CAE1CFD29100A0A6DFEE56`。
- 签名：Android Debug 证书（SHA-256 `0da9553ea7082954aaa4d4d1c398f1457537fdd6f8920a98d8e555140ab11360`）。

---

## 已发布归档：v1.2.4 紧急加修（versionCode 15，2026-12-29）

以下内容已于 v1.2.4 发布（tag `v1.2.4` / Release `BB-fgplayer v1.2.4 紧急加修`）：

1. **紧急修复重力感应旋转后黑屏闪烁**：`updateSurfaceSize()` / `attachDisplaySurface()` 在 `lsfgActive` 且捕获尺寸未变时改为热更新输出 Swapchain（`setOutputSurface + setVsyncPeriodNs + applySurfaceFrameRate`），不再 `destroy → attachDirect → init → commit` 重建整条 FXFG 流；仅捕获尺寸变化/热重绑失败才 150ms 延迟重启；新增 `hotRebind` 日志。
2. **紧急修复起播 / 单曲循环画面形变闪烁**：单曲循环及同 URL 续播改为 `seekTo(0.0)+setPause(false)` 不重载；`load()` 不再清零视频几何，w/h/rotate 改 60ms 防抖原子提交，未知几何用 16:9 占位，不完整参数不反复 `stopLsfgInternal()+attachDirect()`，`stop()/reloadCore()` 清理 pending 回调。
3. **播放器按钮统一蓝色**：采用防误触锁屏按钮蓝色渐变 `#1E6FA8→#123F68` + `#8FD6FF` 描边，统一顶部/底部/侧边 Chip 与锁屏、返回、更多、中央主控按钮。

> 详细更新内容见 `README.md` 顶部「BB-fgplayer v1.2.4 紧急加修」及 GitHub Release 说明。
