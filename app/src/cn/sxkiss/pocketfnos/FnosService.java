package cn.sxkiss.pocketfnos;

import android.content.Context;
import android.content.Intent;
import android.app.Service;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.os.IBinder;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.util.List;

/** fnOS 运行服务：前台保活，QEMU 虚拟机运行系统，强停即全停 */
public class FnosService extends Service {
    private static final String CHANNEL = "fnos";
    private FloatBall floatBall;
    static void start(Context ctx) {
        ctx.startForegroundService(new Intent(ctx, FnosService.class));
    }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public void onCreate() {
        super.onCreate();
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (android.os.Build.VERSION.SDK_INT >= 26)
            nm.createNotificationChannel(new NotificationChannel(CHANNEL, "飞牛系统",
                    NotificationManager.IMPORTANCE_LOW));
        Notification n = new Notification.Builder(this, CHANNEL)
                .setContentTitle("口袋飞牛运行中")
                .setContentText("fnOS 服务: 127.0.0.1:5666")
                .setSmallIcon(android.R.drawable.stat_notify_sync)
                .build();
        startForeground(1, n);
        // 灵动岛式悬浮球：可视化保活锚点，可拖动，默认左侧
        floatBall = new FloatBall(this);
        floatBall.show();
        // 启动流程会阻塞，必须在后台线程执行
        new Thread(this::boot, "fnos-boot").start();
    }

    private void boot() {
        if (floatBall != null) floatBall.updateStatus("飞牛启动中…");
        bootQemu();
    }

    /**
     * 写 libslirp 读取的 resolv.conf。
     *
     * 背景：guest 发往 vnameserver（DHCP 下发的 DNS）的 53 包会被 libslirp 截获，
     * 不按目标地址转发，而是用 get_dns_addr() 从本文件读到的 DNS 再转发出去
     * （libslirp socket.c sotranslate_out4）。内置库的路径已打补丁指向
     * /data/data/<pkg>/dns/resolv.conf，所以这里必须把真实可用的 DNS 写进去，
     * 否则 get_dns_addr 返回 -1 → EPERM → DNS 包全部丢弃 → 飞牛系统整体没网。
     */
    private void writeResolvConf(File filesDir) {
        StringBuilder sb = new StringBuilder();
        sb.append("# 口袋飞牛：libslirp 读取的上游 DNS\n");
        String primary = VmConfig.dns(this);
        sb.append("nameserver ").append(primary).append('\n');
        // 备用：国内外各一，主用用户选择
        String backup = "223.5.5.5".equals(primary) ? "119.29.29.29" : "223.5.5.5";
        sb.append("nameserver ").append(backup).append('\n');
        byte[] content = sb.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);

        // 补丁写死的路径是 /data/data/<pkg>/dns/resolv.conf。
        // 不同设备/多用户环境下 getFilesDir() 可能是 /data/user/0/<pkg>/files，
        // 所以按 /data/data/<pkg> 和 getFilesDir().getParent() 两个候选都写一份，
        // 保证补丁路径一定存在（两份内容相同，无副作用）。
        String pkg = getPackageName();
        java.util.LinkedHashSet<File> targets = new java.util.LinkedHashSet<>();
        targets.add(new File("/data/data/" + pkg + "/dns"));
        File parent = filesDir.getParentFile();
        if (parent != null) targets.add(new File(parent, "dns"));

