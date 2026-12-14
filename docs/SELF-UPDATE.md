# 应用内自更新

Issue #27 的实现说明。目标是一条可验证的链路：

```
检查更新 → 下载 → 双校验（SHA-256 + 签名）→ 升级前数据保险 → 系统安装器
```

**明确做不到**：Android 不允许应用静默安装。应用只能把 APK 通过 `FileProvider` 交给
系统安装器，用户在系统弹窗里再确认一次。任何「自动装好」的宣称都是假的。

## 1. 检查更新

- 接口：`GET https://api.github.com/repos/JarvisHsu/PersonalMonitor/releases/latest`
- 请求头只有 `User-Agent: PersonalMonitor-Android`；不带设备 ID、安装 ID、统计参数或健康数据
  （`Host` / `Connection` 等由 `HttpURLConnection` 按 HTTP 协议自动生成）。
- 解析 `ReleaseParser`：
  - `tag_name` → 版本名（去掉前缀 `v`）；
  - `body` 里的 `versionCode N` → 远端 versionCode（可缺省）；
  - `body` 里的 `SHA-256：<64 位十六进制>` → 发布摘要（**必需**，缺失即拒绝更新）；
  - `assets` 里第一个 `*.apk` 的 `browser_download_url` 与 `size`，下载地址必须是 HTTPS。
- 版本比较 `UpdateVersion.isNewer`：优先 versionCode（权威版本号）；缺失时退回
  versionName 的语义化比较（`1.8` 等价 `1.8.0`，`1.8.3-debug` 等价 `1.8.3`）。
  解析不出版本号时一律不提示更新。
- 触发：
  - 设置页（「我的」→「应用更新」→「检查更新」）手动检查；
  - 启动时自动检查，`SharedPreferences("update_state")` 记录 `last_check_at`，每天最多一次。
- 失败处理：
  - 自动检查失败只写日志，界面不弹窗；
  - 手动检查失败显示「暂时无法检查更新」，不抛异常、不崩溃。

## 2. 下载与双校验

下载到 `context.cacheDir/update/app-update.apk`：

1. 先写 `app-update.apk.part`，边写边算 SHA-256，并显示进度；
2. 下载完成先比大小，再比 SHA-256（与 release body 公布值）；
3. 摘要一致才改名成 `app-update.apk`，否则删除临时文件。

随后做第二道签名校验：

- `PackageManager.getPackageArchiveInfo(path, GET_SIGNING_CERTIFICATES)` 取新包签名证书；
- 当前包用 `getPackageInfo(packageName, GET_SIGNING_CERTIFICATES)` 取签名证书；
- 两边证书的 SHA-256 摘要集合必须完全一致（API 26/27 退回 `GET_SIGNATURES`）。

任一校验失败：删除文件、提示「更新包校验失败」、**绝不起安装器**。

注意：debug 包与 release 包签名不同，debug 包内下载 release APK 一定会校验失败。
这是预期行为，不是 bug。

## 3. 唤起系统安装器

- Manifest 声明 `REQUEST_INSTALL_PACKAGES`；
- `${applicationId}.fileprovider` 暴露 `cacheDir/update/`（`res/xml/file_paths.xml`）；
- `ACTION_VIEW` + `application/vnd.android.package-archive` +
  `FLAG_GRANT_READ_URI_PERMISSION` + `ClipData`；
- 没有「安装未知应用」权限时，先弹窗引导到
  `Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES`，用户授权后回到更新页再点安装。

## 4. 升级前数据保险

点「安装更新」之后、真正拉起系统安装器之前，按固定顺序执行（任一步失败都会中止安装）：

1. **数据库快照**：`DatabaseSnapshotManager.snapshotBeforeInstall()`，命名
   `health.db.pre-update-<yyyyMMdd-HHmmss>`，与 #26 的快照共享「保留最近 3 份」策略；
2. **JSON 备份**：`BackupCodec` 导出到
   `Download/PersonalMonitor/auto-backup-<version>-<ts>.json`（Android 10+ 走 MediaStore，
   不需要存储权限；Android 8/9 退到应用专属外部目录，路径显示在更新页）；
3. **升级前基线**：把总条数、最早/最晚 `measured_at`、四项指标非空计数写入
   `SharedPreferences("update_state")` 的 `upgrade_baseline`，同时记录备份路径。

## 5. 升级后校验

`DatabaseStartup.open()` 成功后，`UpgradeBaselineGuard.verifyAfterStartup()` 读基线并与当前库比对：

- 条数不得减少；
- 最早 / 最晚 `measured_at` 不得变化；
- 各指标非空计数不得减少。

正常：清除基线，之后不再提示。异常：「我的」页顶部显示红色横幅
「升级后数据校验异常，可恢复升级前备份」，展示差异明细与升级前备份路径，并提供
「去数据备份与恢复」入口。

基线为空（升级前本来就没有记录）时直接通过，不打扰用户；但**基线非空、当前库为空**
一定报警，不会静默清掉基线。

## 6. 文件与职责

