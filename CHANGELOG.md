# Changelog

本项目的所有重要变更记录在此。格式参考 [Keep a Changelog](https://keepachangelog.com/zh-CN/1.1.0/)，版本号遵循语义化版本。

## [Unreleased]

### Fixed

- 横屏全屏「全部」图表：每个子图按自身 min~max 独立归一化，固定上下留白改为按标签高度动态预留，
  绘图带不再被压到约 9dp；数值标签按画布等分抽稀（最多 8 个，首末与极值优先），不再重叠（#15）。
- 测试 430 → 440 例（51 个测试套件）。

## [1.8.2] - 2026-12-13

### Added

- 「我的」页新增「反馈问题」「功能建议」入口，直达 GitHub Issue（#4）。

### Changed

- 聚合改为按指标各自取代表值：脉搏 / 体重不再因为「当天血压不是最高」被丢弃；导出报告同步修复。
- 测试 412 → 430 例（49 个测试套件）。

### Fixed

- 修复横屏全屏趋势图「体重」整列消失、脉搏行被压扁（#6 / PR #10）。

## [1.8.1] - 2026-12-13

首个开源版本。功能与已发布的 1.8.1（versionCode 17）一致，未新增功能；源码按未混淆的 APK 反编译结果重写整理。

### Added

- 完整 Kotlin / Jetpack Compose 源码，包名 `com.personalmonitor.healthtracker`，`assembleDebug` / `assembleRelease` 均可构建。
- 记录、历史、趋势、导出（CSV / 报告图片）、备份恢复、大模型导入等全部页面。
- 45 个测试套件、412 个 JVM 用例（含 Room、Compose、报告渲染），无需模拟器即可运行。
- GitHub Actions：`ktlintCheck → lintDebug → testDebugUnitTest → assembleDebug`；打 `v*` tag 时额外产出 release APK。
- 文档：架构、开发指南、已知问题、还原记录、演进建议、文案对照表。

### Changed

- 开源前去掉个人标识，包名由旧值改为 `com.personalmonitor.healthtracker`。
- 精简界面文案；导出按钮统一为「生成图片」。
- 适配 320dp 窄屏与 1.5× 系统字号。
- 「我的」页免责声明改为折叠展示，并增加一次性备份提醒。
- 备份「覆盖导入」改为单事务，避免中途失败留下删了一半的数据。

### Fixed

- 修复测试挖出的缺陷，包括时间计算、NaN / Infinity 校验、全角数字输入、图表区间、大模型解析、配置页刷新等；完整清单见 [KNOWN_ISSUES](docs/KNOWN_ISSUES.md) 的「已修复」一节。

### Known Issues

- 25 条已知问题与待决策项（含现状、影响与建议），见 [KNOWN_ISSUES](docs/KNOWN_ISSUES.md)。
