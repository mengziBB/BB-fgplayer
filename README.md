BB-fgplayer 是一个独立归档、可复现构建的 Android 视频播放器：以 `libmpv` 负责解码与精确播放，结合 Frayxel FXFG 的 Vulkan Compute 实时插帧，让天玑（Dimensity）等 `arm64-v8a` 设备也能流畅观影。仓库为独立归档工程（非 GitHub Fork），内置 `libfxfg-android.so` 与 `libc++_shared.so`，安装即用。

## 主要特性

- **「青春毛玻璃胶囊」全站 UI**：纯 Jetpack Compose 云雾渐变背景、鲜亮双色渐变功能色（冰蓝 / 活力青 / 暖阳橙 / 少女紫）、清晰 1dp 玻璃与卡片轮廓、胶囊优先与大圆角，支持浅色 / 深色 / 跟随系统 / 动态色彩四套材质；播放器强制使用烟熏玻璃，底部快捷栏为整条悬浮玻璃岛，主界面为居中悬浮玻璃 Dock。
- **FXFG 实时插帧**：支持关闭 / 自动倍率与 2×~6× 固定倍率；标准 / 性能着色器、全分辨率 / 半分辨率光流、宽域运动、GPU 计时、温控降级与绕过；另有无伪影（mpv 原生插值）档位。
- **起播与旋转稳定优化**：起播几何门控 + FXFG 就绪等待 + 纯黑幕布，避免首帧变形与直出帧闪黑；旋转时热更新输出 Swapchain，不重建整条 FXFG 流；单曲循环与同 URL 重播不重新 `loadfile`。
- **本地与 WebDAV 媒体库**：本地 SAF 目录、整机视频（按文件夹 / 所有视频）、WebDAV 浏览；历史续播、缩略图/列表模式、多选批量加入播放列表。
- **完整的播放体验**：倍速与自定义速度（0.25×~4×）、长按 3× 加速、字幕（外挂 / 编码 / 位置 / 双字幕）、音轨、章节、A-B 循环、逐帧、画中画、截图、睡眠定时、防误触锁屏。
- **跳过片头片尾**：按当前目录 / 当前播放列表独立保存，新目录 / 新播放列表默认关闭；本地视频支持进度条选点与缩略图预览。
- **手机与平板自适应**：紧凑 / 宽屏统一断点布局，顶部插帧胶囊与底部快捷栏单行横滑保留全部入口；包名 `com.bbfg.player` 保持不变，旧版同签名 APK 可直接覆盖升级。
- **应用内更新**：启动时后台检查 GitHub Releases（24 小时冷却；API 限流自动回退网页解析），应用内下载 APK、SHA-256 校验并调起系统安装器。

## 下载

前往 **[Releases](https://github.com/mengziBB/BB-fgplayer/releases/latest)** 下载最新安装包。

当前最新：**v1.2.8 UI风格微调 · 青春毛玻璃胶囊**（`versionCode 19`，`arm64-v8a` Debug 构建，约 72.8 MB）。

> 安装包使用统一的 Android Debug 测试证书签名，仅用于自用与测试，不用于商店分发；同证书版本可直接覆盖升级。正式分发请使用你自己的密钥重新构建。

## 版本亮点

- **v1.2.8**：青春毛玻璃胶囊风格微调（浅/深色云雾渐变背景与柔彩光晕、鲜亮双色渐变激活胶囊、1dp 清晰玻璃/卡片轮廓、内容卡片细微渐变层次、底部快捷栏胶囊描边、搜索框全圆角胶囊、按压缩放 0.95f 回弹）；同步提高材质可读性与可点击性，未改动播放核心。
- **v1.2.7**：液态玻璃细节精修（Clear / ClearProminent / Regular 材质分层、色彩预算收敛、触控热区 ≥44dp、内容层去玻璃化、Dock 滚动边缘渐隐）；提高防误触锁屏与中央主控按钮不透明度，播放 / 上一集 / 下一集按钮放大（3× 目标，窄屏按可用宽度自适应）。
- **v1.2.6**：「深空液态玻璃」全站 UI 升级 + 修复顶部帧率/电量/时间徽标遮挡插帧胶囊。
- **v1.2.5**：起播闪烁加修（起播几何门控 + 纯黑幕布、FXFG 就绪等待 + 先停旧 FXFG + 1800ms 兜底）；跳过片头片尾按当前目录 / 播放列表独立；播放列表入口前移。
- **v1.2.4**：重力感应旋转黑屏热重绑修复；单曲循环 / 起播形变闪烁修复；播放器按钮配色统一。
- **v1.2.3 及更早**：设置页重排与分组、默认插帧配置、手机端与平板自适应布局、实时信息胶囊、无伪影（mpv 原生）档位、应用内更新等。

完整历史请查看 **[Releases](https://github.com/mengziBB/BB-fgplayer/releases)**。

## 源码与开发

- 最新源码维护在 `main` 分支（原开发分支 `fix/imagereader-rgbx-compat-20261224` 已合并）。
- 本文件为精简主页介绍；原开发分支的详细历史版本说明已归档至 [docs/CHANGELOG.md](./docs/CHANGELOG.md)，构建与校验说明见 [docs/BUILD.md](./docs/BUILD.md)。
- 构建环境：Windows + PowerShell 7、JDK 17、Gradle 8.14.3、Android SDK `platforms;android-35` / `build-tools;35.0.0`；仓库不包含 `gradlew`，使用 `scripts/build-apk.ps1` 构建（示例：`pwsh -NoProfile -File scripts\build-apk.ps1 -Task assembleDebug`）。

## 来源与许可

本仓库为独立维护工程（非 Fork），基于 [xlocalmanx/MPV-FXFG](https://github.com/xlocalmanx/MPV-FXFG) 并打包 `dev.jdtech.mpv:libmpv`（GPL-3.0-or-later）；上游插帧工程参考自 [shiquc/Frayxel-Frame-Generation](https://github.com/shiquc/Frayxel-Frame-Generation)（MIT），着色器包含 [bloc97/Anime4K](https://github.com/bloc97/Anime4K)（MIT）。

主体工程遵循 [GPL-3.0](./LICENSE) 协议，分发 APK 请保留开源溯源与对应源码义务。
