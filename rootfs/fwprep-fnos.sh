#!/bin/bash
# 口袋飞牛 fwprep 等价流程（第一版 shell）：
# 输入 fnOS ISO → 抽 trimfs.tgz → 解包 rootfs → proot 预处理
# 用法: sh fwprep-fnos.sh <iso路径> <输出目录(filesDir)>
set -e
ISO="$1"; OUT="$2"
[ -f "$ISO" ] || { echo "ISO 不存在"; exit 1; }
[ -d "$OUT" ] || mkdir -p "$OUT"

ROOTFS="$OUT/rootfs"
if [ -d "$ROOTFS/usr/trim" ]; then
  echo "rootfs 已就绪，跳过安装"
  exit 0
fi

echo "[1/4] 抽取 trimfs.tgz..."
# 7zz 打包在 rootfs 里（fnOS 自带），但这里在宿主 proot 外跑——用 Android 上可用的 unzip 等价。
# ISO9660 抽取：优先 7zz（APK assets 里没有则退回 busybox 不支持 → 提示装 7zz 到 APP files）
SEVENZZ="$OUT/7zz"
if [ ! -x "$SEVENZZ" ]; then
  echo "需要 7zz 二进制（APK assets 应带 assets/7zz），回退：尝试 unzip/loop 提取"
fi
if [ -x "$SEVENZZ" ]; then
  "$SEVENZZ" x -y -o"$OUT/iso_extract" "$ISO" trimfs.tgz
else
  # 兜底：dd + isoinfo 不在 Android；这里简单报错等第二版 Go 实现
  echo "ERROR: 请把 7zz 放到 $SEVENZZ（7-Zip 静态 arm64 版）"
  exit 2
fi

echo "[2/4] 解包 rootfs (~5.8GB，耐心等)..."
mkdir -p "$ROOTFS"
tar -xzf "$OUT/iso_extract/trimfs.tgz" -C "$ROOTFS" \
  --exclude='./proc/*' --exclude='./sys/*' --exclude='./dev/*'
rm -rf "$OUT/iso_extract"

echo "[3/4] proot 预处理（禁真内核依赖服务）..."
for s in zfs-import zfs-mount zfs-share zfs-zed zfs-volumes docker containerd ctdb \
         ModemManager NetworkManager systemd-modules-load systemd-udevd \
         systemd-udevd-control.socket systemd-udevd-kernel.socket trim_nic_name_consistency; do
  find "$ROOTFS/etc/systemd" -name "$s.service*" 2>/dev/null | while read f; do
    ln -sf /dev/null "$ROOTFS/etc/systemd/system/$(basename "$f").disabled" 2>/dev/null
  done
done
printf 'nameserver 8.8.8.8\nnameserver 223.5.5.5\n' > "$ROOTFS/etc/resolv.conf"
mkdir -p "$ROOTFS/etc/trim"
echo "POCKET_FNOS=1" > "$ROOTFS/etc/trim/pocket_mode.conf"

echo "[4/4] 注入启动脚本..."
cp "$OUT/../libstart-fnos.sh" "$ROOTFS/start-fnos.sh" 2>/dev/null || true
chmod +x "$ROOTFS/start-fnos.sh" 2>/dev/null || true

echo "fwprep 完成: $ROOTFS"
