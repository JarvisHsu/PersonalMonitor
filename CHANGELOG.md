# Changelog

本项目的所有重要变更记录在此。格式参考 [Keep a Changelog](https://keepachangelog.com/zh-CN/1.1.0/)，版本号遵循语义化版本。

## [Unreleased]

### Added

- 数据库升级安全网（#26）：打开 Room 前自动生成带时间戳的升级前快照（保留最近 3 份），
  快照失败则拒绝升级并提示清理存储；迁移后逐条逐值校验，不一致自动回滚快照；
  CI 与单元测试双重禁止 destructive fallback。详见 [DATA-SAFETY](docs/DATA-SAFETY.md)。
- 应用内自更新（#27）：设置页手动 / 启动每天一次检查 GitHub Release；下载到缓存后先比对
  release body 的 SHA-256，再比对 APK 签名证书摘要；通过 `FileProvider` 唤起系统安装器
  （不做也无法做静默安装）。安装前自动生成 `pre-update` 数据库快照、导出
  `Download/PersonalMonitor/auto-backup-*.json` 并记录升级前基线；新版本首次启动校验
  条数 / 历史区间 / 指标非空计数，异常时在「我的」页顶部提示可恢复备份。
  详见 [SELF-UPDATE](docs/SELF-UPDATE.md)。

### Changed

- 测试 502 → 590 例（58 → 73 个测试套件）。

### Fixed

- 记录页在屏幕旋转 / Activity 重建后保留尚未提交的表单输入，不再清空。
- 横屏全屏「全部」趋势图的日期轴改为按画布宽度自适应：30 天视图由固定 5 个日期恢复到 12 个，
  与单指标图一致，标签仍保证互不重叠。

## [1.8.3] - 2026-12-14

### Added

- 「我的」页「反馈与建议」改为应用内弹窗：可复制、可发送到其他应用，**不再需要 GitHub 登录**；
  保留「在 GitHub 上提」（#20）。

### Changed

- 首次设置完成后直接落在记录页；保存成功后提示条提供「去趋势页看看 →」，点击直达趋势页（#5）。
- 导出报告「覆盖 N 天」改为含首尾的自然日数：近 7 天即使只有 6 天有记录也显示 7 天（#16）。
- 测试 430 → 468 例（54 个测试套件）。

### Fixed

- 横屏全屏图表：子图改为 120dp 固定高度并整页纵向滚动；X 轴日期标签与数值标签按画布宽度自适应，
  30 天视图日期标签 5 → 12 个（#15）。
- 横屏全屏「全部」图表：每个子图按自身 min~max 独立归一化，固定上下留白改为按标签高度动态预留，
  绘图带不再被压到约 9dp；数值标签按画布等分抽稀（最多 8 个，首末与极值优先），不再重叠（#15）。
- 记录详情弹窗显示时段标签，与列表、分享文案一致（#18）。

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
