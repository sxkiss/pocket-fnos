<div align="center">

# 🐮 口袋飞牛 · Pocket fnOS

**在安卓手机上运行完整的飞牛 fnOS，无需 root**

[![Platform](https://img.shields.io/badge/platform-Android%2010%2B-green.svg)](https://github.com/sxkiss/pocket-fnos/releases)
[![Arch](https://img.shields.io/badge/arch-arm64-blue.svg)](https://github.com/sxkiss/pocket-fnos/releases)
[![Release](https://img.shields.io/github/v/release/sxkiss/pocket-fnos?color=orange)](https://github.com/sxkiss/pocket-fnos/releases)
[![License](https://img.shields.io/badge/license-MIT-green.svg)](LICENSE)

[下载 APK](#-下载安装) • [使用方法](#-使用) • [技术路线](#技术路线) • [English](README_EN.md)

</div>

---

> ## ⚠️ 免责声明
>
> **本项目仅供学习交流使用。**
> 飞牛 fnOS 及相关商标归其原作者所有，本项目与飞牛官方无任何关联。
> 请遵守相关法律法规，合法合规使用。

---

## 📝 简介

口袋飞牛把飞牛 NAS 装进你的手机——通过内嵌的 ARM 虚拟机完整运行飞牛 fnOS 系统，手机秒变随身 NAS。

- 🎯 **完整系统**：真内核 + systemd，飞牛全套服务原生自启，不是套壳
- 🔒 **无需 root**：普通 APP 权限即可运行，数据存于 APP 私有空间
- 💾 **双盘设计**：系统盘 / 数据盘分离，重置系统不丢数据
- ⚙️ **随需配置**：CPU、内存、端口映射均可 APP 内调整
- 🌐 **局域网可达**：同一 WiFi 下任何设备都能访问手机里的飞牛

## ✨ 功能特性

| 功能 | 说明 |
|------|------|
| 一键安装 | APP 自动应答安装器，全自动完成系统安装 |
| 资源配置 | 内存 / CPU 滑杆调节，带推荐值 |
| 端口映射 | 自定义端口转发，飞牛内任何服务都能对外暴露 |
| Web 管理 | 内置 WebView 管理页，或局域网浏览器访问 |
| 断点续传 | 系统镜像下载支持断点续传 |

## 📲 下载安装

前往 [Releases 页面](https://github.com/sxkiss/pocket-fnos/releases) 下载最新 APK。

**安装要求**：arm64 设备 · Android 10 及以上 · 建议内存 6GB+ · 存储空间 9GB+

## 🚀 使用

1. 安装 APP，打开后自动完成兼容性检测
2. 下载飞牛系统镜像（约 1.2GB，支持断点续传）
3. 点击「启动飞牛」，首次自动安装系统（请耐心等待）
4. 打开飞牛管理页，创建管理员账号即可使用

## 🔧 技术路线

QEMU 全系统虚拟化，非容器、非套壳：

```
qemu-system-aarch64 (bionic 重编) → UEFI → GRUB → 内核 → systemd → fnOS
```

- 从 ISO 提取内核/initrd 直接引导文本安装器，绕过图形安装依赖
- QEMU 用户态 NAT + 端口映射实现局域网访问
- R8 混淆发布，签名证书固定保证可覆盖升级

## 📱 界面预览

<div align="center">

**APP 主界面 —— 全流程完成，飞牛运行中**

<img src="docs/images/preview-app.jpg" width="280" alt="APP 主界面">

**飞牛系统内部 —— 设备信息页**

<img src="docs/images/preview-fnos.jpg" width="280" alt="飞牛设备信息">

</div>

## ☕ 赞赏

如果这个项目对你有帮助，欢迎请作者喝杯咖啡~

<div align="center">
<img src="docs/images/donate.png" width="320" alt="赞赏码">
</div>

## 📄 License

[MIT](LICENSE)
