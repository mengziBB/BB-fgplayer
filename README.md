# BB-fgplayer

> BB-fgplayer（原 MPV-FXFG Standalone / BBplayer）——基于 Android MPV + Frayxel（FXFG）Vulkan Compute 实时插帧的独立归档与可复现构建仓库（非 Fork），锁定上游工程，防止后续仓库变动或消失影响构建与溯源。

## BB-fgplayer v1.2.6「深空液态玻璃」全站 UI 升级（2026-12-29，versionCode 17）

> **深空液态玻璃说明**：本版为 OriginOS 7 HD 风格「深空液态玻璃（Liquid Glass）」全站 UI 升级——纯 Jetpack Compose 渐变、高光细边、半透明层次、大圆角与轻按缩放反馈，零新增依赖、无 PixelCopy / 实时模糊库；不改动 `MpvController`、SurfaceView 挂载与旋转热重绑、几何门控与纯黑幕布等播放核心，同时修复平板端右上角帧率/电量/时间徽标遮挡顶部插帧胶囊的问题。

- **🧊 新建液态玻璃设计系统 `ui/theme/GlassModifiers.kt`**
  - 新增 `LiquidGlassPalette` + `rememberLiquidGlassPalette(player)`，严格区分四套材质，不混用 alpha：
    - **浅色 / 白色模式**：页底冷灰白 `#F3F5F9`；卡片/Dock 白玻璃 `White 0.88 → 0.72`；描边顶部 `White 0.95` → 底部 `Black 0.08` 细轮廓；主文字 `#14181F` / 次文字 `#525B6B`；未选 Chip `Black 0.05`；轻柔和阴影。
    - **深色 / 黑色模式**：页底 `#0B0E14`；卡片 `#1B212E 0.78 → #10141C 0.68`；描边 `White 0.26 → 0.05`；主文字 `#F2F5FA` / 次文字 `#A4AEBE`；未选 Chip `White 0.07`。
    - **播放器强制深色**：烟熏玻璃 `#1D2433 0.74 → #0E121A 0.82`、白字；`PlayerScreen`、顶部插帧胶囊、中央主控、底部玻璃岛、防误触锁屏、`PlayerSidePanel`、`SkipMarkerPanel` 在白色模式下也绝不变亮白。
    - **动态色彩**：激活态基色取 `MaterialTheme.colorScheme.primary` 生成竖向冰蓝/主题渐变；播放器未启用动态色彩时回落柔和冰蓝 `#3B9BFF`；浅色下过亮 primary 使用 `onPrimary` 保证对比度。
  - 新增 `Modifier.liquidGlassSurface`（竖向 sheen 半透明渐变 + 竖向导 Brush 高光细边 + 可选阴影）、`liquidGlassActivePill`（通透冰蓝/主题竖向渐变 + 顶部白色高光）、`liquidGlassCircle` 与 `liquidGlassPressScale`（按压 `animateFloatAsState` 平滑缩放到 `0.92f` 回弹）。
  - `Theme.kt` 默认主色改为柔和冰蓝 `#3B9BFF`，浅色页底 `#F3F5F9` / 深色页底 `#0B0E14`，重排 surface 层次并注入玻璃主题状态。
- **🧊 播放器界面（`PlayerScreen.kt` + `PanelChips.kt`）**
  - **修复顶部徽标遮挡**：帧率 / 电量 / 时间状态胶囊在控制条显示时下移至 `104dp`（紧凑）/ `112dp` 安全区（标题栏与插帧胶囊行以下），不再覆盖右上角「光流: 半分辨率」等按钮；胶囊本身改为烟熏玻璃。
  - 标题栏：返回改为 40dp 圆形玻璃按钮（`Icons.Rounded.ArrowBackIosNew`）；更多入口精简为玻璃胶囊「更多」（`Icons.Rounded.MoreVert`），去掉厚重实心蓝块。
  - 顶部插帧胶囊：保留全部开关与档位平铺单行横滑，高度 36dp / 13sp、间距 8dp；未选中半透明烟熏玻璃 + 高光细边，选中通透冰蓝/主题玻璃胶囊。
  - 中央主控：播放/暂停 68dp 烟熏玻璃圆（白色 36dp Rounded 图标）；上一集/下一集 48dp 玻璃圆（24dp Rounded 图标）；全部带 0.92f 轻按反馈，去掉实心蓝圆。
  - 防误触锁屏：右侧中部改为 64~72dp 圆润烟熏玻璃竖向胶囊（`Icons.Rounded.Lock` + 文案），去掉实心蓝块。
  - 底部快捷栏：外层改为整条悬浮液态玻璃岛（`RoundedCornerShape(32dp)` + `liquidGlassSurface` + 8dp 阴影）；内部 10 个按钮全部无边框透明融于岛内，仅激活/按下显示柔和冰蓝或白色高亮；单行横滑保留全部入口，顺序为 倍速 → 播放列表 → 播放模式 → 旋转 → 跳片头尾 → 章节 → 字幕 → 音轨 → 画中画 → 截图。
  - 进度条：5dp 纤细圆润滑轨，活跃轨道柔和冰蓝 → 浅青渐变，白色微光圆点；时间使用等宽字体避免抖动。
  - 侧边面板、跳过片头片尾面板与更新弹窗：统一 24dp 深空烟熏玻璃圆角（`rgba(14,18,26,0.82)` 底 + 0.75dp 顶部高光细边）与玻璃 Chip。
- **🧊 主界面与导航（`AppRoot` / `Library` / `Playlist` / `History` / `Settings`）**
  - `AppRoot.kt`：底部导航改为居中悬浮液态玻璃 Dock（`RoundedCornerShape(32dp)` + `liquidGlassSurface` + 8dp 柔和阴影，最大宽 480dp，轻微底部边距）；选中项平滑高亮底 + 细高光边；图标统一为 `Icons.Rounded.*`；页底使用浅 `#F3F5F9` / 深 `#0B0E14`。
  - `LibraryScreen` / `PlaylistScreen` / `HistoryScreen` / `SettingsScreen`：卡片、当前列表胶囊、源选择、分段控件、搜索框、筛选 Chip、更新弹窗统一为 16~24dp 细腻液态玻璃/半透明卡片与高光细边；`BrandActionPill` 自适应浅/深玻璃胶囊；设置页 12 个区块顺序与动态色彩并入主题结构保持不变。
  - 未改动 `MpvController.kt`、`LsfgFramegen.kt`、`fxfg_jni.cpp`、SurfaceView、`aspectControlledFrame`、`firstFrameReady` 纯黑幕布、`SkipScopeConfig`、`libfxfg-android.so`、`libc++_shared.so` 与 `egl-output-format=rgba8` 回退逻辑。
