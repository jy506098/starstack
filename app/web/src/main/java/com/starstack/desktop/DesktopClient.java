package com.starstack.desktop;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.Scrollable;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Container;
import java.awt.Insets;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.Rectangle;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.File;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * StarStack 原生桌面客户端。
 *
 * <p>不内嵌任何浏览器：界面全部用 Swing 画，版式和配色照抄网站的
 * {@code static/css/style.css}（导航栏、1100px 容器、hero、卡片、切角），
 * 数据走后端的 JSON 接口（{@code /api/desktop/**}）。后端跑在同一个进程里。
 */
public final class DesktopClient {

    private static final String BASE =
            System.getProperty("starstack.base", "http://127.0.0.1:80");
    private static final ObjectMapper JSON = new ObjectMapper();

    private final HttpClient http = HttpClient.newBuilder()
            .cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ALL))
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    private final Map<String, JComponent> pages = new LinkedHashMap<>();

    private JFrame frame;
    private CardLayout cards;
    private JPanel content;

    // 导航栏
    private MixedLabel navPoints;
    private MixedLabel navVip;
    private JButton navUser;
    private JPopupMenu userMenu;

    // 首页
    private JPanel homeLatest;
    private JPanel homeAuth;

    // 留言板
    private JPanel boardArea;
    private JTextArea postArea;

    // 其它页的内容面板
    private JPanel gamesPane;
    private JPanel storePane;
    private JPanel inventoryPane;
    private JPanel tasksPane;
    private JPanel vipPane;
    private JPanel rechargePane;
    private JPanel mediaPane;
    private JPanel settingsPane;

    // 账号
    private JTextField userField;
    private javax.swing.JPasswordField passField;
    private JTextField phoneField;

    private java.awt.TrayIcon tray;
    private java.awt.Image appIcon;

    private String currentPage = "home";
    private final Map<String, JButton> navLinks = new LinkedHashMap<>();
    private JComponent homeLatestSection;

    private String username = "";
    private long points;
    private String vipTier = "";
    private boolean loggedIn;
    private volatile boolean connected;
    private int tick;

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) {
                // 用默认外观
            }
            new DesktopClient().show();
        });
    }

    public void show() {
        frame = new JFrame("StarStack");
        frame.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        frame.setSize(1180, 760);
        frame.setMinimumSize(new Dimension(960, 620));
        frame.setLocationRelativeTo(null);
        frame.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                // 关闭按钮只隐藏窗口：网站（后端）继续运行，托盘图标可以再打开或退出
                DesktopApp.trace("windowClosing -> hide");
                frame.setVisible(false);
                if (tray != null) {
                    tray.displayMessage("StarStack", "网站仍在运行。右键托盘图标可显示窗口或退出。",
                            java.awt.TrayIcon.MessageType.INFO);
                }
            }
        });

        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(UiTheme.BG1);
        root.setOpaque(false);
        root.add(buildNavbar(), BorderLayout.NORTH);

        content = new JPanel(new CardLayout());
        content.setOpaque(false);
        cards = (CardLayout) content.getLayout();
        root.add(content, BorderLayout.CENTER);

        addPage("home", buildHomePage());
        addPage("board", buildBoardPage());
        addPage("games", buildGamesPage());
        addPage("media", buildMediaPage());
        addPage("store", buildStorePage());
        addPage("inventory", buildInventoryPage());
        addPage("tasks", buildTasksPage());
        addPage("vip", buildVipPage());
        addPage("recharge", buildRechargePage());
        addPage("settings", buildSettingsPage());
        addPage("account", buildAccountPage());

        JPanel bg = new JPanel(new BorderLayout()) {
            @Override
            protected void paintComponent(java.awt.Graphics g) {
                UiTheme.paintBackground(g, getWidth(), getHeight());
            }
        };
        bg.setOpaque(false);
        bg.add(root, BorderLayout.CENTER);
        frame.setContentPane(bg);
        applyIcon();
        frame.setVisible(true);
        DesktopApp.trace("frame visible " + frame.getSize());

        // 后端要二十多秒才起来：没连上时每 5 秒重试，连上后每 15 秒刷新
        // 调试用：把界面直接渲染成 PNG（不依赖窗口是否在前台）
        String snap = System.getProperty("starstack.snapshot");
        if (snap != null && !snap.isBlank()) {
            javax.swing.Timer st = new javax.swing.Timer(6000, e -> {
                try {
                    java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(
                            frame.getWidth(), frame.getHeight(), java.awt.image.BufferedImage.TYPE_INT_ARGB);
                    java.awt.Graphics2D g2 = img.createGraphics();
                    frame.getContentPane().paint(g2);
                    g2.dispose();
                    javax.imageio.ImageIO.write(img, "png", new File(snap));
                    frame.dispose();
                    System.exit(0);
                } catch (Throwable t) {
                    System.err.println("[StarStack] 快照失败: " + t);
                }
            });
            st.setRepeats(false);
            st.start();
        }

        installTray();
        startKeepAlive();

        refreshAsync();
        javax.swing.Timer timer = new javax.swing.Timer(5000, e -> {
            if (!connected || (++tick % 3 == 0)) refreshAsync();
        });
        timer.setRepeats(true);
        timer.start();
    }

    /** 托盘图标：窗口隐藏后从这里显示或退出。 */
    private void installTray() {
        if (!java.awt.SystemTray.isSupported()) {
            DesktopApp.trace("tray not supported");
            return;
        }
        try {
            java.awt.Image img = appIcon;
            if (img == null) {
                java.awt.image.BufferedImage bi = new java.awt.image.BufferedImage(16, 16,
                        java.awt.image.BufferedImage.TYPE_INT_ARGB);
                java.awt.Graphics2D g = bi.createGraphics();
                g.setColor(UiTheme.CYAN);
                g.fillOval(1, 1, 14, 14);
                g.dispose();
                img = bi;
            }
            java.awt.PopupMenu menu = new java.awt.PopupMenu();
            java.awt.MenuItem show = new java.awt.MenuItem("显示窗口");
            show.addActionListener(e -> showWindow());
            java.awt.MenuItem quit = new java.awt.MenuItem("退出 StarStack");
            quit.addActionListener(e -> {
                DesktopApp.trace("tray quit");
                System.exit(0);
            });
            menu.add(show);
            menu.add(quit);
            tray = new java.awt.TrayIcon(img, "StarStack（网站运行中）", menu);
            tray.setImageAutoSize(true);
            tray.addActionListener(e -> showWindow());
            java.awt.SystemTray.getSystemTray().add(tray);
            DesktopApp.trace("tray installed");
        } catch (Throwable t) {
            DesktopApp.trace("tray failed: " + t);
        }
    }

    private void showWindow() {
        SwingUtilities.invokeLater(() -> {
            if (frame == null || !frame.isDisplayable()) {
                show();
                return;
            }
            frame.setVisible(true);
            frame.toFront();
            frame.requestFocus();
        });
    }

    /**
     * 保活线程（非守护）。
     *
     * <p>窗口隐藏后 AWT 的事件线程会结束，而 Tomcat 的线程是守护线程，
     * 没有这个线程 JVM 会直接退出，网站就跟着没了。
     */
    private void startKeepAlive() {
        Thread t = new Thread(() -> {
            while (true) {
                try {
                    Thread.sleep(60_000L);
                } catch (InterruptedException e) {
                    return;
                }
            }
        }, "starstack-keepalive");
        t.setDaemon(false);
        t.start();
    }

    /** 窗口 / 任务栏图标：优先用包内的 icon.png，其次安装目录里的。 */
    private void applyIcon() {
        try {
            java.awt.Image img = null;
            java.net.URL res = DesktopClient.class.getResource("/icon.png");
            if (res != null) {
                javax.swing.ImageIcon ic = new javax.swing.ImageIcon(res);
                if (ic.getIconWidth() > 0) img = ic.getImage();
            }
            if (img == null) {
                for (File f : iconCandidates()) {
                    if (!f.isFile()) continue;
                    javax.swing.ImageIcon ic = new javax.swing.ImageIcon(f.getAbsolutePath());
                    if (ic.getIconWidth() > 0) { img = ic.getImage(); break; }
                }
            }
            if (img == null) return;
            appIcon = img;
            frame.setIconImage(img);
            try { java.awt.Taskbar.getTaskbar().setIconImage(img); } catch (Throwable ignored) { }
        } catch (Throwable ignored) {
            // 图标不是必须的
        }
    }

    private List<File> iconCandidates() {
        List<File> out = new ArrayList<>();
        out.add(new File("app/icon.png"));
        out.add(new File("icon.png"));
        out.add(new File(System.getProperty("user.dir"), "app/icon.png"));
        try {
            java.net.URL loc = DesktopClient.class.getProtectionDomain().getCodeSource().getLocation();
            File jar = new File(loc.toURI());
            File dir = jar.isDirectory() ? jar : jar.getParentFile();
            if (dir != null) {
                out.add(new File(dir, "icon.png"));
                if (dir.getParentFile() != null) out.add(new File(dir.getParentFile(), "icon.png"));
            }
        } catch (Throwable ignored) {
            // 拿不到代码位置就只用上面的候选
        }
        return out;
    }

    // ---------------------------------------------------------------- 导航栏

    private JPanel buildNavbar() {
        JPanel nav = new JPanel(new BorderLayout()) {
            @Override
            protected void paintComponent(java.awt.Graphics g) {
                super.paintComponent(g);
                // .navbar::after 的渐变线（画在底边）。
                // 必须用 Graphics 副本：paintComponent 和 paintChildren 共用同一个 Graphics，
                // 在这里 translate 会把子组件整体下移并被自身裁掉（导航栏内容全消失）。
                java.awt.Graphics g2 = g.create();
                g2.translate(0, getHeight() - 1);
                UiTheme.paintNavLine(g2, getWidth(), 1);
                g2.dispose();
            }
        };
        nav.setBackground(new Color(10, 14, 39, 217));   // rgba(10,14,39,.85)
        nav.setBorder(BorderFactory.createEmptyBorder(
                UiTheme.NAV_PAD_V, UiTheme.NAV_PAD_H, UiTheme.NAV_PAD_V + 1, UiTheme.NAV_PAD_H));

        JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 18, 0));
        left.setBackground(UiTheme.BG1);
        JLabel star = new JLabel("★");
        star.setFont(UiTheme.mono(java.awt.Font.BOLD, 20));
        star.setForeground(UiTheme.GOLD);
        left.add(star);
        left.add(UiTheme.brand("STARSTACK"));
        left.add(navLink("首页", "home"));
        left.add(navLink("留言板", "board"));
        left.add(navLink("游戏", "games"));
        left.add(navLink("影视", "media"));

        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        right.setBackground(UiTheme.BG1);
        navPoints = new MixedLabel("", 14, java.awt.Font.PLAIN, UiTheme.MUTED, 0.02, true);
        navVip = new MixedLabel("", 14, java.awt.Font.PLAIN, UiTheme.MUTED, 0.02, true);
        navUser = new UserTrigger();
        right.add(navPoints);
        right.add(navVip);
        right.add(navUser);

        nav.add(left, BorderLayout.WEST);
        nav.add(right, BorderLayout.EAST);
        return nav;
    }

    private JButton navLink(String text, String page) {
        NavLink b = new NavLink(text, page);
        navLinks.put(page, b);
        return b;
    }

    /** .nav-links a —— 激活态：青色边框 + 淡青底 + 品红 "> " 前缀。 */
    private final class NavLink extends JButton {
        private final String page;
        private boolean hover;

        NavLink(String text, String page) {
            super(text);
            this.page = page;
            setFont(UiTheme.mono(java.awt.Font.PLAIN, 14));
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setMargin(new java.awt.Insets(7, 14, 7, 14));
            setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
            addActionListener(e -> go(page));
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent e) {
                    hover = true;
                    repaint();
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    hover = false;
                    repaint();
                }
            });
        }

        @Override
        public Dimension getPreferredSize() {
            int w = UiTheme.mixedWidth(getText(), 14, java.awt.Font.PLAIN, 0.05, true)
                    + UiTheme.mixedWidth("> ", 14, java.awt.Font.PLAIN, 0.05, true);
            return new Dimension(w + 28, UiTheme.mixedHeight(14, java.awt.Font.PLAIN) + 14);
        }

        @Override
        protected void paintComponent(java.awt.Graphics g) {
            java.awt.Graphics2D g2 = (java.awt.Graphics2D) g.create();
            g2.setRenderingHint(java.awt.RenderingHints.KEY_TEXT_ANTIALIASING,
                    java.awt.RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            boolean active = page.equals(currentPage);
            int w = getWidth(), h = getHeight();
            if (active) {
                g2.setColor(new Color(102, 252, 241, 38));
                g2.fillRect(0, 0, w, h);
                g2.setColor(UiTheme.CYAN);
                g2.drawRect(0, 0, w - 1, h - 1);
            } else if (hover) {
                g2.setColor(new Color(102, 252, 241, 26));
                g2.fillRect(0, 0, w, h);
                g2.setColor(UiTheme.BORDER);
                g2.drawRect(0, 0, w - 1, h - 1);
            }
            int size = 14;
            int x = 14;
            int y = (h + UiTheme.mixedAscent(size, java.awt.Font.PLAIN)
                    - UiTheme.mixedDescent(size, java.awt.Font.PLAIN)) / 2;
            if (active) {
                x = UiTheme.drawMixed(g2, "> ", x, y, size, java.awt.Font.PLAIN,
                        UiTheme.MAGENTA, 0.05, true);
            }
            UiTheme.drawMixed(g2, getText(), x, y, size, java.awt.Font.PLAIN,
                    active ? UiTheme.CYAN_BRIGHT : (hover ? UiTheme.CYAN : UiTheme.MUTED), 0.05, true);
            g2.dispose();
        }
    }

    /** .nav-user-trigger —— 描边方框 + 32px 圆形头像 + 下拉箭头。 */
    private final class UserTrigger extends JButton {
        UserTrigger() {
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
            setPreferredSize(new Dimension(74, 40));
            addActionListener(e -> showUserMenu());
        }

        @Override
        protected void paintComponent(java.awt.Graphics g) {
            java.awt.Graphics2D g2 = (java.awt.Graphics2D) g.create();
            g2.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING,
                    java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth(), h = getHeight();
            g2.setColor(UiTheme.BORDER);
            g2.drawRect(0, 0, w - 1, h - 1);
            int d = 32, cx = 4 + d / 2, cy = h / 2;
            java.awt.FontMetrics fm;
            if (loggedIn) {
                g2.setColor(UiTheme.CYAN);
                g2.drawOval(cx - d / 2, cy - d / 2, d, d);
                g2.setFont(UiTheme.mono(java.awt.Font.BOLD, 15));
                fm = g2.getFontMetrics();
                String ch = username.isEmpty() ? "?" : username.substring(0, 1).toUpperCase();
                g2.drawString(ch, cx - fm.stringWidth(ch) / 2, cy + fm.getAscent() / 2 - 2);
            } else {
                g2.setColor(new Color(102, 252, 241, 13));
                g2.fillOval(cx - d / 2, cy - d / 2, d, d);
                g2.setColor(UiTheme.BORDER);
                g2.drawOval(cx - d / 2, cy - d / 2, d, d);
                g2.setFont(UiTheme.emoji(18));
                fm = g2.getFontMetrics();
                String icon = "👤";
                g2.setColor(UiTheme.MUTED);
                g2.drawString(icon, cx - fm.stringWidth(icon) / 2, cy + fm.getAscent() / 2 - 2);
            }
            g2.setFont(UiTheme.mono(java.awt.Font.PLAIN, 12));
            g2.setColor(UiTheme.MUTED);
            g2.drawString("▼", w - 22, cy + 5);
            g2.dispose();
        }
    }

    /** 用户下拉菜单（和网站 nav-user-menu 一样）。 */
    private void showUserMenu() {
        if (userMenu != null) userMenu.setVisible(false);
        userMenu = new JPopupMenu();
        userMenu.setBackground(UiTheme.BG2);
        userMenu.setBorder(BorderFactory.createLineBorder(UiTheme.BORDER));
        String[][] items = loggedIn
                ? new String[][]{{"充值", "recharge"}, {"商店", "store"}, {"背包", "inventory"},
                        {"任务", "tasks"}, {"设置", "settings"}, {"退出", "logout"}}
                : new String[][]{{"充值", "recharge"}, {"商店", "store"},
                        {"登录", "account"}, {"注册", "account"}};
        for (String[] it : items) {
            JMenuItem mi = new JMenuItem(it[0]);
            mi.setFont(UiTheme.sans(java.awt.Font.PLAIN, 14));
            mi.setBackground(UiTheme.BG2);
            mi.setForeground("logout".equals(it[1]) ? UiTheme.RED : UiTheme.TEXT);
            mi.setBorder(BorderFactory.createEmptyBorder(8, 18, 8, 18));
            mi.addActionListener(e -> {
                if ("logout".equals(it[1])) doLogout();
                else go(it[1]);
            });
            userMenu.add(mi);
        }
        userMenu.show(navUser, 0, navUser.getHeight());
    }

    private void go(String page) {
        currentPage = page;
        for (JButton b : navLinks.values()) b.repaint();
        cards.show(content, page);
        switch (page) {
            case "board" -> refreshPosts(boardArea);
            case "games" -> refreshGames();
            case "media" -> refreshMedia();
            case "store" -> refreshStore();
            case "inventory" -> refreshInventory();
            case "tasks" -> refreshTasks();
            case "vip" -> refreshVip();
            case "recharge" -> refreshRecharge();
            case "settings" -> refreshSettings();
            default -> refreshPosts(homeLatest);
        }
    }

    // ---------------------------------------------------------------- 页面骨架

    private void addPage(String key, JComponent pane) {
        content.add(pane, key);
        pages.put(key, pane);
    }

    /** 可滚动的页面：内容放在最大 1100px、水平居中的列里（对应 .container）。 */
    private JScrollPane scrollPage(JPanel inner) {
        ScrollColumn col = new ScrollColumn(inner);
        col.setOpaque(false);
        col.add(inner);

        JScrollPane sp = new JScrollPane(col,
                JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED, JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        sp.setBorder(null);
        sp.setOpaque(false);
        sp.getViewport().setOpaque(false);
        sp.getVerticalScrollBar().setUnitIncrement(18);
        return sp;
    }

    /** 内容列：把唯一的子面板放在最大 1100px、水平居中的位置。 */
    private static final class ScrollColumn extends JPanel implements Scrollable {
        private final JPanel inner;

        ScrollColumn(JPanel inner) {
            super(null);
            this.inner = inner;
        }

        @Override
        public void doLayout() {
            int avail = getWidth();
            int w = Math.min(UiTheme.CONTAINER_MAX, avail);
            Dimension pref = inner.getPreferredSize();
            inner.setBounds((avail - w) / 2, 0, w, pref.height);
        }

        @Override
        public Dimension getPreferredSize() {
            Dimension pref = inner.getPreferredSize();
            int avail = getWidth() > 0 ? getWidth() : UiTheme.CONTAINER_MAX;
            return new Dimension(Math.min(UiTheme.CONTAINER_MAX, avail), pref.height);
        }

        @Override
        public Dimension getPreferredScrollableViewportSize() {
            return getPreferredSize();
        }

        @Override
        public int getScrollableUnitIncrement(Rectangle r, int o, int d) {
            return 18;
        }

        @Override
        public int getScrollableBlockIncrement(Rectangle r, int o, int d) {
            return 72;
        }

        @Override
        public boolean getScrollableTracksViewportWidth() {
            return true;
        }

        @Override
        public boolean getScrollableTracksViewportHeight() {
            return false;
        }
    }

    /**
     * 纵向堆叠布局：每个子组件按 preferred 高度排列，默认左对齐、保持首选宽度；
     * 标了 client property "center" 的水平居中，标了 "fill" 的撑满整列宽度。
     *
     * <p>不用 BoxLayout 是因为它的对齐行为不好控制（实测会把内容右对齐错位）。
     */
    private static final class ColumnLayout implements java.awt.LayoutManager {
        private final int gap;

        ColumnLayout(int gap) {
            this.gap = gap;
        }

        @Override public void addLayoutComponent(String name, Component comp) { }
        @Override public void removeLayoutComponent(Component comp) { }

        @Override
        public Dimension minimumLayoutSize(Container target) {
            return preferredLayoutSize(target);
        }

        @Override
        public Dimension preferredLayoutSize(Container target) {
            Insets in = target.getInsets();
            int w = 0;
            int h = in.top + in.bottom;
            boolean first = true;
            for (Component c : target.getComponents()) {
                if (!c.isVisible()) continue;
                Dimension p = c.getPreferredSize();
                w = Math.max(w, p.width);
                if (!first) h += gap;
                h += p.height;
                first = false;
            }
            return new Dimension(w + in.left + in.right, h);
        }

        @Override
        public void layoutContainer(Container target) {
            Insets in = target.getInsets();
            int avail = target.getWidth() - in.left - in.right;
            int y = in.top;
            boolean first = true;
            for (Component c : target.getComponents()) {
                if (!c.isVisible()) continue;
                if (!first) y += gap;
                first = false;
                Dimension p = c.getPreferredSize();
                Object center = c instanceof JComponent jc ? jc.getClientProperty("center") : null;
                Object fill = c instanceof JComponent jc ? jc.getClientProperty("fill") : null;
                int w = p.width;
                int x = in.left;
                if (Boolean.TRUE.equals(fill)) {
                    w = avail;
                } else if (Boolean.TRUE.equals(center)) {
                    x = in.left + Math.max(0, (avail - w) / 2);
                }
                c.setBounds(x, y, w, p.height);
                y += p.height;
            }
        }
    }

    private static void markCenter(JComponent c) {
        c.putClientProperty("center", Boolean.TRUE);
    }

    private static void markFill(JComponent c) {
        c.putClientProperty("fill", Boolean.TRUE);
    }

    /** 页面内容列：纵向堆叠，左右 40px 内边距（.container 1.5rem + .hero 1rem）。 */
    private JPanel column() {
        JPanel wrap = new JPanel();
        wrap.setBackground(UiTheme.BG1);
        wrap.setOpaque(false);
        wrap.setLayout(new ColumnLayout(0));
        wrap.setBorder(BorderFactory.createEmptyBorder(
                UiTheme.HERO_PAD_V, UiTheme.NAV_PAD_H, 40, UiTheme.NAV_PAD_H));
        return wrap;
    }

    private JPanel sectionTitle(String text) {
        return sectionTitle(text, null);
    }

    /** h2：品红的 "// " 前缀 + emoji + 标题。 */
    private JPanel sectionTitle(String text, String emoji) {
        JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        row.setOpaque(false);
        row.add(new MixedLabel("// ", 19, java.awt.Font.BOLD, UiTheme.MAGENTA, 0.05, true));
        if (emoji != null && !emoji.isEmpty()) {
            JLabel e = new JLabel(emoji + " ");
            e.setFont(UiTheme.emoji(19));
            e.setForeground(UiTheme.TEXT);
            row.add(e);
        }
        row.add(new MixedLabel(text, 19, java.awt.Font.BOLD, UiTheme.CYAN, 0.05, true));
        markFill(row);
        return row;
    }

    private JPanel listPane(String title) {
        return listPane(title, null);
    }

    private JPanel listPane(String title, String emoji) {
        JPanel wrap = column();
        wrap.add(sectionTitle(title, emoji));
        wrap.add(Box.createVerticalStrut(12));
        return wrap;
    }

    /** 列表页返回可滚动的页面，内容面板存到字段里。 */
    private JScrollPane listPage(JPanel wrap) {
        return scrollPage(wrap);
    }

    // ---------------------------------------------------------------- 首页

    private JScrollPane buildHomePage() {
        JPanel wrap = column();
        // .container 的 2rem 上边距 + .hero::before 的渐变线
        wrap.setBorder(BorderFactory.createEmptyBorder(32, UiTheme.NAV_PAD_H, 40, UiTheme.NAV_PAD_H));

        JPanel topLine = UiTheme.heroTopLine();
        markFill(topLine);
        wrap.add(topLine);
        wrap.add(Box.createVerticalStrut(UiTheme.HERO_PAD_V));

        JPanel title = heroBox(UiTheme.heroTitleBlock("欢迎来到星栈"));
        wrap.add(title);
        wrap.add(Box.createVerticalStrut(16));

        JPanel sub = new JPanel(new FlowLayout(FlowLayout.CENTER, 6, 0));
        sub.setOpaque(false);
        sub.add(UiTheme.heroText("StarStack一切从这里开始"));
        JLabel spark = new JLabel("✨");
        spark.setFont(UiTheme.emoji(17));
        sub.add(spark);
        wrap.add(heroBoxCenter(sub));
        wrap.add(Box.createVerticalStrut(16));

        homeAuth = new JPanel(new FlowLayout(FlowLayout.CENTER, 12, 0));
        homeAuth.setOpaque(false);
        JButton login = NeonComponents.cutButton("登录", UiTheme.BTN_CUT,
                UiTheme.CYAN, UiTheme.CYAN_BRIGHT, new Color(102, 252, 241, 38));
        login.addActionListener(e -> go("account"));
        JButton reg = NeonComponents.cutButton("注册新账号", UiTheme.BTN_CUT,
                UiTheme.GOLD, UiTheme.GOLD_BRIGHT, new Color(255, 215, 0, 36));
        reg.addActionListener(e -> go("account"));
        homeAuth.add(login);
        homeAuth.add(reg);
        wrap.add(heroBoxCenter(homeAuth));
        wrap.add(Box.createVerticalStrut(UiTheme.HERO_PAD_V));

        // ── 快速开始 ──
        JPanel quick = NeonComponents.sectionPanel();
        quick.setLayout(new ColumnLayout(0));
        quick.add(sectionTitle("快速开始", "🚀"));
        quick.add(Box.createVerticalStrut(8));
        quick.add(perkRow("💬", "留言板", "发表想法，浏览其他用户的留言", "board"));
        quick.add(perkRow("🛒", "商店", "用积分兑换教程、游戏、影视中心、VIP 会员", "store"));
        quick.add(perkRow("🎒", "背包", "查看已购商品和使用效果", "inventory"));
        quick.add(perkRow("📋", "任务", "完成每日 / 固定任务赚积分", "tasks"));
        quick.add(perkRow("👑", "VIP 会员", "解锁全部教程 + 影视音乐 + 9 折优惠", "vip"));
        markFill(quick);
        wrap.add(quick);
        wrap.add(Box.createVerticalStrut(24));

        // ── 最新留言（网站是登录后才显示）──
        JPanel latest = NeonComponents.sectionPanel();
        latest.setLayout(new ColumnLayout(UiTheme.ITEM_GAP));
        latest.add(sectionTitle("最新留言", "💬"));
        homeLatest = new JPanel();
        homeLatest.setOpaque(false);
        homeLatest.setLayout(new ColumnLayout(UiTheme.ITEM_GAP));
        markFill(homeLatest);
        latest.add(homeLatest);
        markFill(latest);
        homeLatestSection = latest;
        wrap.add(latest);

        return scrollPage(wrap);
    }

    /** .hero 的 1rem 左右内边距（子元素撑满）。 */
    private JPanel heroBox(JComponent c) {
        JPanel box = new JPanel(new BorderLayout());
        box.setOpaque(false);
        box.setBorder(BorderFactory.createEmptyBorder(0, UiTheme.HERO_PAD_H, 0, UiTheme.HERO_PAD_H));
        box.add(c, BorderLayout.CENTER);
        markFill(box);
        return box;
    }

    /** .hero 的 1rem 左右内边距（子元素居中）。 */
    private JPanel heroBoxCenter(JComponent c) {
        JPanel box = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 0));
        box.setOpaque(false);
        box.setBorder(BorderFactory.createEmptyBorder(0, UiTheme.HERO_PAD_H, 0, UiTheme.HERO_PAD_H));
        box.add(c);
        markFill(box);
        return box;
    }

    /** 快速开始的一行：emoji + 可点的链接 + 说明。 */
    private JPanel perkRow(String emoji, String link, String desc, String page) {
        JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        row.setOpaque(false);
        row.setBorder(BorderFactory.createEmptyBorder(4, 0, 4, 0));

        JLabel g = new JLabel(emoji + " ");
        g.setFont(UiTheme.emoji(16));
        g.setForeground(UiTheme.TEXT);
        MixedLabel a = new MixedLabel(link, 14, java.awt.Font.PLAIN, UiTheme.CYAN, 0.02, true);
        a.setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
        a.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                go(page);
            }

            @Override
            public void mouseEntered(MouseEvent e) {
                a.color(UiTheme.CYAN_BRIGHT).repaint();
            }

            @Override
            public void mouseExited(MouseEvent e) {
                a.color(UiTheme.CYAN).repaint();
            }
        });
        MixedLabel d = new MixedLabel(" — " + desc, 14, java.awt.Font.PLAIN, UiTheme.MUTED, 0.02, true);
        row.add(g);
        row.add(a);
        row.add(d);
        markFill(row);
        return row;
    }

    // ---------------------------------------------------------------- 留言板

    private JScrollPane buildBoardPage() {
        JPanel wrap = column();
        wrap.add(sectionTitle("留言板", "💬"));
        wrap.add(Box.createVerticalStrut(12));

        JPanel panel = NeonComponents.sectionPanel();
        panel.setLayout(new ColumnLayout(UiTheme.ITEM_GAP));
        boardArea = new JPanel();
        boardArea.setOpaque(false);
        boardArea.setLayout(new ColumnLayout(UiTheme.ITEM_GAP));
        markFill(boardArea);
        panel.add(boardArea);
        markFill(panel);
        wrap.add(panel);
        wrap.add(Box.createVerticalStrut(16));

        postArea = new JTextArea(3, 40);
        postArea.setLineWrap(true);
        postArea.setWrapStyleWord(true);
        UiTheme.apply(postArea);
        postArea.setMaximumSize(new Dimension(Integer.MAX_VALUE, 70));
        markFill(postArea);
        wrap.add(postArea);
        wrap.add(Box.createVerticalStrut(8));

        JButton send = NeonComponents.cutButton("发表留言", UiTheme.BTN_CUT,
                UiTheme.MAGENTA, UiTheme.MAGENTA, UiTheme.BG2);
        send.addActionListener(e -> doPost());
        wrap.add(send);

        return scrollPage(wrap);
    }

    private JScrollPane buildGamesPage() {
        gamesPane = listPane("游戏中心", "🎮");
        return listPage(gamesPane);
    }

    private JScrollPane buildMediaPage() {
        mediaPane = listPane("影视", "🎬");
        return listPage(mediaPane);
    }

    private JScrollPane buildStorePage() {
        storePane = listPane("商店", "🛒");
        return listPage(storePane);
    }

    private JScrollPane buildInventoryPage() {
        inventoryPane = listPane("背包", "🎒");
        return listPage(inventoryPane);
    }

    private JScrollPane buildTasksPage() {
        tasksPane = listPane("任务", "📋");
        return listPage(tasksPane);
    }

    private JScrollPane buildVipPage() {
        vipPane = listPane("VIP 会员", "👑");
        return listPage(vipPane);
    }

    private JScrollPane buildRechargePage() {
        rechargePane = listPane("充值", "💰");
        return listPage(rechargePane);
    }

    private JScrollPane buildSettingsPage() {
        settingsPane = listPane("设置", "⚙️");
        return listPage(settingsPane);
    }

    private JScrollPane buildAccountPage() {
        JPanel wrap = listPane("登录 / 注册", "🔐");

        userField = new JTextField();
        passField = new javax.swing.JPasswordField();
        phoneField = new JTextField();
        for (JTextField f : new JTextField[]{userField, passField, phoneField}) {
            UiTheme.apply(f);
            f.setMaximumSize(new Dimension(360, 32));
            f.setAlignmentX(Component.LEFT_ALIGNMENT);
        }
        wrap.add(field("用户名", userField));
        wrap.add(Box.createVerticalStrut(8));
        wrap.add(field("密码（8~16 位）", passField));
        wrap.add(Box.createVerticalStrut(8));
        wrap.add(field("手机号（选填）", phoneField));
        wrap.add(Box.createVerticalStrut(16));

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        buttons.setBackground(UiTheme.BG1);
        buttons.setOpaque(false);
        buttons.setAlignmentX(Component.LEFT_ALIGNMENT);
        JButton login = NeonComponents.cutButton("登录", UiTheme.BTN_CUT, UiTheme.CYAN);
        login.addActionListener(e -> doLogin());
        JButton reg = NeonComponents.cutButton("注册", UiTheme.BTN_CUT, UiTheme.MAGENTA);
        reg.addActionListener(e -> doRegister());
        buttons.add(login);
        buttons.add(reg);
        wrap.add(buttons);
        wrap.add(Box.createVerticalStrut(10));
        JLabel tip = UiTheme.perk("提示：注册后用户名即账号，密码 8~16 位");
        tip.setAlignmentX(Component.LEFT_ALIGNMENT);
        wrap.add(tip);

        return scrollPage(wrap);
    }

    private JPanel field(String label, JTextField f) {
        JPanel row = new JPanel(new BorderLayout(10, 0));
        row.setBackground(UiTheme.BG1);
        row.setOpaque(false);
        row.setAlignmentX(Component.LEFT_ALIGNMENT);
        row.setMaximumSize(new Dimension(360, 44));
        JLabel l = UiTheme.perk(label);
        l.setPreferredSize(new Dimension(130, 28));
        row.add(l, BorderLayout.WEST);
        row.add(f, BorderLayout.CENTER);
        return row;
    }

    // ---------------------------------------------------------------- 数据

    /** 后台线程刷新，不卡界面。 */
    private void refreshAsync() {
        new Thread(this::refreshAll, "starstack-refresh").start();
    }

    private void refreshAll() {
        refreshMe();
        refreshPosts(homeLatest);
        refreshPosts(boardArea);
    }

    private void refreshMe() {
        try {
            JsonNode me = getJson("/api/desktop/me");
            SwingUtilities.invokeLater(() -> {
                loggedIn = me.path("loggedIn").asBoolean(false);
                username = me.path("username").asText("");
                points = me.path("points").asLong(0);
                vipTier = me.path("vipTier").asText("");
                navUser.repaint();
                navPoints.setText(loggedIn ? ("💰 " + points) : "");
                navVip.setText(vipTier == null || vipTier.isBlank() ? "" : ("👑 " + vipTier));
                // 网站：解锁了才显示「游戏」「影视」
                final java.util.List<String> ul = new java.util.ArrayList<>();
                for (JsonNode n : me.path("unlocked")) ul.add(n.asText(""));
                JButton g = navLinks.get("games");
                if (g != null) g.setVisible(ul.contains("游戏手柄"));
                JButton m = navLinks.get("media");
                if (m != null) m.setVisible(ul.contains("影视播放器"));
                homeAuth.setVisible(!loggedIn);
                if (homeLatestSection != null) homeLatestSection.setVisible(loggedIn);
            });
        } catch (Exception e) {
            // 后端还没起来
        }
    }

    private void refreshPosts(JPanel target) {
        if (target == null) return;
        try {
            JsonNode posts = getJson("/api/desktop/posts");
            connected = true;
            final List<JComponent> cards = new ArrayList<>();
            for (JsonNode p : posts.path("posts")) {
                cards.add(messageCard(p.path("name").asText(""),
                        p.path("msg").asText(""),
                        p.path("createdAt").asText("")));
            }
            if (cards.isEmpty()) {
                JLabel tip = UiTheme.perk("还没有留言，来发第一条吧");
                tip.setAlignmentX(Component.LEFT_ALIGNMENT);
                cards.add(tip);
            }
            fill(target, cards);
        } catch (Exception e) {
            connected = false;
            JLabel tip = UiTheme.perk("正在连接服务器…");
            tip.setAlignmentX(Component.LEFT_ALIGNMENT);
            fill(target, List.<JComponent>of(tip));
        }
    }

    /** .message-item：作者 + 时间 + 正文。 */
    private JPanel messageCard(String name, String msg, String time) {
        JPanel card = NeonComponents.messageCard(UiTheme.ITEM_CUT);
        JPanel header = new JPanel(new BorderLayout());
        header.setOpaque(false);
        header.add(new MixedLabel("@" + name, 16, java.awt.Font.BOLD, UiTheme.CYAN, 0.02, true).glow(5),
                BorderLayout.WEST);
        header.add(new MixedLabel(time, 13, java.awt.Font.PLAIN, UiTheme.MUTED, 0.02, true),
                BorderLayout.EAST);
        card.add(header, BorderLayout.NORTH);

        // 正文用 HTML 固定宽度，文字才会像网页一样自动换行（.message-content 继承 16px）
        JLabel body = new JLabel("<html><body style='width:860px'>"
                + escapeHtml(msg) + "</body></html>");
        body.setFont(UiTheme.sans(java.awt.Font.PLAIN, 16));
        body.setForeground(UiTheme.TEXT);
        card.add(body, BorderLayout.CENTER);
        return card;
    }

    private static String escapeHtml(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private void refreshGames() {
        try {
            JsonNode games = getJson("/api/desktop/games").path("games");
            List<JComponent> cards = new ArrayList<>();
            for (JsonNode g : games) {
                boolean unlocked = g.path("unlocked").asBoolean(false);
                cards.add(card3(g.path("name").asText(""),
                        "◆ " + g.path("price").asInt(0) + " 积分",
                        unlocked ? "√ 已解锁" : "○ 未解锁",
                        unlocked ? UiTheme.GREEN : UiTheme.MUTED));
            }
            fillGrid(gamesPane, cards, 3);
        } catch (Exception ignored) {
            // 忽略
        }
    }

    private void refreshMedia() {
        try {
            JsonNode items = getJson("/api/desktop/media").path("items");
            List<JComponent> cards = new ArrayList<>();
            for (JsonNode it : items) {
                boolean owned = it.path("owned").asBoolean(false);
                cards.add(card3(it.path("name").asText(""),
                        it.path("desc").asText(""),
                        owned ? "√ 已拥有" : "○ 未拥有（去商店兑换）",
                        owned ? UiTheme.GREEN : UiTheme.MUTED));
            }
            if (cards.isEmpty()) cards.add(UiTheme.perk("暂无内容"));
            fillGrid(mediaPane, cards, 2);
        } catch (Exception ignored) {
            // 忽略
        }
    }

    private void refreshStore() {
        try {
            JsonNode items = getJson("/api/desktop/store").path("items");
            List<JComponent> cards = new ArrayList<>();
            for (JsonNode it : items) {
                boolean owned = it.path("owned").asBoolean(false);
                cards.add(card3(it.path("name").asText(""),
                        it.path("desc").asText(""),
                        "◆ " + it.path("price").asInt(0) + " 积分" + (owned ? "　√ 已拥有" : ""),
                        UiTheme.MUTED));
            }
            fillGrid(storePane, cards, 3);
        } catch (Exception ignored) {
            // 忽略
        }
    }

    private void refreshInventory() {
        try {
            JsonNode items = getJson("/api/desktop/inventory").path("items");
            List<JComponent> cards = new ArrayList<>();
            for (JsonNode it : items) {
                cards.add(card3(it.path("name").asText(""),
                        it.path("desc").asText(""),
                        it.path("effect").asText(""),
                        UiTheme.MUTED));
            }
            if (cards.isEmpty()) cards.add(UiTheme.perk("背包还是空的，去商店看看吧"));
            fillGrid(inventoryPane, cards, 3);
        } catch (Exception ignored) {
            // 忽略
        }
    }

    private void refreshTasks() {
        try {
            JsonNode t = getJson("/api/desktop/tasks");
            List<String> done = new ArrayList<>();
            for (JsonNode d : t.path("done")) done.add(d.asText(""));
            List<JComponent> cards = new ArrayList<>();
            for (JsonNode f : t.path("fixed")) {
                boolean isDone = done.contains(f.path("id").asText(""));
                cards.add(card3(f.path("label").asText(""),
                        "固定任务",
                        "奖励 ◆ " + f.path("reward").asInt(0) + (isDone ? "　√ 已完成" : ""),
                        isDone ? UiTheme.GREEN : UiTheme.MUTED));
            }
            for (JsonNode d : t.path("daily")) {
                boolean isDone = done.contains(d.path("id").asText(""));
                cards.add(card3(d.path("label").asText(""),
                        "每日任务",
                        "奖励 ◆ " + d.path("reward").asInt(0) + (isDone ? "　√ 已完成" : ""),
                        isDone ? UiTheme.GREEN : UiTheme.MUTED));
            }
            fillGrid(tasksPane, cards, 2);
        } catch (Exception ignored) {
            // 忽略
        }
    }

    private void refreshVip() {
        try {
            JsonNode pkgs = getJson("/api/desktop/vip").path("packages");
            List<JComponent> cards = new ArrayList<>();
            Iterator<Map.Entry<String, JsonNode>> it = pkgs.fields();
            while (it.hasNext()) {
                Map.Entry<String, JsonNode> e = it.next();
                JsonNode p = e.getValue();
                cards.add(card3(p.path("label").asText(e.getKey()),
                        "每日奖励 ◆ " + p.path("daily_bonus").asInt(0),
                        "￥" + p.path("price_cny").asInt(0),
                        UiTheme.MAGENTA));
            }
            if (cards.isEmpty()) cards.add(UiTheme.perk("暂无套餐"));
            fillGrid(vipPane, cards, 3);
        } catch (Exception ignored) {
            // 忽略
        }
    }

    private void refreshRecharge() {
        try {
            JsonNode pkgs = getJson("/api/desktop/recharge").path("packages");
            List<JComponent> cards = new ArrayList<>();
            Iterator<Map.Entry<String, JsonNode>> it = pkgs.fields();
            while (it.hasNext()) {
                Map.Entry<String, JsonNode> e = it.next();
                JsonNode p = e.getValue();
                cards.add(card3(p.path("label").asText(e.getKey()),
                        "到账 ◆ " + p.path("points").asInt(0)
                                + "　赠送 ◆ " + p.path("bonus_points").asInt(0),
                        "￥" + p.path("price_cny").asInt(0),
                        UiTheme.MUTED));
            }
            if (cards.isEmpty()) cards.add(UiTheme.perk("暂无套餐"));
            fillGrid(rechargePane, cards, 2);
        } catch (Exception ignored) {
            // 忽略
        }
    }

    private void refreshSettings() {
        try {
            JsonNode s = getJson("/api/desktop/settings");
            List<JComponent> cards = new ArrayList<>();
            cards.add(card3("用户名", s.path("username").asText("未登录"), "", UiTheme.MUTED));
            cards.add(card3("手机号", s.path("phone").asText(""), "", UiTheme.MUTED));
            cards.add(card3("积分", "◆ " + s.path("points").asLong(0), "", UiTheme.MUTED));
            cards.add(card3("头像", s.path("avatar").asText(""), "", UiTheme.MUTED));
            fillGrid(settingsPane, cards, 2);
        } catch (Exception ignored) {
            // 忽略
        }
    }

    /** 三段式卡片：标题 / 正文 / 底注。 */
    private JComponent card3(String title, String body, String foot, Color footColor) {
        JPanel card = new JPanel(new BorderLayout(0, 6));
        card.setBackground(UiTheme.BG2);
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(UiTheme.BORDER),
                BorderFactory.createEmptyBorder(12, 14, 12, 14)));
        JLabel t = UiTheme.sectionTitle(title, 16);
        card.add(t, BorderLayout.NORTH);
        if (body != null && !body.isBlank()) {
            JLabel b = new JLabel("<html><body style='width:240px'>" + escapeHtml(body) + "</body></html>");
            b.setFont(UiTheme.sans(java.awt.Font.PLAIN, 13));
            b.setForeground(UiTheme.TEXT);
            card.add(b, BorderLayout.CENTER);
        }
        if (foot != null && !foot.isBlank()) {
            JLabel f = new JLabel(foot);
            f.setFont(UiTheme.mono(java.awt.Font.PLAIN, 13));
            f.setForeground(footColor);
            card.add(f, BorderLayout.SOUTH);
        }
        return card;
    }

    private void fill(JPanel target, List<JComponent> cards) {
        SwingUtilities.invokeLater(() -> {
            target.removeAll();
            for (JComponent c : cards) {
                markFill(c);
                target.add(c);
            }
            target.revalidate();
            target.repaint();
            if (frame != null) frame.getContentPane().revalidate();
        });
    }

    private void fillGrid(JPanel pane, List<JComponent> cards, int cols) {
        SwingUtilities.invokeLater(() -> {
            while (pane.getComponentCount() > 2) pane.remove(pane.getComponentCount() - 1);
            JPanel grid = new JPanel(new GridLayout(0, cols, 14, 14));
            grid.setBackground(UiTheme.BG1);
            grid.setOpaque(false);
            markFill(grid);
            for (JComponent c : cards) grid.add(c);
            pane.add(grid);
            pane.revalidate();
            pane.repaint();
            if (frame != null) frame.getContentPane().revalidate();
        });
    }

    // ---------------------------------------------------------------- 操作

    private void doLogin() {
        try {
            postJson("/api/desktop/login", "username", userField.getText().trim(),
                    "password", new String(passField.getPassword()));
            passField.setText("");
            refreshAsync();
            go("home");
        } catch (Exception ignored) {
            // 忽略
        }
    }

    private void doRegister() {
        try {
            postJson("/api/desktop/register", "username", userField.getText().trim(),
                    "password", new String(passField.getPassword()),
                    "phone", phoneField.getText().trim());
            passField.setText("");
            refreshAsync();
            go("home");
        } catch (Exception ignored) {
            // 忽略
        }
    }

    private void doLogout() {
        try {
            postJson("/api/desktop/logout");
        } catch (Exception ignored) {
            // 忽略
        }
        refreshAsync();
        go("home");
    }

    private void doPost() {
        String msg = postArea.getText().trim();
        if (msg.isEmpty()) return;
        try {
            postJson("/api/desktop/posts", "msg", msg);
            postArea.setText("");
            refreshAsync();
        } catch (Exception ignored) {
            // 忽略
        }
    }

    // ---------------------------------------------------------------- HTTP

    private JsonNode getJson(String path) throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create(BASE + path))
                .timeout(Duration.ofSeconds(10))
                .GET()
                .build();
        HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        return JSON.readTree(res.body());
    }

    private JsonNode postJson(String path, String... kv) throws Exception {
        StringBuilder body = new StringBuilder("{");
        for (int i = 0; i + 1 < kv.length; i += 2) {
            if (i > 0) body.append(',');
            body.append('"').append(JSON.writeValueAsString(kv[i])).append("\":")
                    .append(JSON.writeValueAsString(kv[i + 1] == null ? "" : kv[i + 1]));
        }
        body.append('}');
        HttpRequest req = HttpRequest.newBuilder(URI.create(BASE + path))
                .timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8))
                .build();
        HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        return JSON.readTree(res.body());
    }
}
