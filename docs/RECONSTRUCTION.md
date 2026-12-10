# 重构方法与保真度记录

本仓库的源码不是从原工程导出的，而是从一个已发布的 APK 还原出来的。这份文档记录**怎么做的**、
**验证到什么程度**、以及**哪些地方不可能与原文一致**，便于后继维护者判断可信度。

## 输入

| 项 | 值 |
|---|---|
| 包名 | `com.jarvisxxu.healthtracker` |
| 版本 | versionName 1.8.1 / versionCode 17 |
| 体积 | APK 8.0 MB，解压 22.3 MB，`classes.dex` + `classes2.dex`，无 native 依赖（只有 `libandroidx.graphics.path.so`） |
| 签名 | v2/v3 自签名证书 `CN=PersonalMonitor, O=Personal, L=Shenzhen, ST=Guangdong, C=CN` |
| 保真关键 | **未混淆**：类名、方法名、字段名、`source_file`、行号表、Kotlin `@Metadata`（`d1`/`d2`）全部保留 |

## 工具链

| 工具 | 用途 |
|---|---|
| apktool 3.0.3 | 解 `AndroidManifest.xml`、`resources.arsc`、按原始资源名还原 `res/`、导出 smali |
| jadx 1.5.7 | dex → Java 源码（`--no-res`），作为主要阅读材料 |
| 自写 Python 解析器 | 早期侦察：AXML、ARSC、DEX 类/方法/字符串、APK v2 签名证书 DER |
| Temurin JDK 17.0.21 + Gradle 8.14.6 + Android SDK 36 | 编译与 `assembleDebug` 验证 |

jadx 对两个文件反编译失败（`RecordScreenKt.RecordScreen`、部分超大 Compose 方法体），
这类地方改用 **apktool 的 smali** 逐指令还原（smali 里保留了 `.line` 与 SMAP，可以对齐原 `.kt` 行号）。

## 还原依据的优先级

1. **Kotlin `@Metadata(d1, d2)`** —— 原始类名/属性名/函数名/参数名/可空性/默认值的权威来源，
   jadx 会把 `getFoo()` 与 `val foo` 混在一起，以 `d2` 的字符串表为准可纠正。
2. **smali 字节码** —— 控制流、比较方向、`int`/`double` 运算、`when` 分支顺序、`$default` 掩码
   （用来判断「哪些参数用了默认值」）。jadx 在超大方法里会出现分支反转与代码重复，这些地方一律以 smali 定案。
3. **资源表** —— 主题、颜色、图标、`app_name` 从 `resources.arsc` 与 apktool 解码结果直接取。
4. **字符串常量** —— 所有中文文案（含全角标点、前导空格、`%1$s` 占位符）逐字照抄。

## 验证手段

| 验证 | 结果 |
|---|---|
| `gradle assembleDebug` | 通过，产出 `app-debug.apk` |
| `gradle assembleRelease`（含 wrapper 独立构建） | 通过，产出 `app-release-unsigned.apk` **8,379,913 B**；原 APK 8,388,305 B，**体积差 0.1%** |
| 编译告警 | 6 条，全部是 `Icons.Filled.ArrowBack` / `LocalClipboardManager` 的 deprecation——原 APK 字节码里就是这么写的，属于保真而非缺陷 |
| Room schema | KSP 导出 `app/schemas/com.jarvisxxu.healthtracker.data.HealthDatabase/2.json`；建表 SQL 与原 APK 内 `_Impl` 常量逐字一致 |
| 合并后 Manifest | `androidx.startup.InitializationProvider`（3 个 initializer）、`androidx.room.MultiInstanceInvalidationService`、`androidx.profileinstaller.ProfileInstallReceiver` 均与原包一致 |
| 类/方法对拍 | 过滤编译器合成物（`$$ExternalSyntheticLambda`、`ComposableSingletons`、`WhenMappings`、`$lambda$`）后，应用自身类 167 → 156，方法签名 **1110 → 1106 命中（99.6%）** |
| 逐文件静态核对 | 多数文件在写完后用脚本比对过「反编译里所有 CJK 字面量 ⊆ 重写文件」「dp/sp 数值集合一致」「括号配平」「无 BOM/LF」 |

对拍中剩余的差异属于三类，均已确认无害：

1. 编译器合成类（lambda 容器、`ComposableSingletons`）—— 由源码结构决定，不可能逐一相同；
2. 局部函数的 JVM 名（如 `drawChart$yForSeries`）—— 取决于局部函数声明位置，行为无关；
3. 少数 `suspend` lambda 的捕获变量排列 —— 与 `remember`/局部函数写法有关。

## 不可能还原的部分（诚实声明）

- **局部变量名、局部函数参数名**：dex 不保存这些（只有 `@Metadata` 覆盖的公开/成员名）。
  重写时按语义命名。
- **注释与 KDoc**：全部丢失，本仓库的注释是新写的说明，不是原文。
- **Compose 的书写形态**：编译后是 `Composer` + `$changed` + lambda 容器的展开形式，
  重写时还原为 `@Composable` + 尾随 lambda；布局树、常量、语义一致，但
  「某处是否显式写了等于默认值的参数」「`padding(16.dp)` 还是 `padding(horizontal = 16.dp)`」
  这类信息在字节码里不可区分（`$default` 掩码能区分一部分，已尽量用上）。
- **代码行数/`@OptIn`/注解位置**：`@OptIn` 不进 `@Metadata`，无法判断原文写在哪一层。
- **`minifyEnabled` 设置**：发布包资源名被缩写但类名未混淆，推测是 `shrinkResources` + `-dontobfuscate`
  或未开启混淆的 release；本仓库为可读性设 `isMinifyEnabled = false`。

## 与原 APK 的已知行为差异

- `AppRoot` 的导航骨架按字节码重写，结构一致；如有细微差异以实际运行为准（尚未做运行期验证）。
- 大模型相关文案与请求体按字节码还原（`Authorization: Bearer …`、`Accept: application/json`、
  `{baseUrl}/chat/completions`），默认模型名 `deepseek-chat` 只是示例值，不影响未配置时的行为。

## 运行期验证状态

**未做**。本仓库只验证到「能编译出 APK」。真机/模拟器冒烟建议路径：
记录 → 趋势 → 导出图片/CSV → 备份与恢复（合并/覆盖）→ 大模型导入（需要自备 API Key）。
