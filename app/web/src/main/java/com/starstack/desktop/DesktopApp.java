package com.starstack.desktop;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * StarStack 桌面客户端入口。
 *
 * <p>形态：真正的桌面软件，**不依赖任何浏览器**，也**不需要用户装 Java**
 * （安装包里已经带好运行时）。
 * <ul>
 *   <li>Spring Boot 后端（网站 + API + WebSocket）跑在同一个进程里，端口和网站一致；</li>
 *   <li>界面是原生 Swing 窗口（{@link DesktopClient}），数据走后端的 JSON 接口；</li>
 *   <li>数据目录：优先 {@code -DSTARSTACK_DATA_DIR} / 环境变量，其次
 *       {@code %LOCALAPPDATA%\StarStack\data}。</li>
 * </ul>
 */
public final class DesktopApp {

    private DesktopApp() {
    }

    /** 写一行诊断日志到 %TEMP%\desktrace.log（排查界面没出来的问题）。 */
    static void trace(String msg) {
        try {
            java.nio.file.Files.writeString(
                    java.nio.file.Paths.get(System.getProperty("java.io.tmpdir"), "desktrace.log"),
                    java.time.LocalTime.now() + " " + msg + System.lineSeparator(),
                    java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
        } catch (Exception ignored) {
            // 日志失败不影响主流程
        }
    }

    public static void main(String[] args) {
        trace("main enter, headless=" + java.awt.GraphicsEnvironment.isHeadless());
        final Path dataDir = resolveDataDir();

        // 界面在 EDT 上画
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) {
                // 用默认外观
            }
            try {
                trace("EDT: building client");
                new DesktopClient().show();
                trace("EDT: client shown");
            } catch (Throwable t) {
                trace("EDT EXCEPTION: " + t);
                System.err.println("[StarStack] 界面启动失败: " + t);
            }
        });

        // 后端跑在主线程上（阻塞）。这样即使界面起不来，进程也不会退出——
        // 主线程本身就是非守护线程，JVM 会一直活着。
        Runtime.getRuntime().addShutdownHook(new Thread(() -> trace("SHUTDOWN HOOK"), "starstack-shutdown"));
        try {
            com.starstack.StarStackApplication.startServer(dataDir);
            trace("backend run() returned");
        } catch (Throwable t) {
            trace("backend FAILED: " + t);
            System.err.println("[StarStack] 后端启动失败: " + t);
            System.exit(1);
        }
    }

    private static Path resolveDataDir() {
        String dir = System.getProperty("STARSTACK_DATA_DIR");
        if (dir == null || dir.isBlank()) dir = System.getenv("STARSTACK_DATA_DIR");
        if (dir == null || dir.isBlank()) {
            dir = Paths.get(System.getProperty("user.home"), "AppData", "Local",
                    "StarStack", "data").toString();
        }
        return Paths.get(dir).toAbsolutePath().normalize();
    }
}
