# 把包名里的个人标识改成项目名（默认 dry-run，只看不改）。
#
# 用法：
#   powershell -ExecutionPolicy Bypass -File scripts\rename-package.ps1            # 预览将改动什么
#   powershell -ExecutionPolicy Bypass -File scripts\rename-package.ps1 -Apply     # 真正执行
#
# 说明：
#   - 只处理 git 跟踪的文本文件，二进制（png/jar/mp4/...）一律跳过
#   - **先改文件内容，再 git mv 移动目录**：移动之后旧路径就不存在了，
#     顺序反了会漏掉源文件里的 package/import 替换
#   - 写回时保留每个文件原来的 UTF-8 BOM（.ps1 丢了 BOM 在 PowerShell 5.1 里会中文乱码）
#   - 目录用 git mv 移动，历史不丢；移动后清掉留下的空目录
#   - 执行完做残留检查：旧组织名（不分大小写）必须为 0，否则报错退出
#   - 这是一次性迁移脚本：跑过一次后它自己的默认值也会被改成新包名，再跑就是空操作
#   - **applicationId 会变**：老用户（含你自己手机上那份）不会自动升级到新包，
#     需要先导出 JSON 备份，装新包后导入
param(
    [string]$OldPackage = 'com.personalmonitor.healthtracker',
    [string]$NewPackage = 'com.personalmonitor.healthtracker',
    [switch]$Apply
)

$ErrorActionPreference = 'Stop'
$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
Set-Location $repoRoot

$oldPath = $OldPackage -replace '\.', '/'
$newPath = $NewPackage -replace '\.', '/'
$oldOrg = ($OldPackage -split '\.')[1]
$newOrg = ($NewPackage -split '\.')[1]
$binaryPattern = '\.(png|jpe?g|gif|webp|ico|jar|apk|aab|so|mp4|mov|zip|keystore|jks|class)$'

Write-Host "包名: $OldPackage  →  $NewPackage" -ForegroundColor Cyan
Write-Host "目录: $oldPath  →  $newPath" -ForegroundColor Cyan
Write-Host "组织: $oldOrg  →  $newOrg（只替换文档/脚本里单独出现的组织名）" -ForegroundColor Cyan
if (-not $Apply) { Write-Host '当前是预览模式（不会改动任何文件）。加 -Apply 执行。' -ForegroundColor Yellow }

# 读：按字节读入，识别并保留 UTF-8 BOM
function Get-RepoText([string]$relativePath) {
    $bytes = [System.IO.File]::ReadAllBytes((Join-Path $repoRoot $relativePath))
    $hasBom = ($bytes.Length -ge 3 -and $bytes[0] -eq 0xEF -and $bytes[1] -eq 0xBB -and $bytes[2] -eq 0xBF)
    if ($hasBom) {
        $text = [System.Text.Encoding]::UTF8.GetString($bytes, 3, $bytes.Length - 3)
    } else {
        $text = [System.Text.Encoding]::UTF8.GetString($bytes)
    }
    return [pscustomobject]@{ Text = $text; HasBom = $hasBom }
}

# 替换：包名全量替换；文档/脚本里单独出现的组织名也换掉
function Get-RenamedText([string]$relativePath, [string]$text) {
    $result = $text.Replace($OldPackage, $NewPackage)
    if ($relativePath -match '\.(md|ps1|sh|txt|yml|yaml)$') {
        $result = $result.Replace($oldOrg, $newOrg)
    }
    return $result
}

# 1) 需要移动的目录（git 用 / 分隔）
$dirs = @(
    "app/src/main/java/$oldPath",
    "app/src/test/java/$oldPath",
    "app/schemas/$OldPackage.data.HealthDatabase"
)
$moving = @($dirs | Where-Object {
    $target = $_.Replace($oldPath, $newPath).Replace($OldPackage, $NewPackage)
    (Test-Path -LiteralPath (Join-Path $repoRoot $_)) -and ($target -ne $_)
})
Write-Host "`n[1/4] 需要移动的目录（$($moving.Count) 个）：" -ForegroundColor Green
foreach ($d in $moving) {
    $target = $d.Replace($oldPath, $newPath).Replace($OldPackage, $NewPackage)
    Write-Host "   $d  →  $target"
}

# 2) 需要改内容的文本文件（先算好，Apply 时先写内容再移目录）
$textFiles = @(git ls-files | Where-Object { $_ -notmatch $binaryPattern })
$planned = @()
foreach ($file in $textFiles) {
    $full = Join-Path $repoRoot $file
    if (-not (Test-Path -LiteralPath $full)) { continue }
    $entry = Get-RepoText $file
    $newText = Get-RenamedText $file $entry.Text
    if ($newText -ne $entry.Text) {
        $planned += [pscustomobject]@{ Path = $file; Text = $newText; HasBom = $entry.HasBom }
    }
}
Write-Host "`n[2/4] 需要改内容的文件（$($planned.Count) / $($textFiles.Count) 个文本文件）：" -ForegroundColor Green
foreach ($item in $planned) { Write-Host "   $($item.Path)" }

