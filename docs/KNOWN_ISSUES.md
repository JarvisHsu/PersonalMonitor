# 已知问题与遗留决策

这份清单来自补齐单元测试时逐条挖出来的真实行为差异。按「先修纯 bug，改变现有行为的先记录」的口径处理：

- **已修**：开发过程中确认是纯缺陷、修掉不影响产品语义的（见「已修复」一节；1.8.5 起修复、原本记在「待定」的条目保留原文，并在标题下标注「已修复」与 issue / PR）。
- **待定**：修了会改变现有对外行为或可能影响已有数据的，先记录，改动前需要产品决策。

**条目计数（2027-01-01）**：本文件共 36 条记录——「待定」一节 24 个编号条目中，8 条已在原条目下标注「已修复（1.8.5）」（编号 1–5、16、17、24），其余 16 条仍待定；「已修复（附回归测试）」表格另列 12 条。

每条都写清了「现状 / 影响 / 建议」，并有对应测试在 `app/src/test/` 里锁住**当前**行为——
改这些点时，先改测试再改实现。

---

## 待定

### 备份与恢复

1. **`BackupCodec.decode` 不校验数值是否合法**
   > **已修复（1.8.5，#34 / PR #37）**：只接受数字类型且在 `VitalsValidator` 量程内的值，非法 / 越界按缺失（`null`）处理。
   现状：`optInt("abc")` 得 0、`optDouble("abc")` 得 NaN，只要 `measuredAt > 0` 就构造实体入库。
   影响：手改过或损坏的备份会写进脏数据（0 mmHg、NaN 体重）。
   建议：非法值按缺失（`null`）处理，或整文件判失败并提示具体条目。

2. **不校验 `app` 标识**
   > **已修复（1.8.5，#34 / PR #37）**：`decode` 校验 `app == "personal-monitor"`，缺失或不符返回失败。
   现状：`encode` 会写 `"app": "personal-monitor"`，`decode` 从不检查；任意 `{"version":1,"records":[...]}` 都能导入。
   影响：误选其它 JSON 文件也会被当成备份。
   建议：`decode` 校验 `app` 字段，不符时失败。

3. **接受「没有任何指标」的记录**
   > **已修复（1.8.5，#34 / PR #37）**：`decode` 与导入路径都过滤 `!hasAnyValue()`。
   现状：`VitalsRecordEntity.hasAnyValue()` 全仓库无调用方；只有 `measuredAt` 的记录能入库、能被导出。
   影响：列表里出现空记录，聚合时还可能被选为代表值。
   建议：decode 与导入两条路径都过滤 `!hasAnyValue()`。

4. **NaN / Infinity 体重会让导出整体失败**
   > **已修复（1.8.5，#34 / PR #37）**：`encode` 跳过非有限 `weightKg`，导出失败文案改为中文可读提示。
   现状：`JSONObject.put` 对非有限浮点抛 `JSONException: JSON does not allow non-finite numbers`，异常原文直接显示在 UI。
   影响：一条脏数据导致整个备份导出失败，且提示是英文技术信息。
   建议：序列化前过滤/置空非有限值，异常信息改成中文可读文案。

5. **无效档案被静默丢弃**
   > **已修复（1.8.5，#34 / PR #37）**：`BackupPayload.profileDropped`，导入确认弹窗提示「档案未恢复」。
   现状：备份里的档案姓名空白或身高 ≤ 0 时 `profile = null`，界面只提示记录导入成功。
   影响：用户以为档案也恢复了。
   建议：附带提示「档案未恢复」。

### 图表

6. **`LabelLayout.plan` 不知道画布边界**
   现状：只在相对间距上避让；调用方在规划之后才把文本 x 夹到画布内。
   影响：贴边标签被夹取后同层间距可能小于 `minGap`，出现重叠。
   进展：横屏「全部」小多图已改用 `LabelLayout.planThinned`（传入画布宽度、按宽度自适应标签数量、首末与极值优先），
   单折线图仍走旧的 `plan`。
   建议：把画布宽/高作为参数传入 `plan`，规划时一并约束。

### 导出

7. **CSV 的转义分支实际不可达；自由文本被丢弃**
   现状：`escape()` 只作用于 `periodTag`，而 `MeasurementPeriod.labelOf()` 把非枚举值一律变成 `""`。
   影响：`periodTag = "上午,备注"` 输出空单元格而不是加引号保留。
   建议：`labelOf` 找不到映射时回退原始值，再走 `escape`；`escape` 补 `\r` 与首尾空格处理。

