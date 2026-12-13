package cn.sxkiss.pocketfnos;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.atomic.AtomicBoolean;

/** 断点续传下载器：签名 URL 有时效，中断后由上层重新签名续传 */
public class Download {
    public interface Progress { void onProgress(long done, long total); }
    private static final AtomicBoolean cancelled = new AtomicBoolean(false);

    static void cancel() { cancelled.set(true); }

    /** 普通直链下载（用于 APP 自更新，无需签名续签） */
    static void downloadPlain(String url, File dst, Progress cb) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(20000);
        c.setReadTimeout(120000);
        c.setInstanceFollowRedirects(true);
        c.setRequestProperty("User-Agent", "PocketFnOS-Updater");
        int code = c.getResponseCode();
        if (code >= 400) throw new IOException("HTTP " + code);
        long total = c.getContentLengthLong();
        try (InputStream in = c.getInputStream(); OutputStream out = new FileOutputStream(dst)) {
            byte[] buf = new byte[256 * 1024];
            long done = 0;
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                done += n;
                if (cb != null) cb.onProgress(done, total);
            }
        }
    }

    /**
     * 断点续传下载到 dst。签名失效(403)时重新签名续传。
     * 通过 Signer 接口取新签名（由 MainActivity 提供 lambda）。
     */
    static void download(String signedUrl, File dst, Progress cb) throws IOException {
        cancelled.set(false);
        Signer signer = MainActivity.signer();
        int attempts = 0;
        while (attempts++ < 10) {
            long offset = dst.exists() ? dst.length() : 0;
            HttpURLConnection c = (HttpURLConnection) new URL(signedUrl).openConnection();
            c.setConnectTimeout(20000);
            c.setReadTimeout(60000);
            c.setRequestProperty("User-Agent", "PocketFnOS/0.2");
            if (offset > 0) c.setRequestProperty("Range", "bytes=" + offset + "-");
            int code = c.getResponseCode();
            if (code == 403 || code == 410) {
                // 签名过期：重签后继续
                String fresh = signer.renew();
                if (fresh == null) throw new IOException("下载签名失效且无法续签");
                signedUrl = fresh;
                continue;
            }
            long total;
            if (code == 206) {
                String cr = c.getHeaderField("Content-Range");
                total = cr != null ? Long.parseLong(cr.substring(cr.lastIndexOf('/') + 1)) : -1;
            } else if (code == 200) {
                total = c.getContentLengthLong();
                offset = 0; // 服务器不支持断点，重来
            } else {
                throw new IOException("HTTP " + code);
            }
            try (InputStream in = c.getInputStream();
                 OutputStream out = new FileOutputStream(dst, code == 206 && offset > 0)) {
                byte[] buf = new byte[256 * 1024];
                long done = offset;
                int n;
                while ((n = in.read(buf)) > 0) {
                    if (cancelled.get()) throw new IOException("已取消");
                    out.write(buf, 0, n);
                    done += n;
                    if (cb != null) cb.onProgress(done, total);
                }
            }
            if (total < 0 || dst.length() >= total) return;
        }
        throw new IOException("重试次数用尽");
    }

    interface Signer { String renew(); }
}
