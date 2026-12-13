package cn.sxkiss.pocketfnos;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/**
 * 极简 ISO9660 读取器（支持 Rock Ridge / Joliet 文件名）。
 * 目标：从 fnOS ISO 提取 trimfs.tgz，无需外部二进制（Android 无 glibc，桌面版 7zz 跑不了）。
 */
public class Iso9660 {
    private static final int SECTOR = 2048;
    private final InputStream in;
    private long rootExtent;
    private int rootSize;
    private boolean joliet; // 用 Joliet 补充卷描述符

    public Iso9660(InputStream in) throws IOException {
        this.in = in;
        // 扫卷描述符（从 sector 16 起，终止符 type=255）
        byte[] vd = new byte[SECTOR];
        for (int sector = 16; ; sector++) {
            readAt((long) sector * SECTOR, vd);
            int type = vd[0] & 0xFF;
            if (type == 255) break;
            if (type == 2 && new String(vd, 1, 5, StandardCharsets.US_ASCII).equals("CD001")) {
                // Joliet 补充卷描述符：escape sequences %/@ %/C %/E → UCS-2 文件名
                if ((vd[88] & 0xFF) == '%' && vd[89] == '/') { joliet = true; parseRoot(vd); }
            } else if (type == 1 && new String(vd, 1, 5, StandardCharsets.US_ASCII).equals("CD001")) {
                if (!joliet) parseRoot(vd); // PVD 兜底
            }
        }
        if (rootSize == 0) throw new IOException("ISO9660: 未识别到卷描述符");
    }

    private void parseRoot(byte[] vd) {
        // root dir record 在 PVD 偏移 156，长度 34
        int off = 156;
        rootSize = (int) le32(vd, off + 10);
        rootExtent = le32(vd, off + 2);
    }

    private static long le32(byte[] b, int p) {
        return (b[p] & 0xFFL) | ((b[p+1] & 0xFFL) << 8) | ((b[p+2] & 0xFFL) << 16) | ((b[p+3] & 0xFFL) << 24);
    }
    private static long leBoth(byte[] b, int p) { return le32(b, p); } // 双端字段取小端即可

    private void readAt(long pos, byte[] buf) throws IOException {
        synchronized (in) {
            if (in instanceof FileInputStream) {
                ((FileInputStream) in).getChannel().position(pos);
            } else {
                throw new IOException("需要可定位流");
            }
            int off = 0;
            while (off < buf.length) {
                int n = in.read(buf, off, buf.length - off);
                if (n < 0) throw new IOException("ISO 读越界 @" + pos);
                off += n;
            }
        }
    }

    /** 目录记录内的文件名（处理 Rock Ridge NM / Joliet / 基础 ISO） */
    private String fileNameInner(byte[] rec, int recLen) {
        if (joliet) {
            int len = rec[32] & 0xFF;
            if (len > 0) {
                byte[] ucs = new byte[len];
                System.arraycopy(rec, 33, ucs, 0, len);
                return new String(ucs, StandardCharsets.UTF_16BE).replace(";", "");
            }
        }
        int len = rec[32] & 0xFF;
        String base = new String(rec, 33, len, StandardCharsets.US_ASCII);
        // 查 Rock Ridge NM 系统扩展区
        int sa = 33 + len + ((33 + len) % 2);  // name 后补 1 字节对齐到偶数偏移
        int end = recLen - 1; // 最后是 0 填充
        int p = sa;
        while (p + 4 <= end) {
            int sl = rec[p] & 0xFF, ss = rec[p+1] & 0xFF;
            String sig = new String(rec, p+2, 2, StandardCharsets.US_ASCII);
            if (sig.equals("NM")) {
                return new String(rec, p+5, sl-5, StandardCharsets.UTF_8);
            }
            if (sl == 0) break;
            p += sl;
        }
        // 基础 ISO：去掉 ;1 版本号
        int semi = base.indexOf(';');
        return semi > 0 ? base.substring(0, semi) : base;
    }

    /** 在目录 extent 里找指定文件，返回 [extent, size]，找不到返回 null */
    private long[] find(long dirExtent, int dirSize, String name) throws IOException {
        byte[] buf = new byte[dirSize];
        readAt(dirExtent * SECTOR, buf);
        int p = 0;
        while (p < dirSize) {
            int recLen = buf[p] & 0xFF;
            if (recLen == 0) { p = (p / SECTOR + 1) * SECTOR; continue; } // 记录不跨扇区
            if (p + recLen > dirSize) break;
            long extent = le32(buf, p + 2);
            long size = (int) le32(buf, p + 10);
            int flags = buf[p + 25] & 0xFF;
            byte[] rec = java.util.Arrays.copyOfRange(buf, p, p + recLen);
            String fn = fileNameInner(rec, recLen);
            boolean isDir = (flags & 2) != 0;
            if (!isDir && fn.equalsIgnoreCase(name)) return new long[]{extent, size};
            p += recLen;
        }
        return null;
    }

    /**
     * 从 ISO 提取文件到输出。
     * path 例: "trimfs.tgz" 或 "boot/trimfs.tgz"
     */
    public void extract(String path, File out) throws IOException {
        String[] parts = path.split("/");
        long extent = rootExtent;
        int size = rootSize;
        long[] hit = null;
        for (int i = 0; i < parts.length; i++) {
            boolean last = i == parts.length - 1;
            if (last) {
                hit = find(extent, size, parts[i]);
                if (hit == null) throw new IOException("ISO 中未找到: " + path);
            } else {
                byte[] buf = new byte[size];
                readAt(extent * SECTOR, buf);
                // 目录里找子目录
                int p = 0;
                boolean found = false;
                while (p < size) {
                    int recLen = buf[p] & 0xFF;
                    if (recLen == 0) { p = (p / SECTOR + 1) * SECTOR; continue; }
                    if (p + recLen > size) break;
                    int flags = buf[p + 25] & 0xFF;
                    byte[] rec2 = java.util.Arrays.copyOfRange(buf, p, p + recLen);
                    if ((flags & 2) != 0 && fileNameInner(rec2, recLen).equalsIgnoreCase(parts[i])) {
                        extent = le32(buf, p + 2);
                        size = (int) le32(buf, p + 10);
                        found = true;
                        break;
                    }
                    p += recLen;
                }
                if (!found) throw new IOException("ISO 目录未找到: " + parts[i]);
            }
        }
        // 流式拷出
        byte[] buf = new byte[256 * 1024];
        long remaining = hit[1];
        long pos = hit[0] * SECTOR;
        try (OutputStream os = new FileOutputStream(out)) {
            synchronized (in) {
                if (in instanceof FileInputStream)
                    ((FileInputStream) in).getChannel().position(pos);
                while (remaining > 0) {
                    int want = (int) Math.min(buf.length, remaining);
                    int n = in.read(buf, 0, want);
                    if (n < 0) break;
                    os.write(buf, 0, n);
                    remaining -= n;
                }
            }
        }
        if (remaining != 0) throw new IOException("提取不完整: " + (hit[1] - remaining) + "/" + hit[1]);
    }
}
