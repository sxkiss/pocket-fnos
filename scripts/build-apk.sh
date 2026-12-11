#!/bin/bash
# 口袋飞牛 (Pocket fnOS) APK 构建 — 无 gradle，SDK 命令行工具直构
# 环境变量：ANDROID_HOME (SDK)、ANDROID_NDK (NDK 可选)、VERSION_NAME / VERSION_CODE
set -e
cd "$(dirname "$0")/.."
SDK="${ANDROID_HOME:-$HOME/android-sdk}"
BT="$SDK/build-tools/$(ls "$SDK/build-tools" | sort -V | tail -1)"
JAR="$SDK/platforms/android-36/android.jar"
O=build/apk

# 版本来自 git：名称=最近 tag，代码=提交数（只增不减，保证可覆盖安装）
[ -n "$VERSION_NAME" ] || VERSION_NAME="$(git describe --tags --match 'v[0-9]*' 2>/dev/null | sed 's/^v//')"
[ -n "$VERSION_NAME" ] || VERSION_NAME="0.1-test"
[ -n "$VERSION_CODE" ] || VERSION_CODE="$(git rev-list --count HEAD 2>/dev/null)"
[ -n "$VERSION_CODE" ] || VERSION_CODE=1
echo "build-apk.sh: 口袋飞牛 version $VERSION_NAME ($VERSION_CODE)"

rm -rf "$O" && mkdir -p "$O/classes" "$O/dex" "$O/gen"
"$BT/aapt2" compile --dir app/res -o "$O/res.zip"
"$BT/aapt2" link --debug-mode -o "$O/base.apk" -I "$JAR" --manifest app/AndroidManifest.xml \
  --java "$O/gen" --version-code "$VERSION_CODE" --version-name "$VERSION_NAME" "$O/res.zip"
javac --release 11 -Xlint:-options -cp "$JAR" -d "$O/classes" \
  $(find app/src "$O/gen" -name '*.java')
"$BT/d8" --lib "$JAR" --min-api 26 --output "$O/dex" $(find "$O/classes" -name '*.class')
(cd "$O/dex" && zip -q -j ../base.apk classes.dex)

# native 运行时：proot（打包为 libproot.so 才会被 APP 解包到 nativeLibraryDir）
mkdir -p "$O/lib/arm64-v8a"
PROOT_SRC="tools/proot-arm64/usr/bin/proot"
if [ -f "$PROOT_SRC" ]; then
  cp "$PROOT_SRC" "$O/lib/arm64-v8a/libproot.so"
else
  echo "build-apk.sh: WARN 无 proot 二进制（tools/proot-arm64），APP 无法启动系统"
fi

# fwprep 第一版：shell 脚本（打包为 libfwprep.sh 资产）
if [ -f rootfs/fwprep-fnos.sh ]; then
  mkdir -p "$O/assets"
  cp rootfs/fwprep-fnos.sh "$O/assets/"
  (cd "$O" && zip -q base.apk assets/fwprep-fnos.sh)
  # FnosService 读 nativeLibraryDir，改成 zip 进 lib 一起带走
  cp rootfs/fwprep-fnos.sh "$O/lib/arm64-v8a/libfwprep.sh"
  (cd "$O" && zip -q base.apk lib/arm64-v8a/libfwprep.sh)
fi
# 7zz arm64 静态版（fwprep 抽取 ISO 用，APP assets）
if [ -f app/assets/7zz ]; then
  mkdir -p "$O/assets"
  cp app/assets/7zz "$O/assets/"
  (cd "$O" && zip -q base.apk assets/7zz)
else
  echo "build-apk.sh: no app/assets/7zz: fwprep 无法抽取 ISO"
fi
# rootfs 启动脚本（proot 内执行的 /start-fnos.sh）
if [ -f rootfs/start-fnos.sh ]; then
  cp rootfs/start-fnos.sh "$O/lib/arm64-v8a/libstart-fnos.sh"
  (cd "$O" && zip -q base.apk lib/arm64-v8a/libstart-fnos.sh)
fi

(cd "$O" && zip -q base.apk lib/arm64-v8a/* 2>/dev/null || true)

# 签名：固定 keystore（CI secret 注入 build/debug.keystore；本地构建用临时 key）
"$BT/zipalign" -f 4 "$O/base.apk" "$O/aligned.apk"
KS=build/debug.keystore
KS_PASS=android
if [ -f build/pocket-fnos.keystore ]; then
  KS=build/pocket-fnos.keystore; KS_PASS=pocketfnos2026
elif [ ! -f "$KS" ]; then
  keytool -genkeypair -keystore "$KS" -storepass android -keypass android -alias debug \
    -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Pocket fnOS debug" >/dev/null 2>&1
fi
"$BT/apksigner" sign --ks "$KS" --ks-pass "pass:$KS_PASS" --key-pass "pass:$KS_PASS" \
  --out "$O/pocket-fnos.apk" "$O/aligned.apk"
ls -l "$O/pocket-fnos.apk"
echo "build-apk.sh: done"
