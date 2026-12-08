import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/**
 * 最小 RCON 客户端（Minecraft RCON 协议）。
 *
 * 包格式：长度(int) + 请求id(int) + 类型(int) + 字符串 + 两个 \0
 * 类型：3 = AUTH, 2 = EXEC, 0 = RESPONSE, 2(id=-1) = AUTH 失败
 *
 * 注意：Paper 26.3 的 AUTH 成功响应是 type=2 且请求 id 与请求一致，
 * 失败是 id = -1（不要按 type 判断成败）。
 */
public class RconClient implements AutoCloseable {
    private final Socket socket;
    private final DataInputStream in;
    private final DataOutputStream out;
    private final java.nio.charset.Charset charset;
    private int requestId = 1;

    public RconClient(String host, int port, String password) throws IOException {
        this(host, port, password, java.nio.charset.Charset.defaultCharset());
    }

    /**
     * @param charset MC 控制台输出的编码。Paper 在中文 Windows 上按 GBK 输出，
     *                 用默认平台编码最保险（可用 rcon.charset 覆盖）。
     */
    public RconClient(String host, int port, String password, java.nio.charset.Charset charset)
            throws IOException {
        this.charset = charset;
        socket = new Socket();
        socket.connect(new InetSocketAddress(host, port), 5000);
        socket.setSoTimeout(5000);
        in = new DataInputStream(socket.getInputStream());
        out = new DataOutputStream(socket.getOutputStream());
        if (!auth(password)) {
            throw new IOException("RCON 认证失败");
        }
    }

    private boolean auth(String password) throws IOException {
        send(3, password);
        Response r = read();
        return r != null && r.id != -1;
    }

    /** 执行一条控制台命令，返回输出文本（失败时抛 IOException）。 */
    public String exec(String command) throws IOException {
        int id = requestId++;
        send(id, 2, command);
        StringBuilder sb = new StringBuilder();
        while (true) {
            Response r = read();
            if (r == null) break;
            if (r.id != id) continue;              // 别的请求的包
            if (r.body.isEmpty()) break;           // 空包 = 响应结束
            sb.append(r.body);
            socket.setSoTimeout(300);
            try {
                Response more = read();
                if (more != null && more.id == id) sb.append(more.body);
            } catch (java.net.SocketTimeoutException ignored) {
            } finally {
                socket.setSoTimeout(5000);
            }
            break;
        }
        return sb.toString();
    }

    private void send(int type, String body) throws IOException {
        send(requestId++, type, body);
    }

    private void send(int id, int type, String body) throws IOException {
        byte[] payload = body.getBytes(StandardCharsets.UTF_8);
        int len = payload.length + 10;             // id + type + payload + 2 nulls
        // 整个包一次性写出：拆成多次 write 会被 Paper 的 RCON 读包逻辑判为异常并 RST 连接。
        byte[] packet = new byte[len + 4];
        putIntLE(packet, 0, len);
        putIntLE(packet, 4, id);
        putIntLE(packet, 8, type);
        System.arraycopy(payload, 0, packet, 12, payload.length);
        // packet[len-2], packet[len-1] 已是 0（两个结尾 null）
        out.write(packet);
        out.flush();
    }

    private static void putIntLE(byte[] buf, int off, int value) {
        buf[off]     = (byte) (value & 0xFF);
        buf[off + 1] = (byte) ((value >>> 8) & 0xFF);
        buf[off + 2] = (byte) ((value >>> 16) & 0xFF);
        buf[off + 3] = (byte) ((value >>> 24) & 0xFF);
    }

    /** RCON 是小端序，DataInputStream 默认大端，必须自己读。 */
    private static int readIntLE(DataInputStream stream) throws IOException {
        int b1 = stream.readUnsignedByte();
        int b2 = stream.readUnsignedByte();
        int b3 = stream.readUnsignedByte();
        int b4 = stream.readUnsignedByte();
        return b1 | (b2 << 8) | (b3 << 16) | (b4 << 24);
    }

    private Response read() throws IOException {
        int len = readIntLE(in);
        if (len < 10 || len > 4 * 1024 * 1024) throw new IOException("RCON 响应长度异常: " + len);
        byte[] data = new byte[len];
        in.readFully(data);
        int id = (data[0] & 0xFF) | ((data[1] & 0xFF) << 8) | ((data[2] & 0xFF) << 16) | ((data[3] & 0xFF) << 24);
        int type = (data[4] & 0xFF) | ((data[5] & 0xFF) << 8) | ((data[6] & 0xFF) << 16) | ((data[7] & 0xFF) << 24);
        String body = new String(data, 8, len - 10, charset);
        return new Response(id, type, body);
    }

    @Override
    public void close() {
        try { socket.close(); } catch (IOException ignored) { }
    }

    private record Response(int id, int type, String body) { }
}
