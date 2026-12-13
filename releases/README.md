# PersonalMonitor 发布包

## 关于这个目录

从 1.8.2 起，仓库的 `releases/` 目录**不再存放 APK 文件**，安装包统一作为 GitHub Release 的附件分发：

- 最新版本：<https://github.com/JarvisHsu/PersonalMonitor/releases/latest>
- 全部版本：<https://github.com/JarvisHsu/PersonalMonitor/releases>

本文件保留在此，用来说明版本信息与校验方式。仓库里仍能看到早期入库的 `PersonalMonitor-v1.8.1.apk`，那是历史存档，不再更新，也不代表最新版本。

## 本次发布

| 项 | 值 |
|---|---|
| 版本 | 1.8.2（versionCode 18） |
| 构建日期 | 2026-12-13 |
| 文件 | `PersonalMonitor-v1.8.2.apk`（GitHub Release 附件） |
| 大小 | 8,404,485 字节（约 8.0 MB） |
| 包名 | `com.personalmonitor.healthtracker` |
| 签名主体 | `CN=PersonalMonitor, O=PersonalMonitor, C=CN`（RSA 4096，APK Signature Scheme v2） |
| 证书 SHA-256 | `4D:58:DC:57:A1:DB:D4:3D:7A:28:00:E2:17:8E:3D:7F:1A:8A:C3:D0:FB:2F:73:2E:E8:1B:14:24:0A:BC:B4:31` |
| 文件 SHA-256 | `2555B7D9A4F03FFEE048ACD9AA44D100ED3BC282AB53F2650F080735D7AD79FC` |
| 系统要求 | Android 8.0（API 26）及以上 |

## 安装

1. 打开[最新 Release](https://github.com/JarvisHsu/PersonalMonitor/releases/latest)，下载 `PersonalMonitor-v1.8.2.apk`。
2. 点开 APK 安装。本应用没有上架任何应用商店，系统会提示「未知来源」——需要在弹出的设置里允许当前文件管理器/浏览器「安装未知应用」，然后返回继续安装。
3. 1.8.1 正式版可以直接覆盖安装（包名与签名都没变）。如果手机上装过更早的、用旧 keystore 签名的版本，两者签名不同，无法覆盖安装：
   先在旧版「我的 → 备份」导出 JSON，卸载旧版再装本版，最后导入备份。
   debug 包（包名 `com.personalmonitor.healthtracker.debug`）与正式包互不影响，可以共存。
4. 首次启动按引导填写档案即可，之后所有数据只存在本机。

## 校验 SHA-256

安装前建议核对文件是否完整。Windows PowerShell / CMD：

```powershell
certutil -hashfile PersonalMonitor-v1.8.2.apk SHA256
```

macOS / Linux：

```bash
shasum -a 256 PersonalMonitor-v1.8.2.apk
# 或
sha256sum PersonalMonitor-v1.8.2.apk
```

输出应为（小写、无空格）：

```
2555b7d9a4f03ffee048acd9aa44d100ed3bc282ab53f2650f080735d7ad79fc
```

值不一致说明下载或传输过程中文件损坏，不要安装，重新下载。

## 升级说明

后续版本必须用**同一把 keystore**（alias `personalmonitor`）签名，否则 Android 会拒绝覆盖安装，
用户只能卸载重装并丢失本机数据。keystore 与密码不在仓库里，位置与出包方法见
[`docs/DEVELOPMENT.md` 的「签名与发版」](../docs/DEVELOPMENT.md#签名与发版)。