        boolean anyOk = false;
        for (File dnsDir : targets) {
            try {
                if (!dnsDir.exists() && !dnsDir.mkdirs()) {
                    log("resolv.conf 目录创建失败: " + dnsDir);
                    continue;
                }
                File rc = new File(dnsDir, "resolv.conf");
                java.nio.file.Files.write(rc.toPath(), content);
                // 立刻回读校验，确认真的可读（slirp 用 fopen 读，权限必须允许）
                String back = new String(java.nio.file.Files.readAllBytes(rc.toPath()),
                        java.nio.charset.StandardCharsets.UTF_8);
                boolean ok = back.contains(primary) && rc.canRead();
                log("resolv.conf 写入" + (ok ? "成功" : "后校验失败") + ": " + rc.getAbsolutePath()
                        + " (" + back.replace("\n", " | ") + ")");
                anyOk |= ok;
            } catch (Throwable t) {
                log("写 resolv.conf 失败(" + dnsDir + "): " + t.getMessage());
            }
        }
        if (!anyOk) log("⚠️ resolv.conf 全部写入失败，飞牛系统内 DNS 可能不可用");
    }

    /**
     * QEMU 全系统启动。
     * 首次：准备固件与虚拟磁盘，进入安装程序；
     * 之后：从磁盘启动系统。
     */
    private void bootQemu() {
        try {
            File filesDir = getFilesDir();
            File nld = new File(getApplicationInfo().nativeLibraryDir);
            File vm = QemuLauncher.vmDir(filesDir);

            // 0-a) 写 resolv.conf 给 libslirp 读。
            // 内置 libslirp 的 resolv.conf 路径已打补丁指向 /data/data/<pkg>/dns/resolv.conf，
            // 因为 guest 发往 vnameserver 的 53 包会被 slirp 截获、用它读到的 DNS 去转发
            // （libslirp socket.c: sotranslate_out4）。读不到就 EPERM 丢包 → 整个系统没网。
            writeResolvConf(filesDir);

            // 0) QEMU 数据文件（rom/keymaps）：assets/qemu-share → filesDir/qemu/share
            deployQemuShare(filesDir);

            // 1) UEFI 固件：从 nativeLibraryDir 的 libqemu_uefi_code.so / libqemu_uefi_vars.so 复制
            File code = new File(vm, "code.fd");
            File vars = new File(vm, "vars.fd");
            if (!code.isFile()) {
                copyNative(nld, "libqemu_uefi_code.so", code);
                log("UEFI code.fd 就位 " + code.length());
            }
            if (!vars.isFile()) {
                copyNative(nld, "libqemu_uefi_vars.so", vars);
                log("UEFI vars.fd 就位 " + vars.length());
            }
            if (!code.isFile() || !vars.isFile()) {
                log("UEFI 固件缺失，无法启动 QEMU");
                return;
            }

            // 2) 虚拟磁盘：系统盘与数据盘分离
            //    system.qcow2 = 系统盘（重置时删除重建）
            //    data.qcow2   = 数据盘（重置时保留，用户数据不丢）
            //    都是 qcow2 动态盘，模板 192KB 随 APK 打包，按需分配不预占。
            File sys = QemuLauncher.systemDisk(filesDir);
            File data = QemuLauncher.dataDisk(filesDir);
            // 旧版单盘迁移为系统盘
            File legacy = new File(vm, "disk.qcow2");
            if (!sys.exists() && legacy.isFile()) {
                if (legacy.renameTo(sys)) log("旧版磁盘已迁移为系统盘");
                else log("旧版磁盘迁移失败");
            }
            if (!sys.exists()) {
                copyNative(nld, "libqemu_disk_template.so", sys);
                if (!sys.isFile()) { log("qcow2 模板缺失，无法创建系统盘"); return; }
                log("系统盘已创建（" + QemuLauncher.SYSTEM_GB + "G 虚拟，按需分配）");
            }
            if (!data.exists()) {
                copyNative(nld, "libqemu_disk_template_data.so", data);
                if (data.isFile()) log("数据盘已创建（" + QemuLauncher.DATA_GB + "G 虚拟，按需分配）");
            }

            boolean installed = QemuLauncher.isInstalled(filesDir);
            boolean installMode = !installed;
            if (installMode) {
                // ISO 保持原位置（filesDir/fnos.iso），绝不移动——移动会导致下载检测失效、重复下载
                File iso = new File(filesDir, "fnos.iso");
                if (!iso.isFile()) iso = new File(vm, "fnos.iso");  // 兼容旧版
                if (!iso.isFile()) {
                    log("未安装且缺少 fnos.iso，请先在 APP 内完成下载");
                    return;
                }
                log("进入安装模式：ISO 引导 → GRUB → 飞牛安装程序（" + iso.length() / 1024 / 1024 + "MB）");
                // 从 ISO 提取文本版内核/initrd（install.a64/ 下的非 gtk 版）：
                // 直接 -kernel/-initrd 引导，绕过 GRUB 的 Graphical Install（需 X 图形，手机必失败）
                File k = new File(vm, "vmlinuz");
                File r = new File(vm, "initrd.gz");
                if (!k.isFile() || !r.isFile()) {
                    try (java.io.FileInputStream fis = new java.io.FileInputStream(iso)) {
                        Iso9660 isoReader = new Iso9660(fis);
                        log("从 ISO 提取内核/initrd…");
                        isoReader.extract("install.a64/vmlinuz", k);
                        isoReader.extract("install.a64/initrd.gz", r);
                        log("提取完成: vmlinuz=" + k.length() / 1024 / 1024 + "MB, initrd="
                                + r.length() / 1024 / 1024 + "MB");
                    } catch (Throwable t) {
                        log("ISO 提取失败（将回退 GRUB 引导）: " + t.getMessage());
                    }
                }
            } else {
                log("系统已安装，从磁盘启动：GRUB → 内核 → systemd");
            }

            // 3) 组装命令：CPU/内存取手机实际硬件（VM 与手机共享，不能占满，留余量给宿主 Android）
            int[] hw = deviceResources();
            List<String> cmd = QemuLauncher.buildCmd(this, filesDir, nld, installMode, hw[0], hw[1]);
            log("QEMU 启动（宿主 " + hw[1] + "核 / 分配 " + hw[0] + "MB）: " + String.join(" ", cmd));

            ProcessBuilder pb = new ProcessBuilder(cmd);
            pb.redirectErrorStream(true);
            // RUNPATH=$ORIGIN 已指向 nativeLibraryDir，无需 LD_LIBRARY_PATH；保险起见仍设置
            pb.environment().put("LD_LIBRARY_PATH", nld.getAbsolutePath());
            pb.environment().put("TMPDIR", getCacheDir().getAbsolutePath());
            // 打开 libslirp 的 misc 调试（会打印它读到的 DNS 地址），便于排查系统内没网
            pb.environment().put("SLIRP_DEBUG", "misc");
            // 安装模式：不重定向输出，改为接管 stdin/stdout——自动应答需要读写串口。
            // 运行模式：仍写 console.log 便于跟踪。
            final File clog = new File(vm, "console.log");
            if (!installMode) pb.redirectOutput(clog);
            qemu = pb.start();
            log("QEMU 已启动 " + pidOf(qemu));
            if (floatBall != null) floatBall.updateStatus(installMode ? "飞牛安装中…" : "飞牛运行中");

            // 安装模式：启动自动应答（选磁盘 → 确认擦除 → 完成后重启进系统）
            if (installMode) {
                final Process qp0 = qemu;
                new Thread(() -> {
                    InstallAutoPilot pilot = new InstallAutoPilot(
                            qp0.getInputStream(), qp0.getOutputStream(), clog,
                            new InstallAutoPilot.Callback() {
                            @Override public void log(String s) { FnosService.this.log(s); }
                            @Override public void onInstalled() {
                                // 安装完成后写入标记
                                try {
                                    java.nio.file.Files.write(
                                            QemuLauncher.installedFlag(getFilesDir()).toPath(),
                                            "ok".getBytes(java.nio.charset.StandardCharsets.UTF_8));
                                    log("[auto] 已写入安装完成标记 installed.flag");
                                } catch (Throwable t) { log("[auto] 写标记失败: " + t.getMessage()); }
                                // 清除缓存的启动项，让固件重新扫描引导分区
                                try {
                                    File v = new File(QemuLauncher.vmDir(getFilesDir()), "vars.fd");
                                    if (v.exists() && v.delete()) log("[auto] 已重置 UEFI 启动变量（清除旧启动项）");
                                } catch (Throwable t) { log("[auto] 重置 UEFI 变量失败: " + t.getMessage()); }
                                // 安装完成：杀掉安装态 QEMU，等几秒后用「已安装」模式重启
                                try { Thread.sleep(3000); } catch (InterruptedException ignored) {}
                                    if (qp0.isAlive()) qp0.destroy();
                                    try { Thread.sleep(5000); } catch (InterruptedException ignored) {}
                                    log("[auto] 重启进入已安装系统");
                                    bootQemu();
                                }
                            });
                    pilot.run();
                }, "install-autopilot").start();
            }

            // 启动后 3 秒体检：进程秒退说明二进制/库加载失败，把 console.log 打出来定位
            final Process qp = qemu;
            new Thread(() -> {
                try { Thread.sleep(3000); } catch (InterruptedException e) { return; }
                if (qp.isAlive()) return;
                log("QEMU 立即退出 code=" + qp.exitValue());
                try {
                    if (clog.isFile()) {
                        String s = new String(java.nio.file.Files.readAllBytes(clog.toPath()),
                                java.nio.charset.StandardCharsets.UTF_8);
                        if (s.length() > 4000) s = s.substring(s.length() - 4000);
                        log("console.log:\n" + s);
                    }
                } catch (Throwable t) { log("读 console.log 失败: " + t.getMessage()); }
            }, "qemu-health").start();

            // 4) 监控：等 nginx 起来（端口映射 5666 → guest 5666）
            new Thread(() -> watchReady(), "qemu-watch").start();

        } catch (Throwable t) {
            log("QEMU 启动失败: " + t.getMessage());
            Logger.i("QEMU 异常: " + android.util.Log.getStackTraceString(t));
        }
    }

    /**
     * 读取 VM 配额：优先用户设置，未设置时按手机硬件自动推荐。
     * 返回 [内存MB, CPU核数]。
     *
     * 原则：VM 与手机共享硬件，不能吃满，否则宿主 Android 会卡死/OOM 杀进程。
     */
    private int[] deviceResources() {
        long totalMb = VmConfig.totalMemMb(this);
        int cores = VmConfig.totalCores();
        int memMb = VmConfig.memMb(this);
        int vmCores = VmConfig.cores(this);

        log("手机硬件: " + totalMb + "MB 内存 / " + cores + " 核 → 分配 "
                + memMb + "MB / " + vmCores + " 核"
                + (VmConfig.isAuto(this) ? "（自动）" : "（自定义）"));
        return new int[]{memMb, vmCores};
    }

    /** 把 APK assets/qemu-share 解到 filesDir/qemu/share（QEMU 的 -L 数据目录） */
    private void deployQemuShare(File filesDir) {
        try {
            File dst = new File(filesDir, "qemu/share");
            String[] files = getAssets().list("qemu-share");
            if (files == null || files.length == 0) return;
            // 已完整部署过就跳过（按数量粗判）
            if (dst.isDirectory() && dst.list() != null && dst.list().length >= files.length) return;
            dst.mkdirs();
            for (String f : files) {
                File out = new File(dst, f);
                try (java.io.InputStream in = getAssets().open("qemu-share/" + f);
                     java.io.OutputStream os = new java.io.FileOutputStream(out)) {
                    byte[] buf = new byte[65536];
                    int n;
                    while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
                }
            }
            log("QEMU 数据文件已部署 " + files.length + " 个");
        } catch (Throwable t) {
            log("部署 QEMU 数据文件失败: " + t.getMessage());
        }
    }

    /** Process.pid() 是 API 26+ 但部分设备 ART 实现缺失，反射兜底 */
    private static String pidOf(Process p) {
        try {
            Object v = Process.class.getMethod("pid").invoke(p);
            return "pid=" + v;
        } catch (Throwable t) {
            return "(pid 不可用)";
        }
    }

    private void copyNative(File nld, String name, File dst) throws java.io.IOException {
        File src = new File(nld, name);
        if (!src.isFile()) return;
        java.nio.file.Files.copy(src.toPath(), dst.toPath(),
                java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    }

    private void watchReady() {
        File vm = QemuLauncher.vmDir(getFilesDir());
        File clog = new File(vm, "console.log");
        long lastPos = 0;
        int tick = 0;
        for (int i = 0; i < 360; i++) {   // 最多等 30 分钟（纯软件模拟很慢）
            try { Thread.sleep(5000); } catch (InterruptedException e) { return; }
            if (qemu != null && !qemu.isAlive()) {
                log("QEMU 进程已退出 code=" + qemu.exitValue());
                dumpConsole(clog);
                return;
            }
            // 每 30 秒把 QEMU 串口新增内容打到 APP 日志（看 GRUB/内核进度）
            if (++tick % 6 == 0) {
                try {
                    if (clog.isFile() && clog.length() > lastPos) {
                        byte[] all = java.nio.file.Files.readAllBytes(clog.toPath());
                        int from = (int) Math.min(lastPos, all.length);
                        String delta = new String(all, from, all.length - from,
                                java.nio.charset.StandardCharsets.UTF_8);
                        lastPos = all.length;
                        delta = delta.replaceAll("\u001b\\[[0-9;]*[a-zA-Z]", "").trim();
                        if (!delta.isEmpty()) {
                            if (delta.length() > 1500) delta = delta.substring(delta.length() - 1500);
                            log("[qemu] " + delta);
                        }
                    }
                } catch (Throwable ignored) { }
            }
        }
    }

    private void dumpConsole(File clog) {
        try {
            if (!clog.isFile()) return;
            String s = new String(java.nio.file.Files.readAllBytes(clog.toPath()),
                    java.nio.charset.StandardCharsets.UTF_8);
            s = s.replaceAll("\u001b\\[[0-9;]*[a-zA-Z]", "");
            if (s.length() > 3000) s = s.substring(s.length() - 3000);
            log("console.log 尾部:\n" + s);
        } catch (Throwable ignored) { }
    }

    private boolean portOpen(String host, int port) {
        try (java.net.Socket s = new java.net.Socket()) {
            s.connect(new java.net.InetSocketAddress(host, port), 1500);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private Process qemu;

    private void log(String s) { android.util.Log.i("PocketFnOS", s); Logger.i("boot: " + s); }

    @Override public void onDestroy() {
        if (qemu != null) qemu.destroy();
        if (floatBall != null) floatBall.hide();
        super.onDestroy();
    }
}
