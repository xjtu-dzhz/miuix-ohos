# HarmonyOS 适配记录

## 基线

- origin 与 upstream 的 main 同为 11f6898c（0.9.5，rc06 后 48 个提交）。对比 v0.9.5-rc03，共 93 个提交，十个 miuix-* 模块中有 522 个文件变化。模块名未变。上游使用 Kotlin 2.5.0、Compose 1.13.0、AGP 9.5.3、Gradle 9.9.4。
- 阅读 dzhz 的 0ea9f9b 构建、源码锁、适配脚本、平台入口、策略测试和 Actions 51987387473。该次运行的 hap、test 成功，仅作基线。这里独立实现，保留上游模块边界，不引入 GPL 源文件。
- 对照 compose-dzhz-ui 8ef8f3e、oh-tpc/miuix 2221764、oh-tpc/MaterialKolor 3a278a6 和 CPF-KMP-CMP/kmp-cmp-example 884be2f。社区示例版本和模块结构不同，采用本机有双 ABI KLIB 的 CPF 版本。
- 新版 Skiko 已标注 hasPathColorFilterBug。新增的 BackdropRecordings 与 GlassNavigationBarInsets 分别需要线程隔离和导航栏适配。新版 squircle 已不引用 BakedSquircleSdf，直接编译当前形状和着色器源码。旧版按文件匹配的改写规则不能原样沿用。

## 执行顺序

1. 隔离工具链和 Gradle 模型，建立共享源集和补丁检查。
2. 编译基础、导航、UI 和图形库，验证双 ABI 与测试。
3. 接入窗口和宿主，链接示例，组装未签名 HAP。
4. 验证 Maven 本地发布、独立消费者和 Linux CI 配置。
5. 检查官方平台，整理双语说明与验收记录。
