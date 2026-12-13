# 血压体重记录 · PersonalMonitor

一个本地的个人体征记录 App：记录血压、脉搏、体重，看趋势、算区间统计、导出报告，数据只存在手机里。

- 原生 Android，Kotlin + Jetpack Compose，单 Activity
- 无账号、无网络后端、无统计 SDK；除「大模型辅助」外完全离线
- 数据库 Room（SQLite），`health.db` 版本 2
- 支持换机迁移：JSON 备份 / 恢复（合并或覆盖）
- 支持把记录导出成 CSV，或渲染成一张报告图片存进相册

## 截图

在 Android 13（API 36）模拟器上实跑后截的（`scripts/smoke-emulator.ps1` 自动生成）：

| 首次设置 | 记录 |
|---|---|
| ![首次设置](docs/screenshots/01-setup.png) | ![记录](docs/screenshots/02-record.png) |

| 趋势 | 我的 |
|---|---|
| ![趋势](docs/screenshots/03-trend.png) | ![我的](docs/screenshots/04-me.png) |

## 功能

| 页面 | 能力 |
|---|---|
| 首次设置 | 填名字与身高（身高用于 BMI） |
| 记录 | 只填想填的项；补录历史可改测量时间；今日记录列表；删除可撤销；「一句话填写」由大模型把自然语言解析成一条记录 |
| 全部记录 | 按天分组的列表、复制某天文本、点开单条看分级解读、编辑、删除（可撤销） |
| 趋势 | 指标切换（高压/低压/血压/脉搏/体重）、时间范围（7 天/30 天/全部）、采样（按天/按周/按月/原始）、区间统计、近期变化解读、横屏全屏 |
| 导出 | 日期区间 → CSV 明细，或渲染成图片（趋势图 + 逐日明细表）存相册并分享 |
| 备份与恢复 | 导出 JSON 备份；恢复时选择「合并」或「覆盖」，自动跳过重复记录 |
| 大模型辅助 | 配置任意 OpenAI 兼容接口（默认示例 `https://api.deepseek.com/v1` + `deepseek-chat`），把一段文字解析成多条历史记录 |
| 我的 | 个人档案（可改名字/身高）、累计记录与 BMI 概览、各功能入口、免责声明 |

健康分级（血压/心率/BMI）用的是指南区间，只做提示，不构成医疗建议。

## 技术栈

Kotlin 2.2.21 · AGP 8.13.2 · Gradle 8.14.6 · Compose UI 1.9.3 · Material3 1.4.0 ·
Navigation-Compose 2.9.5 · Room 2.8.5 · kotlinx-coroutines 1.8.1 · `org.json`

compileSdk 36 / targetSdk 35 / minSdk 26 / JVM target 17。

依赖版本按发布版 APK 内的版本标记逐一锁定，见 [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)。

## 构建

需要 JDK 17 与 Android SDK（platform 36、build-tools 36.0.0）。

```bash
# local.properties 里写 sdk.dir，或用 ANDROID_HOME
./gradlew assembleDebug
# 产物：app/build/outputs/apk/debug/app-debug.apk
```

首次构建会下载 Gradle 发行版与依赖。

## 开发工作流

```bash
./gradlew ktlintCheck            # 静态检查（Android 代码风格）
./gradlew ktlintFormat           # 自动修复格式
./gradlew testDebugUnitTest      # JVM 单元测试 + Robolectric UI 冒烟（不需要模拟器）
./gradlew assembleDebug          # 构建调试包
./gradlew check                  # 上面这些的合集（CI 跑这个）

# 或者一条命令做完上面三步：
scripts/verify.ps1               # Windows
scripts/verify.sh                # macOS / Linux
```

真机/模拟器冒烟（需要可用的 hypervisor，Windows 上要先启用 Windows Hypervisor Platform 并重启一次）：

```powershell
scripts\smoke-emulator.ps1       # 启动 AVD → 装 debug 包 → 按无障碍树点控件 → 截图到 docs\screenshots
scripts\smoke-emulator.ps1 -KeepRunning   # 跑完不关模拟器
```

