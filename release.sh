#!/usr/bin/env bash
# 一键出可安装的 release 包：下载工具链 -> 构建 -> 用仓库内 keystore 签名
set -euo pipefail
cd "$(dirname "$0")"

CACHE="${AGH_BUILD_CACHE:-$HOME/.cache/agh-build}"
KS="$(cd .. && pwd)/keystore/agh-release.keystore"

[ -f "$KS" ] || { echo "缺少签名密钥: $KS"; exit 1; }

bash build.sh release

VER=$(grep -oP 'versionName = "\K[^"]+' app/build.gradle.kts)
OUT="$(cd .. && pwd)/apk/AGH-Manager-v${VER}.apk"
UNSIGNED=app/build/outputs/apk/release/app-release-unsigned.apk

rm -f "$OUT" "$OUT.idsig"
"$CACHE"/android-sdk/build-tools/37.0.0/zipalign -f -p 4 "$UNSIGNED" "$OUT"
"$CACHE"/android-sdk/build-tools/37.0.0/apksigner sign \
  --ks "$KS" --ks-key-alias agh \
  --ks-pass pass:aghmanager --key-pass pass:aghmanager "$OUT"
"$CACHE"/android-sdk/build-tools/37.0.0/apksigner verify "$OUT"

echo "=============================================="
echo "  产物: $OUT"
echo "  $(stat -c%s "$OUT") 字节"
sha256sum "$OUT"
echo "=============================================="
