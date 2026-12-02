# 砚境空间 · InkDesk Spatial（PICO Spatial SDK 6.2.8 原生多窗口工程）

> 2026 PICO 空间应用创作大赛（中国区 Space Program）· Spatial 空间应用创作赛道参赛开源作品（MIT License）
>
> - **1:1 同源 WebXR / WebGL 交互仿真伴生仓**：`../spatial-preview/`（https://github.com/Qidianyan/inkdesk-spatial-preview）

## 1. 作品核心能力（原生 PICO Spatial SDK 6.2.8）

**《砚境空间 · InkDesk Spatial》** 是面向设计师、古建/硬件结构研究者与文博学习者的多窗口沉浸式空间书房，基于 **Android Kotlin Jetpack Compose + PICO Spatial SDK 6.2.8 (`com.pico.spatial:bom:6.2.8`)** 构建：

- **100% 合规 PICO SpatialUI 原生组件体系**：全面使用 `com.pico.spatial.ui.design.*`（`PicoTheme` / `TitleBar` / `ToggleableChip` / `Slider` / `Switch` / `TextField` / `AlertDialog`）与 `PicoTheme.colorScheme.*` 系统毛玻璃及 Vibrant 语义角色，已通过官方 `spatial-ui-design-style/scripts/verify-design-style.sh` 机械审计（**0 errors / 0 warnings PASS**）。
- **三窗舒适弧面原生协同**：主舞台 A（`inkdesk_stage`，声明 `com.pico.spatial.SPATIAL_APP=true`）+ 左翼空间声景与专注坞 B（`inkdesk_audio_dock`）+ 右翼结构批注与锚点 C（`inkdesk_notes_inspector`），由 `SpatialPanelLayoutEngine` 保证 `1.15m–2.40m` 零重叠舒适区排布。
- **3D `SpatialView` 异步加载 × 榫卯磁吸拆装 × Y/X/Z 剖面 × 空间射线手势（`StagePanel.kt` / `MortiseAssemblyEngine.kt`）**：通过 `Entity.loadSuspend("asset://models/*.glb")` 异步加载 4 套 `.glb` 模型，绑定全量可拾取构件（永乐斗拱完整 7 件、其余展品完整 6 件，无 `.take(5)` 截断）与合法 `CollisionComponent(collisionShape, physicsMaterial)`，接入 `detectSpatialTapGesture` 与 `detectSpatialDragGesture` 空间射线点选及旋转，支持按营造力学顺序磁吸咬合（**统一阈值 `≤ 0.18m (18cm)` / `≤ 15°`**）与探索/拼装双模式 Y/X/Z 三轴实时剖面切片（`-0.85m ~ +0.95m`）。
- **16 枚 3D 空间双向锚点 × 3 档纯暖影棚光 × 本地持久化与导出（`SpatialAnchorEngine.kt` / `AnchorPersistenceCodec.kt`）**：为 4 套文物各注册 4 枚朱砂/铜金构造锚点并映射至 3D ECS 球标实体，支持 `京都晨光 5200K` / `美术馆顶光 4400K` / `宋代烛映 2450K` 实时灯光预设，自定义 3D 锚点持久化落盘（`inkdesk_workspace_state.json`）及 `.md` 研学报告落盘 + Android `ACTION_SEND` 分享。
- **Mono 空间音频锚点 × 桧木咬合声效（`PicoSpatialAudioBridge.kt`）**：`app/src/main/res/raw/` 与 `app/src/main/assets/audio/` 内置 5 条纯程序化合成、无版权风险的单声道 22050Hz PCM `.wav` 声源（`pine_wind.wav`、`eaves_rain.wav`、`charcoal_tea.wav`、`chime_bells.wav`、`hinoki_snap.wav`），满足 PICO `ObjectAudioComponent` 单声道规范，配合头部偏航监听滑动条与空间音频主控开关实时驱动双耳空间音场。

## 2. 工程目录

