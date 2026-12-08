import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/**
 * 用 Java 控制 StarStack CodingCore。
 *
 * 用法：
 *   java Client.java "status"
 *   java Client.java --host 10.0.0.2 --port 25580 "mc op jy_jy"
 *
 * 当库用：
 *   try (CodingCoreClient core = new CodingCoreClient("127.0.0.1", 25580)) {
 *       System.out.println(core.command("give jy_jy minecraft:diamond 64"));
 *   }
 */
public class Client {

    /** 核心客户端（可复用）。 */
    static class CodingCoreClient implements AutoCloseable {
        private final Socket sock;
        private final BufferedReader in;
        private final PrintWriter out;

        CodingCoreClient(String host, int port, String token) throws Exception {
            sock = new Socket();
            sock.connect(new InetSocketAddress(host, port), 10000);
            sock.setSoTimeout(15000);
            in = new BufferedReader(new InputStreamReader(sock.getInputStream(), StandardCharsets.UTF_8));
            out = new PrintWriter(sock.getOutputStream(), true);
            if (token != null && !token.isBlank()) {
                // token 模式：首行带前缀
                out.println("token=" + token);
                in.readLine();
            } else {
                in.readLine();          // 丢掉欢迎行
            }
        }

        public String command(String cmd) throws Exception {
            out.println(cmd);
            return in.readLine();
        }

        @Override
        public void close() {
            try { sock.close(); } catch (Exception ignored) { }
        }
    }

    public static void main(String[] args) throws Exception {
        String host = "127.0.0.1";
        int port = 25580;
        String token = "";
        StringBuilder cmd = new StringBuilder();

        for (int i = 0; i < args.length; i++) {
            if (args[i].equals("--host") && i + 1 < args.length)      { host = args[++i]; }
            else if (args[i].equals("--port") && i + 1 < args.length) { port = Integer.parseInt(args[++i]); }
            else if (args[i].equals("--token") && i + 1 < args.length) { token = args[++i]; }
            else { if (cmd.length() > 0) cmd.append(' '); cmd.append(args[i]); }
        }
        if (cmd.length() == 0) {
            System.out.println("用法: java Client.java [options] <command>");
            return;
        }
        try (CodingCoreClient core = new CodingCoreClient(host, port, token)) {
            // 控制台按 UTF-8 输出，避免中文乱码
            java.io.PrintStream out = new java.io.PrintStream(
                    System.out, true, StandardCharsets.UTF_8);
            out.println(core.command(cmd.toString()));
        }
    }
}
