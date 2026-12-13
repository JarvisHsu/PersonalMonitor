# 本地一键校验（Windows）：静态检查 → 单元测试 → 打包。
# 用法：powershell -ExecutionPolicy Bypass -File scripts\verify.ps1
$ErrorActionPreference = 'Stop'
Set-Location (Join-Path $PSScriptRoot '..')

function Invoke-Step {
    param([string]$Name, [string[]]$Arguments)
    Write-Host "==> $Name" -ForegroundColor Cyan
    & .\gradlew.bat @Arguments --console=plain
    if ($LASTEXITCODE -ne 0) {
        Write-Host "失败：$Name" -ForegroundColor Red
        exit $LASTEXITCODE
    }
}

Invoke-Step 'ktlintCheck' @(':app:ktlintCheck')
Invoke-Step 'testDebugUnitTest' @(':app:testDebugUnitTest')
Invoke-Step 'assembleDebug' @(':app:assembleDebug')

Write-Host ''
Write-Host '全部通过。APK:' -ForegroundColor Green
Get-ChildItem 'app\build\outputs\apk\debug\*.apk' | ForEach-Object { $_.FullName }
