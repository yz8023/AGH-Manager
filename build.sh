#!/usr/bin/env bash
# AGH 管理器 —— 本地一键构建（不需要 Android Studio）
#
#   ./build.sh            # 出 debug 包
#   ./build.sh release    # 出 release 包（R8 瘦身，需要更多内存）
#
# 首次运行会自动下载约 1.5GB 的东西（JDK 21 / Android SDK / Gradle 9.4.1 / 依赖库），
# 全部放在 $AGH_BUILD_CACHE（默认 ~/.cache/agh-build），不会污染项目目录。
set -euo pipefail

CACHE="${AGH_BUILD_CACHE:-$HOME/.cache/agh-build}"
SDK="$CACHE/android-sdk"
JDKDIR="$CACHE/jdk21"
GRADLE="$CACHE/gradle-9.4.1"
mkdir -p "$CACHE"

# 1) JDK 21 —— Kotlin 2.4 和 AGP 9 都要求 21 起步
if [ ! -x "$JDKDIR/bin/javac" ]; then
  echo "==> 下载 JDK 21"
  mkdir -p "$JDKDIR"
  curl -sSL -o "$CACHE/jdk21.tar.gz" \
    "https://api.adoptium.net/v3/binary/latest/21/ga/linux/x64/jdk/hotspot/normal/eclipse"
  tar xzf "$CACHE/jdk21.tar.gz" -C "$JDKDIR" --strip-components=1
  rm -f "$CACHE/jdk21.tar.gz"
fi
export JAVA_HOME="$JDKDIR"

# 2) Android SDK —— platform 37 + build-tools 37
if [ ! -d "$SDK/build-tools/37.0.0" ]; then
  echo "==> 下载 Android cmdline-tools"
  mkdir -p "$CACHE/cmdline-tools"
  curl -sSL -o "$CACHE/ct.zip" \
    https://dl.google.com/android/repository/commandlinetools-linux-13114758_latest.zip
  unzip -qo "$CACHE/ct.zip" -d "$CACHE/cmdline-tools"
  rm -f "$CACHE/ct.zip"
  echo "==> 安装 platforms;android-37.0 + build-tools;37.0.0"
  # 关掉 pipefail：sdkmanager 读完就退，前面的 yes 会被 SIGPIPE 干掉（141），
  # 开着 pipefail 会把整条流水线判成失败，明明 SDK 已经装好了也报错退出。
  set +o pipefail
  yes 2>/dev/null | "$CACHE/cmdline-tools/cmdline-tools/bin/sdkmanager" --sdk_root="$SDK" \
        "platforms;android-37.0" "build-tools;37.0.0" "platform-tools" >/dev/null
  set -o pipefail
fi
export ANDROID_HOME="$SDK"
export ANDROID_SDK_ROOT="$SDK"

# 3) Gradle —— AGP 9.2.1 的硬性下限就是 9.4.1
if [ ! -x "$GRADLE/bin/gradle" ]; then
  echo "==> 下载 Gradle 9.4.1"
  curl -sSL -o "$CACHE/g.zip" https://services.gradle.org/distributions/gradle-9.4.1-bin.zip
  unzip -q "$CACHE/g.zip" -d "$CACHE"
  rm -f "$CACHE/g.zip"
fi

# 4) 构建
export GRADLE_USER_HOME="$CACHE/gradle-home"
cd "$(dirname "$0")"

# --max-workers=1 是为了在 2GB 内存的机器上不被 OOM kill；
# 你自己的机器内存够的话可以去掉它，会快很多。
case "${1:-debug}" in
  release|Release|r) TASK="assembleRelease" ;;
  *) TASK="assembleDebug" ;;
esac
echo "==> $TASK"
# 注意别加 ":" 前缀：任务名前面带冒号 gradle 只会在根项目里找，
# 而 assembleRelease 定义在 :app 子项目上，加了必然报 "task not found"。
exec "$GRADLE/bin/gradle" --no-daemon --max-workers=1 "$TASK" --console=plain
