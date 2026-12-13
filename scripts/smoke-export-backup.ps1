# 导出 / 备份 的端到端冒烟：真机上点按钮 → 过 SAF 保存对话框 → 断言文件落盘。
#
# 前置：AEHD 可用、AVD 已建好（scripts/smoke-emulator.ps1 能跑通）。
# 用法：powershell -ExecutionPolicy Bypass -File scripts\smoke-export-backup.ps1 [-KeepRunning]
param(
    [string]$Avd = 'pm_api36',
    [string]$Apk = 'app\build\outputs\apk\debug\app-debug.apk',
    [string]$OutDir = 'docs\screenshots',
    [switch]$KeepRunning
)

$ErrorActionPreference = 'Stop'
Set-Location (Join-Path $PSScriptRoot '..')

$sdk = $env:ANDROID_HOME
if (-not $sdk) { $sdk = 'E:\Workspace\.tools\android-sdk' }
$adb = Join-Path $sdk 'platform-tools\adb.exe'
$emu = Join-Path $sdk 'emulator\emulator.exe'
$serial = 'emulator-5554'
$pkg = 'com.personalmonitor.healthtracker.debug'
New-Item -ItemType Directory -Force -Path $OutDir | Out-Null

function Invoke-Adb {
    param([string[]]$Arguments, [switch]$IgnoreExitCode)
    $ErrorActionPreference = 'Continue'
    $output = & $adb -s $serial @Arguments 2>&1
    if (-not $IgnoreExitCode -and $LASTEXITCODE -ne 0) {
        Write-Host "  adb $($Arguments -join ' ') → $output" -ForegroundColor DarkYellow
    }
    return ($output -join "`n")
}

function Wait-Boot {
    $deadline = (Get-Date).AddSeconds(180)
    while ((Get-Date) -lt $deadline) {
        $state = (& $adb -s $serial get-state 2>$null) -join ''
        if ($state.Trim() -eq 'device') {
            $done = (Invoke-Adb -Arguments @('shell', 'getprop', 'sys.boot_completed') -IgnoreExitCode).Trim()
            if ($done -eq '1') { return $true }
        }
        Start-Sleep -Seconds 3
    }
    return $false
}

function Get-UiXml {
    Invoke-Adb -Arguments @('shell', 'uiautomator', 'dump', '/sdcard/ui.xml') -IgnoreExitCode | Out-Null
    $local = Join-Path $env:TEMP 'ui.xml'
    Invoke-Adb -Arguments @('pull', '/sdcard/ui.xml', $local) -IgnoreExitCode | Out-Null
    return [xml](Get-Content $local -Raw -Encoding UTF8)
}

function Get-Nodes {
    $xml = Get-UiXml
    return @($xml.SelectNodes('//node'))
}

function Show-Texts {
    param([string]$Why)
    Write-Host "  [诊断] $Why 时屏幕上的文本：" -ForegroundColor DarkGray
    (Get-Nodes | ForEach-Object {
            $t = $_.GetAttribute('text'); $d = $_.GetAttribute('content-desc')
            if ($t) { $t } elseif ($d) { "desc=$d" }
        } | Where-Object { $_ } | Select-Object -Unique -First 25) -join ' | ' | Write-Host -ForegroundColor DarkGray
}

function Invoke-TapText {
    param([string]$Text, [int]$TimeoutSec = 12, [switch]$Required)
    $deadline = (Get-Date).AddSeconds($TimeoutSec)
    while ((Get-Date) -lt $deadline) {
        foreach ($node in Get-Nodes) {
            $label = $node.GetAttribute('text')
            if (-not $label) { $label = $node.GetAttribute('content-desc') }
            if ($label -and $label.Contains($Text) -and $node.GetAttribute('bounds')) {
                $m = [regex]::Match($node.GetAttribute('bounds'), '\[(\d+),(\d+)\]\[(\d+),(\d+)\]')
                if ($m.Success) {
                    $x = ([int]$m.Groups[1].Value + [int]$m.Groups[3].Value) / 2
                    $y = ([int]$m.Groups[2].Value + [int]$m.Groups[4].Value) / 2
                    Invoke-Adb -Arguments @('shell', 'input', 'tap', [string][int]$x, [string][int]$y) -IgnoreExitCode | Out-Null
                    Start-Sleep -Milliseconds 800
                    return $true
                }
            }
        }
        Start-Sleep -Seconds 1
    }
    Write-Host "  找不到「$Text」" -ForegroundColor Yellow
    Show-Texts -Why "找 $Text"
    if ($Required) { throw "关键控件缺失：$Text" }
    return $false
}

function Invoke-TapEdit {
    param([int]$Index, [string]$Text)
    $edits = @(Get-Nodes | Where-Object { $_.GetAttribute('class') -like '*EditText*' })
    if ($edits.Count -le $Index) { Write-Host "  找不到第 $Index 个输入框" -ForegroundColor Yellow; return $false }
    $m = [regex]::Match($edits[$Index].GetAttribute('bounds'), '\[(\d+),(\d+)\]\[(\d+),(\d+)\]')
    $x = ([int]$m.Groups[1].Value + [int]$m.Groups[3].Value) / 2
    $y = ([int]$m.Groups[2].Value + [int]$m.Groups[4].Value) / 2
    Invoke-Adb -Arguments @('shell', 'input', 'tap', [string][int]$x, [string][int]$y) -IgnoreExitCode | Out-Null
    Start-Sleep -Milliseconds 400
    if ($Text) { Invoke-Adb -Arguments @('shell', 'input', 'text', $Text) -IgnoreExitCode | Out-Null }
    return $true
}

