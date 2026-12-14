package cn.sxkiss.pocketfnos;

import android.app.ActivityManager;
import android.content.Context;
import android.content.SharedPreferences;

/**
 * VM 资源配置。
 *
 * CPU/内存在 APP 内可设置，0 表示自动（按手机硬件推荐）。
 */
final class VmConfig {

    private static final String SP = "vm_config";
    private static final String K_MEM = "mem_mb";
    private static final String K_CPU = "cpu_cores";
    private static final String K_PORTS = "port_forwards";
    private static final String K_DNS = "dns_server";

    /** 默认端口映射（飞牛标准服务，用户可在 APP 里增删） */
    static final String DEFAULT_PORTS = "5666:5666,5667:5667";

    /** 默认 DNS：国内（阿里公共 DNS）。注意 QEMU user-mode 只能给 guest 下发一个 DNS */
    static final String DEFAULT_DNS = "223.5.5.5";

    /** 端口映射列表（host:guest 形式，未设置返回默认） */
    static java.util.List<int[]> ports(Context c) {
        String s = sp(c).getString(K_PORTS, DEFAULT_PORTS);
        java.util.List<int[]> out = new java.util.ArrayList<>();
        if (s == null || s.trim().isEmpty()) return out;
        for (String item : s.split(",")) {
            item = item.trim();
            if (item.isEmpty()) continue;
            String[] kv = item.split(":");
            if (kv.length != 2) continue;
            try {
                int h = Integer.parseInt(kv[0].trim());
                int g = Integer.parseInt(kv[1].trim());
                if (h > 0 && h < 65536 && g > 0 && g < 65536) out.add(new int[]{h, g});
            } catch (NumberFormatException ignored) { }
        }
        return out;
    }

    /** 保存端口映射（List<int[]{host,guest}>） */
    static void setPorts(Context c, java.util.List<int[]> list) {
        StringBuilder sb = new StringBuilder();
        for (int[] p : list) {
            if (sb.length() > 0) sb.append(',');
            sb.append(p[0]).append(':').append(p[1]);
        }
        sp(c).edit().putString(K_PORTS, sb.toString()).apply();
    }

    static void resetPorts(Context c) {
        sp(c).edit().remove(K_PORTS).apply();
    }

    /**
     * 生效 DNS（未设置或非法时返回国内默认）。
     *
     * 必须严格校验：QEMU 的 dns= 参数非法会让 inet_aton 失败、QEMU 直接退出，
     * 表现是整个虚拟机起不来（彻底没网）。所以这里做最后一道兜底。
     */
    static String dns(Context c) {
        String s = sp(c).getString(K_DNS, DEFAULT_DNS);
        if (s == null || s.trim().isEmpty()) return DEFAULT_DNS;
        s = s.trim();
        return DnsUtil.isValidIpv4(s) ? s : DEFAULT_DNS;
    }

    /** 保存 DNS（非法地址直接忽略，避免写出会让 QEMU 起不来的值） */
    static void setDns(Context c, String dns) {
        if (dns == null) return;
        String s = dns.trim();
        if (!DnsUtil.isValidIpv4(s)) return;
        sp(c).edit().putString(K_DNS, s).apply();
    }

    static void resetDns(Context c) {
        sp(c).edit().remove(K_DNS).apply();
    }

    /** 手机总内存 MB */
    static long totalMemMb(Context c) {
        try {
            ActivityManager am = (ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
            if (am != null) {
                ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
                am.getMemoryInfo(mi);
                return mi.totalMem / (1024 * 1024);
            }
        } catch (Throwable ignored) { }
        return 4096;
    }

    /** 手机 CPU 核数 */
    static int totalCores() {
        try { return Runtime.getRuntime().availableProcessors(); } catch (Throwable t) { return 4; }
    }

    /** 推荐内存：总内存 55%，2~4GB */
    static int recommendedMemMb(Context c) {
        long v = (long) (totalMemMb(c) * 0.55);
        return (int) Math.max(2048, Math.min(v, 4096));
    }

    /** 推荐核数：总核数-1（留一核给安卓），2~4 */
    static int recommendedCores() {
        return Math.max(2, Math.min(totalCores() - 1, 4));
    }

    /** 生效内存（用户设置值，0=自动） */
    static int memMb(Context c) {
        int v = sp(c).getInt(K_MEM, 0);
        return v > 0 ? v : recommendedMemMb(c);
    }

    /** 生效核数（用户设置值，0=自动） */
    static int cores(Context c) {
        int v = sp(c).getInt(K_CPU, 0);
        return v > 0 ? v : recommendedCores();
    }

    static void set(Context c, int memMb, int cores) {
        sp(c).edit().putInt(K_MEM, memMb).putInt(K_CPU, cores).apply();
    }

    static void resetAuto(Context c) {
        sp(c).edit().remove(K_MEM).remove(K_CPU).apply();
    }

    static boolean isAuto(Context c) {
        return sp(c).getInt(K_MEM, 0) <= 0 && sp(c).getInt(K_CPU, 0) <= 0;
    }

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(SP, Context.MODE_PRIVATE);
    }
}
