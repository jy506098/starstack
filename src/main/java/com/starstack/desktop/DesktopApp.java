package com.starstack.desktop;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.awt.Image;
import java.awt.Toolkit;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.File;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * StarStack 桌面客户端。
 *
 * <p>形态：一个真正的桌面程序窗口，不是"打开浏览器看网站"。
 * <ul>
 *   <li>本进程用 {@link com.starstack.StarStackApplication} 起 Spring Boot 后端
 *       （网站 + API + WebSocket 都在里面）；</li>
 *   <li>前端用 Windows 自带的 Edge/Chromium 的 <b>app 模式</b>（{@code --app=}）
 *       嵌在本窗口里显示：没有地址栏、没有标签页，看起来就是原生应用。
 *       Edge 用系统自带的即可，不需要额外依赖或联网下载 Chromium。</li>
 *   <li>窗口关闭时优雅停掉后端。</li>
 * </ul>
 *
 * <p>如果系统没有 Edge/Chromium，退回系统默认浏览器（仍可用，只是不是内嵌窗口）。
 */
public final class DesktopApp {

    /** 后端端口。80 需要管理员权限，这里用 8080 起的本地后端。 */
    private static final int BACKEND_PORT = 8080;

    private final Path dataDir;
    private Process backend;
    private Process webView;
    private JFrame frame;
    private JLabel statusLabel;
    private JProgressBar bar;

    public DesktopApp(Path dataDir) {
        this.dataDir = dataDir;
    }

