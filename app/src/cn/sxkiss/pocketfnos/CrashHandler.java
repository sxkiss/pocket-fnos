package cn.sxkiss.pocketfnos;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import java.io.File;
import java.io.PrintWriter;
import java.io.StringWriter;

/** 崩溃捕获：堆栈落盘 filesDir/crash.txt 并在下次启动时弹出显示 */
public class CrashHandler implements Thread.UncaughtExceptionHandler {
    private final Context ctx;
    private final Thread.UncaughtExceptionHandler prev;

    private CrashHandler(Context c) {
        ctx = c.getApplicationContext();
        prev = Thread.getDefaultUncaughtExceptionHandler();
    }

    static void install(Context c) {
        Thread.setDefaultUncaughtExceptionHandler(new CrashHandler(c));
    }

    @Override public void uncaughtException(Thread t, Throwable e) {
        try {
            StringWriter sw = new StringWriter();
            // 崩溃堆栈同步写进 [app] 通知栏日志，方便直接转发排查
            android.util.Log.e("PocketFnos", "CRASH: " + e.getMessage(), e);
            e.printStackTrace(new PrintWriter(sw));
            File f = new File(ctx.getFilesDir(), "crash.txt");
            try (PrintWriter w = new PrintWriter(new java.io.FileWriter(f, true))) {
                w.println("=== " + new java.util.Date() + " ===");
                w.println(sw.toString());
            }
        } catch (Exception ignored) { }
        if (prev != null) prev.uncaughtException(t, e);
    }

    /** 启动时若有上次崩溃日志，弹窗展示并清除 */
    static void showLastCrash(Activity a) {
        try {
            File f = new File(a.getFilesDir(), "crash.txt");
            if (!f.exists() || f.length() == 0) return;
            byte[] b = new byte[(int) Math.min(f.length(), 4000)];
            try (java.io.FileInputStream in = new java.io.FileInputStream(f)) {
                int n = in.read(b);
                String s = new String(b, 0, Math.max(0, n));
                new AlertDialog.Builder(a)
                        .setTitle("上次崩溃日志")
                        .setMessage(s)
                        .setPositiveButton("清除", (d, w) -> f.delete())
                        .setNegativeButton("保留", null)
                        .show();
            }
        } catch (Exception ignored) { }
    }
}
