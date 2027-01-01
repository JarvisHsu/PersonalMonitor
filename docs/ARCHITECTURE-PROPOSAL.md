# 架构演进与功能建议

面向「以后要接数据库/云同步、要长期迭代」的场景。分两半：**A. 现在该预留的扩展点**、**B. 功能建议**。
每条都标注了「改动量 / 风险 / 建议时机」，避免一次性大改。

> **状态说明（2027-01-01 对照 main `a0c0251` / v1.9.0 核对）**：本文是 1.8.1 开源前的提案归档，不代表当前待办清单（待办以 GitHub issue 为准）。每条标题已补【状态】，分「已实现 / 部分落实 / 待做（未排期） / 保持现状（不做）」四类，并尽量附上对应 issue / PR。

---

## A. 架构：预留扩展点

### A1. Repository 先抽接口（**建议立刻做，改动小**）【状态：待做（未排期）】

> 现状（v1.9.0）：未做。`HealthRepository` 仍是具体类，UI 与 `MainActivity` 直接构造它；暂无对应 issue。

现状：UI 直接依赖具体类 `HealthRepository(profileDao, recordDao)`，构造在 `MainActivity` 里。

```kotlin
// 现在
class HealthRepository(private val profileDao: ProfileDao, private val recordDao: VitalsRecordDao)
```

建议：

```kotlin
// domain 层定义契约，data 层实现
interface HealthRepository {
    val profile: Flow<ProfileEntity?>
    val allRecords: Flow<List<VitalsRecordEntity>>
    suspend fun saveProfile(name: String, heightCm: Double)
    suspend fun addRecord(record: VitalsRecordEntity): Long
    // …
}

class RoomHealthRepository(
    private val profileDao: ProfileDao,
    private val recordDao: VitalsRecordDao,
) : HealthRepository { … }
```

**收益**：测试不再需要 Room；将来接「本地库 + 云端」时，可以在实现里做双写/合并，UI 一行不改。
**代价**：约 30 行改动 + 1 处构造点；现有 619 个测试用例基本不受影响（它们用的是真实 Room）。

### A2. 时间统一走注入点（**建议做，收益在测试与多时区**）【状态：部分落实】

> 现状（v1.9.0）：`rememberToday(clock)` 与记录页 / 趋势页 / 导出页的 `clock` 注入已落地（1.8.5 #35 / PR #39、1.9.0 #59 / PR #61）；`TimeUtils` 与时间选择器等仍直接使用 `ZoneId.systemDefault()` / `System.currentTimeMillis()`，尚未统一。

现状：`TimeUtils` 直接用 `ZoneId.systemDefault()` 与 `System.currentTimeMillis()`，
页面里也散落 `System.currentTimeMillis()`。

```kotlin
fun interface Now { fun millis(): Long }
object SystemNow : Now { override fun millis() = System.currentTimeMillis() }
```

`TimeUtils` 增加可选 `zone`/`now` 参数，页面接收 `now: Now = SystemNow`。
**收益**：跨午夜「今天的记录」、导出页日期区间这类问题，测试里可以直接推进时钟，不必等 60 秒。
（`docs/KNOWN_ISSUES.md` 里 #17/#18/#26 都与此相关。）

### A3. 数据层为「多数据源」留位（**等真要做云同步时**）【状态：待做（等真要做云同步时）】

不要现在抽。真要做时建议：

```
domain:  HealthRepository（接口）
data:    RoomHealthRepository（本地）
         RemoteHealthRepository（云）
         SyncingHealthRepository（组合 + 冲突合并策略）
```

冲突合并要有明确规则（建议：以 `measuredAt + 指标内容` 为业务主键，取 `createdAt` 最新者），
这套规则应放在 domain 层并用纯函数测试，而不是写在 DAO 里。

### A4. 数据库接入的硬规则（**已有，继续保持**）【状态：已具备（保持现状）】

- `DB_VERSION` 与 `MIGRATIONS` 在 `HealthDatabase` 一处维护
- 版本 +1 必须补迁移，否则 `HealthDatabaseMigrationPolicyTest` 变红
- 迁移必须可回放：`HealthDatabaseUpgradeTest` 用「v1 带数据 → 升到当前版本」验证不丢数据
- 导出格式（`BackupCodec`）也有脱敏 fixture 锁兼容性（`BackupCodecRealFormatTest`）

### A5. 依赖注入：手动容器就够（**不建议现在上 Hilt**）【状态：待做（未排期）】

> 现状（v1.9.0）：未做。依赖仍由 `MainActivity` 手动构造，未引入 `AppContainer`，也未使用 Hilt。

单模块、3 个依赖（DB、Repository、LlmConfigStore）。
建议先做 `AppContainer`（手写）：

```kotlin
class AppContainer(context: Context) {
    private val db by lazy { HealthDatabase.get(context) }
    val repository: HealthRepository by lazy { RoomHealthRepository(db.profileDao(), db.vitalsRecordDao()) }
    val llmConfigStore: LlmConfigStore by lazy { LlmConfigStore(context) }
}
```

