# PersonalMonitor 发布包

## 关于这个目录

从 1.8.2 起，仓库的 `releases/` 目录**不再存放 APK 文件**，安装包统一作为 GitHub Release 的附件分发：

- 最新版本：<https://github.com/JarvisHsu/PersonalMonitor/releases/latest>
- 全部版本：<https://github.com/JarvisHsu/PersonalMonitor/releases>

本文件保留在此，用来说明版本信息与校验方式。仓库里仍能看到早期入库的 `PersonalMonitor-v1.8.1.apk`，那是历史存档，不再更新，也不代表最新版本。

## 本次发布

| 项 | 值 |
|---|---|
| 版本 | 1.9.0（versionCode 10900） |
| 构建日期 | 2026-12-23 |
| 文件 | `PersonalMonitor-v1.9.0.apk`（GitHub Release 附件） |
| 大小 | 8,503,393 字节（约 8.1 MB） |
| 包名 | `com.personalmonitor.healthtracker` |
| 签名主体 | `CN=PersonalMonitor, O=PersonalMonitor, C=CN`（RSA 4096，APK Signature Scheme v2） |
| 证书 SHA-256 | `1D:B1:7A:2E:09:3A:F4:F5:04:BF:75:64:EC:D3:6A:79:BE:8A:70:F1:6E:D9:44:78:1B:34:6B:BE:C3:F7:7B:44` |
| 文件 SHA-256 | `66D9F6FDE30244D745E773011D8B50EDC91777C0F2629EEE8FE050A798D0545F` |
| 系统要求 | Android 8.0（API 26）及以上 |

> **1.8.4 起签名已更换**（原签名密钥密码丢失）：1.8.3 及以前版本无法覆盖安装或应用内更新到 1.9.0，
> 请先导出备份，卸载旧版，装好本版后再导入备份。**1.8.4 至 1.8.6 可直接覆盖安装或应用内更新到 1.9.0。**

## 安装

1. 打开[最新 Release](https://github.com/JarvisHsu/PersonalMonitor/releases/latest)，下载 `PersonalMonitor-v1.9.0.apk`。
2. 点开 APK 安装。本应用没有上架任何应用商店，系统会提示「未知来源」——需要在弹出的设置里允许当前文件管理器/浏览器「安装未知应用」，然后返回继续安装。
3. **1.8.4 至 1.8.6 可直接覆盖安装到 1.9.0**；**1.8.3 及更早版本无法直接覆盖安装到 1.9.0**（1.8.4 起签名已更换）：
   先在旧版「我的 → 数据备份与恢复」导出 JSON 备份，卸载旧版再装本版，最后导入备份。
   debug 包（包名 `com.personalmonitor.healthtracker.debug`）与正式包互不影响，可以共存。
4. 首次启动按引导填写档案即可，之后所有数据只存在本机。

## 校验 SHA-256

安装前建议核对文件是否完整。Windows PowerShell / CMD：

```powershell
certutil -hashfile PersonalMonitor-v1.9.0.apk SHA256
```

macOS / Linux：

```bash
shasum -a 256 PersonalMonitor-v1.9.0.apk
# 或
sha256sum PersonalMonitor-v1.9.0.apk
```

输出应为（小写、无空格）：

```
66d9f6fde30244d745e773011d8b50edc91777c0f2629eee8fe050a798d0545f
```

值不一致说明下载或传输过程中文件损坏，不要安装，重新下载。

## 升级说明

后续版本必须用**同一把 keystore**（`D:\Workspace\.keys\personalmonitor-release.jks`，alias `personalmonitor`）签名，
否则 Android 会拒绝覆盖安装，用户只能卸载重装并丢失本机数据。keystore 与密码不在仓库里，位置与出包方法见
[`docs/DEVELOPMENT.md` 的「签名与发版」](../docs/DEVELOPMENT.md#签名与发版)。

1.8.1–1.8.3 使用的旧 keystore（`personalmonitor.jks`）密码已丢失、无法继续使用；1.8.4 及以后统一用新 keystore 签名。
这次签名更换导致老版本无法直接升级——以后的版本升级只要 keystore 不再更换，就可以正常覆盖安装。
