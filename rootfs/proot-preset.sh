#!/bin/bash
# 口袋飞牛 - fnOS rootfs proot 预处理（宿主=安卓 arm64，无 root）
# 用法: proot-preset.sh <rootfs目录>
ROOT="${1:-.}"
[ -d "$ROOT/usr/trim" ] || { echo "不是 fnOS rootfs"; exit 1; }

# 1) 禁用依赖真内核的服务（zfs/raid/nic 虚拟化等）
DISABLED=(
  zfs-import zfs-mount zfs-share zfs-zed zfs-volumes
  docker containerd ctdb          # dockerd 需 cgroup/overlay 真内核
  ModemManager NetworkManager     # 网卡管理走 Android 宿主
  systemd-modules-load systemd-udevd systemd-udevd-control.socket systemd-udevd-kernel.socket
  trim_nic_name_consistency       # 物理网卡探测
)
for s in "${DISABLED[@]}"; do
  find "$ROOT/etc/systemd" -name "$s.service*" -o -name "$s.socket" 2>/dev/null \
    | while read f; do ln -sf /dev/null "$ROOT/etc/systemd/system/$(basename $f).disabled" 2>/dev/null; done
  ln -sf /dev/null "$ROOT/etc/systemd/system/$s.service" 2>/dev/null
done

# 2) DNS 用 Android 宿主转发（proot 共享宿主 /etc/resolv.conf 不方便，直接写死）
mkdir -p "$ROOT/run"
printf 'nameserver 8.8.8.8\nnameserver 223.5.5.5\n' > "$ROOT/etc/resolv.conf"

# 3) 标记口袋飞牛运行模式（fnOS 服务探测用）
mkdir -p "$ROOT/etc/trim"
echo "POCKET_FNOS=1" > "$ROOT/etc/trim/pocket_mode.conf"
echo "proot 预处理完成: $ROOT"