- **v1.2.5 起播闪烁加修起已包含（累计特性）**：
- **🚑 起播闪烁加修 1：起播几何门控 + 纯黑幕布**
  - 根因：`load()` 发出 `loadfile` 后立即 `pause=false`，未等待新视频 `video-params/w,h,rotate` 到位与 `SurfaceView` 完成 relayout；首次打开使用 16:9 占位、切换视频保留上一部几何期间，mpv 与 FXFG 已按错误比例输出且进度提前推进。
  - 修复：`PlayerState` 新增 `firstFrameReady`（默认 `true`，每次 `load()` 置 `false`）；`MpvController` 新增 `awaitingFirstGeometry`、`awaitingSurfaceLayout`、`loadGeneration`、`geometrySyncSeenForLoad`，`load()` 先暂停 mpv，等待 `FILE_LOADED / VIDEO_RECONFIG` 同步的新视频首组有效几何（w/h 有效直接原子提交，不等 60ms 防抖）与 SurfaceView 目标比例匹配（`stretch` 直接通过，其余相对误差 ≤3%）；`PlayerScreen` 在 SurfaceView 之上、手势层与控制条之下绘制纯黑不透明幕布，就绪后同一时刻撤幕并恢复播放；门控期间手动暂停会被尊重并保持暂停；单曲循环与同 URL 重播只 `seekTo(0)+setPause(false)`，不经过 `load()`、不会重新拉黑幕。
- **🚑 起播闪烁加修 2：等待 FXFG 接管输出 + 切视频先停旧 FXFG + 1800ms 兜底**
  - 根因：`startLsfg()` 内部 `stopLsfgInternal(detachMpv=false) → attachDirect() → 切 ImageReader/FXFG 输出` 会产生约 0.5s 断流；上一版门控只等几何与布局就撤幕，用户先看到 mpv 直出帧或旧比例残留帧，再被 FXFG 切换闪黑一次。
  - 修复：新增 `awaitingLsfgReady`，`fgEnabled` 时 `load()` 额外等待 FXFG 接管输出（`lsfgActive=true`）、自动直通（`multiplier < 2`）、FXFG 不可用 / 初始化失败回退直出或用户手动关闭插帧后才放行；`load()` 中若旧 FXFG 正在运行 / 启动（`lsfgActive || lsfgStarting`）立即停止并切回直出，防止旧比例帧漏出；几何与上一部相同时也会按新文件重新触发 FXFG 判定；兜底超时由 800ms 调整为 1800ms（异常流 / 纯音频强制撤幕恢复）；新增 `first-frame-gate` 诊断日志（`stop-old-lsfg`、`geom-commit`、`surface-ready`、`lsfg-ready`、`release`、`timeout`）。
- **跳过片头片尾按当前目录 / 当前播放列表独立**
  - `SettingsStore` 新增 `SkipScopeConfig` 与 `skip_scopes_v1` 作用域持久化；`PlayerScreen` 按播放列表（`playlist:<id>`）、整机「所有视频」、WebDAV 父目录、MediaStore bucket、SAF 父文档 ID、普通父目录生成 scopeKey；同一目录或同一播放列表内切集共享设置，切换到新目录 / 新播放列表默认关闭并使用默认 85s / 90s，不再沿用旧目录 / 旧列表或旧全局配置。
- **底部快捷栏播放列表入口前移**
  - 底部单行快捷栏顺序调整为：**倍速 → 播放列表 → 播放模式 → 旋转 → 跳片头尾 → 章节 → 字幕 → 音轨 → 画中画 → 截图**（仅调整声明顺序，未改点击逻辑、尺寸或颜色）。
- **v1.2.4 紧急加修起已包含（累计特性）**：
- **🚑 紧急修复：重力感应旋转后黑屏闪烁**
  - 根因：旋转完成后 `updateSurfaceSize()` 延迟 350ms 触发 `scheduleLsfgRestart()`，将 FXFG 整条流 `destroy → attachDirect（切换 mpv VO）→ 异步 init → commit 再切 VO`，导致旋转动画结束、画面已铺满后才黑屏闪一下。
  - 修复：`lsfgActive` 且捕获尺寸未变（旋转绝大多数情况）时改为 **热更新输出 Swapchain**——只调用 `LsfgFramegen.setOutputSurface(displaySurface, newW, newH)` + `setVsyncPeriodNs` + `applySurfaceFrameRate` 并刷新 `lsfgAttemptKey`，**不再销毁 FXFG 流、不重建 ImageReader、不切回 attachDirect、不触发 mpv VO 重建**。旋转导致 Surface 对象替换时同样优先实时重绑；仅捕获尺寸真变化、Surface 无效或热重绑失败时才走 150ms 延迟重启。`lsfgStarting` 期间仅更新显示尺寸并跳过重复重启。新增 `[surface] hotRebind=true/false sameSurface=... display=WxH capture=WxH` 诊断日志。
- **🚑 紧急修复：起播 / 单曲循环画面形变闪烁**
  - 根因：`load()` 每次清零 `videoWidth/videoHeight/videoRotation`，`aspectControlledFrame` 退回 `screenAspect` 全屏比例；随后 `video-params/w`、`h`、`rotate` 分三次到达，SurfaceView 多次跳变，且每次尺寸变化都触发 FXFG 重启/接管；单曲循环反复 `loadfile` 导致循环开头重复出现。
  - 修复：
    - **单曲循环不再重载文件**：EOF 自动连播在 `SINGLE_LOOP` 模式改为直接 `seekTo(0.0) + setPause(false)`；`playEpisode()` 目标 URL 仍是当前 URL 时同样直接 seek 续播，不再 `loadfile`、不清几何、不重启 FXFG。
    - **保留有效几何 + 原子提交**：`load()` 不再清零宽高/旋转；新增 `pendingVideoW/H/Rotation` 与 60ms 防抖，仅在 `w > 0 && h > 0` 时一次性原子提交并只调用一次 `applyFrameGenOutput`；`FILE_LOADED/VIDEO_RECONFIG` 时同步读取一次；无任何有效几何时 `aspectControlledFrame` 使用中性 16:9 占位而非屏幕比例；参数不完整阶段不再反复 `stopLsfgInternal() + attachDirect()`；`stop()/reloadCore()` 清理 pending 几何回调。新增 `[video-geom] commit old -> new` 诊断日志。
