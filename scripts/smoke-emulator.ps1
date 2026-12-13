# 模拟器冒烟：启动 AVD → 安装 APK → 按无障碍树定位控件 → 截图。
#
# 前提：BIOS 虚拟化开启，且 Hypervisor（WHPX 或 AEHD）可用。
#   - Windows：启用 Windows Hypervisor Platform 后需重启一次
#   - 可用 `emulator -accel-check` 自检
#
# 用法：
#   powershell -ExecutionPolicy Bypass -File scripts\smoke-emulator.ps1
#   powershell -ExecutionPolicy Bypass -File scripts\smoke-emulator.ps1 -KeepRunning
#
# 产出：docs\screenshots\*.png
param(
    [string]$Avd = 'pm_api36',
    [string]$Apk = 'app\build\outputs\apk\debug\app-debug.apk',
    [string]$OutDir = 'docs\screenshots',
    [int]$BootTimeoutSec = 180,
    [switch]$KeepRunning
)

$ErrorActionPreference = 'Stop'
Set-Location (Join-Path $PSScriptRoot '..')

$sdk = $env:ANDROID_HOME
if (-not $sdk) { $sdk = 'E:\Workspace\.tools\android-sdk' }
$adb = Join-Path $sdk 'platform-tools\adb.exe'
$emu = Join-Path $sdk 'emulator\emulator.exe'
$serial = 'emulator-5554'

foreach ($tool in @($adb, $emu)) {
    if (-not (Test-Path $tool)) { throw "找不到工具：$tool（先装 emulator 与 platform-tools）" }
}
if (-not (Test-Path $Apk)) { throw "找不到 APK：$Apk（先跑 .\gradlew assembleDebug）" }
New-Item -ItemType Directory -Force -Path $OutDir | Out-Null

function Invoke-Adb {
    param([string[]]$Arguments, [switch]$IgnoreExitCode)
    # adb 会把 pull/install 的进度写到 stderr；在 Stop 模式下那会被当成致命错误
    $ErrorActionPreference = 'Continue'
    $output = & $adb -s $serial @Arguments 2>&1
    if (-not $IgnoreExitCode -and $LASTEXITCODE -ne 0) {
        throw "adb $($Arguments -join ' ') 失败：$output"
    }
    return ($output -join "`n")
}

