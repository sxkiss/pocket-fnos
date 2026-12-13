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
# versionCode 铁律：必须显式传 VERSION_CODE！默认值只做兜底提醒，绝不静默使用
# 历史已发版本 vc90 (v0.4.67)，新包必须 > 90；2026-12-12 vc31 误发导致降级拒绝安装
if [ -z "$VERSION_CODE" ]; then
  echo "!! 必须显式传 VERSION_CODE（历史最高 vc90，新包须 > 90），禁止静默用提交数"
  VERSION_CODE="$(git rev-list --count HEAD 2>/dev/null)"
fi
echo "build-apk.sh: 口袋飞牛 version $VERSION_NAME ($VERSION_CODE)"

rm -rf "$O" && mkdir -p "$O/classes" "$O/dex" "$O/gen"
"$BT/aapt2" compile --dir app/res -o "$O/res.zip"
"$BT/aapt2" link -o "$O/base.apk" -I "$JAR" --manifest app/AndroidManifest.xml \
  --java "$O/gen" --version-code "$VERSION_CODE" --version-name "$VERSION_NAME" "$O/res.zip"
javac --release 11 -Xlint:-options -cp "$JAR" -d "$O/classes" \
  $(find app/src "$O/gen" -name '*.java')
"$BT/d8" --lib "$JAR" --min-api 26 --output "$O/dex" $(find "$O/classes" -name '*.class')

# 代码混淆（R8）：入口组件保留原名，其余类/方法/字段重命名，防止源码逻辑被反编译直接读出。
# 只混淆 dex，不碰 native 库与资源；失败则回退未混淆 dex，保证构建不中断。
R8="$HOME/android-sdk/cmdline-tools/latest/lib/r8.jar"
if [ -f "$R8" ]; then
  mkdir -p "$O/dex_obf"
  cat > "$O/proguard.cfg" <<'PROG'
-keep public class cn.sxkiss.pocketfnos.MainActivity { *; }
-keep public class cn.sxkiss.pocketfnos.AdminActivity { *; }
-keep public class cn.sxkiss.pocketfnos.FnosService { *; }
-keep public class cn.sxkiss.pocketfnos.UpdateProvider { *; }
-keepattributes *Annotation*, LineNumberTable, SourceFile, Signature
-dontoptimize
-dontshrink
PROG
  if java -cp "$R8" com.android.tools.r8.R8 --release --min-api 26 \
       --lib "$JAR" --pg-conf "$O/proguard.cfg" --output "$O/dex_obf" \
       $(find "$O/classes" -name '*.class') >/dev/null 2>&1 \
     && [ -s "$O/dex_obf/classes.dex" ]; then
    cp "$O/dex_obf/classes.dex" "$O/dex/classes.dex"
    echo "build-apk.sh: 代码已混淆（R8）"
  else
    echo "build-apk.sh: WARN 混淆失败，使用未混淆 dex"
  fi
fi

(cd "$O/dex" && zip -q -j ../base.apk classes.dex)

# native 运行时：QEMU 二进制与依赖库打包进 nativeLibraryDir
mkdir -p "$O/lib/arm64-v8a"

# v1.0.0：qemu-system-aarch64 全系统启动运行时（GRUB→内核→systemd）
# qemu 二进制 + 69 个依赖库统一改名 libqemu_*.so，打包进 nativeLibraryDir 可执行
QEMU_DIR="tools/qemu-bionic"
if [ -f "$QEMU_DIR/qemu_new" ]; then
  cp "$QEMU_DIR/qemu_new" "$O/lib/arm64-v8a/libqemu-system-aarch64.so"
  for f in "$QEMU_DIR"/lib_new/*.so; do
    [ -f "$f" ] && cp "$f" "$O/lib/arm64-v8a/$(basename "$f")"
  done
  # UEFI 固件（code 2MB 用 -bios 直接加载；vars 64MB 可写）
  [ -f "$QEMU_DIR/uefi_code.fd" ] && cp "$QEMU_DIR/uefi_code.fd" "$O/lib/arm64-v8a/libqemu_uefi_code.so"
  [ -f "$QEMU_DIR/uefi_vars.fd" ] && cp "$QEMU_DIR/uefi_vars.fd" "$O/lib/arm64-v8a/libqemu_uefi_vars.so"
  # 动态磁盘模板（192KB qcow2，首次复制成虚拟盘，按需分配不预占）
  #   libqemu_disk_template.so      → 系统盘 20G
  #   libqemu_disk_template_data.so → 数据盘 50G
  [ -f "$QEMU_DIR/disk-template.qcow2" ] && cp "$QEMU_DIR/disk-template.qcow2" "$O/lib/arm64-v8a/libqemu_disk_template.so"
  [ -f "$QEMU_DIR/disk-template-data.qcow2" ] && cp "$QEMU_DIR/disk-template-data.qcow2" "$O/lib/arm64-v8a/libqemu_disk_template_data.so"
  echo "build-apk.sh: qemu 运行时已打包（$(ls "$QEMU_DIR"/lib_new/*.so | wc -l) 个库 + 固件 + 磁盘模板）"
else
  echo "build-apk.sh: WARN 无 tools/qemu-bionic/qemu_new（QEMU 全系统启动不可用）"
fi

(cd "$O" && zip -q base.apk lib/arm64-v8a/* 2>/dev/null || true)

# 签名：固定 keystore（CI secret 注入 build/pocket-fnos.keystore）
"$BT/zipalign" -f 4 "$O/base.apk" "$O/aligned.apk"
KS=build/debug.keystore
KS_PASS=android
if [ -f build/pocket-fnos.keystore ]; then
  KS=build/pocket-fnos.keystore; KS_PASS="${KS_PASS_ENV:-pocketfnos2026}"
elif [ ! -f "$KS" ]; then
  keytool -genkeypair -keystore "$KS" -storepass android -keypass android -alias debug \
    -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Pocket fnOS debug" >/dev/null 2>&1
fi
"$BT/apksigner" sign --ks "$KS" --ks-pass "pass:$KS_PASS" --key-pass "pass:$KS_PASS" \
  --out "$O/pocket-fnos.apk" "$O/aligned.apk"
ls -l "$O/pocket-fnos.apk"
echo "build-apk.sh: done"
