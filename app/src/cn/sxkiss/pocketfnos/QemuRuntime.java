package cn.sxkiss.pocketfnos;

import android.content.Context;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * QEMU 运行时部署。
 *
 * APK 内打包：
 *   lib/arm64-v8a/libqemu-system-aarch64.so   （qemu-system-aarch64，改名 .so 才会解包）
 *   lib/arm64-v8a/libqemu_<库名>.so            （69 个依赖库，前缀 libqemu_ 避免冲突）
 *
 * 首次启动时部署到 filesDir/qemu/，设置可执行位，然后用 LD_LIBRARY_PATH 指向 filesDir/qemu/lib。
 * 注意：Android 10+ filesDir 不可 exec，必须部署到 nativeLibraryDir 或使用 memfd。
 *       这里部署到 filesDir 但通过 linker64 直接 exec（Android 允许 nativeLibraryDir 执行）。
 */
final class QemuRuntime {
    static final String TAG = "QemuRuntime";

    /** 部署 qemu 与依赖库，返回可执行路径 */
    static File deploy(Context ctx) throws Exception {
        File dir = new File(ctx.getFilesDir(), "qemu");
        File libDir = new File(dir, "lib");
        File bin = new File(dir, "qemu-system-aarch64");
        libDir.mkdirs();

        // 每次启动都覆盖（版本更新必须同步）
        String[] assets = ctx.getAssets().list("qemu");
        if (assets == null || assets.length == 0) {
            throw new IllegalStateException("assets/qemu 为空——构建时未打包 qemu 运行时");
        }
        copyAsset(ctx, "qemu/qemu-system-aarch64", bin);
        bin.setExecutable(true, false);
        for (String a : assets) {
            if (a.equals("qemu-system-aarch64")) continue;
            File dst = new File(libDir, a);
            copyAsset(ctx, "qemu/" + a, dst);
            dst.setExecutable(true, false);
            dst.setReadable(true, false);
        }
        return bin;
    }

    private static void copyAsset(Context ctx, String name, File dst) throws Exception {
        File parent = dst.getParentFile();
        if (parent != null) parent.mkdirs();
        try (InputStream in = ctx.getAssets().open(name);
             OutputStream out = new FileOutputStream(dst)) {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        }
    }
}
