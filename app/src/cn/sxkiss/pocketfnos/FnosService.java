package cn.sxkiss.pocketfnos;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.IBinder;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;

/**
 * fnOS 运行服务（前台保活）：
 * proot 拉起 fnOS 用户态 → Web 管理页在 127.0.0.1:8000 → 强停 APP 即全部停止。
 */
public class FnosService extends Service {
    private static final String CHANNEL = "fnos";
    private Process proot;

    static void start(Context ctx) {
        ctx.startForegroundService(new Intent(ctx, FnosService.class));
    }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public void onCreate() {
        super.onCreate();
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(new NotificationChannel(CHANNEL, "飞牛系统",
                    NotificationManager.IMPORTANCE_LOW));
        }
        Notification n = new Notification.Builder(this, CHANNEL)
                .setContentTitle("口袋飞牛运行中")
                .setContentText("fnOS 服务: 127.0.0.1:8000")
                .setSmallIcon(android.R.drawable.stat_notify_sync)
                .build();
        startForeground(1, n);
        boot();
    }

    private void boot() {
        try {
            File rootfs = new File(getFilesDir(), "rootfs");
            if (!rootfs.isDirectory()) {
                extractRootfs();
            }
            // proot 二进制打包为 libproot.so（APP 解包后可执行）
            File prootBin = new File(getApplicationInfo().nativeLibraryDir, "libproot.so");
            if (!prootBin.exists()) {
                log("proot 运行时缺失");
                return;
            }
            ProcessBuilder pb = new ProcessBuilder(
                    prootBin.getAbsolutePath(),
                    "-0",                                   // 伪装 uid=0（飞牛内部有 root）
                    "-R", rootfs.getAbsolutePath(),
                    "-b", "/proc", "-b", "/dev", "-b", "/sys",
                    rootfs.getAbsolutePath() + "/start-fnos.sh");
            pb.redirectErrorStream(true);
            proot = pb.start();
            BufferedReader r = new BufferedReader(new InputStreamReader(proot.getInputStream()));
            String line;
            while ((line = r.readLine()) != null) log(line);
        } catch (Exception e) {
            log("启动失败: " + e.getMessage());
        }
    }

    /** fwprep-fnos 等价步骤（第一版 shell 流程，后续替换为 Go 实现） */
    private void extractRootfs() {
        try {
            // ISO → 抽 trimfs.tgz → 解包（第一版用打包进 APK 的 busybox 链）
            File iso = new File(getFilesDir(), "fnos.iso");
            if (!iso.exists()) { log("ISO 不存在，先在主页下载"); return; }
            File sh = new File(getApplicationInfo().nativeLibraryDir, "libfwprep.sh");
            if (!sh.exists()) { log("fwprep 脚本缺失"); return; }
            Process p = new ProcessBuilder("sh", sh.getAbsolutePath(),
                    iso.getAbsolutePath(), getFilesDir().getAbsolutePath())
                    .redirectErrorStream(true).start();
            BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()));
            String line;
            while ((line = r.readLine()) != null) log(line);
        } catch (Exception e) {
            log("安装失败: " + e.getMessage());
        }
    }

    private void log(final String s) {
        android.util.Log.i("PocketFnOS", s);
    }

    @Override public void onDestroy() {
        if (proot != null) proot.destroy();
        super.onDestroy();
    }
}
