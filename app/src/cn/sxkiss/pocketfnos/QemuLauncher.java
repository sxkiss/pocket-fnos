package cn.sxkiss.pocketfnos;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * QEMU 全系统启动。
 *
 * 飞牛是标准 Linux，靠 GRUB → 内核 → systemd 启动，
 * 用 qemu-system-aarch64 完整虚拟化运行，系统自行拉起全部服务。
 *
 * 磁盘布局：
 *   system.qcow2  — 系统盘，20G 动态盘
 *   data.qcow2    — 数据盘，50G 动态盘
 *   重置只清系统盘，数据盘保留。
 *
 * 安装判定：只看 installed.flag，安装程序完成后才写入。
 */
final class QemuLauncher {
    static final int PORT_WEB = 5666;    // 飞牛 Web
    static final int PORT_HTTPS = 5667;  // 飞牛 Web HTTPS

    static final int SYSTEM_GB = 20;
    static final int DATA_GB = 50;

    static File qemuBin(File nativeLibDir) {
        return new File(nativeLibDir, "libqemu-system-aarch64.so");
    }

    static File vmDir(File filesDir) {
        File d = new File(filesDir, "vm");
        d.mkdirs();
        return d;
    }

    static File systemDisk(File filesDir) { return new File(vmDir(filesDir), "system.qcow2"); }
    static File dataDisk(File filesDir)   { return new File(vmDir(filesDir), "data.qcow2"); }
    static File installedFlag(File filesDir) { return new File(vmDir(filesDir), "installed.flag"); }

    /** 是否已安装：只看安装完成标记（不再看磁盘大小，避免分区中途被误判） */
    static boolean isInstalled(File filesDir) {
        return installedFlag(filesDir).isFile() && systemDisk(filesDir).isFile();
    }

    /** 重置系统盘：只删系统盘/固件变量/安装标记，数据盘完整保留 */
    static void resetSystem(File filesDir) {
        File vm = vmDir(filesDir);
        for (String n : new String[]{"system.qcow2", "installed.flag", "vars.fd", "vmlinuz", "initrd.gz", "console.log"}) {
            File f = new File(vm, n);
            if (f.exists()) f.delete();
        }
    }

    /**
     * 构建 qemu 命令行。
     *
     * @param installMode true=装系统（只挂系统盘 + ISO，避免安装器看到数据盘选错）
     *                    false=运行（系统盘 vda + 数据盘 vdb）
     */
    static List<String> buildCmd(android.content.Context context, File filesDir, File nativeLibDir,
                                 boolean installMode, int memMb, int cores) {
        File vm = vmDir(filesDir);
        File sys = systemDisk(filesDir);
        File data = dataDisk(filesDir);
        File iso = new File(filesDir, "fnos.iso");
        if (!iso.isFile()) iso = new File(vm, "fnos.iso");
        File code = new File(vm, "code.fd");
        File vars = new File(vm, "vars.fd");

        List<String> a = new ArrayList<>();
        a.add(qemuBin(nativeLibDir).getAbsolutePath());
        a.add("-M"); a.add("virt");
        a.add("-cpu"); a.add("max");
        a.add("-m"); a.add(String.valueOf(memMb));
        a.add("-smp"); a.add(String.valueOf(cores));
        File share = new File(filesDir, "qemu/share");
        if (share.isDirectory()) {
            a.add("-L"); a.add(share.getAbsolutePath());
        }
        // 串口走 stdio：安装程序是 dialog 文本菜单，APP 侧读写自动应答
        a.add("-nographic");
        a.add("-monitor"); a.add("none");
        // UEFI：-bios 加载 code（2MB），vars 用 pflash 64MB 可写
        a.add("-bios"); a.add(code.getAbsolutePath());
        a.add("-drive"); a.add("if=pflash,format=raw,unit=1,file=" + vars.getAbsolutePath());

        // 系统盘（vda）
        a.add("-drive"); a.add("file=" + sys.getAbsolutePath() + ",if=virtio,format=qcow2");

        if (installMode) {
            // 安装：只挂 ISO，不挂数据盘（安装器只看到一个可装目标，不会选错盘）
            a.add("-drive"); a.add("file=" + iso.getAbsolutePath() + ",media=cdrom,readonly=on");
            File k = new File(vm, "vmlinuz");
            File r = new File(vm, "initrd.gz");
            if (k.isFile() && r.isFile()) {
                a.add("-kernel"); a.add(k.getAbsolutePath());
                a.add("-initrd"); a.add(r.getAbsolutePath());
                a.add("-append"); a.add("console=ttyAMA0 modprobe.blacklist=pcspkr fsck.mode=skip");
            }
        } else {
            // 运行：挂数据盘（vdb），飞牛 Web 里可初始化/挂载
            a.add("-drive"); a.add("file=" + data.getAbsolutePath() + ",if=virtio,format=qcow2");
        }

        // 网络：QEMU 用户态 NAT，guest 固定 10.0.2.15。
        // 无 root 无法桥接，改用端口映射让局域网直连（绑定 0.0.0.0）。
        // 映射表由用户在 APP 内配置。
        StringBuilder fwd = new StringBuilder("user,id=n0");
        for (int[] p : VmConfig.ports(context)) {
            fwd.append(",hostfwd=tcp:0.0.0.0:").append(p[0]).append("-:").append(p[1]);
        }
        // DNS：显式指定，绕过 Termux 版 libslirp 硬编码的 /data/data/com.termux/.../resolv.conf
        // （该路径在 APP 环境不存在，导致 guest 拿不到上游 DNS、域名解析全挂）。
        // 非 restricted 模式下 dns= 可为任意公网地址，guest 的 53 查询走 slirp NAT 转发。
        fwd.append(",dns=").append(VmConfig.dns(context));
        a.add("-netdev"); a.add(fwd.toString());
        a.add("-device"); a.add("virtio-net-pci,netdev=n0,romfile=");
        return a;
    }
}