- **播放器按钮配色统一**：采用防误触锁屏按钮的蓝色（渐变 `#1E6FA8 → #123F68`、描边 `#8FD6FF`），统一顶部插帧 Chip、底部快捷栏、侧边面板 Chip、防误触锁屏、返回、更多、中央播放/上一集/下一集全部按钮；侧边面板 Material 按钮/开关 primary 同步改为 `#8FD6FF`。
- **v1.2.3 起已包含（累计特性）**：
- **设置页重排与分组整合**：主列表调整为「更新检查 / 本地媒体 / 已排除的目录 / 播放 / 实时信息胶囊 / 主题 / 插帧选项 / 高级设置 / 内容备份与恢复 / 诊断与崩溃日志 / WebDAV 连接 / 关于」12 个区块；「动态色彩」开关并入「主题」卡片（紧贴主题选项下方，保留恢复外观默认）；「帧生成后端」介绍移入「关于」；「已排除的文件夹目录」独立成项；更新卡片与诊断日志按钮在手机窄屏自动纵向排列/换行。
- **默认插帧配置**：默认组合调整为 **固定 2× + 标准着色器 + 全分辨率光流 + 宽域运动**（`FrameGenConfig.wideMotion` 默认 `true`、`SettingsStore` 的 `fg_wide_motion` 默认 `true`、`MpvController` 运行时默认对齐固定 2× 与宽域运动；已保存的旧用户配置保持不变）。
- **手机端与平板统一自适应布局**：新增轻量 `WindowLayout` 断点（宽 `<600dp` 紧凑、高 `<480dp` 低高度）。顶部插帧栏与底部快捷操作栏统一改为**单行横向滚动**，所有按钮/档位全部保留在主界面、不藏入二级弹窗；紧凑时按钮高度 `52→44dp`、间距与面板内边距收紧，更多按钮缩为「更多」，右上角帧率/电量/时间胶囊水平内边距与间距收紧。侧边面板宽度：手机竖屏 92%、横屏 `min(72%, 420dp)`、平板保持 50%。媒体库手机竖屏固定 2 列并收紧间距，平板/横屏维持 `Adaptive(150dp)`；播放列表工具栏改 `FlowRow`、多选文案窄屏精简；设置页更新卡片窄屏纵向排布、诊断按钮 `FlowRow`。
- **播放页手机端交互优化**：防误触锁屏按钮从底部快捷栏独立到屏幕右侧正中间并放大醒目（紧凑 76dp / 平板 84dp，蓝色渐变底 + 天蓝描边 + 白色锁图标与粗体文字；手机竖屏自动下移避免与中央主控重叠）；底部快捷栏顺序调整为 **倍速 → 播放列表 → 播放模式 → 旋转 → 跳片头尾 → 章节 → 字幕 → 音轨 → 画中画（倒数第二）→ 截图（最后）**；播放 / 上一集 / 下一集移动到**屏幕正中间**并放大加宽间距（紧凑 90/64/42dp、平板 104/76/60dp），底部快捷栏与进度条整体下沉；长按屏幕手势由 2× 改为 **3× 加速**（松手恢复原速度）；播放速度面板下方新增**自定义速度**输入与应用按钮，明确标注可调范围 **0.25× ~ 4×**，超范围自动限制并提示，`MpvController.setSpeed` 同步钳制范围。
- **防误触锁屏锁定方向**：开启防误触锁屏时记录并锁定当前实际屏幕方向（横屏/反向横屏/竖屏/反向竖屏），锁定期间禁止重力感应旋转；解锁后自动恢复原有手动方向或重力感应。
- **起播先隐藏 UI**：进入播放器默认隐藏控制栏与侧边面板，首次起播、切集、错误重试、二倍速重试以及双击/主控按钮恢复播放时先淡出隐藏 UI（150ms）再播放；播放中单击屏幕才显示 UI，自动隐藏保持播放 5 秒 / 暂停 10 秒。
- **实时信息胶囊（帧率 + 电量 + 24 小时制时间）**：右上角新增电量胶囊（充电 `⚡xx%` 浅绿，未充电 ≤20% 橙色，其余白色）与 `HH:mm` 时间胶囊，与帧率胶囊同排显示；设置页「实时信息胶囊（帧率 / 电量 / 时间）」统一开关与位置选择（左上/中上/右上/左下/中下/右下），关闭后三者一起隐藏。
- **无伪影（mpv 原生插值）档位**：新增持久化开关 `mpv_native_interpolation`（默认关闭）；FXFG 关闭时启用 mpv `video-sync=display-resample` + `interpolation=yes` + `tscale=oversample`，与 FXFG 互斥（开启一方自动关闭另一方）。顶部插帧快捷栏与 More 面板均可切换，并补充「窗户/栅栏高速移动撕裂明显时：建议 2× + 标准 + 全分辨率 + 宽域运动，或切至无伪影（mpv原生）」提示。
- **v1.2.1 起已包含（累计特性）**：
- **画面比例与插帧优化**：修复开启插帧后视频被强行拉伸及「适应/填充/拉伸」失效（改由 `SurfaceView` 外层比例容器统一控制 5 种模式，默认「适应」）；`captureSize()` 对齐视频真实分辨率与旋转（如 `3840×1634` → `1920×816`，偶数对齐），消除黑边参与光流；默认光流改为全分辨率（`halfFlow = false`，不覆盖已有用户设置）；新增 `fg_thermal_throttle_enabled` 开关与「温控降级中」提示；补全 `[lsfg]` 诊断日志与高分辨率优先 2× 提示。
- **跳过片头 / 片尾重构**：入口移至进度条上方快捷栏「跳片头尾」（任一开启即高亮），默认全部关闭、片头与片尾完全独立设置（`0–600` 秒）；点击弹出深色 `SkipMarkerPanel`，支持 Slider 拖动选点 + 本地视频异步缩略图预览（120ms 防抖、`LruCache` 缓存、退出释放）；每个视频仅自动触发一次并尊重「定时关闭 → 播完本集」；修复打开/切换视频时面板自动弹出的问题。
- **播放器 UI 与交互升级**：顶部插帧栏上移并收紧为 `40dp` / `13sp` 紧凑 Chip；进度条上方操作按钮统一胶囊描边、补全「图标 + 文字」、加半透明底色容器并平均分为两行（操作区偏蓝色调、按钮间距加宽）；「播放模式」改为点击弹出说明面板选择；「锁屏」更名为「防误触锁屏」；「截图」与「画中画」移至进度条上方；主控播放/暂停放大至 `68dp` 圆形主按钮、上一集/下一集 `52dp`；进度条缩短居中（最大 `720dp`）；「更多选项面板」按钮放大图标并加外框与文字；UI 自动隐藏改为播放中 `5s` / 暂停时 `10s`；新增高对比度 `PanelFilterChip`，`More` 面板将只读「播放信息」置底。全新清新活力界面：青绿主色 + 纯色背景 + 18dp 大圆角卡片 + 胶囊按钮/分段切换（默认开启动态色彩，Android 12+ 跟随壁纸取色，可在设置关闭改用内置青绿配色）；修复深色模式下设置页等默认文字回退为黑色的问题。
- **媒体库、播放列表与历史优化**：缩略图模式文件夹与视频卡片统一为 1:1 预览 + 两行标题 + 元信息的等高卡片（文件夹使用彩色渐变图标，去掉多余「文件夹」文字）；源选择、按文件夹/所有视频切换、搜索、路径、继续观看全部并入列表头部随内容整体滚动（横竖屏均不再只剩底部小窗滚动）；列表模式在文件名下方显示目录地址；播放历史页改为圆角卡片并在视频名下方显示目录名与进度条；媒体库新增多选模式（支持多选文件或文件夹批量加入播放列表）；彻底移除长按删除本地文件功能避免误删；播放列表改为圆角列表卡片，保留单项移出并新增多选批量移出。
- **应用内更新**：启动后后台向 GitHub Releases 公开 API 检查最新版本（24 小时冷却；API 限流 403/429 或失败时自动回退到 `releases/latest` 重定向 + `releases.atom` + `expanded_assets` 网页解析，不消耗 API 配额），发现新版本弹出更新说明与安装包大小，支持「立即更新 / 跳过此版本 / 稍后再说 / 浏览器打开」；OkHttp 流式下载 APK 到 `cacheDir/updates` 并显示进度，优先用 Release 附件的 SHA-256（`digest` 或更新日志）校验完整性，通过 `FileProvider` 调起系统安装器并处理「安装未知应用」授权；设置页新增手动「检查更新」、当前版本号显示与已跳过版本恢复。
- **兼容性**：包名 `com.bbfg.player` 不变，可覆盖安装 v1.2.5 / v1.2.4 / v1.2.3 / v1.2.2 / v1.2.1 / v1.2.0 / v1.1.0；跳过片头片尾配置按当前目录 / 播放列表作用域独立保存，未配置过的新目录 / 新播放列表默认关闭并使用 85s / 90s；旧版全局 `skip_intro_*` / `skip_outro_*` 配置不再应用到任何目录或播放列表，需要时在目标目录 / 播放列表中重新开启。保留已有 `fg_flow`，`mpv_native_interpolation` 默认关闭；新安装或未保存插帧配置时默认启用固定 2× + 标准 + 全分辨率 + 宽域运动。应用内覆盖安装要求新旧 APK 签名一致，发布时请固定使用同一签名文件（`local.properties` 的 `fxfg.storeFile` 等或 CI Secrets）。
- **版本**：`versionName = 1.2.6`，`versionCode = 17`，`minSdk = 28`，`targetSdk/compileSdk = 35`，仅 `arm64-v8a`。

