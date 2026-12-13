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
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * StarStack 原生桌面客户端。
 *
 * <p>不内嵌任何浏览器：界面全部用 Swing 画，配色/排版对齐网站的
 * {@code static/css/style.css}，数据走后端的 JSON 接口（{@code /api/desktop/**}）。
 * 后端跑在同一个进程里（见 {@link DesktopApp}）。
 */
public final class DesktopClient {

    private static final String BASE = "http://127.0.0.1:80";
    private static final ObjectMapper JSON = new ObjectMapper();

    private final HttpClient http = HttpClient.newBuilder()
            .cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ALL))
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    private final Map<String, JPanel> pages = new LinkedHashMap<>();

    private JFrame frame;
    private CardLayout cards;
    private JPanel content;

    // 导航栏
    private JLabel navUser;
    private JLabel navPoints;
    private JLabel navVip;

    // 首页
    private JPanel homeLatest;
    private JLabel homeUserLine;
    private JLabel homeMc;

    // 留言板
    private JPanel boardArea;
    private JTextField postField;

    // 其它页
    private JPanel gamesPane;
    private JPanel storePane;
    private JPanel inventoryPane;
    private JPanel tasksPane;
    private JPanel vipPane;
    private JPanel accountPane;

    // 账号
    private JTextField userField;
    private javax.swing.JPasswordField passField;
    private JTextField phoneField;

    private String username = "";
    private long points;
    private String vipTier = "";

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
                System.exit(0);
            }
        });

        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(UiTheme.BG1);
        root.add(buildNavbar(), BorderLayout.NORTH);

        content = new JPanel(new CardLayout());
        content.setBackground(UiTheme.BG1);
        content.setOpaque(false);
        cards = (CardLayout) content.getLayout();
        root.add(content, BorderLayout.CENTER);

        addPage("home", buildHomePage());
        addPage("board", buildBoardPage());
        addPage("games", buildGamesPage());
        addPage("store", buildStorePage());
        addPage("inventory", buildInventoryPage());
        addPage("tasks", buildTasksPage());
        addPage("vip", buildVipPage());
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

        // 后端要二十多秒才起来，先试一次，之后定时刷新
        refreshAll();
        javax.swing.Timer timer = new javax.swing.Timer(15000, e -> refreshAll());
        timer.setRepeats(true);
        timer.start();
    }

    /** 窗口图标：安装目录里的 icon.png（jpackage 会带上）。 */
    private void applyIcon() {
        try {
            for (String p : new String[]{"icon.png", "../icon.png", "../../icon.png"}) {
                java.io.File f = new java.io.File(p);
                if (!f.isFile()) continue;
                javax.swing.ImageIcon icon = new javax.swing.ImageIcon(f.getAbsolutePath());
                if (icon.getIconWidth() > 0) {
                    frame.setIconImage(icon.getImage());
                    return;
                }
            }
        } catch (Exception ignored) {
            // 图标不是必须的
        }
    }

    // ---------------------------------------------------------------- 导航栏

    private JPanel buildNavbar() {
        JPanel nav = new JPanel(new BorderLayout());
        nav.setBackground(UiTheme.BG1);
        nav.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, UiTheme.BORDER),
                BorderFactory.createEmptyBorder(
                        UiTheme.NAV_PAD_V, UiTheme.NAV_PAD_H, UiTheme.NAV_PAD_V, UiTheme.NAV_PAD_H)));

        JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 18, 0));
        left.setBackground(UiTheme.BG1);
        left.add(UiTheme.brand("⭐ StarStack"));
        left.add(navLink("首页", "home"));
        left.add(navLink("留言板", "board"));
        left.add(navLink("游戏", "games"));
        left.add(navLink("商店", "store"));
        left.add(navLink("背包", "inventory"));
        left.add(navLink("任务", "tasks"));
        left.add(navLink("VIP 会员", "vip"));

        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        right.setBackground(UiTheme.BG1);
        navPoints = UiTheme.perk("💰 0");
        navVip = UiTheme.perk("");
        navUser = UiTheme.navText("👤 登录");
        right.add(navPoints);
        right.add(navVip);
        right.add(navUser);

        nav.add(left, BorderLayout.WEST);
        nav.add(right, BorderLayout.EAST);
        return nav;
    }

    private JButton navLink(String text, String page) {
        JButton b = new JButton(text);
        b.setFont(UiTheme.mono(java.awt.Font.PLAIN, 14));
        b.setContentAreaFilled(false);
        b.setBorderPainted(false);
        b.setFocusPainted(false);
        b.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        b.setMargin(new java.awt.Insets(7, 14, 7, 14));
        b.setForeground(UiTheme.MUTED);
        b.setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
        b.addActionListener(e -> go(page));
        b.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseEntered(MouseEvent e) {
                b.setForeground(UiTheme.CYAN);
            }

            @Override
            public void mouseExited(MouseEvent e) {
                b.setForeground(UiTheme.MUTED);
            }
        });
        return b;
    }

    private void go(String page) {
        cards.show(content, page);
        switch (page) {
            case "board" -> refreshPosts(boardArea);
            case "games" -> refreshGames();
            case "store" -> refreshStore();
            case "inventory" -> refreshInventory();
            case "tasks" -> refreshTasks();
            case "vip" -> refreshVip();
            case "account" -> refreshMe();
            default -> refreshPosts(homeLatest);
        }
    }

    // ---------------------------------------------------------------- 页面

    private void addPage(String key, JPanel pane) {
        content.add(pane, key);
        pages.put(key, pane);
    }

    private JPanel buildHomePage() {
        JPanel p = page();
        JPanel wrap = new JPanel();
        wrap.setBackground(UiTheme.BG1);
        wrap.setLayout(new BoxLayout(wrap, BoxLayout.Y_AXIS));
        wrap.setBorder(BorderFactory.createEmptyBorder(
                UiTheme.HERO_PAD_V, UiTheme.HERO_PAD_H, 32, UiTheme.HERO_PAD_H));
        wrap.setAlignmentX(Component.LEFT_ALIGNMENT);
        wrap.setMaximumSize(new Dimension(UiTheme.CONTAINER_MAX, Integer.MAX_VALUE));

        JLabel hero = UiTheme.heroTitle("欢迎来到星栈");
        hero.setAlignmentX(Component.CENTER_ALIGNMENT);
        wrap.add(hero);
        wrap.add(Box.createVerticalStrut(8));

        JLabel sub = UiTheme.heroText("StarStack一切从这里开始 ✨");
        sub.setAlignmentX(Component.CENTER_ALIGNMENT);
        wrap.add(sub);

        homeUserLine = UiTheme.heroText("");
        homeUserLine.setAlignmentX(Component.CENTER_ALIGNMENT);
        wrap.add(Box.createVerticalStrut(16));
        wrap.add(homeUserLine);

        homeMc = UiTheme.perk("");
        homeMc.setAlignmentX(Component.CENTER_ALIGNMENT);
        wrap.add(Box.createVerticalStrut(4));
        wrap.add(homeMc);
        wrap.add(Box.createVerticalStrut(32));

        JLabel quick = UiTheme.sectionTitle("🚀 快速开始");
        quick.setAlignmentX(Component.LEFT_ALIGNMENT);
        wrap.add(quick);
        wrap.add(Box.createVerticalStrut(8));
        for (String s : new String[]{
                "💬 留言板 — 发表想法，浏览其他用户的留言",
                "🛒 商店 — 用积分兑换教程、游戏、影视中心、VIP 会员",
                "🎒 背包 — 查看已购商品和使用效果",
                "📋 任务 — 完成每日 / 固定任务赚积分",
                "👑 VIP 会员 — 解锁全部教程 + 影视音乐 + 9 折优惠"}) {
            JLabel li = UiTheme.perk(s);
            li.setAlignmentX(Component.LEFT_ALIGNMENT);
            wrap.add(li);
        }
        wrap.add(Box.createVerticalStrut(28));

        JLabel latest = UiTheme.sectionTitle("💬 最新留言");
        latest.setAlignmentX(Component.LEFT_ALIGNMENT);
        wrap.add(latest);
        wrap.add(Box.createVerticalStrut(12));

        homeLatest = new JPanel();
        homeLatest.setBackground(UiTheme.BG1);
        homeLatest.setOpaque(false);
        homeLatest.setLayout(new BoxLayout(homeLatest, BoxLayout.Y_AXIS));
        homeLatest.setAlignmentX(Component.LEFT_ALIGNMENT);
        homeLatest.setMaximumSize(new Dimension(UiTheme.CONTAINER_MAX, 400));
        wrap.add(homeLatest);

        p.add(centered(wrap), BorderLayout.NORTH);
        return p;
    }

    /** 把内容放进 1100px 的容器里居中（对应网页的 .container）。 */
    private JPanel centered(JPanel inner) {
        JPanel holder = new JPanel(new java.awt.GridBagLayout());
        holder.setBackground(UiTheme.BG1);
        holder.setOpaque(false);
        java.awt.GridBagConstraints gbc = new java.awt.GridBagConstraints();
        gbc.gridx = 0;
        gbc.gridy = 0;
        gbc.weightx = 0;
        gbc.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gbc.anchor = java.awt.GridBagConstraints.NORTH;
        holder.add(inner, gbc);
        return holder;
    }

    private JPanel buildBoardPage() {
        JPanel p = page();
        JPanel wrap = new JPanel(new BorderLayout(0, 12));
        wrap.setBackground(UiTheme.BG1);
        wrap.setBorder(BorderFactory.createEmptyBorder(32, 24, 32, 24));
        wrap.setPreferredSize(new Dimension(UiTheme.CONTAINER_MAX, 640));
        wrap.setMaximumSize(new Dimension(UiTheme.CONTAINER_MAX, Integer.MAX_VALUE));

        JLabel title = UiTheme.sectionTitle("💬 留言板");
        wrap.add(title, BorderLayout.NORTH);

        boardArea = new JPanel();
        boardArea.setBackground(UiTheme.BG1);
        boardArea.setOpaque(false);
        boardArea.setLayout(new BoxLayout(boardArea, BoxLayout.Y_AXIS));

        JScrollPane sp = new JScrollPane(boardArea);
        sp.setBorder(BorderFactory.createLineBorder(UiTheme.BORDER));
        sp.getViewport().setBackground(UiTheme.BG1);
        wrap.add(sp, BorderLayout.CENTER);

        JPanel bottom = new JPanel(new BorderLayout(8, 0));
        bottom.setBackground(UiTheme.BG1);
        postField = new JTextField();
        UiTheme.apply(postField);
        postField.addActionListener(e -> doPost());
        JButton send = NeonComponents.cutButton("发表留言", UiTheme.BTN_CUT, UiTheme.MAGENTA);
        send.addActionListener(e -> doPost());
        bottom.add(postField, BorderLayout.CENTER);
        bottom.add(send, BorderLayout.EAST);
        wrap.add(bottom, BorderLayout.SOUTH);

        p.add(centered(wrap), BorderLayout.CENTER);
        return p;
    }

    private JPanel buildGamesPage() {
        JPanel p = page();
        gamesPane = listPane("🎮 游戏中心");
        p.add(gamesPane, BorderLayout.CENTER);
        return p;
    }

    private JPanel buildStorePage() {
        JPanel p = page();
        storePane = listPane("🛒 商店");
        p.add(storePane, BorderLayout.CENTER);
        return p;
    }

    private JPanel buildInventoryPage() {
        JPanel p = page();
        inventoryPane = listPane("🎒 背包");
        p.add(inventoryPane, BorderLayout.CENTER);
        return p;
    }

    private JPanel buildTasksPage() {
        JPanel p = page();
        tasksPane = listPane("📋 任务");
        p.add(tasksPane, BorderLayout.CENTER);
        return p;
    }

    private JPanel buildVipPage() {
        JPanel p = page();
        vipPane = listPane("👑 VIP 会员");
        p.add(vipPane, BorderLayout.CENTER);
        return p;
    }

    private JPanel listPane(String title) {
        JPanel pane = new JPanel();
        pane.setBackground(UiTheme.BG1);
        pane.setLayout(new BoxLayout(pane, BoxLayout.Y_AXIS));
        pane.setBorder(BorderFactory.createEmptyBorder(22, 40, 22, 40));
        pane.add(sectionTitle(title));
        pane.add(Box.createVerticalStrut(12));
        return pane;
    }

    private JPanel buildAccountPage() {
        JPanel p = page();
        accountPane = listPane("👤 账号");
        accountPane.add(Box.createVerticalStrut(6));

        userField = new JTextField();
        passField = new javax.swing.JPasswordField();
        phoneField = new JTextField();
        for (JTextField f : new JTextField[]{userField, passField, phoneField}) {
            UiTheme.apply(f);
            f.setMaximumSize(new Dimension(360, 32));
            f.setAlignmentX(Component.LEFT_ALIGNMENT);
        }
        accountPane.add(field("用户名", userField));
        accountPane.add(Box.createVerticalStrut(8));
        accountPane.add(field("密码（8~16 位）", passField));
        accountPane.add(Box.createVerticalStrut(8));
        accountPane.add(field("手机号（选填）", phoneField));
        accountPane.add(Box.createVerticalStrut(16));

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        buttons.setBackground(UiTheme.BG1);
        buttons.setAlignmentX(Component.LEFT_ALIGNMENT);
        JButton login = new JButton("登录");
        UiTheme.styleButton(login, true);
        login.addActionListener(e -> doLogin());
        JButton reg = new JButton("注册");
        UiTheme.styleButton(reg, false);
        reg.addActionListener(e -> doRegister());
        JButton logout = new JButton("退出登录");
        UiTheme.styleButton(logout, false);
        logout.addActionListener(e -> doLogout());
        buttons.add(login);
        buttons.add(reg);
        buttons.add(logout);
        accountPane.add(buttons);
        accountPane.add(Box.createVerticalStrut(10));
        accountPane.add(UiTheme.perk("提示：注册后用户名即账号，密码 8~16 位"));

        p.add(accountPane, BorderLayout.CENTER);
        return p;
    }

    private JPanel page() {
        JPanel p = new JPanel(new BorderLayout());
        p.setBackground(UiTheme.BG1);
        p.setOpaque(false);
        return p;
    }

    private JLabel sectionTitle(String text) {
        JLabel l = new JLabel(text);
        l.setFont(UiTheme.sans(java.awt.Font.BOLD, 20));
        l.setForeground(UiTheme.CYAN);
        l.setAlignmentX(Component.LEFT_ALIGNMENT);
        return l;
    }

    private JPanel field(String label, JTextField f) {
        JPanel row = new JPanel(new BorderLayout(10, 0));
        row.setBackground(UiTheme.BG1);
        row.setAlignmentX(Component.LEFT_ALIGNMENT);
        row.setMaximumSize(new Dimension(360, 44));
        JLabel l = UiTheme.perk(label);
        l.setPreferredSize(new Dimension(130, 28));
        row.add(l, BorderLayout.WEST);
        row.add(f, BorderLayout.CENTER);
        return row;
    }

    // ---------------------------------------------------------------- 数据

    private void refreshAll() {
        refreshMe();
        refreshPosts(homeLatest);
        refreshMc();
    }

    private void refreshMe() {
        try {
            JsonNode me = getJson("/api/desktop/me");
            SwingUtilities.invokeLater(() -> {
                username = me.path("username").asText("");
                points = me.path("points").asLong(0);
                vipTier = me.path("vipTier").asText("");
                final boolean loggedIn = me.path("loggedIn").asBoolean(false);
                navUser.setText(loggedIn ? ("👤 " + username) : "👤 登录");
                navPoints.setText(loggedIn ? ("💰 " + points) : "");
                navVip.setText(vipTier == null || vipTier.isBlank() ? "" : ("👑 " + vipTier));
                homeUserLine.setText(loggedIn
                        ? ("已登录：" + username + "　积分：" + points)
                        : "登录 / 注册后即可发表留言、赚积分");
            });
        } catch (Exception e) {
            // 后端还没起来
        }
    }

    private void refreshPosts(JPanel target) {
        try {
            JsonNode posts = getJson("/api/desktop/posts");
            final List<JComponent> cards = new ArrayList<>();
            for (JsonNode p : posts.path("posts")) {
                cards.add(messageCard(p.path("name").asText(""),
                        p.path("msg").asText(""),
                        p.path("createdAt").asText("")));
            }
            if (cards.isEmpty()) {
                cards.add(UiTheme.perk("还没有留言，来发第一条吧"));
            }
            SwingUtilities.invokeLater(() -> {
                target.removeAll();
                for (JComponent c : cards) {
                    c.setAlignmentX(Component.LEFT_ALIGNMENT);
                    target.add(c);
                    target.add(Box.createVerticalStrut(UiTheme.ITEM_GAP));
                }
                target.revalidate();
                target.repaint();
            });
        } catch (Exception e) {
            SwingUtilities.invokeLater(() -> {
                target.removeAll();
                JLabel tip = UiTheme.perk("（读取留言失败：" + e.getMessage() + "）");
                tip.setAlignmentX(Component.LEFT_ALIGNMENT);
                target.add(tip);
                target.revalidate();
                target.repaint();
            });
        }
    }

    /** .message-item：作者 + 时间 + 正文。 */
    private JPanel messageCard(String name, String msg, String time) {
        JPanel card = NeonComponents.messageCard(UiTheme.ITEM_CUT);
        JPanel header = new JPanel(new BorderLayout());
        header.setBackground(UiTheme.BG2);
        header.setOpaque(false);
        header.add(UiTheme.author(name), BorderLayout.WEST);
        header.add(UiTheme.time(time), BorderLayout.EAST);
        card.add(header, BorderLayout.NORTH);

        JLabel body = new JLabel(msg);
        body.setFont(UiTheme.sans(java.awt.Font.PLAIN, 14));
        body.setForeground(UiTheme.TEXT);
        card.add(body, BorderLayout.CENTER);
        return card;
    }

    private void refreshMc() {
        try {
            JsonNode mc = getJson("/api/desktop/mc").path("server");
            SwingUtilities.invokeLater(() -> homeMc.setText("🖥 Minecraft 服务器："
                    + mc.path("host").asText("") + ":" + mc.path("port").asInt(25565)
                    + "　版本 " + mc.path("version").asText("")));
        } catch (Exception ignored) {
            // 忽略
        }
    }

    private void refreshGames() {
        try {
            JsonNode games = getJson("/api/desktop/games").path("games");
            List<JComponent> cards = new ArrayList<>();
            for (JsonNode g : games) {
                JPanel card = new JPanel(new BorderLayout(6, 6));
                card.setBackground(UiTheme.BG2);
                card.setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));
                card.add(UiTheme.sectionTitle(g.path("name").asText(""), 16, false), BorderLayout.NORTH);
                card.add(UiTheme.perk("💰 " + g.path("price").asInt(0) + " 积分"), BorderLayout.CENTER);
                JLabel st = new JLabel(g.path("unlocked").asBoolean(false) ? "✅ 已解锁" : "🔒 未解锁");
                st.setForeground(g.path("unlocked").asBoolean(false) ? UiTheme.GREEN : UiTheme.MUTED);
                card.add(st, BorderLayout.SOUTH);
                cards.add(card);
            }
            fillGrid(gamesPane, cards, 3);
        } catch (Exception ignored) {
            // 忽略
        }
    }

    private void refreshStore() {
        try {
            JsonNode items = getJson("/api/desktop/store").path("items");
            List<JComponent> cards = new ArrayList<>();
            for (JsonNode it : items) {
                JPanel card = new JPanel(new BorderLayout(6, 6));
                card.setBackground(UiTheme.BG2);
                card.setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));
                card.add(UiTheme.sectionTitle(it.path("name").asText(""), 16, false), BorderLayout.NORTH);
                card.add(UiTheme.perk(String.valueOf(it.path("desc").asText(""))), BorderLayout.CENTER);
                card.add(UiTheme.perk("💰 " + it.path("price").asInt(0) + " 积分"
                        + (it.path("owned").asBoolean(false) ? "　✅ 已拥有" : "")), BorderLayout.SOUTH);
                cards.add(card);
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
                JPanel card = new JPanel(new BorderLayout(6, 6));
                card.setBackground(UiTheme.BG2);
                card.setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));
                card.add(UiTheme.sectionTitle(it.path("name").asText(""), 16, false), BorderLayout.NORTH);
                card.add(UiTheme.perk(String.valueOf(it.path("desc").asText(""))), BorderLayout.CENTER);
                card.add(new JLabel(" "), BorderLayout.SOUTH);
                cards.add(card);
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
            List<JComponent> cards = new ArrayList<>();
            for (JsonNode f : t.path("fixed")) {
                cards.add(taskCard(String.valueOf(f.path("name").asText(f.path("id").asText(""))),
                        String.valueOf(f.path("desc").asText("")),
                        String.valueOf(f.path("reward").asText(""))));
            }
            for (JsonNode d : t.path("daily")) {
                cards.add(taskCard(String.valueOf(d.path("name").asText(d.path("id").asText(""))),
                        String.valueOf(d.path("desc").asText("")),
                        String.valueOf(d.path("reward").asText(""))));
            }
            fillGrid(tasksPane, cards, 2);
        } catch (Exception ignored) {
            // 忽略
        }
    }

    private JComponent taskCard(String name, String desc, String reward) {
        JPanel card = new JPanel(new BorderLayout(6, 6));
        card.setBackground(UiTheme.BG2);
        card.setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));
        card.add(UiTheme.sectionTitle(name, 15, false), BorderLayout.NORTH);
        card.add(UiTheme.perk(desc), BorderLayout.CENTER);
        card.add(UiTheme.perk("奖励：" + reward), BorderLayout.SOUTH);
        return card;
    }

    private void refreshVip() {
        try {
            JsonNode v = getJson("/api/desktop/vip");
            List<JComponent> cards = new ArrayList<>();
            for (JsonNode p : v.path("packages")) {
                JPanel card = new JPanel(new BorderLayout(6, 6));
                card.setBackground(UiTheme.BG2);
                card.setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));
                card.add(UiTheme.sectionTitle(String.valueOf(p.path("name").asText("")), 16, true), BorderLayout.NORTH);
                card.add(UiTheme.perk(String.valueOf(p.path("desc").asText(""))), BorderLayout.CENTER);
                card.add(UiTheme.perk("💰 " + p.path("price").asInt(0)), BorderLayout.SOUTH);
                cards.add(card);
            }
            if (cards.isEmpty()) cards.add(UiTheme.perk("暂无套餐"));
            fillGrid(vipPane, cards, 3);
        } catch (Exception ignored) {
            // 忽略
        }
    }

    private void fillGrid(JPanel pane, List<JComponent> cards, int cols) {
        SwingUtilities.invokeLater(() -> {
            while (pane.getComponentCount() > 1) pane.remove(pane.getComponentCount() - 1);
            JPanel grid = new JPanel(new GridLayout(0, cols, 14, 14));
            grid.setBackground(UiTheme.BG1);
            for (JComponent c : cards) grid.add(c);
            pane.add(grid);
            pane.revalidate();
            pane.repaint();
        });
    }

    private void doLogin() {
        try {
            postJson("/api/desktop/login", "username", userField.getText().trim(),
                    "password", new String(passField.getPassword()));
            passField.setText("");
            refreshAll();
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
            refreshAll();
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
        refreshAll();
    }

    private void doPost() {
        String msg = postField.getText().trim();
        if (msg.isEmpty()) return;
        try {
            postJson("/api/desktop/posts", "msg", msg);
            postField.setText("");
            refreshPosts(boardArea);
            refreshPosts(homeLatest);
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
