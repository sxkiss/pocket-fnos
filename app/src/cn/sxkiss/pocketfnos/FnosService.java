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

/** fnOS 运行服务：前台保活，proot 拉起系统，强停即全停 */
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
        if (android.os.Build.VERSION.SDK_INT >= 26)
            nm.createNotificationChannel(new NotificationChannel(CHANNEL, "飞牛系统",
                    NotificationManager.IMPORTANCE_LOW));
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
            File prootBin = new File(getApplicationInfo().nativeLibraryDir, "libproot.so");
            if (!prootBin.exists()) { log("proot 运行时缺失"); return; }
            File start = new File(rootfs, "start-fnos.sh");
            if (!start.exists()) {
                // 从打包资产复制启动脚本
                File src = new File(getApplicationInfo().nativeLibraryDir, "libstart-fnos.sh");
                if (src.exists()) {
                    java.nio.file.Files.copy(src.toPath(), start.toPath(),
                            java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    start.setExecutable(true);
                }
            }
            ProcessBuilder pb = new ProcessBuilder(
                    prootBin.getAbsolutePath(),
                    "-0",
                    "-R", rootfs.getAbsolutePath(),
                    "-b", "/proc", "-b", "/dev", "-b", "/sys",
                    start.getAbsolutePath());
            pb.redirectErrorStream(true);
            pb.environment().put("PROOT_TMP_DIR", getCacheDir().getAbsolutePath());
            pb.environment().put("TMPDIR", getCacheDir().getAbsolutePath());
            proot = pb.start();
            BufferedReader r = new BufferedReader(new InputStreamReader(proot.getInputStream()));
            String line;
            while ((line = r.readLine()) != null) log(line);
        } catch (Exception e) {
            log("启动失败: " + e.getMessage());
        }
    }

    private void log(String s) { android.util.Log.i("PocketFnOS", s); }

    @Override public void onDestroy() {
        if (proot != null) proot.destroy();
        super.onDestroy();
    }
}
