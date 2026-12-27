# Miuix 鸿蒙版

[English](README.md) · [验收记录](PORTING.md) · [第三方声明](NOTICE.md)

仓库根目录沿用上游的 Android、iOS、macOS、Desktop JVM、JS 和 WasmJS 构建。
鸿蒙在 `harmony/` 内使用独立 Gradle Wrapper、插件仓库与十个同名库项目。
两个构建共享源码和 Kotlin 包名，产生各自的平台制品。

| 构建 | Kotlin | Compose | 其他版本 |
| --- | --- | --- | --- |
| 上游 11f6898c | 2.5.0 | 1.13.0 | Gradle 9.9.4、AGP 9.5.3 |
| 鸿蒙 | 2.4.21-0.1.0 | 1.12.0-0.1.0 | Gradle 9.6.1、Skiko 0.150.1-0.1.0、JDK 21 |
| ArkUI 宿主 | ohosArm64、ohosX64 | @cpf-kmp-cmp/compose 1.12.0-0.1.0 | HarmonyOS API 17 起，按版本启用新窗口接口 |

## 在 Windows 上构建

以下命令从仓库根目录执行。准备 JDK 21、Python 3.10 或更高版本、DevEco Studio 和匹配的
[CPF Kotlin/Native](https://maven.eazytec-cloud.com/nexus/repository/maven-public/org/jetbrains/kotlin/kotlin-native-prebuilt/2.4.21-0.1.0/)。
将 Windows 编译器解压到 `harmony/.deps/`，或把下面的路径指向现成工具链。
首次构建还需访问 CPF Maven、Maven Central 和 OHPM。Linux 命令见[英文版](README.md)。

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
两个变体使用相同的 Gradle 链接目录，请顺序打包。

在 `build/artifacts/` 获取按 ABI 分开的未签名 HAP、独立 Maven ZIP 和 SHA-256 文件。
打包会检查清单、ArkTS 字节码、三个共享库的架构、许可证资源和 ZIP 完整性。
宿主模板在 `example/host`，修改请在模板中完成。临时工程位于 `example/build/host`，每次打包会重建。
真机安装需要符合设备策略的签名，构建脚本不读签名证书。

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
- 通过 `LocalHarmonyBrand` 传递 ArkUI 品牌色。缺失时回退到上游默认色。选择自定义种子也可生成浅色和深色方案。
  `LocalDeviceGravity` 接收可见期间的重力数据，隐藏页面后停止采样。缺失时使用中性倾斜。
- 将 `miuix-window` 源码包里的 `ohosMain/ets/MiuixWindow.ets` 放入 ArkTS 工程。
  参考 [Index.ets](example/host/entry/src/main/ets/pages/Index.ets)、
  [entry.cpp](example/host/entry/src/main/cpp/entry.cpp) 和
  [Host.kt](example/src/ohosMain/kotlin/Host.kt) 绑定窗口、焦点、尺寸、安全区和圆角。
  `HarmonyWindowState` 维护快照，`MiuixWindowController` 发送请求。先用 `info.supports(action)`
  判断能力，再根据系统回调确认结果。示例只管理一个单例 Ability，多窗口应用需按窗口分离上下文。
- 毛玻璃和模糊可通过示例开关关闭。实际应用可根据设备帧耗时选用不透明背景。
  自由窗口依赖系统授权和窗口模式，手机不会展示不可用的桌面按钮。

## 跟随上游

首次在其他机器克隆后，用 `git remote -v` 检查 `upstream`。若缺失，先在仓库根目录运行
`git remote add upstream https://github.com/compose-miuix-ui/miuix.git`。每次同步从独立审查分支开始。

```bash
git fetch upstream --tags
git switch -c review/miuix-update feat/harmonyos
git log --oneline HEAD..upstream/main
git diff HEAD...upstream/main -- 'miuix-*' example/shared gradle
```

人工审查后在该分支整合选定的上游版本。检查模块、官方示例和平台接口变动，
逐项处理 [patches.json](patches.json) 与 [adapt.py](tools/adapt.py) 的报错。
只对已审查的源码重新计算 UTF-8、LF 换行的 SHA-256。重新执行双架构、独立消费者、
模拟器及[原平台回归](PORTING.md)，验收后再合并。不要批量重置摘要。

[Linux 工作流](../.github/workflows/harmonyos.yml) 支持推送、PR、手动触发。
[linux.sh](tools/linux.sh) 校验工具链摘要。优先使用仓库变量 `HARMONY_TOOLS_URL`
提供有权使用且摘要匹配的原版工具压缩包，未设置时使用锁定摘要的公开分卷。
SDK 及编译工具需遵循各自分发条款。工作流构建 ARM64 示例与 x64 测试 HAP，
运行 Python、JVM 和消费者检查。模拟器测试需另行执行。独立 Android 任务沿用原仓库构建。
