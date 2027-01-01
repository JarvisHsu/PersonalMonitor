# 开发指南

协作流程（拉分支、提 PR、rebase、合并前检查）见 [CONTRIBUTING.md](../CONTRIBUTING.md)。

给要在这个仓库里改功能的人（包括未来的自己）。先说结论：**改代码前先看测试**，
`app/src/test/` 里已经按层放了 77 个测试套件、619 个用例，每一层都有各自的写法。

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

改行为之前先看 [KNOWN_ISSUES.md](KNOWN_ISSUES.md)：共 36 条记录——「待定」一节 24 个编号条目
（其中 8 条已在原条目下标注 1.8.5 修复、16 条仍待定），另附「已修复（附回归测试）」表格 12 条。
待定里有一部分是产品语义问题（分享文案、去重口径），不要顺手改——改了会改变用户既有数据的展示。
已修复的 20 条（标注 8 条 + 表格 12 条）都留了回归测试，可以直接当范例。

## 六、发布

1. 按 [CONTRIBUTING.md](../CONTRIBUTING.md)「版本号规则」改 `app/build.gradle.kts` 里的 `versionName` 与 `versionCode`
2. 打 tag：`git tag v1.9.0 && git push origin v1.9.0`
3. CI 的 `release` job 会产出 `app-release-unsigned.apk`

正式发布走本地签名（见下一节），签名后的 APK 作为 GitHub Release 附件分发（`releases/` 目录从 1.8.2 起
不再存 APK）。CI 的自动签名还没开通：需要把 keystore 与密码放进仓库 Secrets（`KEYSTORE_BASE64` /
`KEYSTORE_PASSWORD` / `KEY_ALIAS` / `KEY_PASSWORD`），再打开 workflow 末尾注释掉的发布步骤。

### 签名与发版

- **keystore 位置**：`D:\Workspace\.keys\personalmonitor-release.jks`（仓库外），alias `personalmonitor`，
  RSA 4096，有效期 10,000 天，证书主体 `CN=PersonalMonitor, O=PersonalMonitor, C=CN`，
  证书 SHA-256 `1D:B1:7A:2E:09:3A:F4:F5:04:BF:75:64:EC:D3:6A:79:BE:8A:70:F1:6E:D9:44:78:1B:34:6B:BE:C3:F7:7B:44`。
- **签名历史（重要）**：1.8.1–1.8.3 由旧 keystore `personalmonitor.jks` 签名（证书 SHA-256
  `4D:58:DC:57:A1:DB:D4:3D:7A:28:00:E2:17:8E:3D:7F:1A:8A:C3:D0:FB:2F:73:2E:E8:1B:14:24:0A:BC:B4:31`），
  其密码已丢失、无法继续使用；2026-12-17 起（1.8.4 及以后）改用上面的新 keystore。
  **签名不同 → 1.8.3 及以前版本无法覆盖安装到 1.8.4+，应用内更新也会因签名校验失败而装不上**。
  发布这类签名变更的版本时，Release 说明与 README 必须写明：先在旧版「我的 → 数据备份与恢复」导出备份，
  卸载旧版，装好新版后再导入备份。
- **密码只写在仓库根目录的 `keystore.properties`**（`D:\Workspace\.keys\keystore.properties` 有备份），
  该文件已被 `.gitignore` 排除；不要提交、不要贴进 issue / 日志 / 截图。
  `app/build.gradle.kts` 只读这个文件，没有硬编码任何密码。
- **丢失即无法升级**：Android 只允许同签名的 APK 覆盖安装。keystore 或密码一旦丢失，已装用户只能
  卸载重装（本机数据丢失），或者换包名重新发布。请另存到密码管理器或离线介质。
- 出包（必须始终用同一把 keystore）：

  ```powershell
  # keystore.properties（不入库）
  # storeFile=D:/Workspace/.keys/personalmonitor-release.jks
  # storePassword=…
  # keyAlias=personalmonitor
  # keyPassword=…
  $env:JAVA_HOME='D:\Applications\jdk17'
  ./gradlew :app:assembleRelease
  # 产物：app/build/outputs/apk/release/app-release.apk（已签名）
  ```

- 没有 `keystore.properties` 时构建照常，产出未签名的 `app-release-unsigned.apk`——CI 与新克隆的仓库走这条路。
- 校验签名主体：

  ```powershell
  apksigner verify --print-certs app\build\outputs\apk\release\app-release.apk
  # Signer #1 certificate DN: CN=PersonalMonitor, O=PersonalMonitor, C=CN
  ```

- 发布：把签名 APK 上传为 GitHub Release 附件，文件名 `PersonalMonitor-v<version>.apk`，在
  `releases/README.md` 里更新版本、大小、SHA-256（`certutil -hashfile <apk> SHA256`）与安装说明；
  签名有变更时必须在 Release 说明里注明「需先导出备份再卸载重装」。
