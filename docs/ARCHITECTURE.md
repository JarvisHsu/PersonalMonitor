# 架构说明

## 分层

```
app/src/main/java/com/personalmonitor/healthtracker/
├── MainActivity.kt              Compose 入口，单 Activity
├── data/                        持久化与外部配置
│   ├── ProfileEntity.kt         个人档案（单行表）
│   ├── VitalsRecordEntity.kt    体征记录
│   ├── HealthDao.kt             ProfileDao + VitalsRecordDao
│   ├── HealthDatabase.kt        Room 数据库 v2 + MIGRATION_1_2，打开前做升级快照
│   ├── DatabaseSnapshotManager.kt 升级前快照 / 保留 3 份 / 失败回滚
│   ├── DatabaseIntegrityVerifier.kt 迁移后逐值校验
│   ├── DatabaseStartup.kt      启动闸门：快照 → 迁移 → 校验 → 失败回滚
│   ├── HealthRepository.kt      Flow/suspend 统一出口
│   └── LlmConfigStore.kt        大模型配置（SharedPreferences，不入库不进备份）
├── domain/                      纯 Kotlin，无 Android 依赖
│   ├── Models.kt                Severity / TrendDirection / TrendNote / VitalInsight
│   ├── MeasurementPeriod.kt     测量时段（晨起/睡前…），对应 period_tag
│   ├── HealthRules.kt           血压/心率/BMI 分级与中文解读文案
│   ├── VitalsValidator.kt       输入合法性校验
│   ├── StatsCalculator.kt       区间统计
│   ├── DailyAggregator.kt       按天/周/月聚合，按指标合并代表值
│   ├── ChartMath.kt             坐标轴 nice range、时间→像素
│   ├── LabelLayout.kt           折线数值标签避让
│   ├── TrendAnalyzer.kt         趋势方向与措辞
│   ├── ReportBuilder.kt         报告数据装配（按天分组、统计、明细行）
│   ├── CsvExporter.kt           CSV（UTF-8 BOM + LF）
│   ├── RecordShareText.kt       分享文本
│   ├── BackupCodec.kt           JSON 备份编解码 + 版本校验 + 合并
│   ├── RecordDeduplicator.kt    去重（按测量时间+指标内容）
│   ├── RecordBatchImporter.kt   批量导入分批
│   ├── NumberInput.kt           数字输入净化
│   ├── TimeUtils.kt             java.time 格式化
│   └── llm/                     大模型接入
│       ├── LlmConfig.kt         baseUrl / apiKey / model
│       ├── LlmClient.kt         HttpTransport 抽象 + HttpURLConnection 实现 + 协程调用
│       ├── LlmPrompts.kt        抽取与一句话填写的提示词
│       ├── LlmWire.kt           请求体构造、响应 content 提取、错误信息提取
│       └── LlmResponseParser.kt 模型输出 → ParsedRecord → VitalsRecordEntity
└── ui/                          Compose UI
    ├── AppRoot.kt               根：档案状态分派 + 底部导航 + 子页路由
    ├── Tab.kt / SubPage.kt      导航枚举
    ├── ProfileState.kt          档案加载态
    ├── theme/Theme.kt           调色板、亮/暗 ColorScheme、Shapes、severityColor
    ├── setup/SetupScreen.kt     首次设置
    ├── record/RecordScreen.kt   记录页（表单/今日记录/删除撤销/一句话填写）
    ├── history/HistoryScreen.kt 历史页（分组、筛选、编辑、删除、分享）
    ├── trend/TrendScreen.kt     趋势页（指标 chip、时间范围、采样模式、统计、解读）
    ├── chart/                   图表
    │   ├── VitalsLineChart.kt       折线图（Canvas 绘制、参考线、标签避让）
    │   ├── SmallMultiplesChart.kt   多指标小图
    │   └── ChartFullscreenActivity.kt 横屏全屏图表
    ├── export/                  导出
    │   ├── ExportScreen.kt          CSV + 报告图片
    │   ├── ReportRenderer.kt        报告图片 Canvas 渲染（1080 宽）
    │   └── ReportSaver.kt           存相册（MediaStore / 旧版路径）
    ├── backup/BackupScreen.kt   备份与恢复（SAF + JSON）
    ├── llm/                     大模型相关 UI
    │   ├── LlmSettingsScreen.kt     接口配置
    │   ├── LlmImportScreen.kt       粘贴文本批量导入
    │   └── QuickFillDialog.kt       一句话填写
    ├── me/MeScreen.kt           我的（档案、概览、入口、免责声明）
    └── common/                  复用组件
        ├── VitalsForm.kt / VitalsFormState.kt
        ├── RecordRow.kt         记录行
        ├── RecordDetailDialog.kt 详情（含分级解读）
        ├── EditRecordDialog.kt   编辑
        ├── DateTimePicker.kt     测量时间选择（含日期选择与快捷天数）
        ├── InsightBlock.kt       单条解读块
        └── UndoBar.kt            撤销条
```

