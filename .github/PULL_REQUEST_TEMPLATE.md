## 改了什么

<!-- 一句话说明动机，再列改动点 -->

## 怎么验证

<!-- 写清「怎么测的、看到什么」，截图或命令输出均可 -->

- [ ] `./gradlew ktlintCheck`
- [ ] `./gradlew testDebugUnitTest`
- [ ] `./gradlew assembleDebug`

## 是否影响数据迁移

- [ ] 无影响
- [ ] 改了 Room schema：版本号 +1 并补了 `Migration`（测试会强制校验）
- [ ] 改了备份 JSON 格式：同步更新了 `BackupCodec.VERSION` 与兼容测试

> 约定见 [docs/DEVELOPMENT.md](../docs/DEVELOPMENT.md)。
