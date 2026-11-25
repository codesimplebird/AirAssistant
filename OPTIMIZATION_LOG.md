# 优化跟踪与项目进展日志（Optimization Log）

> **给所有开发成员与 AI Agent 的说明**：
> 本文件用于统一记录本项目的**已完成优化、待办优化计划、近期提交记录及验证状态**，作为跨会话/跨 Agent 的共享上下文。
> 每次推进优化或完成 git 提交后，请同步更新对应条目状态、补充 commit hash 与验证结果。

---

## 一、近期提交记录（Git 基准）

| Commit | 说明 |
| --- | --- |
| `78daa5d` | feat: 重构主界面为极简HUD沉浸风格并增加主界面调试参数开关 |
| `44d38c3` | Fix app module compile warnings: deprecated APIs and unused symbols |
| `e4d2cc4` | Fix params chevron direction: point down when collapsed, up when expanded |
| `a91ec96` | Bottom sheet: card-style params header with inline chevron; move inference time into params card as a row |
| `b719309` | 修复深色主题状态栏图标、设置面板预加载与折叠状态、通知文案国际化；版本号升至 2.0.0 |
| `0ddde61` | Preload settings panel view to remove open jank; fix reused view crash |
| `16d64b3` | Collapse live params in bottom sheet, move inference time to status card |
| `c895f7c` | Polish bottom sheet UI: section icons, orange stepper values, wider grabber |
| `43c1ff2` | Force spinner popup background directly for dark/cyber themes |
| `52d63a7` | Set spinner popup background for dark and cyber modes |
| `523be2a` | Fix spinner popup theme for dark/cyber modes |
| `0b87810` | System-level dark theme via night resources; cyber accent mode; theme picker |

---

## 二、已完成与进行中的优化项

- [x] **极简 HUD 沉浸式主界面与调试开关**（Commit: `78daa5d`）
  - 重构主界面为极简 HUD 沉浸风格，新增主界面调试参数开关。
- [x] **编译警告清理**（Commit: `44d38c3`）
  - 修复 `app` 模块废弃 API 与未使用符号警告。
- [x] **设置面板预加载与折叠交互修复**（Commits: `0ddde61`, `b719309`, `a91ec96`, `e4d2cc4`）
  - 预加载设置面板消除首次打开卡顿，修复视图复用崩溃、深色主题状态栏图标及箭头方向。
- [x] **设置弹窗三页白卡统一、手势动作摘要胶囊与滚动渐隐留白**（状态：工作区已实现并真机验证通过）
  - **涉及文件**：
    - `bg_card_advanced.xml`、`bg_card_feedback.xml`、`bg_card_general.xml`、`bg_card_keep.xml`、`bg_card_diag.xml`：统一为 `@color/surface_card` + `1dp @color/divider` 干净白卡风格。
    - `dialog_settings.xml`、`gesture_static.xml`、`MainActivity.kt`：为右挥/左挥/捏合/握拳/张掌 5 个手势行增加动作摘要胶囊（`badge_action_r/_l/_p/_f/_m`），实时联动当前绑定动作并按开关状态调淡；优化弹窗高度（`0.86f`）、底部 `28dp` 留白与纵向渐隐边缘。
- [x] **相机关闭省电控制台占位页与主界面 HUD 透明度调节**（状态：工作区已实现，单元测试与真机验证通过）
  - **涉及文件**：
    - `app/src/main/res/layout/fragment_camera.xml`、`bg_power_save_glow.xml`、`bg_status_badge_green.xml`：关闭相机画面后展示柔和橙光圆环、“后台识别运行中”状态胶囊与省电提示卡片。
    - `app/src/main/java/com/codesimplebird/airassistant/GestureSettings.kt`、`GestureSettingsTest.kt`：新增 `hudOpacityPercent`（默认 90%，范围 50%~100%，单 key 增量持久化）及边界单测。
    - `app/src/main/res/layout/settings_general.xml`、`MainActivity.kt`、`CameraFragment.kt`、`values/strings.xml`、`values-zh/strings.xml`：在「设置 → 系统设置」新增「HUD 透明度」Stepper（步进 10%），实时同步顶部胶囊与底部手势状态卡不透明度。
- [x] **主界面 HUD、取景器氛围感、设置弹窗与底部手势卡现代玻璃态升级**（状态：工作区已实现并真机验证通过）
  - **涉及文件**：
    - `app/src/main/res/layout/activity_main.xml`、`bg_quick_pill.xml`、`colors.xml`、`values-night/colors.xml`：修复顶部左右 HUD 胶囊在 360dp 屏幕上的重叠问题，升级为半透明磨砂胶囊与柔和投影，调整底部错误提示浮层间距。
    - `app/src/main/res/layout/fragment_camera.xml`、`bg_scrim_top.xml`、`bg_scrim_bottom.xml`、`ic_viewfinder_corners.xml`：新增顶部/底部柔和渐变遮罩与极简取景框四角标，提升取景层次感与 HUD 可读性。
    - `app/src/main/res/layout/info_bottom_sheet.xml`、`CameraFragment.kt`、`bg_gesture_chip_idle.xml`、`bg_gesture_chip_active.xml`、`bg_card_sheet_gesture.xml`：为底部 5 个手势状态图标增加 40dp 圆角徽章底托（触发时品牌橙高亮脉冲），底卡改为清透浅灰柔卡。
    - `app/src/main/java/com/codesimplebird/airassistant/MainActivity.kt`、`app/src/main/res/layout/dialog_settings.xml`、`bg_card_gesture.xml`、`bg_icon_badge_orange.xml`：设置弹窗改为居中对称（`width=0.92f`、`Gravity.CENTER`），将“捏合操作” 5 段选择器改为两行均分胶囊布局，升级分组卡片为干净白卡并添加彩色圆角图标徽章。
