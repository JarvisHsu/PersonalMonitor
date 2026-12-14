# 数据库升级数据安全

目标只有一个：**任何一次升级都不能丢数据**。做法不是「迁移 SQL 写得小心一点」，而是把
升级过程变成一条有快照、有校验、失败能回滚的流水线。

## 1. 升级前自动快照

入口在 `HealthDatabase.get(context)`，顺序固定在 `Room.databaseBuilder(...)` **之前**：

1. 定位 `context.getDatabasePath("health.db")`；
2. 文件存在时用 `SQLiteDatabase.openDatabase(path, null, OPEN_READONLY)` 读 `PRAGMA user_version`；
3. 旧版本 `< HealthDatabase.DB_VERSION` 时，复制 `health.db`，以及存在才复制的
   `health.db-wal`、`health.db-shm`；
4. 复制失败（空间不足 / IO 错误 / 目录不可写）→ 抛 `SnapshotFailedException`，
   **不创建 Room 实例、不执行迁移**；
5. 成功才继续正常 `Room.databaseBuilder(...)`。

### 命名规则

快照与 `health.db` 同目录：

```
health.db.pre-v<旧版本号>-<yyyyMMdd-HHmmss>
health.db.pre-v<旧版本号>-<yyyyMMdd-HHmmss>-wal
health.db.pre-v<旧版本号>-<yyyyMMdd-HHmmss>-shm
health.db.pre-update-<yyyyMMdd-HHmmss>          # 应用内更新（安装新 APK）前
```

时间戳用设备本地时区，精确到秒；`-wal` / `-shm` 只在源文件存在时出现。
例：`health.db.pre-v1-20261214-013944`、`health.db.pre-update-20261214-084100`。

应用内更新（Issue #27）在点「安装」前会再强制生成一份 `pre-update` 快照——此时数据库
版本号可能还没变，但仍要在用户手动确认安装系统弹窗之前留一份可恢复文件。

### 保留策略

只保留最近 **3** 份（按文件名中的时间戳排序），更旧的连同 `-wal` / `-shm` 一起删除。
两种前缀共享这个上限。保留多份是为了覆盖「升级失败 → 回滚 → 再试一次」以及跨多个版本的连续升级。

### 失败时用户看到什么

快照复制失败 → 错误页显示 **「存储空间不足，暂无法升级，请清理后重试」**，
并且不进入应用。界面只给说明、不给「继续进入」：此时进应用后的第一次写入很可能让
可恢复的数据变得不可恢复。

## 2. 禁止 destructive fallback

Room 的 destructive fallback 会在迁移缺失时直接清库重建。本项目禁止使用：

- CI（`.github/workflows/android.yml`）有一步 `grep`，命中即失败；
- `DestructiveMigrationForbiddenTest` 在本地扫描 `app/src/main/java`，同样会红。

测试文件里没有把该词原样写出来（用字符串拼接），否则 CI 的 `grep app/src` 会扫到
测试自己的断言文本，守卫会「举报自己」。

## 3. 迁移后逐值校验

`DatabaseIntegrityVerifier` 输入「升级前快照 + 迁移后的 Room」，比对：

- 记录条数；
- 每条记录的 `id`、`measured_at`、`period_tag`、`systolic`、`diastolic`、`pulse`、`weight_kg`；
- 档案的 `name` / `height_cm`（档案也是用户数据，虽然 issue 只点名记录）。

**为什么选逐行、逐字段，而不是只比校验和**：

- 本地健康记录通常几百到几千条，一次性全量对比的耗时可以忽略；
- 逐行能直接指出「哪条、哪个字段」丢了；校验和只能说明「不一样」，排障价值低；
- 条数相等 + 每个值集合相等本来就是逐行对比的子集，所以逐行对比天然覆盖
  「条数 + 校验和」这层最低要求。

快照中不存在的列（例如 v1 没有 `period_tag`）按 `null` 处理：升级前没有这项数据，
升级后也应为 `null`。将来若某次迁移会**主动填充**新列，需要同步更新校验规则，否则会误报。

不一致时抛 `IntegrityMismatchException`，由 `DatabaseStartup` 关库、用快照覆盖
`health.db`（含 `-wal` / `-shm`），清空单例，界面显示「升级后数据校验未通过，已恢复升级前的数据」。
迁移过程本身抛异常（磁盘满、SQL 错）也走同一条回滚路径。

## 4. 线程与代价

- 快照：一次只读 `PRAGMA` + 复制几 KB 到几 MB 文件，`HealthDatabase.get()` 同步执行；
  主启动路径已放在 `Dispatchers.IO`（`DatabaseStartup`），不会卡主线程。
  横屏图表页从主线程调用 `get()`，但此时单例通常已存在，不会重复快照。
- 迁移 + 校验：`DatabaseStartup.open()` 在 IO 线程执行；校验会多读一遍快照和 Room 全表。

## 5. 已知边界

1. **快照不是事务级一致性备份**：复制前提是 App 进程内没有别的连接正在写库
   （`HealthDatabase.get()` 在 Room 打开之前执行，单进程 App 满足）。多进程场景需要改用
   SQLite backup API，本项目当前不是多进程。
2. **WAL 边界**：如果旧库上次不是正常关闭，`health.db-wal` / `-shm` 可能让只读打开失败。
   当前策略是**失败即拦住升级**（宁可这次不进应用，也不冒险迁移），用户数据仍在磁盘上。
   若线上真的遇到，再评估「先复制到临时目录、在副本上 checkpoint」的兜底。
3. **回滚后重试**：恢复的是旧版本库，下次启动会再走一次快照 → 迁移 → 校验；
   如果迁移逻辑本身有 bug，会再次被拦下，但数据不会丢。
4. **保留 3 份**：超过 3 次升级/重试后最早的快照会被清理；这是磁盘占用与恢复窗口的折中。

## 6. 测试清单

| 用例 | 文件 |
|---|---|
| 升级前生成快照、命名与大小 | `DatabaseSnapshotUpgradeTest` |
| 快照失败 → 不打开数据库、`user_version` 仍为旧值 | `DatabaseSnapshotUpgradeTest` |
| 只保留最近 3 份（含 sidecar 清理） | `DatabaseSnapshotManagerTest` |
| 升级后能从快照读出原始条数与值 | `DatabaseSnapshotUpgradeTest` |
| 源码中不存在 destructive fallback | `DestructiveMigrationForbiddenTest` |
| 迁移后少一条 / 改一个值 / 改档案 → 校验失败 | `DatabaseIntegrityVerifierTest` |
| 启动守卫全链路（快照→迁移→校验） | `DatabaseSnapshotUpgradeTest` |

真机（模拟器 debug 包）文件清单与命名验证见 `docs/screenshots/db-snapshot-files.png`。
