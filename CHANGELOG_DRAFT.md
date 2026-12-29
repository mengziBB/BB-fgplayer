# BB-fgplayer 未发布更新记录（自 v1.2.3 / 8948c8b 起）

> 约定说明：从本次开始，后续每次修改完成后都在本文件追加一条记录，直到用户明确说「发布」为止；发布后再统一整理进 README / Release 说明并归档或重置本文件。
>
> APK 存放约定：构建完成后**不在工作区保留任何 APK**，统一复制到桌面（`C:\Users\26951\Desktop\`）方便用户验收，并清理工作区内的 `.apk` 文件。
>
> 汇报约定：每次回复的汇报结果同时生成 Markdown 文档保存到桌面（`C:\Users\26951\Desktop\`）。
>
> 上次发布基线：`8948c8b`（`release: BB-fgplayer v1.2.3 (versionCode 14)`，tag `v1.2.3` 指向包含本次文档整理的最终提交）；上一轮 `v1.2.2` 基线为 `ff3fcc7`，此前第 1~4 次修改已全部整理进 `README.md` 与 `v1.2.3` Release 说明。

当前**暂无未发布修改**；后续每次修改请在下方按序号追加记录（第 1 次、第 2 次……），并在每次完成后执行 `assembleDebug`、复制 APK 到桌面并清理工作区 APK。

## 第 1 次修改：起播/单曲循环形变闪烁与旋转黑屏修复 + 播放器按钮统一蓝色（2026-12-29）

- **单曲循环不再重载文件（PlayerScreen.kt）**：EOF 自动连播在 `PlaybackMode.SINGLE_LOOP` 下改为直接 `MpvController.seekTo(0.0)` + `setPause(false)`，不再调用 `playEpisode()` 重新 `loadfile`；`playEpisode()` 内若目标 URL 仍是当前 URL（只有 1 个视频 / 手动上一集下一集落到当前视频）同样直接 seek 到 0 续播，保留用户主动切换到其它视频时的原逻辑。
- **load() 不清零几何 + w/h/rotate 原子提交（MpvController.kt + PlayerScreen.kt）**：
  - `load()` 不再把 `videoWidth/videoHeight/videoRotation` 清零，保留上一有效几何作为过渡；pending 视频几何初始化为当前有效值。
  - 新增 `pendingVideoW/H/Rotation` 与 60ms 防抖 `videoParamsCommitRunnable`；`onProp` 的 `video-params/w/h/rotate` 只更新 pending 并重置防抖，防抖触发（或 `FILE_LOADED`/`VIDEO_RECONFIG` 时同步读取 `propInt`）后仅当 `w > 0 && h > 0` 时一次性原子更新 `_state` 并只调用一次 `applyFrameGenOutput(force=false)`；新增 `[video-geom] commit old -> new` 日志。
  - `aspectControlledFrame` 在无有效几何时使用中性 16:9 占位，不再使用 `screenAspect` 强制全屏拉伸。
  - `applyFrameGenOutput()` 的参数不完整分支不再反复 `stopLsfgInternal()+attachDirect()`：只在 FXFG 正在运行/启动中或尚未挂载直出 Surface 时处理一次。
- **旋转时热更新 FXFG 输出 Swapchain（MpvController.kt）**：
  - `updateSurfaceSize()`：`lsfgStarting` 时只更新 `displayWidth/Height` 并跳过重复重启；`lsfgActive` 且显示尺寸变化时，若 `captureSize()` 与运行中 `lsfgWidth/lsfgHeight` 一致且 `displaySurface` 有效，直接 `LsfgFramegen.setOutputSurface(displaySurface, width, height)` + `setVsyncPeriodNs` + `applySurfaceFrameRate` 并刷新 `lsfgAttemptKey`，**不调用 `stopLsfgInternal`/`scheduleLsfgRestart`/`attachDirect`**；仅捕获尺寸真变化或重绑失败时才 `scheduleLsfgRestart(delayMs = 150L)`。
  - `attachDisplaySurface()`：旋转导致 Surface 对象替换但 `lsfgActive && surface.isValid` 且捕获尺寸未变时，直接更新 `displaySurface/displayWidth/Height` 并调用 `hotRebindOutputSurface(...)` 实时重绑，不清空 `lsfgAttemptKey`、不销毁重启 FXFG 流；仅异常/尺寸变化时回退完整重启。
  - 新增 `[surface] hotRebind=true/false sameSurface=... display=WxH capture=WxH` 诊断日志（实机可在诊断日志中搜索 `hotRebind`、`skip restart`、`video-geom` 复核）。
- **补充：播放器按钮颜色统一（PanelChips.kt + PlayerScreen.kt）**：采用防误触锁屏按钮的蓝色 `#1E6FA8 → #123F68` 渐变与天蓝 `#8FD6FF` 描边；`PanelFilterChip`/`PanelActionChip` 选中态与未选中态统一为蓝色系（未选中 `#B8D9F2` 10% 底 / 30% 边），播放页顶部插帧 Chip、底部快捷栏、侧边面板 Chip、防误触锁屏、返回键、更多按钮、中央播放/上一集/下一集全部统一蓝色；`PlayerSidePanel` 的 `darkColorScheme` primary 改为 `#8FD6FF`，面板内 Material 按钮/开关同步蓝色。
- 补充：`stop()` / `reloadCore()` 同时清理 `videoParamsCommitRunnable` 与 pending 视频几何，避免退出/重载后延迟回调写入旧尺寸。
- **验证结果**：`pwsh -NoProfile -File scripts\build-apk.ps1 -Task assembleDebug` 通过（BUILD SUCCESSFUL，0 编译错误）；APK 76,307,874 字节（约 72.77 MB），SHA-256 `72BF3DC7B3B7E2B1BECF0E4F4F0E79D022BB31BC354E6A8F240FC562210BB4FE`；已复制到桌面 `BB-fgplayer_1.2.3_vc14_debug_arm64-v8a_20261229_screenfix.apk` 并按约定清理工作区 APK。未改动 `README.md`、未发布新版本、未打新 tag；未改动 `libfxfg-android.so`、`fxfg_jni.cpp`、`egl-output-format=rgba8` 兜底逻辑。

