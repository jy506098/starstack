package com.starstack.desktop;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.awt.image.ConvolveOp;
import java.awt.image.Kernel;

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
    public static final Color ITEM_BG = new Color(15, 21, 53, 128);   // .message-item 的背景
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
    public static final Color GOLD = new Color(0xffd700);         // --gold
    public static final Color GOLD_BRIGHT = new Color(0xfff200);  // --gold-bright
    public static final Color SURFACE_BG = new Color(15, 21, 53, 178);  // --surface rgba(15,21,53,.7)

    /**
     * --font-mono。
     *
     * <p>注意：CSS 里等宽字体是 Consolas，但 Consolas 没有中文字形，
     * 中文会显示成豆腐块。网页有浏览器做字体回退，Swing 没有，
     * 所以这里统一用雅黑（等价于 CSS 里 PingFang SC / Microsoft YaHei 的回退）。
     */
    public static final String MONO = "Microsoft YaHei UI";
    /** --font-sans 的最后一段（PingFang SC / Microsoft YaHei） */
    public static final String SANS = "Microsoft YaHei UI";
    /** emoji 字体（雅黑没有 emoji，会显示成豆腐块） */
    public static final String EMOJI = "Segoe UI Emoji";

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

    /** emoji 字体。 */
    public static Font emoji(int size) {
        return new Font(EMOJI, Font.PLAIN, size);
    }

    /** .hero::before —— 顶部 60% 宽、2px 的青色渐变线。 */
    public static JPanel heroTopLine() {
        JPanel p = new JPanel(null) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                int w = (int) (getWidth() * 0.6);
                int x = (getWidth() - w) / 2;
                g2.setPaint(new GradientPaint(x, 0, new Color(102, 252, 241, 0), x + w / 2f, 0, CYAN));
                g2.fillRect(x, 0, w / 2, 2);
                g2.setPaint(new GradientPaint(x + w / 2f, 0, CYAN, x + w, 0, new Color(102, 252, 241, 0)));
                g2.fillRect(x + w / 2, 0, w - w / 2, 2);
                g2.dispose();
            }

            @Override
            public Dimension getPreferredSize() {
                return new Dimension(10, 2);
            }
        };
        p.setOpaque(false);
        return p;
    }

    /**
     * .hero h1 —— 居中标题 + 三层青色辉光 + 底部 1px 边框线
     * （h1 有 padding-bottom .5rem / border-bottom 1px var(--border)）。
     */
    public static JPanel heroTitleBlock(String text) {
        final Font font = sans(Font.BOLD, 40);
        JPanel p = new JPanel(null) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                        RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                g2.setFont(font);
                FontMetrics fm = g2.getFontMetrics();
                int tw = fm.stringWidth(text);
                int x = Math.max(0, (getWidth() - tw) / 2);
                int baseline = fm.getAscent();
                BufferedImage glow = blurred(text, font, CYAN, 16);
                if (glow != null) g2.drawImage(glow, x - 32, baseline - fm.getAscent() - 32, null);
                g2.setColor(CYAN_BRIGHT);
                g2.drawString(text, x, baseline);
                g2.setColor(BORDER);
                g2.drawLine(0, getHeight() - 1, getWidth(), getHeight() - 1);
                g2.dispose();
            }

            @Override
            public Dimension getPreferredSize() {
                FontMetrics fm = getFontMetrics(font);
                return new Dimension(fm.stringWidth(text), fm.getAscent() + fm.getDescent() + 8 + 1);
            }
        };
        p.setOpaque(false);
        return p;
    }

    /** 霓虹描边 + 玻璃拟态的卡片边框。 */
    public static javax.swing.border.Border card() {
        return BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER),
                BorderFactory.createEmptyBorder(14, 16, 14, 16));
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
        JLabel l = glowLabel(text, mono(Font.BOLD, 18), CYAN, 6);
        return l;
    }

    /** .nav-links a：.85rem 大写、次要色。 */
    public static JLabel navText(String text) {
        JLabel l = new JLabel(text);
        l.setFont(mono(Font.PLAIN, 14));
        l.setForeground(MUTED);
        return l;
    }

    /** .hero h1：2.5rem 大写 + 三层青色辉光（CSS 的 text-shadow）。 */
    public static JLabel heroTitle(String text) {
        return glowLabel(text, sans(Font.BOLD, 40), CYAN_BRIGHT, 16);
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

    /** .navbar::after：透明 → 青 → 品红 → 青 → 透明 的渐变线。 */
    public static void paintNavLine(Graphics g, int w, int h) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setPaint(new GradientPaint(0, 0, new Color(102, 252, 241, 0), w / 5f, 0, CYAN, true));
        g2.fillRect(0, 0, w / 2, h);
        g2.setPaint(new GradientPaint(w / 2f, 0, MAGENTA, w, 0, new Color(247, 37, 133, 0), true));
        g2.fillRect(w / 2, 0, w / 2, h);
        // 中间一段青→品红过渡
        g2.setPaint(new GradientPaint(w / 3f, 0, CYAN, w * 2f / 3f, 0, MAGENTA));
        g2.fillRect(w / 3, 0, w / 3, h);
        g2.dispose();
    }

    // ---------- 文字辉光（对应 CSS text-shadow） ----------

    /** 带辉光的标签：文字先模糊一层垫在下面，再画清晰的字。 */
    private static JLabel glowLabel(String text, Font font, Color color, int radius) {
        JLabel l = new JLabel(text) {
            @Override
            protected void paintComponent(Graphics g) {
                BufferedImage glow = blurred(text, getFont(), color, radius);
                if (glow != null) {
                    g.drawImage(glow, -radius * 2, -radius * 2, null);
                }
                super.paintComponent(g);
            }
        };
        l.setFont(font);
        l.setForeground(color);
        return l;
    }

    /** 把文字画到离屏图上再高斯模糊 —— 就是 CSS text-shadow 的效果。 */
    private static BufferedImage blurred(String text, Font font, Color color, int radius) {
        try {
            BufferedImage probe = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
            Graphics2D pg = probe.createGraphics();
            FontMetrics fm = pg.getFontMetrics(font);
            int tw = fm.stringWidth(text);
            int th = fm.getHeight();
            pg.dispose();

            int pad = radius * 2;
            BufferedImage src = new BufferedImage(tw + pad * 2, th + pad * 2, BufferedImage.TYPE_INT_ARGB);
            Graphics2D sg = src.createGraphics();
            sg.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            sg.setFont(font);
            sg.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), 200));
            sg.drawString(text, pad, pad + fm.getAscent());
            sg.dispose();

            float[] k = new float[radius * 2 + 1];
            float sigma = radius / 2f;
            float sum = 0;
            for (int i = -radius; i <= radius; i++) {
                float v = (float) Math.exp(-(i * i) / (2 * sigma * sigma));
                k[i + radius] = v;
                sum += v;
            }
            for (int i = 0; i < k.length; i++) k[i] /= sum;

            ConvolveOp h = new ConvolveOp(new Kernel(k.length, 1, k), ConvolveOp.EDGE_NO_OP, null);
            ConvolveOp v = new ConvolveOp(new Kernel(1, k.length, k), ConvolveOp.EDGE_NO_OP, null);
            return v.filter(h.filter(src, null), null);
        } catch (Throwable t) {
            return null;
        }
    }
}