# 3) 执行
if ($Apply) {
    Write-Host "`n执行中……" -ForegroundColor Yellow

    # 3a. 先改内容：此时旧路径都还在
    foreach ($item in $planned) {
        $full = Join-Path $repoRoot $item.Path
        $encoding = New-Object System.Text.UTF8Encoding($item.HasBom)
        [System.IO.File]::WriteAllText($full, $item.Text, $encoding)
    }
    Write-Host "   已写入 $($planned.Count) 个文件"

    # 3b. 再移动目录
    foreach ($d in $moving) {
        $target = $d.Replace($oldPath, $newPath).Replace($OldPackage, $NewPackage)
        $parentFull = Join-Path $repoRoot (Split-Path $target -Parent)
        if (-not (Test-Path -LiteralPath $parentFull)) {
            New-Item -ItemType Directory -Force -Path $parentFull | Out-Null
        }
        git mv $d $target
        if ($LASTEXITCODE -ne 0) { throw "git mv 失败：$d → $target" }
        Write-Host "   moved: $d → $target"
    }

    # 3c. 清掉移动后留下的空目录
    foreach ($d in @("app/src/main/java/com/$oldOrg", "app/src/test/java/com/$oldOrg")) {
        $full = Join-Path $repoRoot $d
        if ((Test-Path -LiteralPath $full) -and -not (Get-ChildItem -LiteralPath $full -Force | Select-Object -First 1)) {
            Remove-Item -LiteralPath $full -Recurse -Force
            Write-Host "   removed empty dir: $d"
        }
    }
}

# 4) 残留检查（每次重新取一次 git ls-files：移动后路径已经变了）
$leftover = @()
if ($OldPackage -eq $NewPackage) {
    Write-Host "`n[3/4] 残留检查：OldPackage 与 NewPackage 相同（已迁移完成），跳过" -ForegroundColor Green
} else {
    Write-Host "`n[3/4] 残留检查：旧组织名 $oldOrg 不分大小写（期望 0）" -ForegroundColor Green
    foreach ($file in @(git ls-files | Where-Object { $_ -notmatch $binaryPattern })) {
        $full = Join-Path $repoRoot $file
        if (-not (Test-Path -LiteralPath $full)) { continue }
        $text = [System.Text.Encoding]::UTF8.GetString([System.IO.File]::ReadAllBytes($full))
        $hitCount = ([regex]::Matches($text, [regex]::Escape($oldOrg), 'IgnoreCase')).Count
        if ($hitCount -gt 0) { $leftover += "$hitCount  $file" }
    }
    if ($leftover.Count -eq 0) {
        Write-Host "   干净：0 个文件包含 $oldOrg" -ForegroundColor Green
    } else {
        Write-Host "   仍有 $($leftover.Count) 个文件包含 $oldOrg：" -ForegroundColor Yellow
        $leftover | Select-Object -First 10 | ForEach-Object { Write-Host "   $_" }
    }
}

# 4b. 关键点自检
$gradlePath = Join-Path $repoRoot 'app/build.gradle.kts'
$gradleText = [System.IO.File]::ReadAllText($gradlePath)
$nsOk = $gradleText.Contains('namespace = "' + $NewPackage + '"')
$appIdOk = $gradleText.Contains('applicationId = "' + $NewPackage + '"')
$schemaOk = Test-Path -LiteralPath (Join-Path $repoRoot "app/schemas/$NewPackage.data.HealthDatabase/2.json")
Write-Host "`n[4/4] 关键点自检" -ForegroundColor Green
Write-Host ("   namespace      = {0}  {1}" -f $NewPackage, $nsOk)
Write-Host ("   applicationId  = {0}  {1}" -f $NewPackage, $appIdOk)
Write-Host ("   Room schema    = app/schemas/{0}.data.HealthDatabase/2.json  {1}" -f $NewPackage, $schemaOk)
Write-Host '   下一步：'
Write-Host '   1) ./gradlew.bat ktlintFormat   然后单独一次 ./gradlew.bat ktlintCheck'
Write-Host '   2) ./gradlew.bat :app:testDebugUnitTest'
Write-Host '   3) ./gradlew.bat :app:assembleDebug'

if ($Apply) {
    if ($leftover.Count -gt 0) { throw "仍有 $($leftover.Count) 个文件包含 $oldOrg，先处理再提交" }
    if (-not ($nsOk -and $appIdOk -and $schemaOk)) { throw '关键点自检未通过：namespace / applicationId / Room schema 至少有一项还是旧的' }
    Write-Host "`n完成：包名、目录、Room schema 已全部改成 $NewPackage" -ForegroundColor Green
} else {
    Write-Host "`n预览结束；确认无误后加 -Apply 执行（会真改文件与目录）。" -ForegroundColor Yellow
}
