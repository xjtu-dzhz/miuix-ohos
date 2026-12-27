# HarmonyOS 适配记录

## 基线

- 开始适配时，origin 与 upstream 的 main 同为 11f6898c（0.9.5，rc06 后 48 个提交）。对比 v0.9.5-rc03，共 93 个提交，十个 miuix-* 模块中有 522 个文件变化。模块名未变。上游使用 Kotlin 2.5.0、Compose 1.13.0、AGP 9.5.3、Gradle 9.9.4。
- 阅读 dzhz 的 0ea9f9b 构建、源码锁、适配脚本、平台入口、策略测试和 Actions 51987387473。该次运行的 hap、test 成功，仅作基线。这里独立实现，保留上游模块边界，不引入 GPL 源文件。
- 对照 compose-dzhz-ui 8ef8f3e、oh-tpc/miuix 2221764、oh-tpc/MaterialKolor 3a278a6 和 CPF-KMP-CMP/kmp-cmp-example 884be2f。社区示例版本和模块结构不同，采用本机有双 ABI KLIB 的 CPF 版本。
- 新版 Skiko 已标注 hasPathColorFilterBug。新增的 BackdropRecordings 与 GlassNavigationBarInsets 分别需要线程隔离和导航栏适配。新版 squircle 已不引用 BakedSquircleSdf，直接编译当前形状和着色器源码。旧版按文件匹配的改写规则不能原样沿用。

## 执行顺序

1. 隔离工具链和 Gradle 模型，建立共享源集和补丁检查。
2. 编译基础、导航、UI 和图形库，验证双 ABI 与测试。
3. 接入窗口和宿主，链接示例，组装未签名 HAP。
4. 验证 Maven 本地发布、独立消费者和 Linux CI 配置。
5. 检查官方平台，整理双语说明与验收记录。

## 同步 73b8e854 后的鸿蒙优化

在下游 `ebbf90f1` 上复核了弹层退出时的触摸释放、导航中断与返回分发，更新六份源码摘要。
原有补丁转换和摘要检查继续生效。未改共享控件、Skia 滤镜和其他平台的默认行为。

- 示例的 `Search and overlays` 列表只在玻璃对话框、全高或半高底部弹层显示和退出时录制。
  三个演示沿用上游实现，入口移到对应列表分组之后。退出完成才释放录制层，过期回调不影响新实例。
- 用同一组模拟事件驱动本次和 `ebbf90f1` 的 ArkTS 回调。在首次同步后连续触发 100 次同一轮、
  数值不变的尺寸通知，窗口属性读取次数从 100 降到 1，额外跨桥快照从 100 降到 0。
  无倾斜效果使用者时重力订阅从 1 降到 0。这里统计的是调用次数，未测量真机功耗。
- 本机通过 7 项 Python、5 项 Node、7 项独立 JVM 回归和 27 项上游桌面弹窗与导航定向测试。
  双架构编译、未签名示例 HAP 与独立 Maven ZIP 消费者编译通过。x64 测试 HAP 在 Mate 80 Pro
  模拟器运行 26 个套件共 184 项，0 跳过。手工回归覆盖玻璃对话框嵌套、逐层返回、两种高度的
  玻璃底部弹层和关闭后继续滚动。ARM64 真机、多屏切换及实际传感器功耗仍待验证。

### 普通列表滚动对照

在同一台 1280 × 2832、60 Hz 的 x64 模拟器中，保持玻璃开启，进入 `Search and overlays`，
保持弹层关闭。每次安装后先预热，再从列表顶部执行 `uitest uiInput swipe 620 2100 620 1240 770`，
每次采样后滚回顶部。按旧、新、新、旧的顺序各测三次，每个版本共六次。
用 `tools/frame_stats.py` 按示例进程统计每次拖动期间的缓冲区提交，再取六次结果的中位数。

| x64 Debug HAP（SHA-256 前八位） | 累计提交 | 每秒提交 | 提交间隔中位数 | 提交间隔 P95 |
| --- | ---: | ---: | ---: | ---: |
| 旧包 `621ad4df` | 909 | 45.89 | 19.92 ms | 35.26 ms |
| 新包 `eb8a2a74` | 924 | 46.64 | 18.92 ms | 36.02 ms |

