package com.starstack.desktop;

import javax.swing.JComponent;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

/**
 * 混排文本标签。
 *
 * <p>网站的等宽字体是 Consolas，但 Consolas 没有中文字形（浏览器会自动回退到雅黑）。
 * Swing 没有这种回退，所以这里把文本按字符拆开：拉丁字符用 Consolas，中文用雅黑，
 * 并支持 CSS 的 letter-spacing。
 */
public final class MixedLabel extends JComponent {

    public static final int LEFT = 0;
    public static final int CENTER = 1;
    public static final int RIGHT = 2;

    private String text;
    private final int size;
    private final int style;
    private final double spacingEm;
    private final boolean monoLatin;

    private Color color;
    private int align = LEFT;
    private int glowRadius;

    public MixedLabel(String text, int size, int style, Color color, double spacingEm, boolean monoLatin) {
        this.text = text == null ? "" : text;
        this.size = size;
        this.style = style;
        this.color = color;
        this.spacingEm = spacingEm;
        this.monoLatin = monoLatin;
        setOpaque(false);
    }

    public MixedLabel align(int a) {
        this.align = a;
        return this;
    }

    public MixedLabel glow(int radius) {
        this.glowRadius = radius;
        return this;
    }

    public MixedLabel color(Color c) {
        this.color = c;
        return this;
    }

    public String getText() {
        return text;
    }

    public void setText(String t) {
        this.text = t == null ? "" : t;
        revalidate();
        repaint();
    }

    @Override
    public Dimension getPreferredSize() {
        int w = UiTheme.mixedWidth(text, size, style, spacingEm, monoLatin);
        return new Dimension(w + 2, UiTheme.mixedHeight(size, style));
    }

    @Override
    public Dimension getMaximumSize() {
        return getPreferredSize();
    }

    @Override
    public Dimension getMinimumSize() {
        return getPreferredSize();
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        int w = UiTheme.mixedWidth(text, size, style, spacingEm, monoLatin);
        int x = switch (align) {
            case CENTER -> (getWidth() - w) / 2;
            case RIGHT -> getWidth() - w;
            default -> 0;
        };
        int baseline = (getHeight() + UiTheme.mixedAscent(size, style) - UiTheme.mixedDescent(size, style)) / 2;
        if (glowRadius > 0) {
            UiTheme.drawGlow(g2, text, x, baseline, size, style, glowRadius, spacingEm, monoLatin);
        }
        UiTheme.drawMixed(g2, text, x, baseline, size, style, color, spacingEm, monoLatin);
        g2.dispose();
    }
}