    public static void main(String[] args) {
        String data = System.getProperty("STARSTACK_DATA_DIR");
        if (data == null || data.isBlank()) {
            data = System.getenv("STARSTACK_DATA_DIR");
        }
        if (data == null || data.isBlank()) {
            data = Paths.get(System.getProperty("user.home"), "AppData", "Local",
                    "StarStack", "data").toAbsolutePath().toString();
        }
        final Path dataDir = Paths.get(data).toAbsolutePath().normalize();

        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) {
                // 用默认外观即可
            }
            new DesktopApp(dataDir).start();
        });
    }

    public void start() {
        frame = new JFrame("StarStack");
        frame.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        frame.setMinimumSize(new Dimension(900, 600));
        frame.setSize(1180, 800);
        frame.setLocationRelativeTo(null);

        JPanel root = new JPanel(new BorderLayout());
        statusLabel = new JLabel("正在启动…", SwingConstants.LEFT);
        statusLabel.setFont(new Font("Microsoft YaHei UI", Font.PLAIN, 12));
        statusLabel.setBorder(BorderFactory.createEmptyBorder(6, 10, 6, 10));

        bar = new JProgressBar(0, 100);
        bar.setIndeterminate(true);
        bar.setVisible(false);

        JPanel status = new JPanel(new BorderLayout());
        status.add(statusLabel, BorderLayout.CENTER);
        status.add(bar, BorderLayout.EAST);
        status.setBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, new Color(220, 220, 220)));
        root.add(status, BorderLayout.SOUTH);

        JPanel placeholder = new JPanel(new BorderLayout());
        JLabel hint = new JLabel("正在启动 StarStack 后端…", SwingConstants.CENTER);
        hint.setFont(new Font("Microsoft YaHei UI", Font.PLAIN, 14));
        hint.setForeground(new Color(110, 110, 110));
        placeholder.add(hint, BorderLayout.CENTER);
        root.add(placeholder, BorderLayout.CENTER);

        frame.setContentPane(root);
        applyIcon();
        frame.setVisible(true);

        frame.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                shutdown();
            }
        });

        new Thread(this::boot, "starstack-boot").setDaemon(true);
        new Thread(this::watchBackend, "starstack-watch").setDaemon(true);
    }

    /** 后台启动 Spring Boot + 前端窗口。 */
    private void boot() {
        try {
            Files.createDirectories(dataDir);
        } catch (IOException ignored) {
            // 后面启动会报错，这里不重复处理
        }

        int port = BACKEND_PORT;
        if (!portIsFree(port)) {
            // 端口被占：可能是已在运行的实例，直接复用
            update("已连接到运行中的 StarStack", 100);
            openFrontend(port);
            return;
        }

        update("正在启动后端服务…", -1);
        backend = startBackend(port);
        if (backend == null) {
            update("后端启动失败，详见日志", -1);
            showError("后端启动失败", "无法启动 StarStack 后端服务。\n请检查端口 " + port
                    + " 是否被占用，或查看日志目录。");
            return;
        }

        if (!waitForPort(port, 60)) {
            update("后端启动超时", -1);
            showError("后端启动超时", "StarStack 后端在 60 秒内没有开始监听端口。");
            return;
        }

        update("正在打开窗口…", 100);
        openFrontend(port);
    }

    /**
     * 启动后端进程。用当前 JVM 的 classpath（jpackage app-image 里就是 fat jar）。
     */
    private Process startBackend(int port) {
        List<String> cmd = new ArrayList<>();
        cmd.add(javaBinary());
        cmd.add("-DSTARSTACK_DATA_DIR=" + dataDir);
        cmd.add("-Dfile.encoding=UTF-8");
        cmd.add("-Dserver.port=" + port);
        cmd.add("-Dserver.address=127.0.0.1");
        cmd.add("-jar");
        cmd.add(backendJar().toString());

        ProcessBuilder pb = new ProcessBuilder(cmd);
        pb.directory(dataDir.getParent().toFile());
        pb.redirectErrorStream(true);
        pb.redirectOutput(ProcessBuilder.Redirect.appendTo(
                dataDir.resolve("backend.log").toFile()));
        try {
            return pb.start();
        } catch (IOException e) {
            return null;
        }
    }

    /** 打开前端窗口：优先用 Edge/Chrome 的 app 模式（无地址栏的独立窗口）。 */
    private void openFrontend(int port) {
        String url = "http://127.0.0.1:" + port + "/";
        Path profile = dataDir.resolve("webview-profile");
        Path browser = findChromium();

        if (browser != null) {
            List<String> cmd = Arrays.asList(
                    browser.toString(),
                    "--app=" + url,
                    "--user-data-dir=" + profile,
                    "--window-size=1180,800",
                    "--no-first-run",
                    "--no-default-browser-check",
                    "--disable-features=Translate,InfiniteSessionRestore");
            try {
                webView = new ProcessBuilder(cmd).start();
                update("就绪", 100);
                return;
            } catch (IOException ignored) {
                // 退回默认浏览器
            }
        }
        // 退回系统默认浏览器
        try {
            if (java.awt.Desktop.isDesktopSupported()) {
                java.awt.Desktop.getDesktop().browse(URI.create(url));
                update("已在浏览器中打开", 100);
                return;
            }
        } catch (Exception ignored) {
            // 提示手动访问
        }
        showError("无法打开窗口", "请手动在浏览器访问: " + url);
    }

    /** 找系统自带的 Chromium 内核浏览器（Edge / Chrome）。 */
    private Path findChromium() {
        String pf = System.getenv("ProgramFiles(x86)");
        String pf2 = System.getenv("ProgramFiles");
        String local = System.getenv("LOCALAPPDATA");
        List<Path> candidates = new ArrayList<>();
        if (pf != null) {
            candidates.add(Paths.get(pf, "Microsoft", "Edge", "Application", "msedge.exe"));
        }
        if (pf2 != null) {
            candidates.add(Paths.get(pf2, "Microsoft", "Edge", "Application", "msedge.exe"));
            candidates.add(Paths.get(pf2, "Google", "Chrome", "Application", "chrome.exe"));
        }
        if (local != null) {
            candidates.add(Paths.get(local, "Microsoft", "Edge", "Application", "msedge.exe"));
            candidates.add(Paths.get(local, "Google", "Chrome", "Application", "chrome.exe"));
        }
        for (Path p : candidates) {
            if (Files.isRegularFile(p)) return p;
        }
        return null;
    }

    /** 监视后端进程，意外退出时提示。 */
    private void watchBackend() {
        while (backend != null && backend.isAlive()) {
            try {
                Thread.sleep(1500);
            } catch (InterruptedException e) {
                return;
            }
        }
        if (backend != null && frame != null && frame.isDisplayable()) {
            update("后端已停止", -1);
        }
    }

    private void shutdown() {
        if (webView != null) {
            webView.destroy();
            webView = null;
        }
        if (backend != null) {
            backend.destroy();
            try {
                if (!backend.waitFor(5, TimeUnit.SECONDS)) {
                    backend.destroyForcibly();
                }
            } catch (InterruptedException ignored) {
                backend.destroyForcibly();
            }
        }
        System.exit(0);
    }

    // ---------- 小工具 ----------

    private void update(String text, int percent) {
        SwingUtilities.invokeLater(() -> {
            statusLabel.setText(text);
            if (percent >= 0) {
                bar.setIndeterminate(false);
                bar.setValue(percent);
            }
        });
    }

    private void showError(String title, String message) {
        SwingUtilities.invokeLater(() -> {
            JPanel p = new JPanel(new BorderLayout(8, 8));
            p.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
            JLabel l = new JLabel("<html><b>" + title + "</b><br><br>" + message + "</html>");
            p.add(l, BorderLayout.CENTER);
            JButton ok = new JButton("关闭");
            ok.addActionListener(e -> System.exit(1));
            JPanel b = new JPanel();
            b.add(ok);
            p.add(b, BorderLayout.SOUTH);
            JFrame d = new JFrame("StarStack");
            d.setContentPane(p);
            d.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
            d.pack();
            d.setLocationRelativeTo(frame);
            d.setVisible(true);
        });
    }

    private void applyIcon() {
        try {
            Path ico = dataDir.getParent().resolve("app").resolve("StarStack.ico");
            if (!Files.isRegularFile(ico)) {
                ico = Paths.get(System.getProperty("user.dir"), "app", "StarStack.ico");
            }
            if (Files.isRegularFile(ico)) {
                Image img = Toolkit.getDefaultToolkit().createImage(ico.toFile());
                frame.setIconImage(img);
            }
        } catch (Exception ignored) {
            // 图标不是必须的
        }
    }

    private static String javaBinary() {
        String home = System.getProperty("java.home");
        Path exe = Paths.get(home, "bin", "java.exe");
        if (Files.isRegularFile(exe)) return exe.toString();
        return "java";
    }

    /** 后端 jar：app-image 布局下是 <install>/app/starstack.jar。 */
    private Path backendJar() {
        Path p = Paths.get(System.getProperty("user.dir"), "app", "starstack.jar");
        if (Files.isRegularFile(p)) return p;
        p = Paths.get(System.getProperty("user.dir"), "starstack.jar");
        if (Files.isRegularFile(p)) return p;
        // 开发模式
        Path dev = Paths.get(System.getProperty("user.dir"), "..", "..", "target", "starstack.jar");
        return dev.normalize();
    }

    private static boolean portIsFree(int port) {
        try (ServerSocket s = new ServerSocket()) {
            s.setReuseAddress(true);
            s.bind(new java.net.InetSocketAddress("127.0.0.1", port));
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    private static boolean waitForPort(int port, int timeoutSec) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(timeoutSec);
        while (System.nanoTime() < deadline) {
            try (Socket s = new Socket()) {
                s.connect(new java.net.InetSocketAddress("127.0.0.1", port), 500);
                return true;
            } catch (IOException e) {
                try {
                    Thread.sleep(300);
                } catch (InterruptedException ie) {
                    return false;
                }
            }
        }
        return false;
    }
}