旧包是本地留存的早期调试版，两版的上游代码和部分入口布局也有差异。旧包拖动时长为 3.43–3.53 秒，
新包为 3.22–4.94 秒，保留全部样本。典型间隔缩短，P95 略长，尚不能认定滚动稳定提速。
本组数据不代表屏幕实显帧率、弹层内模糊耗时或真机表现，也不能与下方控件页侧滑数据直接比较。

### 原生宿主和窗口事件

以 `d57d3893` 为对照，用 [宿主测试](tests/host.test.mjs) 的模拟环境驱动两版 ArkTS 回调。
以下统计值衡量回调次数，无法推算实际节电量或帧率。

| 操作 | 原先 | 本次 |
| --- | ---: | ---: |
| 首次同步后，分 100 轮发送键盘或手势区域通知和其他显示屏通知 | 100 次窗口属性读取 | 0 次 |
| 同一次订阅内连续发送 100 个相同重力样本 | 100 次跨桥调用 | 1 次 |

- 只在能监听窗口换屏且知道所属显示屏时排除其他屏幕事件。键盘仍由 Compose 处理。
  窗口快照改用一次 `napi_get_arraybuffer_info` 读取，省去逐项取值与转换。
  旧版 `MiuixWindow` 的数组回调保持兼容。
- 新增 `windowVisibilityChange` 监听，隐藏窗口时暂停采样。重新订阅会发送首个样本。
  监听不可用时仍检查页面可见性和窗口焦点。
- 示例复用 CPF 的触觉反馈。Mate 80 Pro 模拟器报告 0 个振动器，未做能力判断时开关会触发
  `haptic.effect.soft` 并收到设备错误 14600101。加入判断后，连续切换深色模式和玻璃开关，
  示例进程未再记录该错误。实际振感需在有振动器的真机验证。
- x64 示例经全屏切换及前后台切换后恢复为 1280 × 2832 和已聚焦状态。
  [设备检查](tools/device_tests.py) 可加 `--check-gallery`，同时检查测试包首页标题和窗口宽高，
  避免仅凭原生套件通过就认定整个窗口链路可用。

### 静态玻璃缓存实验

在相同的 HarmonyOS 6.1.0.126 x64 模拟器和 Debug 构建模式下，保持浅色、系统配色和特效开启。
从 `Controls and preferences` 侧滑回弹，按基线、实验、实验、基线顺序各预热一次并采集三次。
两版共 12 份 HiTrace，拖动时长 3.86–3.99 秒。每列取每版六次统计值的中位数。

| 示例 HAP（SHA-256 前八位） | 每秒提交 | 提交间隔中位数 | 提交间隔 P95 | 超过 50 ms 的间隔占比 |
| --- | ---: | ---: | ---: | ---: |
| `d57d3893` 实时绘制 `eb8a2a74` | 29.35 | 32.62 ms | 47.81 ms | 3.19% |
| 首页静态位图实验 `c68a0e3f` | 25.94 | 37.27 ms | 52.60 ms | 8.38% |

缓存实验只覆盖首页固定的渐变、玻璃与模糊预览。两轮均未表现出稳定收益，最终保留实时绘制。
该对照不含本次窗口和传感器改动。表中为应用提交缓冲区的间隔，无法分离 GPU 时间或预测真机帧率。

## 初次移植验收范围

构建和接入方法见[中文说明](README.zh-CN.md)与[英文说明](README.md)。以 `11f6898c` 为基线，根构建和原平台源码未改动。鸿蒙代码在 `harmony/`，下游工作流在 [workflows](../.github/workflows)，原工作流保存在 [upstream-workflows](../.github/upstream-workflows)。目录名、包名和库之间的依赖边界保留。示例以共享库形式链接十个模块。KLIB 编译通过不等于该库的每个 API 均经过真机调用。

