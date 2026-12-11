# 架构草案

## 核心设计

客户系统 fnOS 是 Linux（Debian 基座 + 飞牛定制），宿主 Android 也是 Linux 内核，**内核同构**，
不需要 syscall 翻译层。需要的只是：用户态隔离（proot）或硬件虚拟化（KVM）+ APP 壳。

## 路径 A：proot（第一期）

```
[Android APP]
  ├─ assets: fwprep-fnos 脚本 + 7zz
  ├─ JNI/服务: 启动 proot 进程（APP UID 沙箱内，前台服务保活）
  │    proot -0 -R rootfs/ -b /proc -b /dev -b /sys /start-fnos.sh
  ├─ 网络: fnOS 服务绑定 lo:8000 → APP 内 WebView 加载管理页
  └─ 生命周期: 切后台保活 / 强停即全停
```

限制：systemd 依赖真内核（cgroup/mount ns 受限），用最小启动集替代；
Docker 需要 runc+cgroup，proot 下不可用 → 明确降级。

## 路径 B：KVM（第二期，机型白名单）

```
qemu-system-aarch64 -M virt -cpu host -enable-kvm \
  -drive file=fnos_armsr.iso (UEFI) \
  -netdev 桥接 APP 的 tun
```

Android 13+ 允许 APP 持有 /dev/kvm 的机型集合待调研（research/kvm-devices.md）。

## fnOS 镜像要点

- 机型镜像 img.gz：按 SOC 定制（bcm27xx/cm3588 等 rk3588 板）
- armsr ISO：UEFI 通用（ARM SystemReady），proot 抽 rootfs / KVM 直跑都用它最合适
- ISO 内 trimfs.tgz（~2GB）= 完整 rootfs 压缩包，解压 ~5.8GB