### 大模型导入

8. **`numberFrom` 会把多个数字拼成一个**
   现状：字符串先 `filter { isDigit/./- }`，`"120/80"` 变成 `"12080"`。
   影响：报错变成「高压需在 60~260 mmHg 之间」，归因误导。
   建议：检测到多段数字时返回 `null`，让错误落到「无法识别」。

9. **`ParsedRecord.duplicate` 恒为 `false`；全部无效时仍返回 `Success`**
    现状：数组非空即 `Success`，调用方必须自己按 `isValid` 过滤。
    建议：`parse` 在没有有效记录时返回 `Failure`；`duplicate` 要么实现要么删掉。

10. **`extractJsonObject` 用「首个 `{` 到最后一个 `}`」切片**
    现状：模型先输出示例 JSON 再输出结果 JSON 时，会拿示例去解析。
    建议：按括号配对提取第一个完整对象。

### 分享与去重

11. **单条分享文本没有年份；`day()` 单条时忽略传入标题**
    现状：`MM-dd HH:mm` 开头；只有一条时直接复用 `single`，不显示「共 N 次」。
    影响：跨年分享有歧义，「复制当天」在单条时输出与多条格式不一致。

12. **去重按精确毫秒比较**
    现状：同一分钟但秒不同的两条记录不会被判重；`periodTag` 不参与判重。
    影响：LLM 导入与手工录入可能重复入库。

### 输入与时间

13. **`NumberInput.MAX_LENGTH` 按字符计（含小数点）**
    现状：`"12345.6"` 截断成 `"12345."`，`toDoubleOrNull` 得 `12345.0`，小数部分被丢弃。
    影响：体重超过 5 位整数时静默失真。
    建议：整数位与小数位分别限长，而不是共用总长。

14. **时间处理全部依赖 `ZoneId.systemDefault()`，没有注入点**
    影响：分享/报告/统计的时间语义随机器时区变化；跨时区协作时测试与排查成本高。
    建议：给 `TimeUtils` 增加可注入的 `zone`/`clock`。

15. **非法记录的错误文案缺少定位信息**
    现状：`"2026-03-04 10:30：高压需在 60~260 mmHg 之间"`，同一分钟多条非法记录文案完全相同。
    建议：补序号与原始数值。

### 页面级（屏幕测试时发现）

16. **「今天的记录」跨午夜不会自动滚动**
    > **已修复（1.8.5，#35 / PR #39）**：`rememberToday(clock)` 在 `ON_RESUME` 时按新日期重算 `todayStart`。
    现状：`todayStart` 只在 `ON_RESUME` 时刷新（`RecordScreen.kt`）。
    影响：应用一直在前台跨过 0 点后，列表仍按前一天的起点过滤。
    建议：加定时器或每次保存后刷新。

17. **导出页的日期区间不可注入、跨天不刷新**
    > **已修复（1.8.5，#35 / PR #39）**：`ExportScreen` 增加 `clock` 参数 + `rememberToday`，默认 7 天窗口随跨天刷新。
    现状：`startDate/endDate` 在 `remember` 里取一次 `LocalDate.now()`。
    影响：应用跨过午夜后区间还是旧的；测试也无法覆盖非空初始态。
    建议：抽出 `clock`/`LocalDate.now()` 注入点，或在 `ON_RESUME` 时刷新。

18. **导出页 CSV 的「空区间」分支是死代码**
    现状：按钮 `enabled = !busy && !report.isEmpty`，空区间时根本点不到 `onClick` 里的空区间提示。
    影响：交互文案（陈述句「该区间无记录」）与可达性不一致。
    建议：要么允许点击并在 `onClick` 里提示，要么删掉这段分支。

19. **「我的」页没有独立的只读/编辑态**
    现状：姓名、身高输入框常驻可编辑，只有「保存档案」，没有「修改」按钮与取消。
    影响：与「点修改才进入编辑」的预期交互不一致；误触会改动档案输入框内容（未保存前不影响数据）。
    决策点：属交互设计，需产品确认。

20. **「我的」页的提示文案不会在再次编辑时清除**
    现状：`message` 只在下次保存时覆盖，输入变化不清空。
    影响：用户改了输入，旧的成功/失败提示仍挂在那里。

21. **身高输入允许连续小数点；格式错误被归为「请填写身高」**
    现状：过滤只保留数字与小数点，不限制个数；`toDoubleOrNull()` 失败统一提示「请填写身高」。
    影响：用户输入 `175..5` 时不知道是格式问题。