| 模块 | ARM64 / x64 KLIB | 实现与验证边界 |
| --- | --- | --- |
| miuix-core | 通过 / 通过 | 平台识别、物理像素圆角转 dp。缺失圆角回退为零 |
| miuix-material | 通过 / 通过 | 共用材质与图形生命周期。ArkUI 可见期间订阅重力，未接入传感器时保持中性 |
| miuix-icons-symbol | 通过 / 通过 | 保留可变图标，运行 6 项原生测试 |
| miuix-ui | 通过 / 通过 | 主题、控件、弹层与 MaterialKolor。窗口逻辑尺寸无效时按像素和当前密度换算 |
| miuix-preference | 通过 / 通过 | 模拟器验证选项切换、弹出菜单与选择结果 |
| miuix-nav | 通过 / 通过 | 保留 NavKey、NavBackStack、NavController、NavDisplay、转场、状态存取、Lifecycle、ViewModel 和 NavigationEvent。验证滑动返回、系统返回及弹层优先级 |
| miuix-squircle | 通过 / 通过 | 使用当前连续圆角实现。真机屏幕和自由窗口边缘仍需对比 |
| miuix-blur | 通过 / 通过 | 继续用 Skiko RenderEffect 和 SkSL。缺少 localClipBounds 时只提前过滤空矩形，剩余裁剪交给 Skia |
| miuix-glass | 通过 / 通过 | 原有材质、折射、阴影与模糊代码参与构建。运行 42 项原生测试，模拟器查看胶囊和玻璃弹窗 |
| miuix-window | 通过 / 通过 | 独立 Kotlin 窗口模型和 ArkTS 监听器。模拟器验证手机窗口尺寸与焦点，JVM 测试能力判断，PC 和平板操作待真机 |

## 兼容性和维护

