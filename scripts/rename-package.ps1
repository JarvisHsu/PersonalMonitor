# 把包名里的个人标识改成项目名（默认 dry-run，只看不改）。
#
# 用法：
#   powershell -ExecutionPolicy Bypass -File scripts\rename-package.ps1                 # 预览将改动什么
#   powershell -ExecutionPolicy Bypass -File scripts\rename-package.ps1 -Apply          # 真正执行
#
# 说明：
#   - 只处理 git 跟踪的文本文件，跳过 build/ 与 .git/
#   - 目录用 git mv 移动，历史不丢
#   - 执行后会再跑一次残留检查；有残留会明确打印出来
#   - **applicationId 会变**：老用户（含你自己手机上那份）不会自动升级到新包，
#     需要先导出 JSON 备份，装新包后导入
param(
    [string]$OldPackage = 'com.jarvisxxu.healthtracker',
    [string]$NewPackage = 'com.personalmonitor.healthtracker',
    [switch]$Apply
)

$ErrorActionPreference = 'Stop'
Set-Location (Join-Path $PSScriptRoot '..')

$oldPath = $OldPackage -replace '\.', '\'
$newPath = $NewPackage -replace '\.', '\'
$oldOrg = ($OldPackage -split '\.')[1]
$newOrg = ($NewPackage -split '\.')[1]

Write-Host "包名: $OldPackage  →  $NewPackage" -ForegroundColor Cyan
Write-Host "目录: java\$oldPath  →  java\$newPath" -ForegroundColor Cyan
if (-not $Apply) { Write-Host '当前是预览模式（不会改动任何文件）。加 -Apply 执行。' -ForegroundColor Yellow }

# 1) 需要移动的目录
$dirs = @(
    "app\src\main\java\$oldPath",
    "app\src\test\java\$oldPath",
    "app\schemas\$OldPackage.data.HealthDatabase"
)
$moving = @($dirs | Where-Object { Test-Path $_ })
Write-Host "`n[1/4] 移动目录 $($moving.Count) 个：" -ForegroundColor Green
$moving | ForEach-Object {
    $targetPreview = $_ -replace [regex]::Escape($oldPath), $newPath -replace [regex]::Escape($OldPackage), $NewPackage
    "   $_  →  $targetPreview"
}

# 2) 需要改文本的文件
$textFiles = @(git ls-files | Where-Object {
        $_ -match '\.(kt|kts|xml|toml|yml|yaml|md|ps1|sh|json|pro|properties|txt)$' -and
        $_ -notmatch '^app/schemas/.*\.json$'   # schema JSON 单独按目录改名即可，内容不含包名
    })
Write-Host "`n[2/4] 扫描文本文件 $($textFiles.Count) 个，替换旧包名与旧组织名" -ForegroundColor Green

# 3) 执行
if ($Apply) {
    foreach ($d in $moving) {
        $target = $d -replace [regex]::Escape($oldPath), $newPath -replace [regex]::Escape($OldPackage), $NewPackage
        $parent = Split-Path $target -Parent
        if (-not (Test-Path $parent)) { New-Item -ItemType Directory -Force -Path $parent | Out-Null }
        git mv $d $target
        Write-Host "   moved: $d → $target"
    }

    $changed = 0
    foreach ($file in $textFiles) {
        if (-not (Test-Path $file)) { continue }
        $raw = [System.IO.File]::ReadAllText((Resolve-Path $file))
        $new = $raw.Replace($OldPackage, $NewPackage)
        if ($file -eq '.github/workflows/android.yml' -or $file -match '\.(md|ps1|sh|txt)$') {
            $new = $new.Replace($oldOrg, $newOrg)
        }
        if ($new -ne $raw) {
            [System.IO.File]::WriteAllText((Resolve-Path $file), $new, (New-Object System.Text.UTF8Encoding($false)))
            $changed++
            Write-Host "   updated: $file"
        }
    }
    Write-Host "   共修改 $changed 个文件"
}

# 4) 残留检查
Write-Host "`n[3/4] 残留检查（期望为 0）" -ForegroundColor Green
$leftover = @(git ls-files | Where-Object { $_ -notmatch '^app/build/' } | ForEach-Object {
        if (Test-Path $_) {
            $c = (Select-String -Path $_ -Pattern $OldOrg -SimpleMatch -AllMatches -ErrorAction SilentlyContinue).Matches.Count
            if ($c -gt 0) { "$c  $_" }
        }
    })
if ($leftover.Count -eq 0) { Write-Host '   干净' -ForegroundColor Green }
else { Write-Host "   仍有 $($leftover.Count) 个文件包含 $OldOrg：" -ForegroundColor Yellow; $leftover | Select-Object -First 20 | ForEach-Object { "   $_" } }

Write-Host "`n[4/4] 下一步" -ForegroundColor Green
Write-Host '   1) 确认 app/build.gradle.kts 里 namespace 与 applicationId 已变成新包名'
Write-Host '   2) ./gradlew ktlintCheck testDebugUnitTest assembleDebug'
Write-Host '   3) scripts\smoke-emulator.ps1（重新安装新包名的 APK 并截图）'
Write-Host '   4) 老用户升级路径：导出 JSON → 装新包 → 我的 → 备份与恢复 → 导入'
if (-not $Apply) { Write-Host '`n预览结束；确认无误后加 -Apply 执行（会真改文件与目录）。' -ForegroundColor Yellow }
