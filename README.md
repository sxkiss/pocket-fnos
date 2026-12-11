# 口袋飞牛 (Pocket fnOS)

在安卓设备上以普通 APP 的方式运行飞牛 fnOS（ARM 版）。

## 目标

- 普通安卓 APP，无需 root、无需刷机
- 在手机/平板的 arm64 CPU 上运行飞牛 fnOS ARM 系统（https://fnnas.com/download-arm）
- 保留 fnOS 的 NAS 核心能力：SMB/WebDAV 文件服务、Docker（评估）、相册备份

## 技术路线


## 两条候选路径

1. **proot 路线（首选验证）**：从 fnOS ARM 镜像抽取 rootfs，安卓 APP 内嵌 Termux 运行时
   + proot 挂载 rootfs + 端口转发 → 手机浏览器访问 fnOS Web 管理。
   - 优点：无 root、实现快、进程/生命周期由 APP 沙箱管理
   - 限制：无真内核 → Docker/systemd 部分 NAS 功能降级
2. **KVM 路线（进阶）**：安卓 13+ 部分机型开放 `/dev/kvm`（如 Pixel/部分骁龙平台），
   qemu-system-aarch64 直跑 fnOS armsr ISO（UEFI 通用镜像）。
   - 优点：真内核，功能完整
   - 限制：机型受限，性能损耗 10-30%

## 仓库结构（规划）

```
app/          安卓 APP（Java 壳：三步流 UI + 前台服务 + WebView）
rootfs/       fnOS rootfs 抽取与预处理脚本
scripts/      构建/打包/部署脚本
research/     镜像分析、可行性验证记录
docs/         架构文档
```

## 参考资源

- fnOS ARM 下载页：https://fnnas.com/download-arm
- 通用镜像（armsr/UEFI）：`fnos_Mainland-PE_arm_1.2.1011_armsr_3133.iso`

## 当前进度（2026-12-11）

- [x] fnOS armsr ISO 3.2GB 下载（CDN 签名直链已破解，支持断点续传）
- [x] trimfs.tgz 抽取 + rootfs 解包（5.6GB，Debian 12.12 基座）
- [x] rootfs 分析：自编译内核 6.18.18-trim、271 个 systemd 单元、dockerd、samba、PostgreSQL 15、nginx Web(:8000)
- [x] arm64 proot 运行时（静态二进制）
- [x] proot 预处理脚本 + 最小启动集脚本
- [ ] 安卓 APP 壳（SetupActivity 三步流 + WebView）
- [ ] 真机 proot 启动验证
