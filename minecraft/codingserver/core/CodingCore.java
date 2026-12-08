import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicLong;

/**
 * CodingCore —— StarStack 的可编程 MC 核心。
 *
 * 行为：
 *  - 监听 TCP（默认 127.0.0.1:25580），一行一条指令；
 *  - 把 "mc ..." 开头的指令通过 RCON 转给正在运行的 Paper 服务器；
 *  - "open"/"close" 控制水龙头（水龙头 = 核心的总闸），关闭时拒绝所有 MC 指令；
 *  - 任何语言都能连：只要能发 TCP 文本即可（附 Python / Java 客户端示例）。
 */
public class CodingCore {

    private final Config config;
    private final AtomicLong commandCount = new AtomicLong();
    private volatile boolean faucetOpen = true;

    public CodingCore(Config config) {
        this.config = config;
    }

    public static void main(String[] args) throws Exception {
        Config config = Config.load();
        CodingCore core = new CodingCore(config);
        core.serve();
    }

    private void serve() throws IOException {
        try (ServerSocket server = new ServerSocket()) {
            server.setReuseAddress(true);
            server.bind(new InetSocketAddress(config.coreBind(), config.corePort()));
            System.out.println("[CodingCore] listening on " + config.coreBind() + ":" + config.corePort());
            System.out.println("[CodingCore] rcon -> " + config.rconHost() + ":" + config.rconPort());
            System.out.println("[CodingCore] faucet " + (faucetOpen ? "open" : "closed"));
            while (true) {
                Socket client = server.accept();
                Thread t = new Thread(() -> handle(client), "client-" + client.getPort());
                t.setDaemon(true);
                t.start();
            }
        }
    }

    private void handle(Socket client) {
        try (Socket sock = client;
             BufferedReader in = new BufferedReader(
                     new InputStreamReader(sock.getInputStream(), StandardCharsets.UTF_8));
             PrintWriter out = new PrintWriter(
                     new java.io.OutputStreamWriter(sock.getOutputStream(), StandardCharsets.UTF_8), true)) {

            sock.setSoTimeout(0);   // 客户端可以长时间不发言
            out.println("OK: CodingCore ready (\"help\" for commands)");

            String line;
            while ((line = in.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) continue;

                if (config.requireToken()) {
                    String prefix = "token=" + config.token() + " ";
                    if (!line.startsWith(prefix)) {
                        out.println("ERR: bad or missing token");
                        continue;
                    }
                    line = line.substring(prefix.length()).trim();
                }

                String reply = dispatch(line);
                out.println(reply);
                commandCount.incrementAndGet();
            }
        } catch (IOException ignored) {
            // 客户端断开
        }
    }

    /** 处理一条指令，返回要回给客户端的整段文本。 */
    String dispatch(String line) {
        String lower = line.toLowerCase();

        if (lower.equals("help")) {
            return "OK: commands = status | open | close | mc <console cmd> | give <p> <item> [n]"
                 + " | tp <p> <x> <y> <z> | cmd <p> <cmd>";
        }
        if (lower.equals("status")) {
            return "OK: faucet=" + (faucetOpen ? "open" : "closed")
                 + " mc=" + (mcOnline() ? "online" : "offline")
                 + " commands=" + commandCount.get();
        }
        if (lower.equals("open")) {
            faucetOpen = true;
            return "OK: faucet opened";
        }
        if (lower.equals("close")) {
            faucetOpen = false;
            return "OK: faucet closed";
        }

        String mcCmd = null;
        if (lower.startsWith("mc ")) {
            mcCmd = line.substring(3).trim();
        } else if (lower.startsWith("give ")) {
            mcCmd = "give " + line.substring(5).trim();
        } else if (lower.startsWith("tp ")) {
            mcCmd = "tp " + line.substring(3).trim();
        } else if (lower.startsWith("cmd ")) {
            String rest = line.substring(4).trim();
            int sp = rest.indexOf(' ');
            if (sp < 0) return "ERR: usage: cmd <player> <command>";
            mcCmd = "execute as " + rest.substring(0, sp)
                  + " run " + rest.substring(sp + 1).trim();
        } else {
            return "ERR: unknown command (\"help\" for list)";
        }

        if (!faucetOpen) return "ERR: faucet is closed";
        if (mcCmd.isEmpty()) return "ERR: empty command";

        try (RconClient rcon = new RconClient(config.rconHost(), config.rconPort(), config.rconPassword(), config.charset())) {
            String out = rcon.exec(mcCmd);
            if (out == null || out.isBlank()) return "OK: " + mcCmd;
            return "OK: " + out.trim();
        } catch (IOException e) {
            return "ERR: MC server unreachable (" + e.getMessage() + ")";
        }
    }

    private boolean mcOnline() {
        try (RconClient rcon = new RconClient(config.rconHost(), config.rconPort(), config.rconPassword(), config.charset())) {
            String out = rcon.exec("list");
            return out != null && !out.isBlank();
        } catch (IOException e) {
            return false;
        }
    }
}