脚本用 `uiautomator dump` 按文本定位控件，不依赖硬编码坐标；截图文件名是
`01-setup.png` / `02-record.png` / `03-trend.png` / `04-me.png`。

测试分三层：

| 层 | 位置 | 说明 |
|---|---|---|
| 纯逻辑单测 | `app/src/test/.../domain/` | 分级规则、统计、聚合、图表数学、校验、备份、CSV、LLM 解析，全部跑在 JVM 上 |
| UI 冒烟 | `app/src/test/.../ui/` | Robolectric + Compose 测试规则，用内存 Room 真实渲染界面并断言文案 |
| 仪器测试 | `app/src/androidTest/` | 需要真机/模拟器，留给后续补充 |

CI（[.github/workflows/android.yml](.github/workflows/android.yml)）在每次 push / PR 上跑
`ktlintCheck → testDebugUnitTest → assembleDebug`，打 `v*` tag 时额外产出 release APK。

## 目录

```
app/src/main/java/com/personalmonitor/healthtracker/
  data/      Room 实体/DAO/数据库/仓库 + 大模型配置存储
  domain/    纯 Kotlin：分级规则、统计、聚合、图表数学、报告、CSV、备份、LLM 解析
  ui/        Compose 页面与组件（record / history / trend / chart / export / backup / llm / me / common）
```

分层与关键流程（保存、趋势、报告、备份、大模型）详见 [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)。

新人上手、改功能的动线、测试约定与发布流程见 [docs/DEVELOPMENT.md](docs/DEVELOPMENT.md)。

后续演进（Repository 接口、Clock 注入、云同步扩展点）与功能建议见 [docs/ARCHITECTURE-PROPOSAL.md](docs/ARCHITECTURE-PROPOSAL.md)。

## 数据与隐私

- 所有记录只在应用私有目录的 `health.db` 里；卸载即清除。备份文件由你手动导出到你选的位置。
- 导出的报告图片写到相册 `Pictures/PersonalMonitor/`。
- 大模型配置（接口地址 / API Key / 模型名）存在独立的 SharedPreferences（`llm_config`），**不进备份文件**。
- 只有使用「一句话填写」或「导入历史」时，你粘贴的文本才会发给你自己配置的接口；健康解读全部在本地完成。

## 关于本仓库

这个仓库的源码是**根据公开发布版 APK（v1.8.1 / versionCode 17）反编译后重新整理**得到的：
原始 Kotlin 源码没有随包发布，本文档与代码是照着 dex 里的类名、方法签名、Kotlin Metadata、
字符串常量与控制流还原的，目标是「行为等价、结构一致、可编译」。

- 反编译产物里没有混淆，类名/方法名/文件名/Kotlin Metadata 完整，所以还原度高：
  应用自身类 167 个全部对齐，方法签名一致率 **99.7%**（1140/1143；差异集中在编译器合成的
  lambda 类名与个别局部函数命名）。共 58 个 Kotlin 文件、约 7900 行。
- Compose 代码是由编译后的调用树重写回 idiomatic Kotlin 的，布局与常量严格照抄，
  但局部变量名、注释、少量内联写法不可能是原文。
- 已验证 `assembleDebug` / `assembleRelease` 可构建；**已在 API 36 模拟器上实跑并走通**
  「首次设置 → 记录保存 → 趋势图 → 我的」主路径（截图见上），
  另外 390 个 JVM 测试（含 Room、Compose、报告渲染）全部通过。

如果你要基于它继续开发，建议先跑一遍真机冒烟：记录 → 趋势 → 导出 → 备份恢复 → 大模型导入。

已知问题与待决策项（含每条的影响与建议改法）见 [docs/KNOWN_ISSUES.md](docs/KNOWN_ISSUES.md)。

## License

Copyright 2026 PersonalMonitor Contributors。

Apache License 2.0，见 [LICENSE](LICENSE)。