---

## 已发布归档：v1.2.3（versionCode 14，2026-12-29）

以下内容均已于 v1.2.3 发布（tag `v1.2.3` / Release `BB-fgplayer v1.2.3`）：

1. **设置页重排与分组整合**：12 个区块重排；动态色彩并入主题卡片；帧生成后端移入关于；已排除目录独立成项；更新卡片窄屏纵向、诊断按钮 FlowRow。
2. **默认插帧组合调整**：默认改为固定 2× + 标准 + 全分辨率 + 宽域运动（`FrameGenConfig.wideMotion`、`SettingsStore`、`MpvController` 默认值同步；旧用户已保存配置保持）。
3. **手机端与平板统一自适应布局**：新增 `WindowLayout`（宽 <600dp / 高 <480dp）；播放页顶部插帧栏与底部快捷栏改单行横向滚动、所有按钮保留；紧凑尺寸收紧；侧边面板宽度自适应；媒体库手机竖屏固定 2 列；播放列表工具栏 FlowRow 与多选文案精简；设置页防溢出。
4. **播放页交互与按钮调整**：防误触锁屏独立至屏幕右侧正中间并放大醒目（蓝底天蓝描边）；底部按钮顺序调整为 倍速/播放模式/旋转/跳片头尾/章节/播放列表/字幕/音轨/画中画/截图；主控三键移至屏幕正中间并放大、间距加宽；底部快捷栏与进度条整体下沉；长按手势改为 3× 加速；播放速度面板新增自定义速度（0.25×~4×，超范围自动钳制并提示）。

> 详细更新内容见 `README.md` 顶部「BB-fgplayer v1.2.3 更新摘要」及 GitHub Release 说明。
