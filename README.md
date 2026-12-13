# 血压体重记录 · PersonalMonitor

本地优先的体征记录 App：记录血压、脉搏、体重，看趋势、算区间统计、导出一张可分享的报告图片。
原生 Android（Kotlin + Jetpack Compose + Room），无账号、无后端、无统计 SDK。

## 截图

<p align="center">
  <img src="docs/screenshots/01-setup.png" width="240" alt="首次设置">
  <img src="docs/screenshots/02-record.png" width="240" alt="记录">
  <img src="docs/screenshots/03-trend.png" width="240" alt="趋势">
</p>

## 功能

- **记录**：血压 / 脉搏 / 体重想填哪项填哪项，补录历史可改测量时间；今日记录列表，删除可撤销
- **全部记录**：按天分组，点开单条看分级解读，支持编辑、删除、复制
- **趋势**：五项指标 ×（7 天 / 30 天 / 全部）×（按天 / 按周 / 按月 / 原始），附区间统计与趋势解读
- **导出**：所选日期区间导出 CSV，或渲染成报告图片（趋势图 + 逐日明细）存入相册
- **备份与恢复**：JSON 备份，恢复时可选合并或覆盖，自动跳过重复记录
- **大模型辅助（可选）**：接任意 OpenAI 兼容接口，把一段文字解析成多条历史记录
- **我的**：个人档案、累计记录与 BMI 概览、各功能入口

所有记录只存在本机；可选的大模型功能只把你粘贴的文字发给你自己配置的接口，健康分级全部在本地计算。

## 下载安装

签名好的安装包在 [`releases/PersonalMonitor-v1.8.1.apk`](releases/PersonalMonitor-v1.8.1.apk)（8.0 MB，
要求 Android 8.0 / API 26 及以上）。下载后用手机打开安装即可。

**本应用未上架任何应用商店，Android 会提示「未知来源」**——按提示允许当前浏览器/文件管理器
「安装未知应用」，再返回继续安装。文件校验、SHA-256 与升级注意见
[`releases/README.md`](releases/README.md)。

## 快速开始

需要 JDK 17 与 Android SDK（compileSdk 36、build-tools 36.0.0），`local.properties` 里写 `sdk.dir` 或用 `ANDROID_HOME` 指向 SDK。

```bash
./gradlew assembleDebug        # 产物 app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest    # JVM 单测 + Robolectric UI 冒烟，412 例，无需模拟器
./gradlew ktlintCheck          # 代码风格检查
```

Windows 上一条命令跑完这三步：`scripts\verify.ps1`（macOS / Linux 用 `scripts/verify.sh`）。

真机/模拟器冒烟（需要可用的 hypervisor）：

```powershell
scripts\smoke-emulator.ps1        # 启动 AVD → 装 debug 包 → 按无障碍树点控件 → 截图
scripts\smoke-export-backup.ps1   # 导出图片 / CSV / 备份恢复三条系统路径
```

CI（[.github/workflows/android.yml](.github/workflows/android.yml)）在每次 push / PR 上跑
`ktlintCheck → lintDebug → testDebugUnitTest → assembleDebug`。

## 项目结构

```
app/src/main/java/com/personalmonitor/healthtracker/
├── data/     Room 实体 / DAO / 数据库 / 仓库 + 大模型配置
├── domain/   纯 Kotlin：分级规则、统计、聚合、图表数学、报告、CSV、备份、LLM 解析
└── ui/       Compose 页面（setup / record / history / trend / chart / export / backup / llm / me）
```

分层、数据模型与关键流程见 [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)。
本仓库源码由 v1.8.1 发布版 APK 还原而来，方法与保真度见 [RECONSTRUCTION](docs/RECONSTRUCTION.md)。

## 文档

| 文档 | 内容 |
|---|---|
| [ARCHITECTURE](docs/ARCHITECTURE.md) | 分层、数据模型、关键流程、依赖版本 |
| [DEVELOPMENT](docs/DEVELOPMENT.md) | 改功能的动线、测试约定、提交前检查、发布流程 |
| [KNOWN_ISSUES](docs/KNOWN_ISSUES.md) | 25 条已知问题与待决策项 |
| [RECONSTRUCTION](docs/RECONSTRUCTION.md) | 源码自 APK 还原的方法、保真度与差异 |
| [ARCHITECTURE-PROPOSAL](docs/ARCHITECTURE-PROPOSAL.md) | 后续演进与功能建议 |
| [COPY_AUDIT](docs/COPY_AUDIT.md) | 文案精简对照表 |

## 已知问题

当前版本 1.8.1（versionCode 17）。25 条已知问题（每条含现状、影响与建议）见
[docs/KNOWN_ISSUES.md](docs/KNOWN_ISSUES.md)；改行为前先读它。

## License

Apache-2.0，见 [LICENSE](LICENSE)。

作者：JarvisHsu