## 数据模型

`health.db`（Room，version = 2；`MIGRATION_1_2` 增加 `period_tag`）：

```sql
CREATE TABLE profile (
  id        INTEGER NOT NULL,   -- 恒为 1（单行）
  name      TEXT    NOT NULL,
  height_cm REAL    NOT NULL,
  PRIMARY KEY(id)
);

CREATE TABLE vitals_record (
  id          INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
  measured_at INTEGER NOT NULL,
  systolic    INTEGER,          -- 可空：本次未测
  diastolic   INTEGER,
  pulse       INTEGER,
  weight_kg   REAL,
  created_at  INTEGER NOT NULL,
  period_tag  TEXT              -- 可空：晨起/午饭后/睡前…
);
CREATE INDEX index_vitals_record_measured_at ON vitals_record(measured_at);
```

## 关键流程

**记录保存**：`VitalsFormState`（字符串态）→ `NumberInput` 净化 → `VitalsValidator` 校验 →
`VitalsRecordEntity(measuredAt, …, createdAt = now)` → `HealthRepository.addRecord` → 清空表单 + `UndoBar`。

**趋势**：`allRecords` → 按 `TimeRange` 过滤 → `SampleMode` 决定 `DailyAggregator.Grouping` →
`ChartMath` 计算轴范围 → `VitalsLineChart` / `SmallMultiplesChart` 绘制（标签由 `LabelLayout.plan` 避让）；
区间统计走 `StatsCalculator`，文字解读走 `TrendAnalyzer` + `HealthRules`。

**报告**：`ReportBuilder.build(profile, records, from, to)` → `ReportData` →
`ReportRenderer.render`（`Bitmap` 1080×H，Canvas 画表头/统计/折线或小图/明细表/页脚）→
`ReportSaver.save`（API ≥ 29 走 `MediaStore` 的 `relative_path = Pictures/PersonalMonitor`，低版本走
`getExternalStoragePublicDirectory` + `MediaScanner`）。

**备份**：`BackupCodec.encode(profile, records)` → `{version, exportedAt, profile, records[]}`；
恢复时 `decode` 校验版本 → 提示选择「合并」或「覆盖」→ `RecordDeduplicator` 去重 → 批量入库。

**大模型**：`LlmConfig`（SharedPreferences）→ `LlmClient` 用 `HttpURLConnection` POST 到
`{baseUrl}/chat/completions`（OpenAI 兼容，默认模型名 `deepseek-chat`）→ `LlmWire` 取 `choices[0].message.content`
→ `LlmResponseParser` 解析成 `ParsedRecord`（含血压高低值自动纠正）→ 去重/校验 → 入库。
模型只做「文本 → 结构化记录」，不参与任何健康解读。

## 依赖版本（与 APK 内版本标记一致）

| 组件 | 版本 |
|---|---|
| AGP | 8.13.2 |
| Gradle | 8.14.6 |
| Kotlin | 2.2.21 |
| compileSdk / targetSdk / minSdk | 36 / 35 / 26 |
| Compose UI / Foundation / Animation | 1.9.3 |
| Material3 | 1.4.0 |
| material-icons-core | 1.7.8 |
| activity-compose | 1.11.0 |
| lifecycle | 2.9.4 |
| navigation-compose | 2.9.5 |
| Room | 2.8.5 |
| kotlinx-coroutines | 1.8.1 |

JSON 处理统一用 Android 自带的 `org.json`（与原始 APK 一致），未引入 kotlinx.serialization。
