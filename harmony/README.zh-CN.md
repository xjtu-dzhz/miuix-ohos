# Miuix 鸿蒙版

[English](README.md) · [验收记录](PORTING.md) · [第三方声明](NOTICE.md)

仓库根目录沿用上游的 Android、iOS、macOS、Desktop JVM、JS 和 WasmJS 构建。
鸿蒙在 `harmony/` 内使用独立 Gradle Wrapper、插件仓库与十个同名库项目。
两个构建共享源码和 Kotlin 包名，产生各自的平台制品。

| 构建 | Kotlin | Compose | 其他版本 |
| --- | --- | --- | --- |
| 上游 7065441b | 2.5.0 | 1.13.0 | Gradle 9.9.4、AGP 9.5.3 |
| 鸿蒙 | 2.4.21-0.1.0 | 1.12.0-0.1.0 | Gradle 9.6.1、Skiko 0.150.1-0.1.0、JDK 21 |
| ArkUI 宿主 | ohosArm64、ohosX64 | @cpf-kmp-cmp/compose 1.12.0-0.1.0 | HarmonyOS API 17 起，按版本启用新窗口接口 |

## 在 Windows 上构建

以下命令从仓库根目录执行。准备 JDK 21、Python 3.10 或更高版本、DevEco Studio 和匹配的
[CPF Kotlin/Native](https://maven.eazytec-cloud.com/nexus/repository/maven-public/org/jetbrains/kotlin/kotlin-native-prebuilt/2.4.21-0.1.0/)。
将 Windows 编译器解压到 `harmony/.deps/`，或把下面的路径指向现成工具链。
首次构建还需访问 CPF Maven、Maven Central 和 OHPM。Linux 命令见[英文版](README.md)。

在切换到 SDK 自带的 Node 前，用 Node 24 执行 `node --test harmony/tests/host.test.mjs`。
该测试用模拟的窗口与传感器事件驱动实际 ArkTS 回调。ArkUI 布局和 SDK 接口由 HAP 构建另行检查。

```powershell
Set-Location harmony
$dev = 'C:\Program Files\Huawei\DevEco Studio'
$env:CPF_KOTLIN_NATIVE_HOME = (Resolve-Path '.deps\kotlin-native-prebuilt-windows-x86_64-2.4.21-0.1.0').Path
$env:DEVECO_SDK_HOME = "$dev\sdk"
$env:HOS_SDK_HOME = "$dev\sdk"
$env:DEVECO_NODE_HOME = "$dev\tools\node"
$env:PATH = "$dev\tools\node;$dev\tools\hvigor\bin;$dev\tools\ohpm\bin;$dev\sdk\default\openharmony\toolchains;" + $env:PATH
$compiler = "-Pkotlin.native.home=$env:CPF_KOTLIN_NATIVE_HOME"

python -m unittest discover -s tests -v
.\gradlew.bat $compiler -Ppython=python compileKotlinOhosArm64 compileKotlinOhosX64 compileTestKotlinOhosArm64 compileTestKotlinOhosX64 publishToMavenLocal
python tools/check_publications.py
.\gradlew.bat -p consumer $compiler compileKotlinOhosArm64 compileKotlinOhosX64
.\gradlew.bat -p tests jvmTest
python tools/hap.py arm64-v8a
python tools/hap.py x86_64
python tools/hap.py x86_64 --tests
hdc list targets
```

选择允许调试安装未签名 HAP 的模拟器，在 `harmony/` 运行
`python tools/device_tests.py --device 模拟器ID`。测试宿主使用独立包名
`io.github.jimmywang0417.miuix.tests`，在应用进程里初始化主线程并执行 Kotlin/Native 测试。
脚本检查对应进程的日志，遇到测试失败、漏跑或跳过会报错。日志保存在 `build/device-tests.log`。
若模拟器能在同一屏显示首页标题和窗口尺寸，可追加 `--check-gallery`。该检查通过
`uitest dumpLayout -b` 仅读取测试包的界面，确认启动后窗口宽高均大于零。
仅测试包在窗口更新或返回回调时记录新的 `MiuixGC` 样本。日志包含回收序号、回收后的 Kotlin 堆字节数
（缺失为 `-1`）、两段暂停合计纳秒数和稳定引用数量。采样不强制回收，可能跳过中间轮次。
进程 PSS 另用 `hidumper --mem <pid>` 观测。
两个变体使用相同的 Gradle 链接目录，请顺序打包。

在 `build/artifacts/` 获取按 ABI 分开的未签名 HAP、独立 Maven ZIP 和 SHA-256 文件。
打包会检查清单、ArkTS 字节码、三个共享库的架构、许可证资源和 ZIP 完整性。
宿主模板在 `example/host`，修改请在模板中完成。临时工程位于 `example/build/host`，每次打包会重建。
每次链接 HAP 使用一次性 Gradle 进程，在 `build/` 下隔离编译器临时目录。链接成功或失败后，
工具都会清理本次目录，包括 Kotlin/Native 解包的静态库。
真机安装需要符合设备策略的签名，构建脚本不读签名证书。

## 比较玻璃与模糊的开销

在 `harmony/` 运行 `python tools/hap.py x86_64 --release` 构建未签名的优化版示例。
ARM64 使用 `arm64-v8a`。此选项同时切换 Kotlin/Native 和 ArkUI 的构建模式，
不执行签名或发布，也不覆盖调试版产物。`--tests` 只适用于调试版。

在同一设备和构建上，分别打开、关闭首页的 **Glass and blur**。进入 **Controls and preferences**，
预热一次后，从左向右拖动约三分之一屏幕再松开，让页面回弹。每份文本 HiTrace 只录一次手势。
在 1280 × 2832 的模拟器上可用以下命令复现。其他分辨率需调整坐标。

```bash
app_pid=$(hdc shell pidof io.github.jimmywang0417.miuix | tr -d '\r\n')
hdc shell hitrace --trace_begin -b 32768 graphic
hdc shell uitest uiInput swipe 140 1150 615 1150 380
hdc shell hitrace --trace_finish -o /data/local/tmp/miuix-drag.trace
hdc file recv /data/local/tmp/miuix-drag.trace drag.trace
python tools/frame_stats.py --pid "$app_pid" drag.trace
```

脚本从该进程的触摸按下到抬起之间提取 `NativeWindowFlushBuffer`，计算提交频率和间隔分布。
这些数据无法直接得出屏幕实际显示帧率、GPU 耗时或功耗。原始 trace 可能含有其他进程的信息，请留在本地。

## 渲染后端与运动采样

默认采用 Skia。可在局部通过 `top.yukonga.miuix.kmp.blur.LocalBackdropMotion`
传入拖动和回弹状态。[示例](example/src/ohosMain/kotlin/Showcase.kt) 仅在首页材质区域
读取 `LocalNavTransitionScope.current.isRunning`。满足条件的等轴模糊会在运动时调整采样档位，
保持设定半径，静止后恢复原档。默认值为 `false`。要求逐像素一致的区域可保持默认值。

以下命令在 `harmony` 目录运行，用于验证可选的 Fusion 后端。

```powershell
python tools/hap.py x86_64 --fusion
python tools/hap.py x86_64 --fusion --tests
python tools/device_tests.py --device <模拟器标识> --fusion --check-gallery
```

当前 Fusion 依赖缺少 Miuix 使用的原生 SkSL 编译入口。兼容版报告
`isRuntimeShaderSupported() == false`，示例禁用玻璃和模糊开关。
自定义着色器调用前要检查该能力。文件名带 `-fusion`，与同类 Skia 包共用应用标识，
安装时会覆盖设备上的同类包。其他应用如需使用 Fusion，库和宿主均须采用
`-PrendererBackend=fusion-renderer` 构建并隔离产物仓库。默认 Maven ZIP 面向 Skia。

## 独立引用

参考 [consumer](consumer) 的 CPF 构建和仓库顺序。该工程仅从 Maven Local 获取
`io.github.jimmywang0417`，不依赖仓库内的项目替换。按需加入鸿蒙源集。

```kotlin
val release = "0.9.5-ohos.1-SNAPSHOT"
implementation("io.github.jimmywang0417:miuix-ui:$release")
implementation("io.github.jimmywang0417:miuix-nav:$release")
implementation("io.github.jimmywang0417:miuix-glass:$release")
```

也可将 `miuix-local-maven.zip` 解压到空目录，用该目录作为独立 Maven 仓库。
鸿蒙坐标只有两个 OHOS 变体。上游平台继续用官方坐标，同一目标请勿同时引入两份同包名实现。
GitHub Packages 通过 `enableGitHubPackages` 显式开启，默认关闭。CI 只执行本地发布。

## 接入 ArkUI 宿主

- 在创建控制器前初始化协程主线程。每个窗口只使用一个 `HarmonyBackDispatcher`。
  系统返回交给 Compose，未处理的事件走一次回调。示例在非根页面启用随阅读方向变化的手势，
  由 Miuix 驱动进度和转场。系统只提供完成事件时，无法获得系统手势的逐帧进度。
  释放时仅取消正在进行的手势一次，释放后忽略迟到的事件。
- 通过 `LocalHarmonyBrand` 传递 ArkUI 品牌色。缺失时回退到上游默认色。选择自定义种子也可生成浅色和深色方案。
- `LocalDeviceGravity` 可继续接收 `State<GravitySample?>`，也可为每个宿主创建一个 `HarmonyGravitySource`。
  首个 `rememberDeviceTilt` 使用者进入和最后一个离开时触发需求回调。示例用命令 0 传递该信号。
  只在有需求、页面和窗口均可见且窗口有焦点时采样。单次订阅内跳过连续相同的读数，
  暂停时调用 `update(null)`。无传感器时使用中性倾斜。
- 示例为 CPF 自带的触觉反馈声明 `ohos.permission.VIBRATE`。创建控制器时检查一次系统能力，
  API 19 及以上再读取振动器列表。明确无硬件时禁用振动，检测失败时保留 Compose 默认处理。
  库本身不申请权限。
- 将 `miuix-window` 源码包里的 `ohosMain/ets/MiuixWindow.ets` 放入 ArkTS 工程。
  参考 [Index.ets](example/host/entry/src/main/ets/pages/Index.ets)、
  [entry.cpp](example/host/entry/src/main/cpp/entry.cpp) 和
  [Host.kt](example/src/ohosMain/kotlin/Host.kt) 绑定窗口、焦点、尺寸、安全区和圆角。
  三处示例和类型声明需同步更新。`MiuixWindow` 仍回传 `number[]`，示例通过一个可复用的
  52 字节 `ArrayBuffer` 传递 13 个有符号 32 位整数，原生侧在回调内同步复制到宿主独享的缓冲区。
  请求调整窗口时读取当前窗口的像素上下限。沉浸模式下逐边合并系统栏、挖孔和宿主安全区。
  在外层消费已应用的边距，输入列表再按软键盘高度避让。
  `HarmonyWindowState` 维护快照，`MiuixWindowController` 发送请求。先用 `info.supports(action)`
  判断能力，再根据系统回调确认结果。示例只管理一个单例 Ability，多窗口应用需按窗口分离上下文。
  宿主合并同一轮的窗口通知，首次同步后只发送有变化的快照。窗口铺满所在显示屏时才使用屏幕圆角，
  浮窗内的控件按窗口自身圆角和所在显示屏的密度换算。将 `window.info.navigationCornerRadiusPx`
  传给 `LocalNavSystemCornerRadiusPx`，浮窗、最大化窗口和分屏的导航转场圆角就会归零。
  未接入这个值的宿主仍沿用原有窗口圆角。
- 示例只在玻璃对话框或底部弹层打开时开始录制列表背景，等 `onDismissFinished` 再释放，忽略旧实例回调。
  毛玻璃和模糊可通过示例开关关闭。实际应用可根据设备帧耗时选用不透明背景。
  自由窗口依赖系统授权和窗口模式，手机不会展示不可用的桌面按钮。

## 跟随上游

首次在其他机器克隆后，用 `git remote -v` 检查 `upstream`。若缺失，先在仓库根目录运行
`git remote add upstream https://github.com/compose-miuix-ui/miuix.git`。每次同步从独立审查分支开始。

```bash
git fetch upstream --tags
git switch -c review/miuix-update main
git log --oneline HEAD..upstream/main
git diff HEAD...upstream/main -- 'miuix-*' example/shared gradle
```

人工审查后在该分支整合选定的上游版本。检查模块、官方示例和平台接口变动，
逐项处理 [patches.json](patches.json) 与 [adapt.py](tools/adapt.py) 的报错。
只对已审查的源码重新计算 UTF-8、LF 换行的 SHA-256。重新执行双架构、独立消费者、
模拟器及[原平台回归](PORTING.md)，验收后再合并。不要批量重置摘要。

## GitHub Actions

[PR Gate](../.github/workflows/pr-gate.yml) 在分支推送和 PR 上按路径选择任务。
只改说明文档时仍返回 `gate`。共享源码、构建脚本、工作流或未知目录的改动触发全量验证。
给 PR 添加 `ci/full` 标签或手动运行 PR Gate 也会全量验证。手动运行时可用 `no_cache` 禁用远程缓存。

[Matrix CI](../.github/workflows/matrix-ci.yml) 检查格式、Android 测试包与未签名示例、
Linux 桌面测试、Windows 编译、JS 和 Wasm 浏览器测试、macOS 原生测试及 iOS 模拟器测试链接。
[HarmonyOS](../.github/workflows/harmonyos.yml) 在 Linux 构建双架构，运行 Python 和 JVM 测试，
校验 Maven ZIP，并从解压后的仓库编译独立消费者。两个工作流也可各自手动运行。

从运行页面的 **Artifacts** 下载产物和报告，保留 7 天。安装前可用同目录的 SHA-256 文件核对完整性。

| 名称 | 内容 |
| --- | --- |
| `miuix-harmony-unsigned` | ARM64、x64 示例和独立的 x64 测试 HAP |
| `miuix-local-maven` | 十个库、双架构 KLIB、源码、元数据与声明 |
| `miuix-android-unsigned` | 未签名 Android 调试示例 APK |
| `reports-*` | 对应任务生成的测试或构建报告 |

原生测试需要在模拟器上另行运行。CI 不签名、不发布。同步时请检查
[上游工作流存档](../.github/upstream-workflows)，避免把自动发布和通知任务重新放入活动目录。

[linux.sh](tools/linux.sh) 校验工具链摘要。优先使用仓库变量 `HARMONY_TOOLS_URL`
提供有权使用且摘要匹配的原版工具压缩包，未设置时使用锁定摘要的公开分卷。
SDK 及编译工具需遵循各自分发条款。
