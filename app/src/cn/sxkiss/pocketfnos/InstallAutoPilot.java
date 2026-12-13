package cn.sxkiss.pocketfnos;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/**
 * 安装程序自动应答 + 串口日志落盘。
 *
 * 安装器是 dialog 文本菜单，走 stdin/stdout。本类负责：
 *   1. 把串口输出写入 console.log
 *   2. 匹配提示后自动送按键，完成安装
 */
final class InstallAutoPilot {

    private final InputStream out;
    private final OutputStream in;
    private final File logFile;
    private final Callback cb;

    private boolean sentDisk;
    private boolean sentErase;
    private boolean done;
    private final StringBuilder buf = new StringBuilder();

    interface Callback {
        void log(String s);
        void onInstalled();
    }

    InstallAutoPilot(InputStream qemuOut, OutputStream qemuIn, File logFile, Callback cb) {
        this.out = qemuOut;
        this.in = qemuIn;
        this.logFile = logFile;
        this.cb = cb;
    }

    void run() {
        byte[] b = new byte[8192];
        FileOutputStream log = null;
        try {
            log = new FileOutputStream(logFile, false);   // 每次安装覆盖旧日志
            int n;
            while ((n = out.read(b)) > 0) {
                // 1) 原样落盘（保留控制符，便于事后分析）
                try { log.write(b, 0, n); log.flush(); } catch (Throwable ignored) {}

                // 2) 清洗后匹配
                String s = new String(b, 0, n, StandardCharsets.UTF_8);
                String clean = s.replaceAll("\u001b\\[[0-9;?=]*[a-zA-Z]", " ")
                        .replaceAll("[\u0000-\u001f]", " ")
                        .replaceAll("\\s+", " ");
                buf.append(clean);
                if (buf.length() > 12000) buf.delete(0, buf.length() - 6000);
                String all = buf.toString();

                if (!sentDisk && all.contains("Select a disk to install")) {
                    sentDisk = true;
                    cb.log("[auto] 检测到选磁盘界面 → 回车选默认磁盘");
                    Thread.sleep(2000);
                    in.write('\r'); in.flush();
                } else if (sentDisk && !sentErase && all.contains("will be erased")) {
                    sentErase = true;
                    cb.log("[auto] 检测到擦除确认 → 回车确认");
                    Thread.sleep(2000);
                    in.write('\r'); in.flush();
                } else if (!done && (all.contains("Install TRIM OK")
                        || all.contains("remove Installation CD"))) {
                    done = true;
                    cb.log("[auto] 安装完成");
                    Thread.sleep(1500);
                    try { in.write('\r'); in.flush(); } catch (Throwable ignored) {}
                    cb.onInstalled();
                    return;
                } else if (!done && all.contains("Install TRIM failed")) {
                    done = true;
                    cb.log("[auto] 安装失败！(Install TRIM failed)");
                    return;
                }
            }
        } catch (Throwable t) {
            cb.log("[auto] 串口读取结束: " + t.getMessage());
        } finally {
            try { if (log != null) log.close(); } catch (Throwable ignored) {}
        }
    }
}