```text
code/inkdesk-spatial/
├── gradlew / gradlew.bat / gradle/wrapper/   # 官方 Gradle 8.11.1 Wrapper（匹配 AGP 8.8.2 + Kotlin 2.0.0）
├── settings.gradle.kts                       # PICO Volcengine Maven 仓库与模块配置
├── build.gradle.kts                          # AGP 8.8.2 + Kotlin 2.0.0 + Compose Compiler
├── gradle/libs.versions.toml                 # 官方 com.pico.spatial:bom:6.2.8 版本目录
├── app/
│   ├── build.gradle.kts                      # compileSdk/minSdk 35, arm64-v8a, androidResources { noCompress += ["glb","wav","ogg"] }
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml           # 含 com.pico.spatial.SPATIAL_APP=true 与三窗声明
│       │   ├── assets/models/*.glb           # 4 套真实二进制 glTF 2.0 3D 资产
│       │   ├── assets/audio/*.wav            # 5 条单声道 22.05kHz Spatial Audio PCM WAV 资产
│       │   ├── res/raw/*.wav                 # 同步放置的 Android 原生 raw 空间音频资产
│       │   └── java/com/elidot/inkdesk/
│       │       ├── app/                      # InkDeskSpatialApplication, LaunchActivity, InkDeskMain
│       │       ├── model/                    # InkDeskModels (4 件器物 25 构件与音频/会话模型)
│       │       ├── domain/                   # MortiseAssemblyEngine (0.18m/15°磁吸+三轴剖面), SpatialAnchorEngine
│       │       ├── spatial/                  # Layout, Exploded, Audio, SessionStore, AnchorPersistenceCodec
│       │       └── ui/                       # StagePanel, AudioFocusDockPanel, NotesInspectorPanel, InkDeskViewModel, PicoSpatialAudioBridge, InkDeskTheme
│       └── test/java/com/elidot/inkdesk/
│           ├── domain/                       # MortiseAssemblyEngineTest, SpatialAnchorEngineTest
│           └── spatial/                      # 49 项 JUnit 4 单元测试（含阈值、JSON持久化、报告落盘与 mono WAV 头校验）
└── scripts/run_kotlin_domain_tests.sh        # JDK 17 + K2JVMCompiler：49 项单测 + ui/*.kt/app/*.kt 严格 SDK 6.2.8 Stub 编译校验
```

## 3. 诚实核验边界与构建说明

1. **当前本地已实测通过的验证（无 Android SDK / PICO 真机环境）**：
   - **PICO SpatialUI 合规扫描**：运行官方 `spatial-ui-design-style/scripts/verify-design-style.sh app --no-design-colors` 达成 **0 errors / 0 warnings PASS**。
   - **纯 Kotlin 领域测试与 UI/App SDK Stub 编译核验**：运行 `bash scripts/run_kotlin_domain_tests.sh`，使用 JDK 17 + Kotlin `K2JVMCompiler` 编译并执行全部 **49 项 JUnit4 单测（49/49 PASS）**，覆盖榫卯 `0.18m / 15°` 磁吸、Y/X/Z 剖面、16 锚点、三窗排布、HRTF 算子、自定义锚点 JSON 持久化与 5 条单声道 WAV 资产二进制头检验；并同步以无默认值 `CollisionComponent` / 真实 `PartRenderTransform` 契约对全量 `ui/*.kt` 与 `app/*.kt` 执行 SDK 6.2.8 Stub 跨模块编译检查（**0 errors**）。
   - **双端交互仿真验证**：同源伴生仓 `../spatial-preview/`（Three.js + 标准 WebXR `navigator.xr?.isSessionSupported('immersive-vr')`）已完成 **36 项 Vitest 单测**、`tsc --noEmit` 与无头渲染验收。
2. **尚待云构建 / 真机环境完成的环节**：
   - 因本开发机未安装 Android SDK (API 35) 与 PICO OS 6 模拟器/真机，`./gradlew assembleDebug` 全量 APK 编译打包及 PICO Space Pro 手势/HRTF 硬件实机运行尚未在本地执行，将在 **PICO VibeLab 云构建或入围后真机接入阶段**完成最终 APK 验证。

## 4. 在 Android Studio / PICO VibeLab 中构建运行

1. 安装 Android Studio（API 35）或上传至 PICO VibeLab 构建环境，确保可访问 PICO Volcengine Maven（`com.pico.spatial:bom:6.2.8`）。
2. 在 `code/inkdesk-spatial/` 根目录执行 `./gradlew assembleDebug`。
3. 通过 `pico-cli app install` 部署至 PICO Spatial Emulator 或 PICO Space Pro 真机。
