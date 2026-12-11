package cn.sxkiss.pocketfnos;

import android.app.DownloadManager;
import android.content.Context;
import android.net.Uri;
import android.os.Environment;

/**
 * 签名直链下载器（fnnas CDN：?sign=<32hex>&t=<unix秒>，HTTP 206 断点续传）。
 * DownloadManager 系统级下载：断网重连自动续传，下载完在 Notification 可见。
 */
public class FirmwareDownload {
    static void start(Context ctx, String signedUrl) {
        DownloadManager.Request req = new DownloadManager.Request(Uri.parse(signedUrl));
        String name = "fnos_" + System.currentTimeMillis() + ".iso";
        req.setTitle("飞牛系统镜像");
        req.setDescription("口袋飞牛下载中（断点续传）");
        req.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
        req.setDestinationInExternalFilesDir(ctx, Environment.DIRECTORY_DOWNLOADS, name);
        req.allowScanningByMediaScanner();
        DownloadManager dm = (DownloadManager) ctx.getSystemService(Context.DOWNLOAD_SERVICE);
        if (dm != null) dm.enqueue(req);
    }
}
