package cn.sxkiss.pocketfnos;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.FileNotFoundException;
import java.util.Base64;

/**
 * 极简 FileProvider：把 APP 私有目录里的 APK 以 content:// Uri 分享给系统安装器。
 * Uri 格式：content://cn.sxkiss.pocketfnos.update/<base64(绝对路径)>，避免路径斜杠歧义。
 * 只放行 getExternalFilesDir 下的文件，防止任意文件读取。
 */
public class UpdateProvider extends ContentProvider {
    private static final String AUTH = "cn.sxkiss.pocketfnos.update";

    static Uri uriFor(Context ctx, File apk) {
        String b64 = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(apk.getAbsolutePath().getBytes(java.nio.charset.StandardCharsets.UTF_8));
        return Uri.parse("content://" + AUTH + "/" + b64);
    }

    @Override public boolean onCreate() { return true; }

    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        String seg = uri.getLastPathSegment();
        if (seg == null) throw new FileNotFoundException("无路径");
        String path;
        try {
            path = new String(Base64.getUrlDecoder().decode(seg), java.nio.charset.StandardCharsets.UTF_8);
        } catch (Throwable t) {
            throw new FileNotFoundException("路径解析失败");
        }
        File f = new File(path);
        File allowed = new File(getContext().getExternalFilesDir(null).getAbsolutePath());
        if (!f.getAbsolutePath().startsWith(allowed.getAbsolutePath())) {
            throw new FileNotFoundException("越权访问: " + path);
        }
        if (!f.isFile()) throw new FileNotFoundException(path);
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) { return null; }
    @Override public String getType(Uri u) { return "application/vnd.android.package-archive"; }
    @Override public Uri insert(Uri u, ContentValues v) { return null; }
    @Override public int delete(Uri u, String s, String[] a) { return 0; }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
}
