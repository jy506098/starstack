package com.starstack.desktop;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Image;
import java.awt.Toolkit;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * StarStack 桌面客户端入口。
 *
 * <p>形态：一个真正的桌面程序，而不是"打开浏览器看网站"。
 * <ul>
 *   <li>Spring Boot 后端（网站 + API + WebSocket）就在本进程里跑，
 *       端口和网站一致（80）；</li>
 *   <li>前端用系统自带的 Edge/Chromium 的 <b>app 模式</b>（{@code --app=}）
 *       打开：独立窗口、没有地址栏、没有标签页，看起来就是原生应用；</li>
 *   <li>没有 Edge/Chromium 时退回系统默认浏览器，同时保留控制窗口。</li>
 * </ul>
 *
 * <p>数据目录：优先 {@code -DSTARSTACK_DATA_DIR} / 环境变量，其次
 * {@code %LOCALAPPDATA%\StarStack\data}。
 */
public final class DesktopApp {

    /** 后端端口，和网站配置保持一致。 */
    private static final int PORT = 80;

    private final Path dataDir;
    private JFrame control;
    private JLabel status;
    private Process webView;

    public DesktopApp(Path dataDir) {
        this.dataDir = dataDir;
    }

    public static void main(String[] args) {
        final Path dataDir = resolveDataDir();
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) {
                // 用默认外观即可
            }
            new DesktopApp(dataDir).start();
        });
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

    public void start() {
        buildControlWindow();

        if (isPortInUse(PORT)) {
            update("已在运行（端口 " + PORT + "），直接打开主界面", 100);
            openFrontend();
            return;
        }

        update("正在启动后端服务…", -1);

        // SpringApplication.run() 会一直阻塞到应用关闭，所以后端必须放到单独的
        // 线程里跑，这里另起一个线程去等端口，起来了再开界面。
        final Thread backend = new Thread(() -> {
            try {
                Files.createDirectories(dataDir);
            } catch (IOException ignored) {
                // 后面启动会报错，这里不重复处理
            }
            try {
                com.starstack.StarStackApplication.startServer(dataDir);
            } catch (Throwable t) {
                showError("后端启动失败", String.valueOf(t.getMessage()));
            }
        }, "starstack-backend");
        backend.setDaemon(true);
        backend.start();

        final Thread waiter = new Thread(() -> {
            if (!waitForPort(PORT, 120)) {
                showError("后端启动超时", "StarStack 后端在 120 秒内没有开始监听端口 " + PORT + "。");
                return;
            }
            update("服务已就绪", 100);
            openFrontend();
        }, "starstack-waiter");
        waiter.setDaemon(true);
        waiter.start();
    }

    /** 打开前端窗口：优先用 Edge/Chrome 的 app 模式（无地址栏的独立窗口）。 */
    private void openFrontend() {
        final String url = "http://127.0.0.1:" + PORT + "/";
        final Path browser = findChromium();

        if (browser != null) {
            final List<String> cmd = Arrays.asList(
                    browser.toString(),
                    "--app=" + url,
                    "--user-data-dir=" + dataDir.resolve("webview-profile"),
                    "--window-size=1280,860",
                    "--no-first-run",
                    "--no-default-browser-check",
                    "--disable-features=Translate,InfiniteSessionRestore");
            try {
                webView = new ProcessBuilder(cmd).start();
                return;
            } catch (IOException ignored) {
                // 退回默认浏览器
            }
        }
        try {
            if (java.awt.Desktop.isDesktopSupported()) {
                java.awt.Desktop.getDesktop().browse(URI.create(url));
                return;
            }
        } catch (Exception ignored) {
            // 提示手动访问
        }
        showError("无法打开窗口", "请手动在浏览器访问: " + url);
    }

    // ---------- 控制窗口 ----------

    private void buildControlWindow() {
        control = new JFrame("StarStack");
        control.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        control.setMinimumSize(new Dimension(380, 170));
        control.setSize(420, 200);
        control.setLocationRelativeTo(null);

        JPanel root = new JPanel(new BorderLayout(8, 8));
        root.setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));

        JLabel title = new JLabel("StarStack");
        title.setFont(new Font("Microsoft YaHei UI", Font.BOLD, 16));
        root.add(title, BorderLayout.NORTH);

        status = new JLabel("正在启动…", SwingConstants.LEFT);
        status.setFont(new Font("Microsoft YaHei UI", Font.PLAIN, 12));
        status.setForeground(new Color(70, 70, 70));
        root.add(status, BorderLayout.CENTER);

        JPanel buttons = new JPanel();
        buttons.setLayout(new javax.swing.BoxLayout(buttons, javax.swing.BoxLayout.X_AXIS));
        JButton open = new JButton("打开主界面");
        open.addActionListener(e -> openFrontend());
        JButton exit = new JButton("退出");
        exit.addActionListener(e -> System.exit(0));
        buttons.add(open);
        buttons.add(javax.swing.Box.createHorizontalStrut(8));
        buttons.add(exit);
        root.add(buttons, BorderLayout.SOUTH);

        control.setContentPane(root);
        applyIcon();
        control.setVisible(true);

        control.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                // 关掉控制窗口不退出服务，只是隐藏
                control.setVisible(false);
            }
        });
    }

    private void update(String text, int percent) {
        SwingUtilities.invokeLater(() -> {
            if (status != null) status.setText(text);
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
            d.setLocationRelativeTo(control);
            d.setVisible(true);
        });
    }

    private void applyIcon() {
        try {
            Path ico = Paths.get(System.getProperty("user.dir"), "icon.ico");
            if (!Files.isRegularFile(ico)) {
                ico = Paths.get(System.getProperty("user.home"), "AppData", "Local",
                        "StarStack", "icon.ico");
            }
            if (Files.isRegularFile(ico)) {
                Image img = Toolkit.getDefaultToolkit().createImage(ico.toString());
                control.setIconImage(img);
            }
        } catch (Exception ignored) {
            // 图标不是必须的
        }
    }

    // ---------- 小工具 ----------

    static boolean isPortInUse(int port) {
        try (java.net.Socket s = new java.net.Socket()) {
            s.connect(new java.net.InetSocketAddress("127.0.0.1", port), 800);
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    static boolean waitForPort(int port, int timeoutSec) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(timeoutSec);
        while (System.nanoTime() < deadline) {
            if (isPortInUse(port)) return true;
            try {
                Thread.sleep(300);
            } catch (InterruptedException ie) {
                return false;
            }
        }
        return false;
    }

    /** 找系统自带的 Chromium 内核浏览器（Edge / Chrome）。 */
    static Path findChromium() {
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
}
