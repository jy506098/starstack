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

    public static void main(String[] args) {
        final Path dataDir = resolveDataDir();

        // 先把界面画出来（EDT），后端在后台线程启动
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) {
                // 用默认外观即可
            }
            new DesktopClient().show();
        });

        final Thread backend = new Thread(() -> {
            try {
                com.starstack.StarStackApplication.startServer(dataDir);
            } catch (Throwable t) {
                System.err.println("[StarStack] 后端启动失败: " + t);
            }
        }, "starstack-backend");
        // 不用守护线程：即使界面起不来（比如没有桌面环境），后端也要继续跑着
        backend.start();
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
