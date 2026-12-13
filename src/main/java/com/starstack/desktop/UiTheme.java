package com.starstack.desktop;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

/**
 * 桌面客户端的配色与尺寸。
 *
 * <p>数值全部照抄网站 {@code static/css/style.css}：1rem = 16px，
 * 颜色就是 :root 里的 CSS 变量。客户端和网页因此是同一套版式。
 */
public final class UiTheme {

    // —— 与 style.css 的 :root 变量一致 ——
    public static final Color BG0 = new Color(0x050816);      // --bg-0
    public static final Color BG1 = new Color(0x0a0e27);      // --bg-1 主背景
    public static final Color BG2 = new Color(0x0f1535);      // --bg-2 次背景
    public static final Color SURFACE = new Color(15, 21, 53, 128);   // --surface rgba(15,21,53,.7)
    public static final Color ITEM_BG = new Color(15, 21, 53, 128);  // .message-item 的背景
    public static final Color CYAN = new Color(0x66fcf1);     // --cyan
    public static final Color CYAN_BRIGHT = new Color(0x00ffff);
    public static final Color CYAN_DIM = new Color(0x0891b2);
    public static final Color MAGENTA = new Color(0xf72585);   // --magenta
    public static final Color YELLOW = new Color(0xfbbf24);
    public static final Color GREEN = new Color(0x06ffa5);
    public static final Color RED = new Color(0xff3860);
    public static final Color TEXT = new Color(0xe0e7ff);     // --text
    public static final Color MUTED = new Color(0x94a3b8);    // --text-muted
    public static final Color BORDER = new Color(102, 252, 241, 77);   // rgba(102,252,241,.3)

    /** --font-mono。Consolas 没有中文字形，中文会变成豆腐块，
     *  所以中文一律用雅黑（等价于 CSS 里 PingFang SC / Microsoft YaHei 的回退）。 */
    public static final String MONO = "Microsoft YaHei UI";
    /** --font-sans 的最后一段（PingFang SC / Microsoft YaHei） */
    public static final String SANS = "Microsoft YaHei UI";

    // —— 常用尺寸（px，1rem = 16px）——
    public static final int CONTAINER_MAX = 1100;   // .container max-width
    public static final int NAV_PAD_V = 12;         // .navbar padding .75rem
    public static final int NAV_PAD_H = 24;         // .navbar padding 1.5rem
    public static final int HERO_PAD_V = 48;         // .hero padding 3rem
    public static final int HERO_PAD_H = 16;         // .hero padding 1rem
    public static final int ITEM_PAD = 16;           // .message-item padding 1rem
    public static final int ITEM_GAP = 12;           // .message-item margin-bottom .75rem
    public static final int ITEM_CUT = 6;            // clip-path 切角
    public static final int BTN_CUT = 8;             // .btn clip-path 切角
    public static final int RADIUS_SM = 2;           // --radius-sm

    private UiTheme() {
    }

    /** 等宽字体（CSS var(--font-mono)）。 */
    public static Font mono(int style, int size) {
        return new Font(MONO, style, size);
    }

    /** 无衬线字体（CSS var(--font-sans)）。 */
    public static Font sans(int style, int size) {
        return new Font(SANS, style, size);
    }