- 直接引用上游 commonMain、skikoMain 及少量可复用的非触摸滚动、图层记录、导航栏实现。生成目录只存兼容文件和选定的官方示例。38 个上游文件带有源码摘要，包含两个示例文件。版本或摘要不匹配时构建中止。
- CPF 1.12 使用 derivedStateOf 和 AnimatedVisibility 别名，处理 TAU、原生元数据中的 JVM 注解、TextField 输入限制和窗口尺寸差异。Compose 1.13 的捕获动画行为与 1.12 实现仍需逐帧对照。
- MaterialKolor 6.1.0 从带 SHA-256 的源码包构建。五处 Poko 类型改为数据类，处理自定义 copy 冲突和构造器可见性。ViewingConditions 的内部数组改为不可变语义的列表，测试覆盖复制、相等和哈希。依赖清单见 [NOTICE.md](NOTICE.md)。
- 系统完成事件交给单一返回分发器。应用内滑动提供交互动画，未声称支持系统逐帧预测返回。模拟器测试过从二级页返回、关闭弹窗后保留当前页。进程被系统回收后的状态恢复仍需额外验证。
- [Window 公开接口](https://developer.huawei.com/consumer/cn/doc/harmonyOS-references/arkts-apis-window-window/) 与本机 SDK 声明是窗口桥接依据。监听尺寸、焦点、状态、安全区和自由窗口切换。进入可用的悬浮或最大化模式时尝试替换系统装饰。移动、最小化、最大化、恢复、关闭、调整尺寸、全屏与圆角请求由宿主执行，能力不足时保留系统行为。桌面原实现仍使用原平台接口。
- 检查了 DrawBackdropModifier 和 LayerBackdropModifier 的解绑释放路径。保留原有资源回收机制，页面隐藏时撤销重力订阅，宿主销毁时释放窗口监听和 N-API 引用。示例可关闭玻璃与模糊。未做长时间 GPU 内存、帧时间、功耗和多窗口压力测试。

## 验证结果

| 项目 | 结果 |
| --- | --- |
| Android | Windows 本机未安装 Android SDK，首次构建在 SDK 检查处终止。[Linux 上的 Android Example](https://github.com/xjtu-dzhz/miuix-ohos/actions/runs/52070377010/job/161003656587) 已通过 assembleAndroidTest、未签名 assembleDebug 和 APK 完整性检查 |
| Desktop JVM | 667 项通过，失败、错误和跳过均为 0。统计范围是根工程各库 desktopTest 报告 |
| JS / WasmJS | 两项 Kotlin 编译任务通过。未执行浏览器端 UI 自动化 |
| iOS / macOS | 原目标和构建配置保留。当前 Windows 环境未进行 Apple 编译和运行 |
| 适配与格式 | 5 项 Python 检查通过。独立 JVM 工程的 3 项颜色算法、2 项窗口策略测试通过。根工程 spotlessCheck 通过 |
| OHOS 编译 | 十个库和示例的 ohosArm64、ohosX64 主源码编译通过。四个有原生用例的库的测试源码也在两个架构编译通过 |
| OHOS 原生测试 | x64 模拟器中 25 个套件、183 项通过，0 跳过。包括导航 127、玻璃 42、图标 6、UI 8。通过独立测试 HAP 调用 Kotlin/Native 的测试运行器。命令行直接运行 kexe 时系统动态链接器无法加载 Ark 运行库。ARM64 仅编译测试源码 |
| 链接与打包 | ARM64 与 x64 分别输出 libkn.so、libentry.so 和未签名调试 HAP，校验 ELF 架构、ArkTS 字节码、模块清单、许可证资源和 ZIP 校验和通过 |
| 模拟器 | x86_64 手机模拟器安装并启动。验证深色和配色切换、玻璃及模糊、控件及偏好页、滑动返回、单次系统返回、玻璃弹窗、菜单选择、普通和玻璃底部抽屉、全屏进入与退出。TextField 和 SearchBar 已渲染，未做输入法组合输入的全量验证 |
| CI | [7ca0ca30 的 Linux 记录](https://github.com/xjtu-dzhz/miuix-ohos/actions/runs/52061893992) 中 Android 和 OHOS 均通过，已上传 ARM64 示例、x64 测试 HAP、Maven ZIP 和 JVM 报告。该次运行早于背景和窗口尺寸修复，后续记录见 [PR Gate](https://github.com/xjtu-dzhz/miuix-ohos/actions/workflows/pr-gate.yml) |
| Maven | 本地版本 `io.github.jimmywang0417:miuix-*:0.9.5-ohos.1-SNAPSHOT`。10 个根发布与 20 个 ABI 发布逐项检查 POM、Gradle 元数据、源码归档、KLIB 和模块依赖。独立消费者从 Maven Local 和解压到空目录的 ZIP 各编译双架构通过 |

首次启动曾因协程主线程尚未注册而崩溃，已在创建控制器前初始化。模拟器复测还发现过转场后的透明背景和只有遮罩的抽屉。已为示例页面增加独立背景，在库内为无效 dp 尺寸增加像素换算，并逐项复测。构建仍可能输出第三方多语言资源重名、HAR sourceMapsPath 缺失与编译器目标特性警告。

### 模拟器侧滑采样

HarmonyOS 6.1.0.126、x86_64 手机模拟器、1280 × 2832、60 Hz。进入控件页，预热后向右拖动约三分之一屏并回弹。
每种配置采集三次，表中为每次操作期间统计值的中位数。[采集步骤](README.zh-CN.md#比较玻璃与模糊的开销)
使用 HiTrace 的 `graphic` 类别，仅计入示例进程发起的 `NativeWindowFlushBuffer`。

| 构建 | 玻璃和模糊 | 每秒提交次数 | 提交间隔中位数 | 提交间隔 P95 |
| --- | --- | ---: | ---: | ---: |
| 改动前 Debug | 开 | 21.49 | 44.69 ms | 62.92 ms |
| 改动前 Debug | 关 | 25.32 | 37.81 ms | 51.56 ms |
| 改动后 Release | 开 | 20.48 | 46.24 ms | 73.18 ms |
| 改动后 Release | 关 | 21.83 | 44.59 ms | 59.27 ms |

关闭效果后，首页预览和弹层列表都不再创建或录制背景图层。Release 同时优化原生库和宿主。
两轮的构建模式、代码和宿主负载均有差异，不能据此量化改动带来的提速。
同一构建下关闭特效仍有较长的提交间隔。采样没有测得屏幕实际显示帧率、GPU 时间或功耗，
也没有分离玻璃和模糊各自的开销。真机需单独测试。

### 尚待验证

未接入 ARM64 真机、纯 OpenHarmony 系统、平板自由窗口和鸿蒙 PC。优先在可签名设备上验证底部安全区、输入法、窗口模式切换、系统装饰回退、标题栏拖动、最小化与恢复、缩放、实际圆角、外接鼠标和传感器方向。其次压力测试前后台切换、玻璃叠层、长列表和连续返回。尚未发布外部 Maven 制品，没有使用私钥或签名凭据。

## 原平台复测命令

在根目录使用相应系统的 Gradle Wrapper。Android 命令需要本机 SDK，初始化脚本只对这次调试构建取消签名配置。

```bash
./gradlew spotlessCheck
./gradlew compileKotlinDesktop desktopTest compileKotlinJs compileKotlinWasmJs --continue
./gradlew -I harmony/tools/unsigned.gradle :example:android:assembleDebug
```
