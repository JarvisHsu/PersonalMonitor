# PersonalMonitor 发布包

## 本次发布

| 项 | 值 |
|---|---|
| 版本 | 1.8.1（versionCode 17） |
| 构建日期 | 2026-12-13 |
| 文件 | `PersonalMonitor-v1.8.1.apk` |
| 大小 | 8,388,101 字节（约 8.0 MB） |
| 包名 | `com.personalmonitor.healthtracker` |
| 签名主体 | `CN=PersonalMonitor, O=PersonalMonitor, C=CN`（RSA 4096，APK Signature Scheme v2） |
| 证书 SHA-256 | `4D:58:DC:57:A1:DB:D4:3D:7A:28:00:E2:17:8E:3D:7F:1A:8A:C3:D0:FB:2F:73:2E:E8:1B:14:24:0A:BC:B4:31` |
| 系统要求 | Android 8.0（API 26）及以上 |

## 安装

1. 把 APK 传到手机（数据线、网盘或直接在手机上下载）。
2. 点开 APK 安装。本应用没有上架任何应用商店，系统会提示「未知来源」——需要在弹出的设置里允许当前文件管理器/浏览器「安装未知应用」，然后返回继续安装。
3. 如果手机上装过**原发布版**（旧 keystore 签名的 1.8.1），两者签名不同，无法覆盖安装：
   先卸载旧版再装这个包。旧版数据不会自动迁移，卸载前请先在旧版「我的 → 备份」里导出 JSON，
   装好新版后恢复。debug 包（包名 `com.personalmonitor.healthtracker.debug`）与正式包互不影响，可以共存。
4. 首次启动按引导填写档案即可，之后所有数据只存在本机。

## 校验 SHA-256

安装前建议核对文件是否完整。Windows PowerShell / CMD：

```powershell
certutil -hashfile PersonalMonitor-v1.8.1.apk SHA256
```

macOS / Linux：

```bash
shasum -a 256 PersonalMonitor-v1.8.1.apk
# 或
sha256sum PersonalMonitor-v1.8.1.apk
```

输出应为（小写、无空格）：

```
68ec007a0be87e64b9ae29bff880151f6f2528cc0862add61e5dbf7408157b23
```

值不一致说明下载或传输过程中文件损坏，不要安装，重新下载。

## 升级说明

后续版本必须用**同一把 keystore**（alias `personalmonitor`）签名，否则 Android 会拒绝覆盖安装，
用户只能卸载重装并丢失本机数据。keystore 与密码不在仓库里，位置与出包方法见
[`docs/DEVELOPMENT.md` 的「签名与发版」](../docs/DEVELOPMENT.md#签名与发版)。
