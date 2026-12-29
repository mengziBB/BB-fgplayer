# BB-fgplayer 未发布更新记录（自 v1.2.4 / 4a43dd0 起）

> 约定说明：从本次开始，后续每次修改完成后都在本文件追加一条记录，直到用户明确说「发布」为止；发布后再统一整理进 README / Release 说明并归档或重置本文件。
>
> APK 存放约定：构建完成后**不在工作区保留任何 APK**，统一复制到桌面（`C:\Users\26951\Desktop\`）方便用户验收，并清理工作区内的 `.apk` 文件。
>
> 汇报约定：每次回复的汇报结果同时生成 Markdown 文档保存到桌面（`C:\Users\26951\Desktop\`）。
>
> 上次发布基线：`4a43dd0`（`release: BB-fgplayer v1.2.4 紧急加修 (versionCode 15)`，tag `v1.2.4` 指向包含本次文档整理的最终提交）；上一轮 `v1.2.3` 基线为 `8948c8b`，此前记录已整理进 `README.md` 与 `v1.2.4` Release 说明。

当前开始新一轮（自 v1.2.4 起）未发布修改记录；后续每次修改请在下方按序号追加记录（第 1 次、第 2 次……），按需执行编译验证，发布时再统一生成/复制 APK。

## 第 1 次修改：播放列表入口前移到播放模式之前（2026-12-29）

- `PlayerScreen.kt`：播放页底部单行横向滚动快捷栏中，将「播放列表」按钮整块前移到「播放模式」按钮之前。
- 调整后顺序：**倍速 → 播放列表 → 播放模式 → 旋转 → 跳片头尾 → 章节 → 字幕 → 音轨 → 画中画 → 截图**（防误触锁屏仍在屏幕右侧中部独立按钮）。
- 仅调整按钮声明顺序，未改动任何点击逻辑、图标、尺寸、颜色或播放器行为；平板/手机共用同一单行滚动布局。
- 验证：本次按要求**不生成 APK**，仅运行 `gradlew compileDebugKotlin`（通过脚本 `-Task compileDebugKotlin`）确认 `BUILD SUCCESSFUL in 26s`，工作区 APK 数量 0。
- 上一轮发布标签已确认：`v1.2.4`（附注标签）→ `4e75485`，分支 `fix/imagereader-rgbx-compat-20261224` 与标签均已推送至 `origin`，工作区干净。

## 第 2 次修改：跳过片头片尾按当前目录 / 当前播放列表独立作用域（2026-12-29）

- **问题**：跳过片头/片尾的开关与时长此前使用全局 `skip_intro_*` / `skip_outro_*` 偏好，切换到另一个文件夹或播放列表（新的自动队列）时仍沿用旧设置。
- `SettingsStore.kt`：
  - 新增 `data class SkipScopeConfig(introEnabled=false, introSec=85, outroEnabled=false, outroSec=90)`；
  - 新增带作用域的持久化 `skipScopeConfig(scopeKey)` / `saveSkipScopeConfig(scopeKey, config)`，以 JSON 映射存于 `skip_scopes_v1`；未配置过的 scopeKey 返回默认值（开关关闭、默认时长 85/90）；
  - 原全局 `skipIntro*` / `skipOutro*` 方法保留但播放器不再使用（旧全局值不会泄漏到任何新目录/播放列表）。
- `PlayerScreen.kt`：
  - 新增 `resolveSkipScopeKey(context, settings, req)`：持久化播放列表 → `playlist:<playlistId>`；整机「所有视频」→ `all_videos:<sourceKey>`；WebDAV → `webdav:<sourceKey>:<父目录URL>`；整机视频目录 → `device_bucket:<MediaStore bucketId>`（取不到退回 `device_dir:<完整目录路径>`）；SAF 本地目录 → `saf:<sourceKey>:<父文档ID>`；普通链接/文件 → 父目录路径；
  - 进入播放器及切换视频时按当前作用域加载 `SkipScopeConfig`，`skipIntroEnabled/skipOutro*` 初始值改为关闭/85/90，不再读取全局旧值；新增 `[skip] scope=... intro=... outro=...` 诊断日志；
  - `SkipMarkerSheet` 的开关/滑块/清除全部回调统一调用 `saveCurrentSkipScope()` 仅保存到当前作用域；同一目录或同一播放列表内切集共享；切换目录或播放列表得到新 scope 默认关闭且使用默认时长。
- 验证：本次仍**不生成 APK**，执行 `scripts\build-apk.ps1 -Task compileDebugKotlin` → `BUILD SUCCESSFUL in 30s`，0 编译错误；工作区 APK 数量 0。

## 第 3 次修改：起播闪烁第二次修复（起播几何门控 + 纯黑幕布）（2026-12-29）

- **问题**：`load()` 发送 `loadfile` 后立即 `pause=false`，未等待新视频 `video-params/w,h,rotate` 到位与 `SurfaceView` 完成 relayout；首次打开（16:9 占位）/切视频（保留上一部几何）时 mpv 与 FXFG 以错误比例提前输出，且进度已前进。
- `PlayerState.kt`：新增 `firstFrameReady: Boolean = true`（默认 true 防止异常状态永久黑屏，每次 `load()` 置 false）。
- `MpvController.kt`：
  - 新增起播门控状态 `awaitingFirstGeometry`、`awaitingSurfaceLayout`、`autoResumeAfterGeometry`、`loadGeneration`、`firstFrameGateTimeoutRunnable`（800ms 兜底强制放行并写 `DiagLog`）；新增 `geometrySyncSeenForLoad` 防止旧 pending 宽高误放行新视频。
  - `load()`：`loadGeneration++`，取消旧超时与 `videoParamsCommitRunnable`，置两个 awaiting 为 true；状态置 `firstFrameReady=false`、`playing=true`、`paused=true`；pending 宽高清零（`_state` 仍保留上一部几何用于过渡布局）；在 `loadfile` 前设置 mpv `pause=true`，删除结尾立即 `pause=false`，并启动 800ms 超时。
  - `syncVideoParamsFromMpv()`：FILE_LOADED / VIDEO_RECONFIG 时以本次读取几何为准，w/h 有效即直接原子提交，不等 60ms；`commitPendingVideoParams()` 在新文件事件到达后首组有效几何提交时解除 `awaitingFirstGeometry`。
  - `updateSurfaceSize()` / `attachDisplaySurface()`：几何提交后校验 SurfaceView 比例，`stretch` 直接通过，其余按当前 `aspectMode`（fit/fill/16:9/4:3，考虑 rotation 交换宽高）相对误差 ≤3% 判定；匹配后解除 `awaitingSurfaceLayout`，并在输出管道配置完成后调用 `maybeReleaseFirstFrameGate`。
  - `maybeReleaseFirstFrameGate()`：仅几何与布局都就绪（或超时）时同刻撤除幕布；`autoResumeAfterGeometry=true` 时置 mpv `pause=false` 并更新 `paused=false`；门控期间手动 `setPause(true)` 会置 `autoResumeAfterGeometry=false` 保持暂停；`stop()` / `reloadCore()` 清理状态与超时并重置 `firstFrameReady=true`。单曲循环不经过 `load()`，不重置门控。
- `PlayerScreen.kt`：在播放器外层 `Box` 的 `AndroidView(SurfaceView)` 之后、手势层与控制条之前，当 `!state.firstFrameReady` 时绘制 `Box(Modifier.fillMaxSize().background(Color.Black))` 纯黑不透明幕布，不加动画、不拦截触摸。
- 未修改 `README.md`，未改动 `TextureView`、双 FXFG 流、包名、`libfxfg-android.so` / `libc++_shared.so` 与 `egl-output-format=rgba8` 回退逻辑。
- 验证：按用户本次要求生成 APK，执行 `scripts\build-apk.ps1 -Task assembleDebug` → `BUILD SUCCESSFUL`，`versionName 1.2.4 / versionCode 15 / arm64-v8a`；APK 已复制到桌面，仓库工作区不保留 `.apk`。

## 第 4 次修改：起播闪烁第三次修复（起播门控额外等待 FXFG 就绪 + 切视频先停旧 FXFG）（2026-12-29）

- **问题**：开着 FXFG 时，几乎每个视频起播约 0.5s 会出现「mpv 直出第一帧 → FXFG 切换黑屏 0.5s → FXFG 恢复」的闪烁；从竖屏切横屏或不同宽高比切换时，黑屏重启 FXFG 前会短暂露出被旧 FXFG / SurfaceView 比例压扁的一帧。根因是 `startLsfg()` 内部 `stopLsfgInternal(detachMpv=false) → attachDirect() → 后续切 ImageReader/FXFG 输出` 必然有约 0.5s 断流，而起播门控在几何与 SurfaceView 尺寸匹配后提前撤幕恢复，未等待 FXFG 接管输出。
- `MpvController.kt`：
  - 新增 `awaitingLsfgReady: Boolean = false`。
  - `load()`：在原有 `awaitingFirstGeometry=true`、`awaitingSurfaceLayout=true`、`autoResumeAfterGeometry=true`、`firstFrameReady=false`、mpv `pause=true` 基础上，按 `awaitingLsfgReady = fgEnabled` 设置 FXFG 等待；清空 `lsfgAttemptKey`；若旧 FXFG 仍在运行/启动中（`lsfgActive || lsfgStarting`）立即 `stopLsfgInternal(detachMpv=false) → attachDirect() → cleanupCapture() → applySmoothing(false)` 并同步状态为未激活，防止旧比例帧漏出；800ms 兜底超时调整为 **1800ms**。
  - 解除 FXFG 等待并调用 `maybeReleaseFirstFrameGate` 的路径（统一经 `clearAwaitingLsfgReady(reason)`）：
    1. `commitLsfgOutput()` 成功进入 `lsfgActive=true` → `reason=lsfg-active`；
    2. `applyFrameGenOutput()` 自动直通（`multiplier < 2`，`lsfgAutoPassthrough=true`）→ `reason=lsfg-passthrough`；
    3. `applyFrameGenOutput()` FXFG 不可用回退直出（`lsfgError=reason`）→ `reason=lsfg-unavailable`；
    4. `lsfgInitFailed()` 启动/初始化失败回退直出 → `reason=lsfg-failed`；
    5. 门控等待期间用户手动关闭插帧（`!fgEnabled` 分支）→ `reason=fg-disabled`。
  - `maybeReleaseFirstFrameGate()`：放行条件改为 `!awaitingFirstGeometry && !awaitingSurfaceLayout && !awaitingLsfgReady`（或 timeout 强制放行）；仍只在 `autoResumeAfterGeometry=true` 时置 mpv `pause=false` 与 `paused=false`；日志改为 `release gen=$loadGeneration reason=$reason fg=$fgEnabled lsfgActive=$lsfgActive force=$force autoResume=$resume`；新增 `lsfg-ready gen=... reason=... fg=... lsfgActive=...` 与 `stop-old-lsfg gen=...`、timeout 的 `lsfgDone=...` 日志。
  - `commitPendingVideoParams()`：新视频几何与上一部相同时（`changed=false`）也会在几何提交后按新文件重新触发 `applyFrameGenOutput(force=false)`，避免旧 FXFG 被停止后不重启、只能等超时。
  - `stop()` / `reloadCore()`：同步重置 `awaitingLsfgReady=false`；单曲循环与同 URL 重播仍只 `seekTo(0)+setPause(false)`，不经过 `load()`，不会重新拉黑幕。
- `PlayerScreen.kt`：无需改动，`!state.firstFrameReady` 纯黑幕布现已覆盖整个 FXFG 切换期（SurfaceView 之上、手势与控制条之下，不拦截触摸）。
- 未修改 `README.md`；未改动现有 SurfaceView、`aspectControlledFrame`、`hotRebindOutputSurface`、包名 `com.bbfg.player`、`libfxfg-android.so`、`libc++_shared.so` 与 `egl-output-format=rgba8` 回退逻辑。
- 验证：先执行 `scripts\build-apk.ps1 -Task compileDebugKotlin` → `BUILD SUCCESSFUL in 29s`，0 编译错误；后按用户要求执行 `scripts\build-apk.ps1 -Task assembleDebug` 生成 APK 并复制到桌面 `BB-fgplayer_1.2.4_vc15_debug_arm64-v8a_起播闪烁第三次修复.apk`（76,327,862 B，SHA-256 `9468EE071F7CACE2883CDF896B4A81BEEC0C14FAEE168C8B65D343F74FB5BDF5`，versionName 1.2.4 / versionCode 15 / arm64-v8a / Android Debug 证书一致）；仓库工作区 APK 数量 0。

---

## 已发布归档：v1.2.4 紧急加修（versionCode 15，2026-12-29）

以下内容已于 v1.2.4 发布（tag `v1.2.4` / Release `BB-fgplayer v1.2.4 紧急加修`）：

1. **紧急修复重力感应旋转后黑屏闪烁**：`updateSurfaceSize()` / `attachDisplaySurface()` 在 `lsfgActive` 且捕获尺寸未变时改为热更新输出 Swapchain（`setOutputSurface + setVsyncPeriodNs + applySurfaceFrameRate`），不再 `destroy → attachDirect → init → commit` 重建整条 FXFG 流；仅捕获尺寸变化/热重绑失败才 150ms 延迟重启；新增 `hotRebind` 日志。
2. **紧急修复起播 / 单曲循环画面形变闪烁**：单曲循环及同 URL 续播改为 `seekTo(0.0)+setPause(false)` 不重载；`load()` 不再清零视频几何，w/h/rotate 改 60ms 防抖原子提交，未知几何用 16:9 占位，不完整参数不反复 `stopLsfgInternal()+attachDirect()`，`stop()/reloadCore()` 清理 pending 回调。
3. **播放器按钮统一蓝色**：采用防误触锁屏按钮蓝色渐变 `#1E6FA8→#123F68` + `#8FD6FF` 描边，统一顶部/底部/侧边 Chip 与锁屏、返回、更多、中央主控按钮。

> 详细更新内容见 `README.md` 顶部「BB-fgplayer v1.2.4 紧急加修」及 GitHub Release 说明。
