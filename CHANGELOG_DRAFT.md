# BB-fgplayer 未发布更新记录（自 ff3fcc7 起）

> 约定说明：从本次开始，后续每次修改完成后都在本文件追加一条记录，直到用户明确说「发布」为止；发布后再统一整理进 README / Release 说明并归档或重置本文件。
>
> APK 存放约定：构建完成后**不在工作区保留任何 APK**，统一复制到桌面（`C:\Users\26951\Desktop\`）方便用户验收，并清理工作区内的 `.apk` 文件。
>
> 上一轮基线 commit：`ff3fcc7`（2026-12-29 已发布 v1.2.2 后的文档记录提交；发布 tag `v1.2.2` → `7748285`，包含 `7e7f1e8` / `ab72edf` 两项功能提交）。

## 第 1 次修改：设置页重排与分组整合（2026-12-29）

- 设置页主列表（`SettingsScreen.kt` 的 `page == 0`）按以下 12 项顺序重排：
  1. 更新检查（原「更新」区块）
  2. 本地媒体（媒体源、添加文件夹、自动扫描整机视频，不含已排除入口）
  3. 已排除的目录（独立成项，保留数量显示与点击进入子页面的原有逻辑）
  4. 播放（播完自动下一集、屏幕方向、后台继续播放音频、恢复播放默认；不含实时信息胶囊与帧生成后端）
  5. 实时信息胶囊（帧率 / 电量 / 时间，含统一开关与六宫格位置选择）
  6. 主题（合并「动态色彩」开关与「恢复外观默认」）
  7. 插帧选项（原「平滑插帧 / 插帧与后处理」入口）
  8. 高级设置（自定义宏、播放器配置 mpv.conf）
  9. 内容备份与恢复（导出 / 导入配置）
  10. 诊断与崩溃日志（运行状态、日志查看 / 导出 / 复制 / 清理、设备信息、诊断摘要）
  11. WebDAV 连接（连接列表、编辑 / 删除、添加连接）
  12. 关于（版本与第三方组件，含并入的「帧生成后端」介绍块）
- 合并「主题」与「动态色彩」：取消动态色彩独立卡片，将动态色彩开关原样移入主题卡片内、紧贴主题选项下方，保留「恢复外观默认」按钮；开关逻辑与 `vm.setTheme(it, state.darkMode)` 不变。
- 将原「播放」中的「帧生成后端」介绍卡片（状态、版本、内置 SPIR-V 说明、SDR RGBA8 管线）完整移入「关于」区块内，位于关于卡片之后。
- 未改动任何原有开关逻辑、跳转子页面逻辑或数据 Key。
- 验证结果：`pwsh -NoProfile -File scripts\build-apk.ps1 -Task assembleDebug` 通过（BUILD SUCCESSFUL，0 编译错误）；APK `app/build/outputs/apk/debug/app-debug.apk`，76,277,498 字节（约 72.74 MB），SHA-256 `225EC20D79600B3E4481D1289D44EFFF2C18BF48292E021656DFE464BBB9F702`；已复制到桌面 `BB-fgplayer_1.2.2_vc13_debug_arm64-v8a_20261229_batch2.apk`。
- 说明：本次为未发布修改，未改动版本号（仍为 `1.2.2 / versionCode 13`）、`README.md` 与已发布 tag/Release；发布前暂存于本文件。

## 第 2 次修改：默认插帧组合调整为 2× + 标准 + 全分辨率 + 宽域运动（2026-12-29）

- `data/Models.kt`：`FrameGenConfig.wideMotion` 默认值 `false → true`（其余默认保持：`enabled=true`、`multiplier=2`、`fillDisplay=false`、`halfFlow=false`、`performanceMode=false`）。
- `data/SettingsStore.kt`：`frameGen()` 读取 `KEY_FG_WIDE` 的默认值改为 `true`，即首次安装/尚未保存过插帧配置时默认启用宽域运动；`multiplier` 默认 2（非自动补满）、`performanceMode` 默认 false（标准）、`halfFlow` 默认 false（全分辨率）保持不变。
- `player/MpvController.kt`：运行时默认字段对齐新默认组合：`fgFillDisplay = false`（固定 2×，原默认字段为 true）、`fgWideMotion = true`（原默认 false）；`fgMultiplier=2`、`fgHalfFlow=false`、`fgPerformance=false` 保持。`fgConfig = FrameGenConfig()` 与 `SettingsViewModel` 状态默认值随 `FrameGenConfig` 自动生效。
- 说明：已通过界面/配置保存过 `fg_wide_motion`、`fg_fill` 等键的旧用户保持其已有显式选择，不被强制覆盖；新安装或未保存过该配置的用户默认即为「2× + 标准 + 全分辨率 + 宽域运动」。
- 验证结果：`pwsh -NoProfile -File scripts\build-apk.ps1 -Task assembleDebug` 通过（BUILD SUCCESSFUL，0 编译错误）；APK `app/build/outputs/apk/debug/app-debug.apk`，76,450,606 字节（约 72.91 MB），SHA-256 `ED13DD9E3381BF96F30B85D4C7F44380FD4970F597D1B3FD4B18095A5509A913`；已覆盖复制到桌面 `BB-fgplayer_1.2.2_vc13_debug_arm64-v8a_20261229_batch2.apk`。
