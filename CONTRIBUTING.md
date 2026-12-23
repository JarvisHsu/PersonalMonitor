# 贡献指南

## 一、流程：拉分支 → PR → 在 GitHub 上 merge

**禁止直接向 `main` 提交或推送。** 所有改动都从 `main` 拉一条低一级的分支，提 PR，由维护者在 GitHub 上合并。

```bash
git checkout main
git pull --ff-only origin main
git checkout -b feat/your-change
# …改代码 → 自测 → 提交 → 推送…
git push -u origin feat/your-change
```

`main` 视作只追加：任何人都**不在 `main` 上 rebase、不强推 `main`**。

## 二、分支命名

`feat/xxx`、`fix/xxx`、`docs/xxx`、`chore/xxx`、`refactor/xxx`。

`xxx` 用短横线连接的英文短语，能看出改动范围，如 `fix/record-timezone`、`docs/product-readme`。

## 三、提交信息

沿用现有风格：**中文 + 前缀**，一次提交只做一件事。

```
feat(record): 补录支持修改测量时间
fix(trend): 30 天区间首日数据缺失
docs(readme): README 改成产品介绍
chore(ci): 缓存 Gradle 依赖
```

前缀用 `feat` / `fix` / `docs` / `chore` / `refactor` / `test`，括号里写范围（`record` / `trend` / `export` / `backup` / `llm` / `ci` 等）。

## 四、远端有更新：rebase，不要 merge

```bash
git fetch origin
git rebase origin/main
# 有冲突：逐个解决 → git add <file> → git rebase --continue
git push --force-with-lease   # 只能对自己的分支用
```

- **禁止在 `main` 上 rebase / 强推**。`main` 只通过 GitHub 的合并前进。
- 强推只允许针对**自己的** PR 分支；用 `--force-with-lease`，不要裸 `--force`，避免覆盖别人刚推的提交。
- rebase 后先 `git log --oneline` 确认历史，再推。

## 五、每次更新都要全绿

不是只在最后跑一次——**每次同步远端、每次继续开发之前都跑一遍**：

```bash
./gradlew ktlintCheck
./gradlew testDebugUnitTest
./gradlew assembleDebug
```

Windows 上等价的一条命令：

```powershell
powershell -File scripts\verify.ps1
```

基线：**77 个测试套件 / 619 个用例 / 0 失败**。用例数只增不减；确实要删，在 PR 里说明原因。

CI 在每次 push 和 PR 上跑同样三步（外加 `lintDebug`），本地过了 CI 基本不会红。

## 六、PR 要求

PR 描述写清三件事：

1. **改了什么**：一句话交代动机，再列改动点。
2. **怎么验证的**：贴命令输出或步骤，说明是否跑过真机 / 模拟器冒烟。
3. **是否影响数据迁移**：有没有改数据库 schema 或备份 JSON 格式，配套测试在哪。

另外：CI 必须全绿；由维护者在 GitHub 上合并，**建议 Squash merge**，保持 `main` 线性；合并后删除远端分支。

## 七、数据库与备份（附加规则）

- 改 `HealthDatabase.DB_VERSION` **必须同时加一条 `Migration` 并登记到 `MIGRATIONS`**，否则 `HealthDatabaseMigrationPolicyTest` 会红。
- 改备份 JSON 格式**必须同步改 `BackupCodec.VERSION`**，并加与真机备份格式兼容的测试（旧备份能导入，或明确拒绝并提示）。
- 改聚合、去重、分级口径会改变用户既有数据的展示：先在 `docs/KNOWN_ISSUES.md` 里对齐语义，再动代码。

## 八、文案与署名

- 界面文案保持简短，一句话能说清就别写两句；不放技术名词（对照表见 `docs/COPY_AUDIT.md`）。
- 代码、包名、界面里不出现个人姓名 / 邮箱 / 头像；署名只保留在 `LICENSE` 与 `README.md` 的作者行。

---

改功能的动线、测试写法、发布与签名细节见 [docs/DEVELOPMENT.md](docs/DEVELOPMENT.md)。

## 版本号规则

从 **1.9.0** 起，版本号按 `MAJOR.MINOR.PATCH` 管理，`versionCode = major * 10000 + minor * 100 + patch`（只能增）。

