/*
 * SkinHttpServer — 在 MC 插件进程内起一个极小的 HTTP 服务，把选择器 NPC 的
 * PNG 皮肤公开出去，让客户端能按 profile 的 "url" 字段下载。
 *
 * 为什么需要它：现代 MC 客户端拿到玩家 profile 的 "textures" 属性后，只会按
 * 里面的 "url" 去下载皮肤（base64 内联的 "texture" 字段客户端不认，Paper 的
 * CraftPlayerTextures 反编译也证实它只生成/解析 url）。早先插件用
 * data:image/png;base64,... 作 url，客户端下载失败，于是回退成默认 Steve 皮肤。
 *
 * 所以必须给一个客户端能访问到的真实 http:// 地址。这里用 JDK 自带的
 * com.sun.net.httpserver，不引入任何第三方依赖。
 *
 * 对外地址用本机在局域网中的 IPv4 —— 客户端从 10.0.0.2 连过来，走这个地址
 * 才能取到。地址在启动时探测一次；探测不到就退化成 127.0.0.1（仅本机可用）。
 */

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.Enumeration;

public class SkinHttpServer {

    /** 皮肤 HTTP 端口。选一个不与 MC(25565)/RCON(25575)/核心(25580) 冲突的。 */
    public static final int PORT = 25581;

    private final HttpServer server;
    private final String publicUrl;

    private SkinHttpServer(HttpServer server, String publicUrl) {
        this.server = server;
        this.publicUrl = publicUrl;
    }

    /**
     * 启动皮肤服务。
     *
     * @param pngPath 皮肤 PNG 路径
     * @param log     日志回调（可直接传 plugin.getLogger()::info）
     * @param forcedHost 强制使用的对外 host（null = 自动探测）。
     *                   admin 可在配置里写死，避免多网卡环境探测到虚拟网卡地址。
     * @return 服务实例；失败返回 null（调用方应回退到无皮肤）
     */
    public static SkinHttpServer start(Path pngPath, java.util.function.Consumer<String> log,
                                       String forcedHost) {
        try {
            if (!Files.isRegularFile(pngPath)) {
                log.accept("[SkinHttp] 皮肤文件不存在: " + pngPath);
                return null;
            }
            byte[] png = Files.readAllBytes(pngPath);

            HttpServer http = HttpServer.create(new InetSocketAddress("0.0.0.0", PORT), 0);
            http.createContext("/skin.png", (HttpExchange ex) -> {
                try {
                    byte[] path = ex.getRequestURI().getPath().getBytes(StandardCharsets.UTF_8);
                    if (!"/skin.png".equals(new String(path, StandardCharsets.UTF_8))) {
                        ex.sendResponseHeaders(404, -1);
                        return;
                    }
                    ex.getResponseHeaders().add("Content-Type", "image/png");
                    ex.getResponseHeaders().add("Cache-Control", "no-cache");
                    ex.sendResponseHeaders(200, png.length);
                    try (OutputStream out = ex.getResponseBody()) {
                        out.write(png);
                    }
                } catch (IOException ignored) {
                    // 客户端中途断开是常事，忽略即可
                } finally {
                    ex.close();
                }
            });
            http.setExecutor(java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "SkinHttp");
                t.setDaemon(true);
                return t;
            }));
            http.start();

            String host = (forcedHost != null && !forcedHost.isBlank())
                    ? forcedHost.trim()
                    : detectLanAddress();
            String url = "http://" + host + ":" + PORT + "/skin.png";
            log.accept("[SkinHttp] 皮肤服务已启动: " + url + "  (" + png.length + " bytes)");
            return new SkinHttpServer(http, url);
        } catch (Exception e) {
            log.accept("[SkinHttp] 启动失败: " + e);
            return null;
        }
    }

    /** 供客户端访问的皮肤 URL。 */
    public String getPublicUrl() {
        return publicUrl;
    }

    public void stop() {
        if (server != null) server.stop(0);
    }

    /**
     * 探测本机在局域网中的 IPv4 地址。
     *
     * 难点：机器上常有多块网卡（VirtualBox/VMware 虚拟网卡也是 192.168.x，
     * 客户端根本走不到）。所以按优先级挑：
     *   1. 10.x 开头的地址 —— 真实局域网最常见的段，且虚拟网卡不会用 10.x；
     *   2. 非虚拟网卡（网卡名不含 VirtualBox/VMware/Virtual/Hyper-V/TAP 等）；
     *   3. 其它私有地址；
     *   4. 任意非回环地址。
     * 若都不合适，回环地址（仅本机可见，客户端取不到皮肤）。
     */
    private static String detectLanAddress() {
        String tenX = null;        // 10.x —— 首选
        String realNic = null;     // 非虚拟网卡上的私有地址
        String privateAddr = null;
        String anyAddr = null;

        try {
            Enumeration<NetworkInterface> nics = NetworkInterface.getNetworkInterfaces();
            for (NetworkInterface nic : Collections.list(nics)) {
                if (!nic.isUp() || nic.isLoopback()) continue;
                boolean virtual = isVirtualNic(nic.getName());
                for (InetAddress addr : Collections.list(nic.getInetAddresses())) {
                    if (!(addr instanceof Inet4Address) || addr.isLoopbackAddress()) continue;
                    String ip = addr.getHostAddress();
                    if (anyAddr == null) anyAddr = ip;
                    if (ip.startsWith("10.") && tenX == null) tenX = ip;
                    if (isPrivate(ip)) {
                        if (privateAddr == null) privateAddr = ip;
                        if (!virtual && realNic == null) realNic = ip;
                    }
                }
            }
        } catch (Exception ignored) {
            // 探测失败就用回环
        }
        if (tenX != null) return tenX;
        if (realNic != null) return realNic;
        if (privateAddr != null) return privateAddr;
        if (anyAddr != null) return anyAddr;
        return "127.0.0.1";
    }

    /** 虚拟网卡名识别：这些网段的地址客户端访问不到。 */
    private static boolean isVirtualNic(String nicName) {
        if (nicName == null) return false;
        String n = nicName.toLowerCase();
        return n.contains("virtualbox")
                || n.contains("vbox")
                || n.contains("vmware")
                || n.contains("hyper-v")
                || n.contains("tap")
                || n.contains("loopback")
                || n.contains("bluetooth");
    }

    private static boolean isPrivate(String ip) {
        if (ip.startsWith("10.")) return true;
        if (ip.startsWith("192.168.")) return true;
        if (ip.startsWith("172.")) {
            try {
                int second = Integer.parseInt(ip.split("\\.")[1]);
                return second >= 16 && second <= 31;
            } catch (Exception e) {
                return false;
            }
        }
        return false;
    }
}
