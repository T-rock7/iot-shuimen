package org.example.socket;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;

public class Test {

    // === 按需修改 ===
    private static final String HOST = "127.0.0.1"; // 你的本地服务IP
    private static final int PORT = 7779;           // 你的本地服务端口（看你应用的server.port）
    private static final int CONNECT_TIMEOUT_MS = 5000;

    // 生产日志里那帧（空格随意，大小写都行）
    private static final String HEX_FRAME =
            "68 3E 01 3E 01 68 88 22 20 FD 52 00 0C 60 01 01 01 03 15 10 17 09 25 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 10 00 10 00 10 00 10 59 22 63 22 56 22 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 AD 16";

    public static void main(String[] args) throws Exception {
        byte[] payload = hexToBytes(HEX_FRAME);

        System.out.println("[SEND] bytes length = " + payload.length);
        System.out.println("[SEND] hex         = " + toPrettyHex(payload));

        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(HOST, PORT), CONNECT_TIMEOUT_MS);
            socket.setTcpNoDelay(true);

            OutputStream os = socket.getOutputStream();
            os.write(payload);
            os.flush();

            System.out.println("[SEND] done -> " + HOST + ":" + PORT);

            // 若需要保持连接一会儿观察服务端日志，可以稍微睡一下
            Thread.sleep(500);
        }
    }

    /** 把形如 "68 3E 01 ..." 的字符串转成字节数组 */
    private static byte[] hexToBytes(String hex) {
        String cleaned = hex.replaceAll("(?i)0x", "")
                .replaceAll("[^0-9A-Fa-f]", "");
        if ((cleaned.length() & 1) == 1) {
            throw new IllegalArgumentException("非法十六进制长度: " + cleaned.length());
        }
        int len = cleaned.length() / 2;
        byte[] out = new byte[len];
        for (int i = 0; i < len; i++) {
            int hi = Character.digit(cleaned.charAt(i * 2), 16);
            int lo = Character.digit(cleaned.charAt(i * 2 + 1), 16);
            if (hi < 0 || lo < 0) {
                throw new IllegalArgumentException("包含非十六进制字符");
            }
            out[i] = (byte) ((hi << 4) | lo);
        }
        return out;
    }

    /** 打印友好的十六进制（两位大写+空格） */
    private static String toPrettyHex(byte[] data) {
        StringBuilder sb = new StringBuilder(data.length * 3);
        for (int i = 0; i < data.length; i++) {
            sb.append(String.format("%02X", data[i]));
            if (i < data.length - 1) sb.append(' ');
        }
        return sb.toString();
    }

}