| 位 | 含义 | 何时 +1 |
|---|---|---|
| 第 1 位 MAJOR | 大版本 | 仅不兼容变更：数据库 / 备份格式无法兼容旧版、签名或包名变化、提高 minSdk、核心行为需用户迁移。平时长期为 1 |
| 第 2 位 MINOR | 功能版本 | 用户可感知的新功能、新入口、新指标、较大迭代或重构；每次 +1，从 `.0` 起步，不跳号（1.9.0 → 1.10.0 → 1.11.0） |
| 第 3 位 PATCH | 修复版本 | 只修 bug、文案、稳定性 / 性能小优化，不新增功能；范围 0–99，每次 +1 |

- 更新日志里出现「新增」且用户可见新能力 → 升 MINOR，PATCH 归零；只有「修复 / 优化」→ 升 PATCH。
- PATCH 到 99 后不再发 `.100`，并入下一个 MINOR（如 1.10.0 同时带上这批修复）。
- 数据模型只加字段且提供兼容迁移属于 MINOR；旧版读不了新数据属于 MAJOR。
- 文档、测试、CI 改动不单独发版，随下一次 MINOR 或 PATCH 带走。
- 示例：`1.9.0`（versionCode 10900）、`1.9.1`（10901）、`1.9.99`（10999）、`1.10.0`（11000）、`2.0.0`（20000）。

## 发版规则

1. **版本号在 `app/build.gradle.kts` 里改**：按上面的「版本号规则」改 `versionName`，`versionCode` 同步按公式计算（只能增）。
2. **先更新 `CHANGELOG.md`**，写清这一版改了什么、有没有会影响老用户数据的变更。
3. **打 tag 前确认 PR 已合并、且该提交的 CI 是绿的**——tag 会触发 release job，红着打就等于发了个坏包。
4. **tag 一旦推送到远端就不再移动。** 发现打错了，不要 `--force` 改 tag，而是发一个新的版本号（`v1.8.2`）。强制移动 tag 会让已经拉取过的人历史不一致。
5. tag 命名固定 `vX.Y.Z`，用附注 tag：`git tag -a v1.9.0 -m "PersonalMonitor v1.9.0"`。
6. **发布 Release 时要上传签名的 APK 作为附件**，并在说明里写：
   - 最低系统版本、安装方式、「未知来源」提示
   - APK 的 SHA-256（`certutil -hashfile <apk> SHA256`）
   - 如果包名或签名变了，必须明确写出「需先导出备份再卸载重装」
7. **签名密钥不可更换**：换 key 会导致老用户无法覆盖安装。`keystore.properties` 与 `.jks` 只在本机保存，永不入库。
8. 发布顺序：改版本号 → 更新 CHANGELOG → **同步测试基线（`CONTRIBUTING.md` / `docs/DEVELOPMENT.md` 的套件数与用例数，与 `testDebugUnitTest` 结果一致）** → PR 合并 → 本地 `assembleRelease` 出签名包 → 打 tag 推送 → 创建 Release 并上传 APK。

## 需求与问题管理

**所有要做的事都先变成 issue**，包括：用户反馈、自己用出来的问题、想法、技术债。issue 是唯一待办入口，聊天记录和脑子里的想法都不算。

### 提 issue 时要写清三件事

1. **背景**：什么场景下遇到的 / 为什么要做
2. **期望**：做完之后是什么样（能用验收标准描述的，就写成验收标准）
3. **范围**：涉及哪些页面或模块；是否可能影响数据迁移

### 评审（有空时统一做）

评审一个 issue 时，按这四点判断，并把结论作为评论写回 issue：

| 判断项 | 说明 |
|---|---|
| 能不能做 | 技术上是否可行，有没有已知阻碍 |
| 值不值得做 | 对「用户能用起来、少踩坑」的目标贡献多大 |
| 多大成本 | 小（半天内）/ 中（1–2 天）/ 大（需要拆分） |
| 什么时候做 | 立刻做 / 排进本版本 / 放 backlog |

结论用标签标记：`priority: high`（立刻做）、`priority: low`（backlog），无法做或不做就**说明原因后关闭**，不要留着不表态。

### 实施

- 一个 issue 对应一个分支、一个 PR，PR 描述里写 `Closes #<issue 编号>`，合并时自动关闭 issue
- 若一个 issue 太大，拆成多个子 issue，并互相引用
- 做完发版时，`CHANGELOG.md` 里写明关闭了哪些 issue（写编号即可）

### 不做的事也要留痕

判定不做的 issue 不要直接删，而是写清「为什么不做」再关闭——以后有人提同样的需求时，可以直接指向这条记录。