    public static void apply(JComponent c) {
        if (c instanceof JLabel l) {
            l.setForeground(TEXT);
            l.setBackground(BG1);
        } else if (c instanceof javax.swing.text.JTextComponent t) {
            t.setBackground(BG2);
            t.setForeground(TEXT);
            t.setCaretColor(CYAN);
            t.setFont(sans(Font.PLAIN, 14));
            t.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(BORDER),
                    BorderFactory.createEmptyBorder(6, 9, 6, 9)));
        } else if (c instanceof JButton b) {
            styleButton(b, false);
        } else if (c instanceof JScrollPane sp) {
            sp.getViewport().setBackground(BG1);
            sp.setBorder(BorderFactory.createLineBorder(BORDER));
        } else if (c instanceof JPanel p) {
            p.setBackground(BG1);
        }
    }

    /** .btn：等宽字体、.9rem、大写、字间距 .05em、切角。 */
    public static void styleButton(JButton b, boolean primary) {
        b.setFont(mono(Font.BOLD, 14));
        b.setFocusPainted(false);
        b.setContentAreaFilled(false);
        b.setBorderPainted(false);
        b.setOpaque(false);
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.setForeground(primary ? MAGENTA : CYAN);
        b.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseEntered(MouseEvent e) {
                b.setForeground(CYAN_BRIGHT);
            }

            @Override
            public void mouseExited(MouseEvent e) {
                b.setForeground(primary ? MAGENTA : CYAN);
            }
        });
    }

    /** .nav-brand：等宽 1.1rem 大写 + 字间距 .1em + 青色辉光。 */
    public static JLabel brand(String text) {
        JLabel l = new JLabel(text);
        l.setFont(mono(Font.BOLD, 18));
        l.setForeground(CYAN);
        return l;
    }

    /** .nav-links a：.85rem 大写、次要色。 */
    public static JLabel navText(String text) {
        JLabel l = new JLabel(text);
        l.setFont(mono(Font.PLAIN, 14));
        l.setForeground(MUTED);
        return l;
    }

    /** .hero h1：2.5rem 大写 + 青色辉光（对应 CSS 的 text-shadow 三层）。 */
    public static JLabel heroTitle(String text) {
        JLabel l = new JLabel(text) {
            @Override
            protected void paintComponent(java.awt.Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                        RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                g2.setFont(getFont());
                int w = getWidth(), h = getHeight();
                for (int[] r : new int[][]{{40, 12}, {20, 8}, {10, 4}}) {
                    g2.setColor(new Color(102, 252, 241, 60));
                    g2.drawString(getText(), 0, h - 6);
                    g2.drawString(getText(), 0, h - 6);
                }
                g2.dispose();
                super.paintComponent(g);
            }
        };
        l.setFont(sans(Font.BOLD, 40));
        l.setForeground(CYAN_BRIGHT);
        return l;
    }

    /** .hero p：1.05rem 次要色。 */
    public static JLabel heroText(String text) {
        JLabel l = new JLabel(text);
        l.setFont(sans(Font.PLAIN, 17));
        l.setForeground(MUTED);
        return l;
    }

    /** .settings-section h2 */
    public static JLabel sectionTitle(String text) {
        return sectionTitle(text, 20);
    }

    public static JLabel sectionTitle(String text, int size) {
        return sectionTitle(text, size, false);
    }

    public static JLabel sectionTitle(String text, int size, boolean magenta) {
        JLabel l = new JLabel(text);
        l.setFont(sans(Font.BOLD, size));
        l.setForeground(magenta ? MAGENTA : CYAN);
        return l;
    }

    /** .vip-perks：等宽 .9rem 次要色。 */
    public static JLabel perk(String text) {
        JLabel l = new JLabel(text);
        l.setFont(mono(Font.PLAIN, 14));
        l.setForeground(MUTED);
        return l;
    }

    /** .message-author：等宽 600 青色 */
    public static JLabel author(String text) {
        JLabel l = new JLabel("@" + text);
        l.setFont(mono(Font.BOLD, 14));
        l.setForeground(CYAN);
        return l;
    }

    /** .message-time */
    public static JLabel time(String text) {
        JLabel l = new JLabel(text);
        l.setFont(mono(Font.PLAIN, 13));
        l.setForeground(MUTED);
        return l;
    }

    /** 画网页那套「网格 + 扫描线 + 光晕」的背景。 */
    public static void paintBackground(Graphics g, int w, int h) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setColor(BG1);
        g2.fillRect(0, 0, w, h);

        g2.setColor(new Color(102, 252, 241, 10));
        for (int x = 0; x < w; x += 40) g2.drawLine(x, 0, x, h);
        for (int y = 0; y < h; y += 40) g2.drawLine(0, y, w, y);

        g2.setPaint(new GradientPaint(0, 0, new Color(102, 252, 241, 20), 0, h / 2f, new Color(102, 252, 241, 0)));
        g2.fillRect(0, 0, w, h / 2);
        g2.setPaint(new GradientPaint(w, h, new Color(247, 37, 133, 16), w, h / 2f, new Color(247, 37, 133, 0)));
        g2.fillRect(0, h / 2, w, h / 2);
        g2.setColor(new Color(102, 252, 241, 6));
        for (int y = 0; y < h; y += 3) g2.drawLine(0, y, w, y);
        g2.dispose();
    }
}
