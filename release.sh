#!/usr/bin/env bash
# 一键出可安装的 release 包：下载工具链 -> 构建 -> 用仓库内 keystore 签名
set -euo pipefail
cd "$(dirname "$0")"

CACHE="${AGH_BUILD_CACHE:-$HOME/.cache/agh-build}"
ROOT="$(cd "$(dirname "$0")" && pwd)"

# 签名密钥按这个顺序找：环境变量 > 仓库内 keystore/ > 仓库外上一级 keystore/
# 仓库里不带密钥（.gitignore 已排除 *.keystore / *.jks），自己生成一个即可。
if [ -n "${AGH_KEYSTORE:-}" ]; then
  KS="$AGH_KEYSTORE"
elif [ -f "$ROOT/keystore/agh-release.keystore" ]; then
  KS="$ROOT/keystore/agh-release.keystore"
else
  KS="$(cd "$ROOT/.." && pwd)/keystore/agh-release.keystore"
fi

if [ ! -f "$KS" ]; then
  echo "缺少签名密钥: $KS"
  echo
  echo "仓库里不附带签名密钥。自己生成一个（只做一次，之后一直用它）："
  echo
  echo "  mkdir -p keystore"
  echo "  keytool -genkeypair -v -keystore keystore/agh-release.keystore \\"
  echo "      -alias agh -keyalg RSA -keysize 2048 -validity 10000 \\"
  echo "      -storepass aghmanager -keypass aghmanager \\"
  echo '      -dname "CN=AGH Manager, OU=Dev, O=AGH, L=, S=, C=CN"'
  echo
  echo "想用别的路径/口令就设环境变量：AGH_KEYSTORE=/path/to.keystore"
  exit 1
fi

bash build.sh release

VER=$(grep -oP 'versionName = "\K[^"]+' app/build.gradle.kts)
OUT="$ROOT/apk/AGH-Manager-v${VER}.apk"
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
