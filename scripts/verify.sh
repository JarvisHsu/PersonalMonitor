#!/usr/bin/env bash
# 本地一键校验：静态检查 → 单元测试 → 打包。CI 跑的也是这三步。
set -euo pipefail
cd "$(dirname "$0")/.."

echo "==> ktlintCheck"
./gradlew ktlintCheck --console=plain

echo "==> testDebugUnitTest"
./gradlew testDebugUnitTest --console=plain

echo "==> assembleDebug"
./gradlew assembleDebug --console=plain

echo
echo "全部通过。APK:"
ls -1 app/build/outputs/apk/debug/*.apk