等模块拆到 3 个以上、或者需要 scope 管理时再换 Hilt，迁移成本更低。

### A6. 新指标（比如血氧）的扩展路径（**已具备**）【状态：已具备（逐指标加字段）；多指标注册表方案见 #25（暂缓）】

`VitalsRecordEntity` 加字段 → `DB_VERSION +1` + 迁移 → `VitalsValidator`/`HealthRules` 加规则 →
`VitalsForm` 加输入框 → `ChartModels` 加指标 → `ReportBuilder` 加列。
每一步都有对应测试范式可以照抄（见 `docs/DEVELOPMENT.md` 的表格）。

---

## B. 功能建议

按「用户价值 / 成本」排序。前三条我都标注了依据。

### B1. 备份提醒（**最高优先，直接关系数据安全**）【状态：已实现】

> 现状（v1.9.0）：`MeScreen` 已有备份提醒（自 1.8.1 开源版起，`backupReminderText`：记录 ≥10 条且从未备份或距上次备份超过 30 天时提示）；1.9.0 起 `AndroidManifest.xml` 设 `allowBackup="false"`（#49）。

依据：记录只存在本机、全靠手动导出备份；系统云备份不可依赖（1.9.0 起已显式关闭 `allowBackup`）。
建议：本地记录 > 10 条且距上次备份 > 30 天时，在「我的」页显示一行提示 + 快捷入口；不要弹窗打断。
成本：一个 `SharedPreferences` 时间戳 + 一行 UI。

### B2. 时段标签的取舍（**用户价值存疑**）【状态：待定（未做）】

依据：时段标签是可选附加信息，实际使用率没有统计（应用不收集使用数据），产品价值待验证。
两个方向：
- 要么**强化**：记录页把时段做成默认选中（如按当前时间自动猜：早上→`WAKE`），减少一次点击
- 要么**弱化**：从表单移除，只在详情里显示历史值
建议先做「自动猜 + 可改」，观察一周使用率再决定去留。

### B3. 趋势页「目标线」而非只有「异常上限」【状态：待定（未做）】

依据：现在图上只有 140/90、120/80 两条医学参考线，无法表达用户自己的控制目标（如减重、控压目标）。
建议：允许用户设一个体重目标（如 85kg 或「距目标还差 5.0 kg」），图上画目标线。
成本：一个偏好存储 + 一条参考线绘制；`ReferenceLine` 已经支持。

### B4. 快捷录入（桌面小组件 / 通知栏常驻）【状态：待定（未做）】

健康记录的核心痛点是「懒得打开」。建议先做 **App Shortcut**（长按图标 → 直接进记录页并聚焦高压），
成本低；小组件（Glance）成本高，可后置。

### B5. 数据可移植性（开源友好）【状态：待定（未做）】

已有 JSON 备份/CSV 导出。建议再加**导入 CSV**（现在只支持 JSON 与 LLM 文本），
方便从其它 App/表格迁移进来。`RecordBatchImporter` 的分区逻辑可以复用。

### B6. 隐私与导出【状态：待定（未做）】

> 现状（v1.9.0）：报告图片仍会带姓名（`ReportRenderer` 标题），备份仍是明文 JSON；均未加开关或加密。

- 报告图片里默认带姓名，建议分享前给一次「是否隐藏姓名」的选择
- 备份文件建议支持**密码加密**（现在是明文 JSON，含全部健康数据）

### B7. 不做的事（避免膨胀）【状态：保持现状（不做）】

- 不做账号体系（会引入服务端与合规成本）
- 不做社交/排行（健康数据敏感）
- 不做自动用药提醒（涉及医疗责任，除非有明确免责与审核）

---

## C. 建议的推进顺序

| 顺序 | 事项 | 状态 | 说明 |
|---|---|---|---|
| 1 | 文案精简（`docs/COPY_AUDIT.md` 待审） | 待做 | 文档仍是待审状态，未勾选 |
| 2 | 适配验证（320~420dp + 字号 1.0/1.3/1.5 截图） | 已完成 | 1.8.1 起适配 320dp 窄屏与 1.5× 系统字号（见 CHANGELOG 1.8.1） |
| 3 | A1 Repository 接口 + A2 Clock 注入 | 部分完成 | A2 的时钟注入已用于 `rememberToday` 与记录 / 趋势 / 导出页（#35、#59）；A1 未做 |
| 4 | B1 备份提醒 | 已完成 | 1.8.1 起「我的」页备份提醒；1.9.0 起 `allowBackup=false`（#49） |
| 5 | B2 时段自动猜 / B3 目标线 | 待定 | 需要产品判断，未排期 |

> 已完成项保留在表中用于追溯；当前真正待做的提案为 A1、A5 与 B2–B6，均未排期，待办以 GitHub issue 为准。