function Save-Shot {
    param([string]$Name)
    Invoke-Adb -Arguments @('shell', 'screencap', '-p', "/sdcard/$Name.png") -IgnoreExitCode | Out-Null
    $local = Join-Path (Resolve-Path $OutDir).Path "$Name.png"
    Invoke-Adb -Arguments @('pull', "/sdcard/$Name.png", $local) -IgnoreExitCode | Out-Null
    Write-Host "  截图 $local" -ForegroundColor Green
}

function Confirm-SafSave {
    # DocumentsUI 的确认按钮：英文 ROM 是 SAVE，中文是 保存
    foreach ($label in @('SAVE', 'Save', '保存')) {
        if (Invoke-TapText -Text $label -TimeoutSec 6) { Start-Sleep -Seconds 2; return $true }
    }
    return $false
}

# ---------- 启动 & 安装 ----------
$running = (& $adb devices) -join "`n"
if ($running -notmatch [regex]::Escape($serial)) {
    Write-Host '启动模拟器…' -ForegroundColor Cyan
    Start-Process -FilePath $emu -ArgumentList @('-avd', $Avd, '-no-window', '-no-audio', '-no-boot-anim', '-no-snapshot', '-gpu', 'swiftshader_indirect', '-port', '5554') | Out-Null
}
if (-not (Wait-Boot)) { throw '模拟器未能启动' }
Write-Host '模拟器就绪' -ForegroundColor Green

Write-Host '安装 APK（先卸载保证首启状态）' -ForegroundColor Cyan
Invoke-Adb -Arguments @('uninstall', $pkg) -IgnoreExitCode | Out-Null
Invoke-Adb -Arguments @('install', '-r', (Resolve-Path $Apk).Path) -IgnoreExitCode | Out-Null
Invoke-Adb -Arguments @('shell', 'am', 'start', '-n', "$pkg/com.personalmonitor.healthtracker.MainActivity") -IgnoreExitCode | Out-Null
Start-Sleep -Seconds 3

# ---------- 首次设置 + 一条记录 ----------
Invoke-TapEdit -Index 0 -Text 'Tester' | Out-Null
Invoke-TapEdit -Index 1 -Text '175' | Out-Null
Invoke-Adb -Arguments @('shell', 'input', 'keyevent', '4') | Out-Null
Start-Sleep -Milliseconds 500
Invoke-TapText -Text '开始使用' -Required | Out-Null
Start-Sleep -Seconds 2

Invoke-TapEdit -Index 0 -Text '120' | Out-Null
Invoke-TapEdit -Index 1 -Text '80' | Out-Null
Invoke-Adb -Arguments @('shell', 'input', 'keyevent', '4') | Out-Null
Start-Sleep -Milliseconds 500
Invoke-TapText -Text '保存记录' -Required | Out-Null
Start-Sleep -Seconds 2

# ---------- 导出：报告图片 ----------
$results = [ordered]@{}
Write-Host '→ 我的页' -ForegroundColor Cyan
Invoke-TapText -Text '我的' -Required | Out-Null
Start-Sleep -Seconds 2
Save-Shot -Name '05-me'

Write-Host '→ 导出页' -ForegroundColor Cyan
Invoke-TapText -Text '导出' -Required | Out-Null
Start-Sleep -Seconds 2
Save-Shot -Name '06-export'

Write-Host '→ 生成并保存到相册' -ForegroundColor Cyan
Invoke-TapText -Text '生成并保存到相册' | Out-Null
Start-Sleep -Seconds 3
$results['saf_image'] = Confirm-SafSave
Start-Sleep -Seconds 3
$img = Invoke-Adb -Arguments @('shell', 'ls', '/sdcard/Pictures/PersonalMonitor/') -IgnoreExitCode
Write-Host "  /sdcard/Pictures/PersonalMonitor/ → $img" -ForegroundColor DarkGray
$results['report_png'] = ($img -match '\.png')
Save-Shot -Name '07-export-saved'

# ---------- 导出：CSV ----------
Write-Host '→ 导出 CSV' -ForegroundColor Cyan
Invoke-TapText -Text 'CSV' | Out-Null
Start-Sleep -Seconds 2
$results['saf_csv'] = Confirm-SafSave
Start-Sleep -Seconds 2
$csv = Invoke-Adb -Arguments @('shell', 'ls', '/sdcard/Download/') -IgnoreExitCode
Write-Host "  /sdcard/Download/ → $csv" -ForegroundColor DarkGray
$results['csv'] = ($csv -match '\.csv')

# ---------- 备份导出 ----------
Write-Host '→ 我的页 → 备份与恢复' -ForegroundColor Cyan
Invoke-Adb -Arguments @('shell', 'input', 'keyevent', '4') -IgnoreExitCode | Out-Null
Start-Sleep -Seconds 1
Invoke-TapText -Text '备份' -Required | Out-Null
Start-Sleep -Seconds 2
Save-Shot -Name '08-backup'

Write-Host '→ 选择位置并导出' -ForegroundColor Cyan
Invoke-TapText -Text '选择位置并导出' | Out-Null
Start-Sleep -Seconds 3
$results['saf_json'] = Confirm-SafSave
Start-Sleep -Seconds 3
$json = Invoke-Adb -Arguments @('shell', 'ls', '/sdcard/Download/') -IgnoreExitCode
Write-Host "  /sdcard/Download/ → $json" -ForegroundColor DarkGray
$results['backup_json'] = ($json -match '\.json')
Save-Shot -Name '09-backup-exported'

# ---------- 汇总 ----------
Write-Host ''
Write-Host '=== 结果 ===' -ForegroundColor Green
$results.GetEnumerator() | ForEach-Object { Write-Host ("  {0,-16} {1}" -f $_.Key, $(if ($_.Value) { 'PASS' } else { 'FAIL' })) }

if (-not $KeepRunning) {
    & $adb -s $serial emu kill 2>$null | Out-Null
}
