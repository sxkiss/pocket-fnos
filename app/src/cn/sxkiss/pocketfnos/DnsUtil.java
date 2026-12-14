package cn.sxkiss.pocketfnos;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;

/**
 * DNS 工具：严格 IPv4 校验 + 可用性探测。
 *
 * 为什么需要：
 * 1) QEMU 启动参数 dns= 非法（如 999.999.999.999）会让 inet_aton 失败、QEMU 直接退出，
 *    表现为整个虚拟机起不来（彻底没网）。所以下发前必须严格校验。
 * 2) 格式合法但不可达的 DNS（如填了内网地址）会让域名解析全部超时，也是"没网"。
 *    所以保存前实测一次解析，不可用就拒绝。
 */
final class DnsUtil {

    /** 严格 IPv4 校验：四段 0-255，且排除 0.0.0.0 / 255.255.255.255 / 127.x / 224+ 组播 */
    static boolean isValidIpv4(String s) {
        if (s == null) return false;
        s = s.trim();
        String[] parts = s.split("\\.", -1);
        if (parts.length != 4) return false;
        int[] v = new int[4];
        for (int i = 0; i < 4; i++) {
            String p = parts[i];
            if (p.isEmpty() || p.length() > 3) return false;
            for (int k = 0; k < p.length(); k++) {
                if (!Character.isDigit(p.charAt(k))) return false;
            }
            // 禁止前导零（"01" 这类 QEMU 会按八进制解析，产生意外地址）
            if (p.length() > 1 && p.charAt(0) == '0') return false;
            v[i] = Integer.parseInt(p);
            if (v[i] < 0 || v[i] > 255) return false;
        }
        if (v[0] == 0) return false;                       // 0.0.0.0/8 保留
        if (v[0] == 127) return false;                     // 回环
        if (v[0] >= 224) return false;                     // 组播/保留
        if (v[0] == 255 && v[1] == 255 && v[2] == 255 && v[3] == 255) return false;
        return true;
    }

    /**
     * 实测 DNS 可用性：向该地址发一个 A 记录查询，能拿到应答即认为可用。
     *
     * @param dnsIp  DNS 服务器地址
     * @param domain 测试域名
     * @param timeoutMs 超时（毫秒）
     * @return true=能解析
     */
    static boolean probe(String dnsIp, String domain, int timeoutMs) {
        if (!isValidIpv4(dnsIp)) return false;
        DatagramSocket sock = null;
        try {
            byte[] query = buildQuery(domain);
            sock = new DatagramSocket();
            sock.setSoTimeout(timeoutMs);
            InetAddress addr = InetAddress.getByName(dnsIp);
            sock.send(new DatagramPacket(query, query.length, addr, 53));

            byte[] buf = new byte[512];
            DatagramPacket resp = new DatagramPacket(buf, buf.length);
            sock.receive(resp);
            if (resp.getLength() < 12) return false;
            // DNS header: ID(2) FLAGS(2) ...  RCODE 在 FLAGS 低 4 位
            int flags = ((buf[2] & 0xFF) << 8) | (buf[3] & 0xFF);
            int rcode = flags & 0x0F;
            int ancount = ((buf[6] & 0xFF) << 8) | (buf[7] & 0xFF);
            return rcode == 0 && ancount > 0;
        } catch (Throwable t) {
            return false;
        } finally {
            if (sock != null) sock.close();
        }
    }

    /** 构造标准 DNS A 查询包 */
    private static byte[] buildQuery(String domain) {
        byte[] d = domain.getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        // header 12 + labels + 结尾 0 + QTYPE(2) + QCLASS(2)
        int qnameLen = 1;
        for (byte b : d) if (b == '.') qnameLen++;
        // 每个 label 前加长度字节
        int labelsLen = 0;
        for (String label : domain.split("\\.")) labelsLen += 1 + label.length();
        int total = 12 + labelsLen + 1 + 4;

        byte[] q = new byte[total];
        q[0] = 0x12; q[1] = 0x34;      // ID
        q[2] = 0x01; q[3] = 0x00;      // RD=1
        q[4] = 0x00; q[5] = 0x01;      // QDCOUNT=1
        // 6..11 其余计数为 0

        int i = 12;
        for (String label : domain.split("\\.")) {
            byte[] lb = label.getBytes(java.nio.charset.StandardCharsets.US_ASCII);
            q[i++] = (byte) lb.length;
            System.arraycopy(lb, 0, q, i, lb.length);
            i += lb.length;
        }
        q[i++] = 0;                    // QNAME 结束
        q[i++] = 0x00; q[i++] = 0x01;  // QTYPE=A
        q[i++] = 0x00; q[i++] = 0x01;  // QCLASS=IN
        return q;
    }
}
