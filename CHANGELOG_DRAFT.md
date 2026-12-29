# BB-fgplayer 未发布更新记录（自 v1.2.4 / 4a43dd0 起）

> 约定说明：从本次开始，后续每次修改完成后都在本文件追加一条记录，直到用户明确说「发布」为止；发布后再统一整理进 README / Release 说明并归档或重置本文件。
>
> APK 存放约定：构建完成后**不在工作区保留任何 APK**，统一复制到桌面（`C:\Users\26951\Desktop\`）方便用户验收，并清理工作区内的 `.apk` 文件。
>
> 汇报约定：每次回复的汇报结果同时生成 Markdown 文档保存到桌面（`C:\Users\26951\Desktop\`）。
>
> 上次发布基线：`4a43dd0`（`release: BB-fgplayer v1.2.4 紧急加修 (versionCode 15)`，tag `v1.2.4` 指向包含本次文档整理的最终提交）；上一轮 `v1.2.3` 基线为 `8948c8b`，此前记录已整理进 `README.md` 与 `v1.2.4` Release 说明。

当前**暂无未发布修改**；后续每次修改请在下方按序号追加记录（第 1 次、第 2 次……），并在每次完成后执行 `assembleDebug`、复制 APK 到桌面并清理工作区 APK。

---

## 已发布归档：v1.2.4 紧急加修（versionCode 15，2026-12-29）

以下内容已于 v1.2.4 发布（tag `v1.2.4` / Release `BB-fgplayer v1.2.4 紧急加修`）：

1. **紧急修复重力感应旋转后黑屏闪烁**：`updateSurfaceSize()` / `attachDisplaySurface()` 在 `lsfgActive` 且捕获尺寸未变时改为热更新输出 Swapchain（`setOutputSurface + setVsyncPeriodNs + applySurfaceFrameRate`），不再 `destroy → attachDirect → init → commit` 重建整条 FXFG 流；仅捕获尺寸变化/热重绑失败才 150ms 延迟重启；新增 `hotRebind` 日志。
2. **紧急修复起播 / 单曲循环画面形变闪烁**：单曲循环及同 URL 续播改为 `seekTo(0.0)+setPause(false)` 不重载；`load()` 不再清零视频几何，w/h/rotate 改 60ms 防抖原子提交，未知几何用 16:9 占位，不完整参数不反复 `stopLsfgInternal()+attachDirect()`，`stop()/reloadCore()` 清理 pending 回调。
3. **播放器按钮统一蓝色**：采用防误触锁屏按钮蓝色渐变 `#1E6FA8→#123F68` + `#8FD6FF` 描边，统一顶部/底部/侧边 Chip 与锁屏、返回、更多、中央主控按钮。

> 详细更新内容见 `README.md` 顶部「BB-fgplayer v1.2.4 紧急加修」及 GitHub Release 说明。
