package com.starstack.desktop;

import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JPanel;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Path2D;

/**
 * 精确还原 CSS clip-path 的两个组件。
 *
 * <p>网页上按钮是八角切角（polygon(8px 0, 100% 0, 100% calc(100% - 8px),
 * calc(100% - 8px) 100%, 0 100%, 0 8px)），留言卡片是右下角切 6px
 * （polygon(0 0, 100% 0, 100% calc(100% - 6px), calc(100% - 6px) 100%, 0 100%)）。
 * Swing 没有 clip-path，这里直接用 Path2D 画同样的多边形，尺寸完全一致。
 */
public final class NeonComponents {

    private NeonComponents() {
    }

    /** .settings-section —— 半透明面板 + 1px 描边 + 四角切 8px + 阴影。 */
    public static JPanel sectionPanel() {
        final java.awt.image.BufferedImage[] shadowCache = new java.awt.image.BufferedImage[1];
        final int[] shadowSize = new int[2];
        JPanel p = new JPanel() {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                int w = getWidth(), h = getHeight(), c = 8;
                // box-shadow: 0 4px 20px rgba(0,0,0,.5) —— 画在面板下面
                try {
                    if (shadowCache[0] == null || shadowSize[0] != w || shadowSize[1] != h) {
                        int pad = 24;
                        java.awt.image.BufferedImage sh = new java.awt.image.BufferedImage(
                                w + pad * 2, h + pad * 2, java.awt.image.BufferedImage.TYPE_INT_ARGB);
                        Graphics2D sg = sh.createGraphics();
                        sg.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                        sg.setColor(new Color(0, 0, 0, 128));
                        sg.fillRoundRect(pad, pad, w, h, 8, 8);
                        sg.dispose();
                        shadowCache[0] = UiTheme.blur(sh, 10);
                        shadowSize[0] = w;
                        shadowSize[1] = h;
                    }
                    if (shadowCache[0] != null) g2.drawImage(shadowCache[0], -24, -24 + 4, null);
                } catch (Throwable ignored) {
                    // 阴影失败不影响面板
                }
                Path2D path = new Path2D.Double();
                path.moveTo(0, c);
                path.lineTo(c, 0);
                path.lineTo(w - c, 0);
                path.lineTo(w, c);
                path.lineTo(w, h - c);
                path.lineTo(w - c, h);
                path.lineTo(c, h);
                path.lineTo(0, h - c);
                path.closePath();
                g2.setColor(UiTheme.SURFACE_BG);
                g2.fill(path);
                g2.setColor(UiTheme.BORDER);
                g2.setStroke(new java.awt.BasicStroke(1f));
                g2.draw(path);
                g2.dispose();
            }
        };
        p.setOpaque(false);
        p.setBorder(javax.swing.BorderFactory.createEmptyBorder(24, 24, 24, 24));
        return p;
    }

    /** .btn —— 八角切角按钮（描边色 / 文字色 / 填充色）。 */
    public static JButton cutButton(String text, int cut, Color color) {
        return cutButton(text, cut, color, color, UiTheme.BG2);
    }

    public static JButton cutButton(String text, int cut, Color border, Color textColor, Color fill) {
        JButton b = new JButton(text) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                int w = getWidth(), h = getHeight();
                Path2D p = new Path2D.Double();
                p.moveTo(cut, 0);
                p.lineTo(w, 0);
                p.lineTo(w, h - cut);
                p.lineTo(w - cut, h);
                p.lineTo(0, h);
                p.lineTo(0, cut);
                p.closePath();
                g2.setColor(fill);
                g2.fill(p);
                g2.setColor(border);
                g2.setStroke(new java.awt.BasicStroke(1f));
                g2.draw(p);
                g2.dispose();
                // 文字自己画：等宽拉丁 + 雅黑中文，带 .05em 字间距（.btn 的 letter-spacing）
                java.awt.Graphics2D tg = (java.awt.Graphics2D) g.create();
                tg.setRenderingHint(java.awt.RenderingHints.KEY_TEXT_ANTIALIASING,
                        java.awt.RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                int size = 14;
                int tw = UiTheme.mixedWidth(getText(), size, java.awt.Font.BOLD, 0.05, true);
                int x = (getWidth() - tw) / 2;
                int y = (getHeight() + UiTheme.mixedAscent(size, java.awt.Font.BOLD)
                        - UiTheme.mixedDescent(size, java.awt.Font.BOLD)) / 2;
                UiTheme.drawMixed(tg, getText(), x, y, size, java.awt.Font.BOLD, getForeground(), 0.05, true);
                tg.dispose();
            }
        };
        b.setFont(UiTheme.mono(java.awt.Font.BOLD, 14));
        b.setContentAreaFilled(false);
        b.setBorderPainted(false);
        b.setOpaque(false);
        b.setFocusPainted(false);
        b.setForeground(textColor);
        b.setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
        b.setBorder(javax.swing.BorderFactory.createEmptyBorder(8, 18, 8, 18));
        return b;
    }

    /** .message-item —— 左 3px 青色竖线 + 右下切角的留言卡片。 */
    public static JPanel messageCard(int cut) {
        JPanel p = new JPanel() {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                int w = getWidth(), h = getHeight();
                Path2D path = new Path2D.Double();
                path.moveTo(0, 0);
                path.lineTo(w, 0);
                path.lineTo(w, h - cut);
                path.lineTo(w - cut, h);
                path.lineTo(0, h);
                path.closePath();
                g2.setColor(UiTheme.ITEM_BG);
                g2.fill(path);
                g2.setColor(UiTheme.BORDER);
                g2.setStroke(new java.awt.BasicStroke(1f));
                g2.draw(path);
                // 左边 3px 青色竖线
                g2.setColor(UiTheme.CYAN);
                g2.fillRect(0, 0, 3, h);
                g2.dispose();
                super.paintComponent(g);
            }
        };
        p.setOpaque(false);
        p.setBorder(javax.swing.BorderFactory.createEmptyBorder(
                UiTheme.ITEM_PAD, UiTheme.ITEM_PAD, UiTheme.ITEM_PAD - 4, UiTheme.ITEM_PAD));
        return p;
    }

    /** .flash —— 提示条。 */
    public static JPanel flash(String text, boolean error) {
        JPanel p = new JPanel(new java.awt.BorderLayout());
        p.setBackground(UiTheme.BG2);
        p.setBorder(javax.swing.BorderFactory.createCompoundBorder(
                javax.swing.BorderFactory.createMatteBorder(0, 4, 0, 0, error ? UiTheme.RED : UiTheme.CYAN),
                javax.swing.BorderFactory.createMatteBorder(0, 0, 0, 1, UiTheme.BORDER)));
        javax.swing.JLabel l = new javax.swing.JLabel(text);
        l.setFont(UiTheme.mono(java.awt.Font.PLAIN, 14));
        l.setForeground(error ? UiTheme.RED : UiTheme.TEXT);
        l.setBorder(javax.swing.BorderFactory.createEmptyBorder(12, 12, 12, 12));
        p.add(l, java.awt.BorderLayout.CENTER);
        return p;
    }
}