### 大模型导入与趋势页

22. **进页面不预检模型配置**
    现状：未配置的用户也能看到完整可操作的导入界面；必须先粘贴文本、点解析、再走一次 IO 才看到「请先在设置中完成大模型配置」，且提示没有跳转到配置页的入口。

23. **同屏两个「全部」chip**
    现状：`ChartMetric.ALL` 与 `TimeRange.ALL` 的 label 都是「全部」。
    影响：用户与无障碍都难区分，测试只能按出现次数断言。
    建议：改为「全部指标」「全部时间」。

24. **趋势页的时间范围是首次组合时的快照**
    > **已修复（1.8.5，#35 / PR #39）**：`TrendScreen` 增加 `clock` 参数 + `rememberToday`，`startMillis = remember(range, today) { range.startMillis(clock()) }`。
    现状：`remember(range) { range.startMillis() }` 把 `System.currentTimeMillis()` 固化。
    影响：页面停留跨零点后「近 7 天」不会滚动。

---

## 已修复（附回归测试）

| 缺陷 | 修复 | 测试 |
|---|---|---|
| `TimeUtils.daysAgoStart(0)` 返回未来一天（`days - 1` off-by-one） | 参数小于 1 时按 1 处理，并加 KDoc 说明 | `TimeUtilsTest.daysAgoStart 传 0 或负数按今天处理` |
| `VitalsValidator` 放行 NaN / Infinity 体重 | 显式 `isFinite()` 校验 | `VitalsValidatorTest.体重为 NaN 或无穷时报错` |
| 全角数字能进输入框但 `toDoubleOrNull` 失败（体重输入失效） | `NumberInput.sanitize` 把全角数字/小数点归一化为半角 | `NumberInputTest.全角数字归一化为半角` |
| `ChartMath.computeRange` 对常量负值返回反向区间（`min > max`） | 留白改取 `abs(maxValue) * 0.1` | `ChartMathTest.computeRange 负常量不会得到反向区间` |
| LLM 解析不支持「今天/昨天/前天/纯时刻」，只有日期时补「当前时分」而不是 08:00（与提示词规则 3/9/10 矛盾） | `parseDateTime` 增加相对日期、时段词、纯时刻支持；只有日期时固定 08:00；`date` + `time` 分字段正确拼装 | `LlmResponseParserTest` / `LlmDateTimeParsingTest` |
| 「沿用上次体重」取到**最旧**一条体重（`allRecords` 是 `measured_at DESC`，却用 `lastOrNull`） | 改成 `firstOrNull` | `RecordScreenTest.沿用上次体重取最近一条而不是最旧一条` |
| `LlmSettingsScreen` 的「当前生效配置」是 `remember { store.load() }` 快照，保存/清除后不刷新 | 改成 `mutableStateOf`，保存与清除后重新 `load()` | `LlmSettingsRefreshTest`（3 例） |
| `LlmImportScreen` 内部硬编码 `LlmClient(config)`，成功/失败路径无法单测 | 页面新增 `transport: HttpTransport = UrlConnectionTransport()` 参数 | `LlmImportScreenTransportTest`（3 例，含解析成功、传输层报错） |
| 「取消解析」被写进 `error`，用红色错误样式渲染 | 新增独立的 `notice` 状态，用中性色渲染 | `LlmImportScreenTransportTest`（取消路径依赖挂起请求，已记录为手工验证项） |
| 趋势页把 `VitalsValidator.SYSTOLIC_MAX`（血压上限 260）当图表高度 dp 用 | 抽出 `CHART_HEIGHT_DP = 260` 常量，去掉对校验范围的隐式依赖 | 渲染结果不变，由 `TrendScreenTest` 覆盖 |
| 备份「覆盖导入」逐条删除再插入，不在事务里（中途失败会留下删了一半的数据） | DAO 新增 `@Transaction replaceAll`，仓库层暴露 `replaceRecords`，导入走单事务 | `HealthDaoTest.replaceAll 清空旧记录并写入新记录` / `replaceAll 传空列表会清空全部记录` |
| 聚合的「代表记录」只按收缩压挑选，脉搏 / 体重被整条丢弃（趋势图体重列消失、报告体重折线缺天） | 按指标合并：血压仍取收缩压最高的一条，脉搏 / 体重各取桶内最晚一条有该指标的记录 | `DailyAggregatorTest`（5 例）/ `ChartModelsTest`（5 例）/ `ReportBuilderTest`（1 例） |