| 文件 | 职责 |
|---|---|
| `domain/update/UpdateVersion.kt` | versionCode 优先 / versionName 语义化比较 |
| `domain/update/ReleaseParser.kt` | GitHub Release JSON 解析与持久化编解码 |
| `domain/update/UpdateIntegrity.kt` | SHA-256 文本摘要、签名证书摘要比较 |
| `domain/update/UpgradeBaseline.kt` | 基线数据结构、比对规则、报警文案、编解码 |
| `domain/update/UpdateSchedule.kt` | 每日一次的节流规则 |
| `data/update/UpdateChecker.kt` | 检查更新（可注入 transport，失败收敛为 Unavailable） |
| `data/update/UpdateDownloader.kt` | 下载、进度、大小 / SHA-256 校验 |
| `data/update/ApkSigning.kt` | 新包与当前包签名证书摘要比对 |
| `data/update/UpdatePrefs.kt` | 检查时间、已发现版本、基线、备份路径 |
| `data/update/UpdateInstallPreparer.kt` | 安装前快照 + JSON 备份 + 基线 |
| `data/update/AutoBackupWriter.kt` | 自动备份落盘（MediaStore / 应用外部目录） |
| `data/update/UpdateInstaller.kt` | FileProvider URI、安装 Intent、未知来源设置页 |
| `data/update/UpdateAutoCheck.kt` | 启动自动检查（每天最多一次、失败静默） |
| `data/update/UpgradeBaselineGuard.kt` | 新版本首次启动的基线比对与横幅数据 |
| `ui/update/UpdateScreen.kt` | 检查 / 下载 / 双校验 / 安装准备界面 |
| `ui/me/MeScreen.kt` | 「应用更新」入口、当前版本、升级异常横幅 |
| `MainActivity.kt` | 启动后先做基线校验，再做每日自动检查 |

## 7. 测试清单

| 用例 | 文件 |
|---|---|
| 版本比较：更大 / 相等 / 更小、versionCode 优先、缺失时语义化、解析失败 | `UpdateVersionTest` |
| Release 解析：完整、缺 versionCode、SHA 大小写、缺 SHA、无 APK、非 HTTPS、限流 | `ReleaseParserTest` |
| SHA-256：标准向量、匹配放行、不匹配拒绝、非法摘要拒绝 | `UpdateIntegrityTest` |
| 签名：同证书通过、不同证书拒绝、空证书拒绝 | `UpdateIntegrityTest` |
| 下载：成功、摘要不符删文件、大小不符、HTTP 失败、中断清理 | `UpdateDownloaderTest` |
| 检查更新静默降级：403 / 超时 / 坏 JSON / 缺摘要 | `UpdateCheckerTest`、`UpdateScreenTest` |
| 基线：条数增加通过、减少报警、区间变化报警、指标减少报警 | `UpgradeBaselineCheckTest` |
| 旧基线 + 当前空库 → 报警（真实 Room） | `UpgradeBaselineGuardTest` |
| 每日节流与 SharedPreferences 往返 | `UpdateScheduleTest`、`UpdatePrefsTest` |
| 安装前快照命名与失败处理 | `DatabaseSnapshotManagerTest` |
| 设置页版本入口与异常横幅 | `MeScreenTest` |

## 8. 已知边界

1. **不能静默安装**：必须由用户在系统安装器里确认；部分 ROM 还会额外弹二次确认。
2. **签名校验使用证书摘要，不校验证书链**：自签名 APK 没有可信链，能证明的只是
   「新包与当前包同一签名」。debug / release 互装会被拒绝。
3. **不校验 release 发布者身份**：数据来源是 GitHub API 的 HTTPS 响应；如果仓库或
   GitHub 账号被攻破，攻击者可以同时改 body 里的 SHA-256 与 APK。签名校验能挡住
   「换签名」的包，但挡不住用同一签名密钥签出的恶意包。
4. **无增量更新、无断点续传**：每次都下载完整 APK；失败重下。
5. **下载后缓存不自动清理**：成功安装后系统安装器会读取缓存文件，应用下次启动不会主动删除
   （失败路径会删）；缓存目录由系统在空间不足时回收。
6. **自动检查失败不重试**：失败也记一次「今天查过了」，避免离线用户每次启动都等超时。
7. **恢复是手动的**：异常横幅只提供入口，实际恢复走现有「数据备份与恢复」页；应用不会
   自动覆盖用户当前数据。
8. **`pre-update` 快照是文件级复制**：点安装时 Room 已经打开，若恰有并发写入，复制不保证
   事务一致。逐条导出的 JSON 备份是逻辑上更可靠的兜底，两者一起使用。

## 9. 真机（模拟器）验证记录

环境：`emulator-5554`、Android 16（API 36）、debug 包（`versionName=1.8.3-debug`）。

| 操作 | 实际观察 | 截图 |
|---|---|---|
| 「我的」页滚动到「应用更新」 | 入口显示「检查更新 / 当前版本 v1.8.3-debug（19）」 | `docs/screenshots/update-entry.png` |
| 点入口 → 点「检查更新」（联网） | 请求 GitHub 最新 release（v1.8.3），versionName 去掉 `-debug` 后相等 → 「已是最新版本」 | `docs/screenshots/update-check.png` |
| 关闭 Wi-Fi / 移动数据后再点「检查更新」 | 约 20 秒后显示「暂时无法检查更新」，无崩溃、无安装器 | `docs/screenshots/update-check-fallback.png` |
| 检查后读 `shared_prefs/update_state.xml` | 写入 `last_check_at`，用于每天最多一次的节流 | — |

**未在真机覆盖**：下载 / 双校验 / 安装器唤起。当前仓库没有比 1.8.3 更高的 Release，
且 debug 包不能安装 release 签名包（签名校验会按设计拒绝）。这条路径的纯逻辑
（摘要比较、签名摘要比较、下载失败清理）由单元测试覆盖。

