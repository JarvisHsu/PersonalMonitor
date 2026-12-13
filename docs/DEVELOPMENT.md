# 开发指南

给要在这个仓库里改功能的人（包括未来的自己）。先说结论：**改代码前先看测试**，
`app/src/test/` 里已经按层放了 390 个用例，每一层都有各自的写法。

## 一、改一个功能，动哪几个文件

以「新增一个指标，比如血氧」为例，按依赖方向走一遍：

| 层 | 文件 | 要做的事 |
|---|---|---|
| 数据 | `data/VitalsRecordEntity.kt` | 加字段 + `@ColumnInfo`；改 `HealthDatabase` 版本号并写 `Migration` |
| 数据 | `data/HealthDao.kt` | 若是新的查询，加 DAO 方法（注意 SQL 的排序/区间语义，见 `HealthDaoTest`） |
| 领域 | `domain/Models.kt` / `HealthRules.kt` | 分级规则与解读文案（纯函数，最先写测试） |
| 领域 | `domain/VitalsValidator.kt` | 量程校验 + 错误文案 |
| 领域 | `domain/StatsCalculator.kt` / `DailyAggregator.kt` | 统计与聚合是否要纳入新指标 |
| UI | `ui/common/VitalsForm.kt` | 输入框（`NumberField` 已封装清洗与后缀） |
| UI | `ui/common/RecordRow.kt` / `RecordDetailDialog.kt` | 列表行与详情的展示 |
| UI | `ui/trend/ChartModels.kt` | 指标 chip、颜色、`buildChartBundle` |
| 导出 | `domain/ReportBuilder.kt` + `ui/export/ReportRenderer.kt` | 报告列与图表 |
| 备份 | `domain/BackupCodec.kt` | JSON 字段与 `VERSION` |

## 二、测试放哪、怎么写

```
app/src/test/java/com/personalmonitor/healthtracker/
├── domain/      纯 Kotlin 单测（JUnit4，无 Android）
├── data/        Room 真机行为（Robolectric + 内存库 + 直接执行器）
├── ui/common/   组件级 Compose 测试
├── ui/<screen>/ 页面级 Compose 测试
└── ui/AppRootSmokeTest.kt  最小冒烟：应用能起来
```

几条约定（都是从踩过的坑里来的）：

1. **纯逻辑优先**：能写成纯函数的逻辑不要塞进 Composable，`domain/` 里的东西跑 JVM 单测最快。
2. **Room 测试用「当前线程直接执行」**：
   ```kotlin
   Room.inMemoryDatabaseBuilder(context, HealthDatabase::class.java)
       .setQueryExecutor { it.run() }
       .setTransactionExecutor { it.run() }
       .allowMainThreadQueries()
       .build()
   ```
   否则 Flow 首次发射要等后台线程，断言会 flaky。
3. **时间一律用 `TimeUtils.toEpochMillis(LocalDateTime.of(...))` 造**，不要依赖跑测机器的当前时间与时区。
4. **Compose 测试里等异步用 `compose.waitUntil { ... }`**，不要 `Thread.sleep`。
5. **断言用户可见的中文文案**，不要断言内部状态；文案改了测试就该红。
6. **`org.json` 在单测里是真实实现**（`testImplementation("org.json:json")` 覆盖了 Android 桩），可以直接测 `BackupCodec` / `LlmResponseParser`。

## 三、网络相关（大模型）

- `domain/llm/LlmClient` 的 `HttpTransport` 是注入点：页面（`LlmImportScreen`）接受 `transport` 参数，
  测试里传假实现即可覆盖成功 / 报错 / 取消，不需要联网。
- 提示词在 `domain/llm/LlmPrompts.kt`，**改动要同步改解析器**（例如提示词要求「只有日期填 08:00」，
  解析器就必须按这个规则兜底，`LlmDateTimeParsingTest` 锁着）。

## 四、提交前

```bash
./gradlew ktlintCheck          # 或在 Windows 上 powershell -File scripts\verify.ps1
./gradlew testDebugUnitTest
./gradlew assembleDebug
```

CI（`.github/workflows/android.yml`）就是这三步 + 打 tag 时出 release 包。PR 上跑不过就是真挂了。

## 五、已知问题与决策记录

改行为之前先看 [KNOWN_ISSUES.md](KNOWN_ISSUES.md)：里面有 25 条「现状 / 影响 / 建议」，其中一部分
是产品语义问题（聚合代表值、分享文案、去重口径），不要顺手改——改了会改变用户既有数据的展示。
已修复的 12 条也都留了回归测试，可以直接当范例。

## 六、发布

1. 改 `app/build.gradle.kts` 里的 `versionCode` / `versionName`
2. 打 tag：`git tag v1.9.0 && git push origin v1.9.0`
3. CI 的 `release` job 会产出 `app-release-unsigned.apk`

正式发布还需要签名：把 keystore 放进仓库 Secrets（`KEYSTORE_BASE64` / `KEYSTORE_PASSWORD` /
`KEY_ALIAS` / `KEY_PASSWORD`），在 `app/build.gradle.kts` 里加 `signingConfigs`，
再打开 workflow 末尾注释掉的发布步骤。**keystore 与密码不要进仓库。**