function Wait-BootCompleted {
    $deadline = (Get-Date).AddSeconds($BootTimeoutSec)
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

# ---- 启动模拟器（若没在跑）----
$running = (& $adb devices) -join "`n"
if ($running -notmatch [regex]::Escape($serial)) {
    Write-Host "启动模拟器 $Avd（无窗口）…" -ForegroundColor Cyan
    Start-Process -FilePath $emu -ArgumentList @(
        '-avd', $Avd, '-no-window', '-no-audio', '-no-boot-anim',
        '-no-snapshot', '-gpu', 'swiftshader_indirect', '-port', '5554'
    ) | Out-Null
}

if (-not (Wait-BootCompleted)) {
    throw "模拟器在 $BootTimeoutSec 秒内没有启动完成。先跑 ``emulator -accel-check`` 确认 hypervisor 可用。"
}
Write-Host '模拟器已就绪' -ForegroundColor Green

# ---- 安装并启动 ----
Write-Host "安装 $Apk" -ForegroundColor Cyan
& $adb -s $serial uninstall 'com.personalmonitor.healthtracker.debug' 2>$null | Out-Null
$apkPath = (Resolve-Path $Apk).Path
Invoke-Adb -Arguments @('install', '-r', $apkPath) | Out-Null
Invoke-Adb -Arguments @('shell', 'am', 'start', '-n',
    'com.personalmonitor.healthtracker.debug/com.personalmonitor.healthtracker.MainActivity') | Out-Null
Start-Sleep -Seconds 3

# ---- 无障碍树工具 ----
function Get-UiXml {
    Invoke-Adb -Arguments @('shell', 'uiautomator', 'dump', '/sdcard/ui.xml') -IgnoreExitCode | Out-Null
    $local = Join-Path $env:TEMP 'ui.xml'
    Invoke-Adb -Arguments @('pull', '/sdcard/ui.xml', $local) | Out-Null
    return [xml](Get-Content $local -Raw -Encoding UTF8)
}

function Find-NodeByText {
    param([string]$Text)
    $xml = Get-UiXml
    foreach ($node in $xml.SelectNodes('//node')) {
        $label = $node.GetAttribute('text')
        if (-not $label) { $label = $node.GetAttribute('content-desc') }
        if ($label -and $label.Contains($Text)) { return $node }
    }
    return $null
}

function Invoke-TapText {
    param([string]$Text, [int]$TimeoutSec = 15)
    $deadline = (Get-Date).AddSeconds($TimeoutSec)
    while ((Get-Date) -lt $deadline) {
        $node = Find-NodeByText -Text $Text
        if ($node) {
            $bounds = $node.GetAttribute('bounds')
            $m = [regex]::Match($bounds, '\[(\d+),(\d+)\]\[(\d+),(\d+)\]')
            if ($m.Success) {
                $x = ([int]$m.Groups[1].Value + [int]$m.Groups[3].Value) / 2
                $y = ([int]$m.Groups[2].Value + [int]$m.Groups[4].Value) / 2
                Invoke-Adb -Arguments @('shell', 'input', 'tap', [string][int]$x, [string][int]$y) | Out-Null
                Start-Sleep -Milliseconds 500
                return $true
            }
        }
        Start-Sleep -Seconds 1
    }
    Write-Host "找不到可点击的「$Text」" -ForegroundColor Yellow
    return $false
}

function Invoke-TapEdit {
    # 按「第几个输入框」定位：直接点 EditText 的 bounds，比点 label 可靠
    param([int]$Index, [string]$Text, [int]$TimeoutSec = 15)
    $deadline = (Get-Date).AddSeconds($TimeoutSec)
    while ((Get-Date) -lt $deadline) {
        $xml = Get-UiXml
        $edits = @($xml.SelectNodes('//node') | Where-Object { $_.GetAttribute('class') -like '*EditText*' })
        if ($edits.Count -gt $Index) {
            $bounds = $edits[$Index].GetAttribute('bounds')
            $m = [regex]::Match($bounds, '\[(\d+),(\d+)\]\[(\d+),(\d+)\]')
            if ($m.Success) {
                $x = ([int]$m.Groups[1].Value + [int]$m.Groups[3].Value) / 2
                $y = ([int]$m.Groups[2].Value + [int]$m.Groups[4].Value) / 2
                Invoke-Adb -Arguments @('shell', 'input', 'tap', [string][int]$x, [string][int]$y) | Out-Null
                Start-Sleep -Milliseconds 400
                if ($Text) { Invoke-Adb -Arguments @('shell', 'input', 'text', $Text) | Out-Null }
                return $true
            }
        }
        Start-Sleep -Seconds 1
    }
    Write-Host "找不到第 $Index 个输入框" -ForegroundColor Yellow
    return $false
}

function Invoke-TapTab {
    # 底部导航按文本点击；找不到就按三等分的坐标兜底（1080 宽屏）
    param([string]$Text, [int]$X)
    if (Invoke-TapText -Text $Text -TimeoutSec 5) { return }
    Write-Host "按坐标兜底点击「$Text」" -ForegroundColor Yellow
    Invoke-Adb -Arguments @('shell', 'input', 'tap', [string]$X, '2320') | Out-Null
    Start-Sleep -Milliseconds 600
}

function Save-Screenshot {
    param([string]$Name)
    $target = Join-Path $OutDir "$Name.png"
    $remote = "/sdcard/$Name.png"
    Invoke-Adb -Arguments @('shell', 'screencap', '-p', $remote) | Out-Null
    $localPath = Join-Path (Resolve-Path $OutDir).Path "$Name.png"
    Invoke-Adb -Arguments @('pull', $remote, $localPath) | Out-Null
    Write-Host "截图：$target" -ForegroundColor Green
}

# ---- 冒烟路径：首次设置 → 记录 → 趋势 → 我的 ----
Save-Screenshot -Name '01-setup'

Invoke-TapEdit -Index 0 -Text 'Tester' | Out-Null
Invoke-TapEdit -Index 1 -Text '175' | Out-Null
Invoke-Adb -Arguments @('shell', 'input', 'keyevent', '4') | Out-Null   # 收键盘
Start-Sleep -Milliseconds 500
Invoke-TapText -Text '开始使用' | Out-Null
Start-Sleep -Seconds 3

if (Invoke-TapText -Text '高压') {
    Invoke-Adb -Arguments @('shell', 'input', 'text', '120') | Out-Null
}
if (Invoke-TapText -Text '低压') {
    Invoke-Adb -Arguments @('shell', 'input', 'text', '80') | Out-Null
}
Invoke-Adb -Arguments @('shell', 'input', 'keyevent', '4') | Out-Null   # 收键盘
Invoke-TapText -Text '保存记录' | Out-Null
Start-Sleep -Seconds 2
Save-Screenshot -Name '02-record'

Invoke-TapTab -Text '趋势' -X 540
Start-Sleep -Seconds 2
Save-Screenshot -Name '03-trend'

Invoke-TapTab -Text '我的' -X 900
Start-Sleep -Seconds 2
Save-Screenshot -Name '04-me'

Write-Host ''
Write-Host "冒烟完成，截图在 $OutDir" -ForegroundColor Green

if (-not $KeepRunning) {
    Write-Host '关闭模拟器…' -ForegroundColor Cyan
    & $adb -s $serial emu kill 2>$null | Out-Null
}
