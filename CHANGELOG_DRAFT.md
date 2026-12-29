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

## 第 3 次修改：手机端与平板统一自适应布局（2026-12-29）

- 新增 `ui/WindowLayout.kt`：`rememberWindowLayout()` 读取 `LocalConfiguration.current`，返回 `WindowLayout(isCompactWidth = widthDp < 600, isShortHeight = heightDp < 480)`，平板与手机共用一套布局，仅在轻量断点处微调。
- `PlayerScreen.kt`：
  - 顶部插帧栏由 FlowRow 自动换行改为单行 `horizontalScroll` Row，全部 8 个 Chip（含无伪影 mpv 原生档位）仍常驻表面，手机竖屏/横屏固定占 1 行；
  - 右上角「更多选项面板」按钮在 compact/shortHeight 时收窄内边距（12→8dp）、图标 32→28dp、文案缩短为「更多」，平板保持完整样式；
  - 底部 11 个快捷按钮由两行 FlowRow 改为单行 `horizontalScroll` Row，全部保留（倍速、播放模式、跳片头尾、截图、画中画、章节、播放列表、字幕、音轨、旋转、防误触锁屏）；compact/shortHeight 时按钮最小高度 52→44dp、面板内边距与按钮间距收紧（14/11→10/7dp、12→8dp）；
  - `PrimaryPlaybackRow` 在 shortHeight 时播放/暂停 68→56dp、上/下一集 52→44dp、间距 32→24dp，平板保持原尺寸；
  - `PlayerSidePanel` 宽度自适应：compact 竖屏 92% 宽、shortHeight 横屏 `min(72%, 420dp)`、其余平板/宽屏保持 50% 宽，内部深底白字与滚动逻辑不变；
  - 右上角信息胶囊（帧率 + 电量 + 时间）在 compact/shortHeight 时水平内边距 9→6dp、胶囊间距 6→4dp，开关与避让逻辑不变。
- `LibraryScreen.kt`：compact 宽度固定 `GridCells.Fixed(2)`（小屏稳定两列），网格边距/间距 12/10→8/8dp，`MediaGridCard` 内边距 8→6dp；平板/横屏维持 `GridCells.Adaptive(150.dp)`。
- `PlaylistScreen.kt`：工具栏 3 个胶囊按钮改 `FlowRow` 自动换行（窄屏间距 6dp）；多选操作栏窄屏收紧按钮水平内边距 12→6dp，「取消全选/批量移出」精简为「取消/移出」。
- `SettingsScreen.kt`：「更新检查」卡片窄屏时「检查更新」按钮排在版本说明下方（纵向 Column），宽屏保持横向 Row；诊断日志 4 个按钮改 `FlowRow` 自动换行；其余顺序与逻辑不变。
- `AppRoot.kt` 底部 4 Tab 导航未改动；未改动任何播放/FXFG/锁屏/电量逻辑；未隐藏任何顶部或底部常用按钮。
- 验证结果：`pwsh -NoProfile -File scripts\build-apk.ps1 -Task assembleDebug` 通过（BUILD SUCCESSFUL，0 编译错误）；APK `app/build/outputs/apk/debug/app-debug.apk`，76,285,486 字节（约 72.75 MB），SHA-256 `0163FA14ACA2C57A959AF5312203FA149AC349F110F5EDD1AAB66A02ACC1DA76`；已复制桌面 `BB-fgplayer_1.2.2_vc13_debug_arm64-v8a_20261229_phone.apk`，并按约定清理工作区 APK。

## 第 4 次修改：锁屏按钮独立到右侧中部、底部按钮重排、长按 3× 加速与自定义速度（2026-12-29）

- `PlayerScreen.kt`：
  - 防误触锁屏从底部快捷栏移出，独立为屏幕右侧正中间的大号醒目按钮（紧凑 76dp / 平板 84dp，圆角 24dp，蓝色渐变底 `#1E6FA8→#123F68` + 1.5dp 天蓝 `#8FD6FF` 描边，白色锁图标 32/34dp + 11/12sp 粗体「防误触锁屏」），随控制栏显示/隐藏。
  - 底部单行横向滚动快捷栏按钮顺序调整为：倍速 → 播放模式 → **旋转（第 3 位）** → 跳片头尾 → 章节（有章节时）→ 播放列表 → 字幕 → 音轨 → **画中画（倒数第二）** → **截图（最后）**；防误触锁屏不再占用底部位置。
  - 播放 / 上一集 / 下一集三键从底部移至屏幕正中间并整体放大：紧凑屏主控 90dp、两侧 64dp、间距 42dp；平板主控 104dp、两侧 76dp、间距 60dp；底部移除主控行后，快捷操作栏与进度条整体下沉贴近屏幕底部（手机竖屏时为避免与中央三键重叠，右侧防误触锁屏按钮向下偏移 92dp；平板/横屏保持正右侧居中）。
  - 长按屏幕手势加速由 2× 调整为 **3×**（保持 700ms 静止触发，松手后恢复长按前速度）。
  - 播放速度面板 `SpeedSheet` 下方新增「自定义速度」：数字小数输入框（`KeyboardType.Decimal`、单小数点、最长 6 位）+「应用」按钮 + 键盘完成提交；下方明确标注 **可调范围 0.25× ~ 4×**，输入超出范围时提示将自动取边界并限制到上下限（实时黄色提示）；预设档位与面板整体改为可纵向滚动，适配手机横屏低高度。
- `MpvController.kt`：新增 `MIN_PLAYBACK_SPEED = 0.25`、`MAX_PLAYBACK_SPEED = 4.0`，`setSpeed()` 统一 `coerceIn` 钳制到该范围。
- 验证结果：`pwsh -NoProfile -File scripts\build-apk.ps1 -Task assembleDebug` 通过（BUILD SUCCESSFUL，0 编译错误）；APK `app/build/outputs/apk/debug/app-debug.apk`，76,302,178 字节（约 72.77 MB），SHA-256 `4718AA1D38F6235CE89C0673B7B6F37B6F5E31382625FC9F8879B7338911CC98`；已覆盖复制到桌面 `BB-fgplayer_1.2.2_vc13_debug_arm64-v8a_20261229_phone.apk`，并按约定清理工作区 APK。
