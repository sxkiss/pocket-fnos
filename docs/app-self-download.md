# APP 自下载安装运行飞牛系统 —— 设计文档

需求（boss 2026-12-11）：APP 自己完成「下载 fnOS → 安装 → 运行」，用户只需点按钮（检查设备→下载固件→准备→启动）。

## 全流程

```
1. 设备检查   arm64 + LSE / Linux 内核版本 / 内存 / 存储
2. 下载固件   fnnas 官方下载页 → 抓签名 CDN 直链 → 分块断点续传下载 ISO (~3.2GB)
3. 安装准备   fwprep-fnos: ISO → 抽 trimfs.tgz → 解包 rootfs → proot 预处理（绑定挂载表、禁用真内核依赖服务）
4. 运行       proot 启动 fnOS 用户态 + 端口转发 → APP 内 WebView 打开 fnOS Web 管理
```

## 1. 下载器（FirmwareDownload.java）

CDN 签名机制（2026-12-11 抓包实测）：
- 直链裸访问 403：`https://iso.liveupdate.fnnas.com/...iso`
- 页面点击「直接下载」→ 公测声明弹窗「确定，继续下载」→ 生成带签名的 URL：
  `...iso?sign=<32位hex>&t=<unix秒>`（HTTP 206 支持断点续传）
- APP 实现：内嵌 WebView 打开 fnnas.com/download-arm，JS 注入拦截「直接下载」点击后的
  网络请求，抓 `sign` URL 交给原生下载器（WorkManager + Range 分块 + CRC/MD5 校验）
- 签名有时效 → 下载中断后重新抓签名续传（Range 头带 offset）

机型选择：默认 armsr（UEFI 通用，rootfs 与机型无关，proot 路线不需要机型 dtb）；
后续 KVM 路线同样用 armsr ISO。可选下载指定机型 img（同一签名机制）。

## 2. 安装准备（fwprep-fnos，Go）

输入：fnos_*.iso；输出：可 proot 的 rootfs 目录
1. ISO9660 解析（纯 Go，不依赖 mount）→ 抽出 /trimfs.tgz（~2GB）
2. 解包 trimfs.tgz → rootfs/（~5.8GB，trimfs_size=5854853120）
3. proot 预处理：
   - 生成绑定挂载表：/proc /sys /dev（proot -b 参数）
   - 禁用依赖真内核的服务（写 marker 到 /etc/systemd 禁用列表）：
     * 全部内核模块依赖（zfs、nas 驱动、raid）→ KVM 路线才可用
     * systemd → 用 --systemd-callback 或降级 supervisor 启动关键服务
     * 保留：smbd/nmbd（用户态）、Web 服务（fnOS 管理页）、PostgreSQL、dockerd（评估 rootless）
4. 首启配置：跳过安装向导（trimfs.conf 的 trimfs_version 注入）、注入默认密码/SSH 开关

体积预估：APP 私有目录 ~9GB（ISO 3.2 + rootfs 5.8），可下载完即删 ISO。

## 3. 运行（APP 壳）

APP 壳架构：
- JNI 启动 proot（arm64 静态二进制打包进 lib/arm64/）
- 进程管理：切换后台保活 / 强停即全停
- 网络：fnOS 服务绑定 lo:5666 → APP WebView 加载 http://127.0.0.1:5666
- SMB/WebDAV 对外暴露：端口转发到 Android 网络接口（局域网访问）