> 以下开源溯源说明与历史修复/构建记录保留原 MPV-FXFG 名称与内容不变。

## 1. 项目定位与来源说明

本仓库是 **独立归档 + 构建备份仓库**，不是 GitHub Fork，完整保留开源溯源信息：

| 组成 | 来源 | 本仓库位置 / 版本 |
| --- | --- | --- |
| 主体播放工程 | [`xlocalmanx/MPV-FXFG`](https://github.com/xlocalmanx/MPV-FXFG)（fork 基准：`mengziBB/MPV-FXFG`） | 根目录源码；commit `5cb82d7d7597a830831fd93a0409ed557074b3f4`，tag `1.0.3` |
| 上游插帧 SDK 快照 | [`shiquc/Frayxel-Frame-Generation`](https://github.com/shiquc/Frayxel-Frame-Generation) | `upstream/Frayxel-Frame-Generation/`；commit `ff148150241988225eae8f19eadaa23ad85fda00`（MIT） |
| Android 适配层 | 上游 `Frayxel-Android` | 未公开，因此**仓库内不包含其源码**；预编译二进制已内置于主体工程 |
| 原工程 README 留档 | `MPV-FXFG/README.md` 原文 | [`docs/UPSTREAM_MPV_FXFG_README.md`](docs/UPSTREAM_MPV_FXFG_README.md) |
| 构建与校验记录 | 本次实际构建产物 | [`docs/build-notes/`](docs/build-notes/) |

**核心差异与事实说明：**

- **SPIR-V 已内嵌在预编译库中**：`app/src/main/jniLibs/arm64-v8a/libfxfg-android.so` 已内嵌 SPIR-V 着色器字节码，仓库内**没有独立 `.spv` 文件**；`app/src/main/cpp/CMakeLists.txt` 虽引用 `../Frayxel-Android`，但 `app/build.gradle.kts` 未配置 `externalNativeBuild`，Gradle 构建不重编该 `.so`，因此无需 `Frayxel-Android` 源码即可产出 APK。
- **上游无 Android 代码**：`upstream/Frayxel-Frame-Generation/` 仅含 Windows/桌面侧 Vulkan 参考实现，不含 Android / `AHardwareBuffer` 适配代码，仅作参考快照留存。
- **内置二进制**：`app/src/main/jniLibs/arm64-v8a/` 包含 `libfxfg-android.so`（3,389,224 B）与 `libc++_shared.so`；`libmpv.so` 等由依赖 `dev.jdtech.mpv:libmpv:1.1.0` 提供。
- **Anime4K 着色器**：`app/src/main/assets/shaders/Anime4K/` 共 39 个 `.glsl`。
- 本仓库不含 `gradlew` / `gradle/wrapper`，构建时直接调用便携或本机 Gradle（见第 3 节）。

```text
BB-fgplayer/
├── app/                                  # 主体 Android 工程（含 jniLibs/arm64-v8a/libfxfg-android.so 与 Anime4K 着色器）
├── build.gradle.kts, settings.gradle.kts, gradle.properties, LICENSE
├── docs/
│   ├── UPSTREAM_MPV_FXFG_README.md       # 原 MPV-FXFG README 原文
│   └── build-notes/                      # 脱敏后的 APK 校验与 Gradle 构建日志
│       ├── verify-apk.txt
│       ├── gradle-assembleDebug.log
│       └── gradle-assembleRelease.log
├── upstream/
│   └── Frayxel-Frame-Generation/         # 上游源码快照（MIT，含 LICENSE 与 PROVENANCE.md）
├── scripts/
│   └── build-apk.ps1                     # Windows + pwsh 参数化构建脚本（无任何密钥/个人路径）
├── .gitignore
└── README.md
```

## 2. APK 下载指引

请前往本仓库的 **Releases** 页面下载最新 tag **`v1.2.6`** 下的附件（`arm64-v8a` Debug 构建，`applicationId = com.bbfg.player`）：

| 附件 | 用途 | 签名 |
| --- | --- | --- |
| `BB-fgplayer_1.2.6_vc17_debug_arm64-v8a.apk` | BB-fgplayer v1.2.6「深空液态玻璃」全站 UI 升级测试包 | Android Debug 默认测试证书（v2） |

以下为更早的历史 Release（`v1.0.3-fxfg`，旧包名 `com.fxfg.mpvplayer`）附件，保留用于溯源：

| 附件 | 用途 | 签名 |
| --- | --- | --- |
| `MPV-FXFG_1.0.3-fxfg_vc6_release-testkey_arm64-v8a.apk` | **推荐装机/性能测试优先使用**（非 debuggable，体积更小） | 本地临时测试密钥（APK Signature Scheme v2） |
| `MPV-FXFG_1.0.3-fxfg_vc6_debug_arm64-v8a.apk` | 调试/排查问题使用 | Android Debug 默认测试证书（v2） |
| `SHA256SUMS.txt` | 上述两个 APK 的 SHA-256 校验值 | — |
| `verify-apk.txt` | 包名、版本、签名、`lib/` 与 `assets/` 组成校验记录 | — |

- 包信息：`applicationId = com.fxfg.mpvplayer`，`versionName = 1.0.3-fxfg`，`versionCode = 6`，`minSdk = 28`（Android 9+），`targetSdk = 35`，`compileSdk = 35`，仅 `arm64-v8a`。
- ⚠️ **Release 包使用本地临时测试密钥签名，仅用于自用/测试安装，不用于正式商店分发。** 正式分发请使用你自己的密钥重新签名或重新构建。
- 校验方法（PowerShell，下载目录内执行）：

```powershell
Get-FileHash .\MPV-FXFG_1.0.3-fxfg_vc6_release-testkey_arm64-v8a.apk -Algorithm SHA256
Get-FileHash .\MPV-FXFG_1.0.3-fxfg_vc6_debug_arm64-v8a.apk -Algorithm SHA256
# 与 SHA256SUMS.txt 中的值逐字比对
Get-Content .\SHA256SUMS.txt
```

## 兼容性与推荐设置（vivo / 天玑设备）

- **适用问题**：vivo Pad 5（`PA2553` / 天玑 9300+ `MT6989T` / Android 16）上开启 FXFG 后黑屏或定格，`[lsfg-stats]` 恒为 `generated=0 posted=0 unique=0`。根因是 `ImageReader` 的 `RGBA_8888 (0x1)` 与 mpv 默认的 `RGBX_8888 (0x2)` 输出冲突，每帧抛出 `UnsupportedOperationException`，并非 native 插帧计算失败。
- **修复版 `1.0.3-fxfg-fix1`（`versionCode 8`）**：应用仅在 `mpv.conf` 未显式配置 `egl-output-format` 时，于启动阶段自动注入 `egl-output-format=rgba8`；不会改写或覆盖已有的 `mpv.conf`，用户显式写入的值仍然优先。旧版或手动配置的临时绕过是 `egl-output-format=rgba8` + `hwdec=no`。
- **普通电视剧实测甜点**：`hwdec=no`（fix1 不自动注入，按需设置）；着色器变体选「标准」（`performanceMode=false`）；光流分辨率选「全分辨率」（`halfFlow=false`）；关闭「宽域运动」（`wideMotion=false`）；关闭「GPU 计时」（`gpuTiming=false`）；倍率 `3x` / `4x` 流畅且无明显果冻尾影。`egl-output-format=rgba8` 在 fix1 上可省略（已自动兜底），显式保留也兼容。
- **避坑**：`panscan=1.0` 会放大位移与压缩块、加剧光流撕裂；同时设置 `dither-depth=no` 与 `deband=no` 会产生被光流追踪的量化色块撕裂；带极端快闪灯光和 H.264 参考帧/时间戳异常的测试片（如 `01.mp4`）会放大伪影，不代表普通片源效果。
- 完整排查过程、源码证据、构建校验与上机验收步骤见 [`docs/debugging/2026-12-24-vivo-pad5-fxfg-compat.md`](docs/debugging/2026-12-24-vivo-pad5-fxfg-compat.md)。

## 3. 本机可复现构建（Windows + `pwsh`）

**已验证通过的环境组合**（PowerShell 7 全程执行，UTF-8 无 BOM）：

- PowerShell 7（`pwsh`，Windows 10/11 x64）
- OpenJDK 17（本次为 Microsoft Build of OpenJDK 17.0.21.1 LTS）
- Gradle 8.14.3（便携版）
- Android SDK：`platforms;android-35`、`build-tools;35.0.0`（另需 `cmdline-tools` 与 `platform-tools`）
- 版本配置：AGP 8.5.2、Kotlin 2.2.10、Compose BOM 2024.09.02、`dev.jdtech.mpv:libmpv:1.1.0`

**关键绕过项（脚本已自动处理前两项）：**

1. **仓库无 `gradlew` / `gradle/wrapper`**：需自行准备便携 Gradle 并直接用 `gradle.bat` 调用（本脚本通过 `-GradleExe` 或默认 `.tools\gradle-8.14.3\bin\gradle.bat` 定位）。
2. **清空 Termux 的 `aapt2` 硬编码路径**：`gradle.properties` 中 `android.aapt2FromMavenOverride=/data/data/com.termux/files/home/.lsfg-build/sdk/build-tools/35.0.0/aapt2` 在 Windows 无效；脚本会追加 `-Pandroid.aapt2FromMavenOverride=` 清空，回退到 SDK `build-tools\35.0.0` 自带 `aapt2.exe`。
3. **`compileSdk` 检查豁免**：`gradle.properties` 已设置 `android.experimental.disableCompileSdkChecks=true`，因为 `libmpv 1.1.0` AAR 元数据声明要求 `compileSdk 37`；实际 Java/Kotlin API 仅使用标准 `Context`/`Surface`/`Bitmap`，故保持 `compileSdk 35` 无需升级整套 AGP/SDK。

**工具目录约定（任选其一）：**

- 方式 A：把便携工具放到仓库根目录 `.tools\`（已被 `.gitignore` 忽略，不会提交）：
  - `.tools\jdk17\`（`bin\java.exe`）
  - `.tools\android-sdk\`（含 `platforms\android-35\`、`build-tools\35.0.0\`）
  - `.tools\gradle-8.14.3\bin\gradle.bat`
- 方式 B：用参数显式指定，或设置当前会话的 `JAVA_HOME` / `ANDROID_HOME`。

**用法：**

```powershell
# Debug（默认任务；自动使用本机 Android debug keystore 签名）
pwsh -NoProfile -File scripts\build-apk.ps1 -Task assembleDebug

# Release（需签名配置，见下）
pwsh -NoProfile -File scripts\build-apk.ps1 -Task assembleRelease

# 自定义工具路径 + 完整堆栈
pwsh -NoProfile -File scripts\build-apk.ps1 -Task assembleRelease `
    -JdkHome 'D:\tools\jdk17' -AndroidSdk 'D:\tools\android-sdk' `
    -GradleExe 'D:\tools\gradle-8.14.3\bin\gradle.bat' -Stacktrace
```

**自行创建测试签名 keystore（本仓库不包含任何签名密钥）：**

```powershell
# 1) 生成 PKCS12 keystore（请替换为你自己的强密码）
& "$env:JAVA_HOME\bin\keytool.exe" -genkeypair -v -keystore 'D:\keys\fxfg-test.jks' `
    -storetype PKCS12 -alias fxfg -keyalg RSA -keysize 2048 -validity 10000 `
    -storepass '<你的密码>' -keypass '<你的密码>' `
    -dname 'CN=FXFG Local Test, OU=LocalBuild, O=Local, C=CN'

# 2) 写入仓库根目录 local.properties（已被 .gitignore 忽略，切勿提交）：
#    fxfg.storeFile=D:/keys/fxfg-test.jks
#    fxfg.storePassword=<你的密码>
#    fxfg.keyAlias=fxfg
#    fxfg.keyPassword=<你的密码>
#    也可改用环境变量 FXFG_STORE_FILE / FXFG_STORE_PASSWORD / FXFG_KEY_ALIAS / FXFG_KEY_PASSWORD

# 3) 构建 Release
pwsh -NoProfile -File scripts\build-apk.ps1 -Task assembleRelease
```

- 脚本会自动创建 `.build-logs\` 并写入 UTF-8（无 BOM）日志，默认不进版本控制。
- 产物位置：`app\build\outputs\apk\debug\app-debug.apk` 与 `app\build\outputs\apk\release\app-release.apk`。
- 首次构建需联网访问 `google()`、`mavenCentral()`、`plugins.gradle.org` 与 `jitpack.io`。
- 本次实测曾出现：`mergeDebugJavaResource` 在 Windows 下偶发 `zip-cache` 文件占用（删除 `app\build\intermediates\incremental\debug-mergeJavaRes\zip-cache` 后重跑即可）；`lintVitalRelease` 打印 Kotlin 元数据版本不兼容告警（`2.2.0 vs 2.0.0`）但不阻断构建。

**归档校验记录**：`docs/build-notes/verify-apk.txt` 为两个 APK 的包信息与 `lib/`、`assets/` 校验摘要；`docs/build-notes/gradle-assembleDebug.log` 与 `gradle-assembleRelease.log` 为实际构建日志。日志中本机路径已脱敏为 `<WORKSPACE>`、`<HOME>`、`<GRADLE_USER_HOME>`、`<USER>` 占位符。

## 4. 许可协议与第三方声明

- 本仓库主体工程遵循 **GNU General Public License v3.0 or later（`GPL-3.0-or-later`）**，完整条款见根目录 [`LICENSE`](LICENSE)。主体源码源自 `MPV-FXFG`，并打包 `dev.jdtech.mpv:libmpv:1.1.0`（GPL-3.0-or-later）；分发 APK 时请遵守 GPLv3 对应源码提供义务。
- `upstream/Frayxel-Frame-Generation/`（含其 `LICENSE` 与 `PROVENANCE.md`）遵循 **MIT** 许可，版权归 `shiquc` 所有。
- `app/src/main/assets/shaders/Anime4K/` 着色器来自 `bloc97/Anime4K`，遵循 **MIT** 许可。
- 完整原始声明与致谢见 [`docs/UPSTREAM_MPV_FXFG_README.md`](docs/UPSTREAM_MPV_FXFG_README.md)。

## 5. 致谢与原 README 入口

- 原工程 README 全文：[`docs/UPSTREAM_MPV_FXFG_README.md`](docs/UPSTREAM_MPV_FXFG_README.md)
- 构建与校验记录：[`docs/build-notes/`](docs/build-notes/)（含 `verify-apk.txt`、两份 Gradle 构建日志）
- 感谢 [`xlocalmanx/MPV-FXFG`](https://github.com/xlocalmanx/MPV-FXFG)、[`shiquc/Frayxel-Frame-Generation`](https://github.com/shiquc/Frayxel-Frame-Generation)、[`bloc97/Anime4K`](https://github.com/bloc97/Anime4K)、[`jarnedemeulemeester/libmpv-android`](https://github.com/jarnedemeulemeester/libmpv-android) 等开源项目。

## 6. 播放画面形变与旋转黑屏问题分析（2026-12-29，未实施修改）


> 仅做原因分析与方案设计，**未修改任何代码**；桌面同步文档：`BB-fgplayer_画面形变与旋转黑屏问题分析.md`。

### 问题 1：刚开始播放 / 单集循环重播时，画面先拉伸收缩、压扁变长、闪烁后才恢复正常

#### 直接原因判断

这是多条链路叠加导致的，核心是**播放开始阶段的视频尺寸状态被清空，随后分多次恢复，并反复触发 SurfaceView 重排和 FXFG 重启**。

##### 链路 A：`load()` 把视频尺寸清零，容器先退回屏幕比例

`MpvController.load()` 每次加载都会执行 `videoWidth = 0`、`videoHeight = 0`、`videoRotation = 0`。

而 `PlayerScreen` 的 `aspectControlledFrame()` 在没有视频尺寸时使用 `targetAspect = fixedAspect ?: videoAspect ?: screenAspect`，也就是**视频尺寸未知时 SurfaceView 直接使用屏幕比例（全屏）**。

过程变成：

1. 上一秒 SurfaceView 还是视频真实比例（如 2.35:1 上下黑边）；
2. `load()` 把尺寸清零；
3. SurfaceView 立刻变回屏幕比例（手机约 20:9，平板约 16:10），画面被拉伸；
4. 缩放比例与屏幕比例不同的设备会出现压扁、变长再恢复。

**单集循环每次都会调用 `playEpisode()` → `MpvController.load()`，所以每次循环开头都会重复一次。**

##### 链路 B：视频宽、高、旋转信息分三次到达

`MpvController.onProp()` 分别监听 `video-params/w`、`video-params/h`、`video-params/rotate`，每个属性独立更新 `_state` 并触发重组：

- 只有 w 到达时宽高不完整，几何仍使用屏幕比例；
- h 到达后 SurfaceView 切到第一次算出的真实比例；
- rotate 再到达（90/270）宽高交换，SurfaceView 再切一次。

因此可能连续跳 2~3 个不同尺寸，视觉上是「拉伸 → 收缩 → 压扁/变长 → 恢复」。

如果用户选择过「跟随视频」屏幕方向模式，尺寸清零还会让 `landscapeVideo` 短暂变为 false，导致 `targetOrientation` 先请求竖屏再请求横屏，叠加旋转与形变；默认「跟随系统」下影响较小，但仍是潜在因素。

##### 链路 C：尺寸变化反复触发 FXFG 重启

`MpvController.updateSurfaceSize()` 中，只要 `lsfgActive || lsfgStarting` 且尺寸变化就 `scheduleLsfgRestart()`（350ms 后重启）。启动阶段 SurfaceView 连续经历屏幕比例、中间比例、真实比例、rotate 交换比例，每次尺寸变化都会取消上一次并重新计时。

同时 `onProp` 又调用 `applyFrameGenOutput()`：

- `videoWidth/Height` 不完整时走 `videoWidth <= 0 || videoHeight <= 0` 分支：`stopLsfgInternal()` → `attachDirect()`（mpv 直接输出到可见 SurfaceView）→ `cleanupCapture()`；
- 宽高完整后走 `startLsfg()` → `stopLsfgInternal()` → `attachDirect()` → 异步创建 ImageReader → 等待 `FILE_LOADED` 后 900ms 才 `commitLsfgOutput()`；
- `commitLsfgOutput()` 调 `attachMpvTo(reader.surface)`，通过交替 `vo`（`gpu` ↔ `gpu,lavfi`）强制 mpv 重建 VO，再 `LsfgFramegen.setOutputSurface(display, w, h)` 把 FXFG 接回 SurfaceView。

画面在「旧 FXFG 输出 / mpv 直出 / FXFG 重新初始化 / FXFG 接管」之间切换，每次切换都可能出现比例跳变或短暂黑/花。

##### 链路 D：单集循环时旧 FXFG 没有先停，旧画面短暂被拉伸

单集循环触发 `playEpisode()` 后，`load()` 先清空尺寸，但旧 FXFG 流没有同步停止或重建，仍可能把上一轮最后一帧输出到已变成全屏比例的 SurfaceView 上，所以会看到旧画面瞬间被拉宽/压扁，之后才进入新文件加载流程。

#### 问题 1 修改方案

##### 方案 P1-A（推荐，优先做）：视频几何与加载状态解耦

在 `MpvController` 中区分：

- 当前播放状态里的 `videoWidth/videoHeight/videoRotation`（用于 UI/信息显示）；
- 当前 SurfaceView 使用的 `displayVideoGeometry`（用于布局）。

规则：

1. `load()` 不要立刻把 `videoWidth/videoHeight/videoRotation` 清成 0，至少保留上一次几何到新的完整几何到达；
2. 同一 URL 的单集循环直接保留上一轮几何，SurfaceView 不需要任何尺寸变化；
3. 切换视频时可保留上一部几何作为占位，或统一使用中性占位比例（如 16:9），**不要用 `screenAspect` 作为未知尺寸 fallback**；
4. 等新的 w/h/rotate 三个参数完整到达后一次性切换几何。

##### 方案 P1-B：w/h/rotate 原子化更新

`onProp` 不再每收到一个属性就立即更新 `_state` 并触发 FXFG，而是：

- 缓存 pending 的 `w / h / rotate`；
- 短防抖（约 50~100ms）后，或在 `VIDEO_RECONFIG` / `FILE_LOADED` 时一次性提交；
- 一次提交只触发一次 SurfaceView 几何变化和一次 `applyFrameGenOutput` 检查。

也可在 `FILE_LOADED`/`VIDEO_RECONFIG` 时用 `propInt("video-params/w")` 同步读取三个属性，避免异步属性回调的中间状态。

##### 方案 P1-C：合并 FXFG 重启请求，跳过中间态

- 视频几何不完整（w<=0 或 h<=0）时不启动 FXFG，也不要每次属性变化都 `stopLsfgInternal + attachDirect`；
- 几何变化防抖（约 120~200ms），只接受最后一次目标尺寸，只调度一次重启；
- `updateSurfaceSize` 比较最终稳定目标几何，忽略启动阶段临时中间尺寸；
- 单集循环同一 URL 且捕获尺寸/倍率/配置未变时：不销毁 FXFG 原生流、不重建 ImageReader，只让 mpv 重新 `loadfile`，FXFG 在下一帧到来时继续工作。

##### 方案 P1-D：消除启动阶段的 `attachDirect → 异步 init → commit` 闪烁

- 新的 ImageReader / FXFG 流先在后台初始化；
- 初始化与 `commitLsfgOutput` 完成前保留旧输出或干净等待帧，不先 `attachDirect()` 把 mpv 切回可见 Surface；
- 新流准备好后一次性完成 mpv 切到新 capture Surface、FXFG `setOutputSurface` 接管显示、释放旧流。

##### 验证建议

加带时间戳日志打点：`load`、几何清零/更新（w,h,rotate）、`aspectControlledFrame` 每次 layout 尺寸、`updateSurfaceSize` 入参与当前 displayWidth/Height、`scheduleLsfgRestart`/实际 restart、`applyFrameGenOutput` 命中的分支、`startLsfg`/`commitLsfgOutput`/`lsfgActive`。用 2.35:1 横屏、竖屏、rotate=90 视频在单集循环下观察，确认几何只变一次、FXFG 只启动一次。

---

### 问题 2：重力感应旋转时，画面已经旋转铺满后，再黑屏闪一下

#### 直接原因判断

核心是：**旋转完成后系统状态已稳定、本不需要重建 FXFG，但当前代码把「显示 Surface 尺寸变化」当成「FXFG 需要整体销毁重建」，并在 350ms 后执行。**

##### 链路 A：旋转结束后才触发 `scheduleLsfgRestart`

默认跟随系统方向（`ORIENTATION_SYSTEM`），旋转时 Activity 配置变化通过 `configChanges` 自行处理，Compose 重新布局：

1. `aspectControlledFrame` 按新的屏幕宽高重算 SurfaceView 尺寸；
2. `onSizeChanged` 调 `MpvController.updateSurfaceSize(newW, newH)`；
3. 此时 `lsfgActive || lsfgStarting` 为真且尺寸变化，于是更新 `displayWidth/Height` 并 `scheduleLsfgRestart()`（350ms 后 `applyFrameGenOutput(force = true)`）。

所以用户看到：旋转动画正常播放 → 旋转完成画面已按新尺寸铺满 → 350ms 后重建 FXFG → 黑屏闪一下。这个延迟正好解释「旋转过来之后才黑、闪一下」。

##### 链路 B：重建 FXFG 时完整走「销毁 → mpv 直出 → 重新初始化 → 再接管」

350ms 后 `startLsfg()`：

1. `stopLsfgInternal()`：递增 `lsfgToken`、`LsfgFramegen.destroy()` 停止并 join 原生渲染线程、销毁 Vulkan 流与输出 swapchain、`setOutputSurface(null,0,0)`；此期间无生产者向可见 SurfaceView 提交帧，画面变黑。
2. `attachDirect()`：mpv 重新绑回可见 SurfaceView；`attachMpvTo()` 交替切换 `vo` 名称 `gpu` ↔ `gpu,lavfi` 强制重建 VO/EGL，重配期间也可能出现黑帧。
3. `cleanupCapture()` 后线程池中重建 ImageReader、启动 `lsfg-capture` 线程、`LsfgFramegen.init(...)` 初始化 Vulkan 流。
4. `commitLsfgOutput()`：再次 `attachMpvTo(reader.surface)` 让 mpv 再切换一次 VO，`LsfgFramegen.setOutputSurface(display, newW, newH)` 创建新 swapchain，等 FXFG 第一帧出来才恢复。

整个过程跨越多个线程与多次 VO 重建，表现为旋转动画结束后的明显黑闪。

##### 链路 C：旋转时若 SurfaceView 的 Surface 对象被重建，会立刻走同一套重建

若 `surfaceCreated/surfaceChanged` 得到新的 `Surface`：`surfaceChanged = displaySurface !== surface` → `lsfgAttemptKey = ""` → `applyFrameGenOutput(force = true)`，立刻进入 `startLsfg()` 销毁重建；同时 `onSizeChanged` 还可能再安排 350ms 重启，造成重复取消/重启或 `commitLsfgOutput` 判定过期后再安排重启。

#### 问题 2 修改方案

##### 关键观察

旋转只改变「显示输出的尺寸/窗口」，未改变视频捕获内容：`videoWidth/Height`、`videoRotation`、`captureSize()`、倍率、着色器、光流参数都不变，变化的只有 `displayWidth/Height` 与可见 SurfaceView 窗口（可能还有新的 `Surface` 对象）。因此原理上**无需销毁 FXFG 原生流和 ImageReader**，只需重新绑定输出窗口尺寸。

##### 方案 P2-A（推荐）：只重建输出 Swapchain，不重启 FXFG

原生层 `fxfg_jni.cpp` 已支持运行中更新输出 Surface：`NativeBridge.setOutputSurface(surface, w, h)` 只更新 `pendingWin/pendingW/pendingH/pendingGen`，渲染线程 `applyPendingSurfaceIfNeeded()` 执行 `destroySwapchain()` + `createSwapchain()`，**不销毁 FxRT stream、不重建捕获线程**。

Java 侧可改为：

- `updateSurfaceSize()` 在 FXFG 运行时更新 `displayWidth/Height`，直接调用 `LsfgFramegen.setOutputSurface(displaySurface, width, height)`，需要时调用 `setVsyncPeriodNs(...)`；更新 `lsfgAttemptKey` 的显示尺寸部分（或把显示尺寸从重建 key 拆出）；**不调用 `stopLsfgInternal()/destroy()/attachDirect()/init()`**。
- 若旋转导致 Surface 对象替换：把 `displaySurface = newSurface`，调用 `setOutputSurface(newSurface, newW, newH)`；只要捕获尺寸/倍率/配置未变，不销毁 ImageReader 和 FXFG 流；仅在 `displaySurface` 无效或原生返回失败时回退完整重启。
- 这样旋转后仅重建输出 swapchain，mpv 仍持续写原 capture reader，不会出现「mpv 切回直出又切走」的多段黑屏。

##### 方案 P2-B：移除或缩短 350ms 延迟

若某些场景仍需完整重建，不要固定延迟 350ms 后销毁：优先让重建在旋转动画期间或与动画并行，或先初始化好新流再一次性切换输出；只有新流未准备好时才保留旧输出。

##### 方案 P2-C：合并重复回调，避免二次重启

统一维护待处理输出尺寸，相同尺寸重复回调直接忽略；新 Surface 对象且捕获不变时只做 live rebind，不设 `lsfgAttemptKey = ""` 强制重启；`commitLsfgOutput` 发现过期时不要回退成整条流销毁。

##### 方案 P2-D：若原生 swapchain 重建仍有 1 帧黑屏的兜底

- 原生侧保留旧 swapchain，等新 swapchain 第一帧呈现后再释放；
- 或显示载体由 `SurfaceView` 换为 `TextureView`（Compose 可保留/合成最后一帧），但会牵涉 FXFG 输出窗口、截图 `PixelCopy`、画中画与功耗，属于大改，不建议首选。

---

### 总结

1. **播放开始 / 单集循环的形变闪烁**：`load()` 清空视频尺寸 → 布局退回屏幕比例 → w/h/rotate 分三次到达 → 每次尺寸变化又调度 FXFG 重启/接管；核心修复是**保留/原子提交视频几何，合并并延后 FXFG 重启；同一 URL 循环不要重建 FXFG**。
2. **旋转后的黑屏闪烁**：旋转完成后 `updateSurfaceSize()` 延迟 350ms 调度了 FXFG 全量销毁和重建，导致 `destroy → attachDirect（VO 切换）→ 异步 init → commit 再切 VO`；核心修复是**旋转时只对输出 Surface 做 `setOutputSurface` 级别的实时重绑，不销毁 FXFG 流、不重建捕获、不切换 mpv VO**。
