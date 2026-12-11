package cn.sxkiss.pocketfnos;

import android.content.Context;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;

/** 初始化（fwprep）：ISO → 抽 trimfs.tgz → 解包 rootfs → proot 预处理 */
public class Fwprep {
    public interface Progress { void onProgress(String msg, int pct); }

    /** 在 APP 沙箱内执行 fwprep 脚本（打包为 libfwprep.sh） */
    static int run(Context ctx, File iso, File filesDir, Progress cb) {
        try {
            File sh = new File(ctx.getApplicationInfo().nativeLibraryDir, "libfwprep.sh");
            if (!sh.exists()) {
                cb.onProgress("fwprep 脚本缺失", -1);
                return -1;
            }
            File rootfs = new File(filesDir, "rootfs");
            if (new File(rootfs, "usr/trim").isDirectory()) {
                cb.onProgress("系统已就绪", 100);
                return 0;
            }
            cb.onProgress("抽取 trimfs.tgz…", 10);
            // 7zz 打包在 assets（arm64 静态版）
            File seven = new File(filesDir, "7zz");
            if (!seven.exists()) {
                try (java.io.InputStream in = ctx.getAssets().open("7zz");
                     java.io.FileOutputStream out = new java.io.FileOutputStream(seven)) {
                    byte[] buf = new byte[65536];
                    int n;
                    while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                }
                seven.setExecutable(true);
            }
            ProcessBuilder pb = new ProcessBuilder("sh", sh.getAbsolutePath(),
                    iso.getAbsolutePath(), filesDir.getAbsolutePath());
            pb.environment().put("TMPDIR", ctx.getCacheDir().getAbsolutePath());
            pb.redirectErrorStream(true);
            Process p = pb.start();
            BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()));
            String line;
            while ((line = r.readLine()) != null) {
                cb.onProgress(line, -1);
            }
            int rc = p.waitFor();
            if (rc == 0) cb.onProgress("初始化完成", 100);
            return rc;
        } catch (Exception e) {
            cb.onProgress("失败: " + e.getMessage(), -1);
            return -2;
        }
    }
}
