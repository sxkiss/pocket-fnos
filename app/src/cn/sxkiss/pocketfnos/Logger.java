package cn.sxkiss.pocketfnos;

import android.content.Context;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/**
 * 日志落盘：/storage/emulated/0/Android/data/cn.sxkiss.pocketfnos/files/log.txt
 * 启动时抓取本 APP 的 logcat 输出（含崩溃堆栈），滚动保留 2MB。
 */
public class Logger {
    private static File logFile;

    static File init(Context ctx) {
        try {
            File dir = new File("/storage/emulated/0/Android/data/cn.sxkiss.pocketfnos/files");
            if (!dir.isDirectory() && !dir.mkdirs()) {
                dir = new File(ctx.getExternalFilesDir(null), "log");
                dir.mkdirs();
            }
            logFile = new File(dir, "log.txt");
            // 滚动：超 2MB 重命名 .old
            if (logFile.exists() && logFile.length() > 2 * 1024 * 1024) {
                File old = new File(dir, "log.old.txt");
                old.delete();
                logFile.renameTo(old);
            }
            // 后台线程：持续把 logcat -s 我们进程的输出写到日志文件
            final String tag = "PocketFnos";
            Thread t = new Thread(() -> {
                try {
                    Process p = new ProcessBuilder("logcat", "-v", "time", tag + ":V", "*:S")
                            .redirectErrorStream(true).start();
                    try (OutputStream out = new FileOutputStream(logFile, true)) {
                        byte[] buf = new byte[8192];
                        int n;
                        while ((n = p.getInputStream().read(buf)) > 0) out.write(buf, 0, n);
                    }
                } catch (Throwable ignored) { }
            }, "logcat-capture");
            t.setDaemon(true);
            t.start();
        } catch (Throwable ignored) { }
        return logFile;
    }

    /** 每次启动重写：清空日志文件（本次启动的内容从此追加） */
    static void reset() {
        try {
            if (logFile != null && logFile.exists()) {
                new FileOutputStream(logFile, false).close();  // truncate
            }
        } catch (Throwable ignored) { }
    }

    static void i(String msg) {
        android.util.Log.i("PocketFnos", msg);
        append(msg);
    }

    static void e(String msg, Throwable t) {
        android.util.Log.e("PocketFnos", msg, t);
        append(msg + "\n" + android.util.Log.getStackTraceString(t));
    }

    private static synchronized void append(String msg) {
        try {
            if (logFile == null) return;
            try (OutputStream out = new FileOutputStream(logFile, true)) {
                out.write(("[app] " + msg + "\n").getBytes(StandardCharsets.UTF_8));
            }
        } catch (Throwable ignored) { }
    }
}