- [~] **设置增量持久化与空安全保护**（状态：工作区未提交，待基线验证后提交）
  - **涉及文件**：
    - `app/src/main/java/com/codesimplebird/airassistant/GestureSettings.kt`：将全量 `save()` 改为单 key 增量保存（`saveBoolean` / `saveInt` / `saveLong` / `saveFloat`），减少主线程 I/O 与 GC 抖动。
    - `app/src/main/java/com/codesimplebird/airassistant/fragment/CameraFragment.kt`：异步模型初始化回调改用 `_fragmentCameraBinding?.` 与 `isAdded` 保护，防止视图销毁后空指针。
    - `app/src/main/res/layout/activity_main.xml`、`dialog_settings.xml`、`info_bottom_sheet.xml`、`colors.xml`、`values-night/colors.xml`：布局与配色微调。

---

## 三、待办优化计划（Roadmap）

> 约定：每完成一个 Phase 后，需运行 `.\gradlew.bat testDebugUnitTest --offline` 与 `.\gradlew.bat app:assembleDebug --offline` 验证；涉及生命周期/UI/渲染的改动须配合真机验证。

### Phase 0：基线确认（前置）
- [x] **验证并收尾当前工作区未提交改动**
  - 目标：跑通离线单元测试与 Debug 构建，确认当前工作区改动可安全提交。
  - 验证命令：`.\gradlew.bat testDebugUnitTest --offline`、`.\gradlew.bat app:assembleDebug --offline`（已通过）
  - Commit：`待提交（工作区已合并后续优化）`

### Phase 1：热路径内存与性能优化
- [x] **1.1 推理帧 `Bitmap` 环形缓冲池**
  - 文件：`app/src/main/java/com/codesimplebird/airassistant/HandLandmarkerHelper.kt`
  - 方案：已引入 3 帧环形 `Bitmap` 缓冲池（`rotatedBitmapPool`）+ `Canvas`/`Matrix` 绘制复用，消除每帧 `Bitmap.createBitmap` 分配与 GC 抖动。
  - Commit：`待提交`
- [x] **1.2 后台悬浮窗渲染缓冲复用**
  - 文件：`app/src/main/java/com/codesimplebird/airassistant/HandGestureService.kt`
  - 方案：已预分配复用 `reusableRenderBytes`、`renderSrcBitmap` 与双缓冲 `orientedBitmaps`，降低后台渲染内存抖动。
  - Commit：`待提交`

### Phase 2：无障碍拖拽容错与窗口尺寸适配
- [x] **2.1 拖拽派发失败时自动复位状态**
  - 文件：`app/src/main/java/com/codesimplebird/airassistant/GestureAccessibilityService.kt`
  - 方案：在 `performDragStart()` / `performDragMove()` 中检查 `dispatch()` 返回值，系统拒绝时立即清空 `dragStroke` 与 `dragElapsedMs`。
  - Commit：`待提交`
- [x] **2.2 拖拽坐标多窗口尺寸兼容**
  - 文件：`app/src/main/java/com/codesimplebird/airassistant/HandLandmarkerHelper.kt`
  - 方案：`screenSize()` 在 Android 11（API 30）及以上优先使用 `WindowManager.currentWindowMetrics`，低版本保留 `displayMetrics` 兜底。
  - Commit：`待提交`

### Phase 3：抽离“手势仲裁层”与补齐单元测试
- [x] **3.1 抽离纯 Kotlin 手势仲裁协调器**
  - 文件：新增 `GestureCoordinator.kt`，精简 `HandLandmarkerHelper.kt` 中的 `returnLivestreamResult()`（净减少约 250 行）。
  - 方案：将“静态手势 > 捏合/拖拽 > 挥手”的互斥仲裁、冷却节流、拖拽状态转换抽离为无 Android 依赖的纯状态机（保留 `LandmarkerManager.visionExecutor` 线程模型不变）。
  - Commit：`待提交`
- [x] **3.2 补齐仲裁层与设置边界 JVM 单测**
  - 文件：新增 `app/src/test/java/com/codesimplebird/airassistant/GestureCoordinatorTest.kt`、`GestureSettingsTest.kt`。
  - 方案：覆盖多手势冲突抑制、拖拽节流与手消失收尾、`action_disabled` 降级提示、禁用方向静默忽略及 `GestureSettings` 边界裁剪。
  - Commit：`待提交`

### Phase 4（可选）：大文件与冗余路径瘦身
- [ ] **4.1 评估清理未使用的 `detectImage()` / `detectVideoFile()`**
  - 文件：`app/src/main/java/com/codesimplebird/airassistant/HandLandmarkerHelper.kt`
  - 需先确认 `app/src/androidTest` 是否仍依赖这两个方法。
  - Commit：`待填写`
- [ ] **4.2 拆分 `CameraFragment` HUD 与调试控制辅助类**
  - 文件：`app/src/main/java/com/codesimplebird/airassistant/fragment/CameraFragment.kt`
  - 方案：将手势状态脉冲动画（`pulseGestureStatus`）与调试面板控制逻辑拆出为独立 Helper，降低单文件体积。
  - Commit：`待填写`
