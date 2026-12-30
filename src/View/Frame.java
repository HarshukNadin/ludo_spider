package View;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.LinearGradientPaint;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.font.TextLayout;
import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.SwingConstants;

/**
 * The crafted parts of the screens (EI-UI-9): stone plates in a thin gold frame with cut corners, titles in old gold,
 * and key caps. Everything is drawn here, without pictures, so it is sharp in every size.
 */
final class Frame {
    static final Color GOLD = new Color(0xC99A4A), GOLD_LIGHT = new Color(0xFFD993), GOLD_DARK = new Color(0x6B4C22);
    /** A button lower than this has no room for the second line and the knots in its corners. */
    private static final int LARGE = 44;

    private Frame() { }

    /** @return a rectangle whose corners are cut */
    static Path2D cut(double x, double y, double w, double h, double corner) {
        double c = Math.min(corner, Math.min(w, h) / 3);
        Path2D p = new Path2D.Double();
        p.moveTo(x + c, y);
        p.lineTo(x + w - c, y);
        p.lineTo(x + w, y + c);
        p.lineTo(x + w, y + h - c);
        p.lineTo(x + w - c, y + h);
        p.lineTo(x + c, y + h);
        p.lineTo(x, y + h - c);
        p.lineTo(x, y + c);
        p.closePath();
        return p;
    }

    /**
     * Draws a button or a tile.
     *
     * @param fill  its color
     * @param lit   true under the mouse: the frame gets light, and a glow comes from below
     * @param on    false for a button that cannot be used now
     * @param focus true if the keyboard is on it
     */
    static void plate(Graphics2D g0, int w, int h, Color fill, boolean lit, boolean on, boolean focus) {
        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        boolean large = h >= LARGE;
        double corner = large ? 9 : 6;
        Shape edge = cut(1, 1, w - 2.0, h - 2.0, corner);
        g.setPaint(new LinearGradientPaint(0, 0, 0, Math.max(1, h), new float[] {0, 0.5f, 1},
                new Color[] {Theme.mix(fill, Color.WHITE, 0.07f), fill, Theme.mix(fill, Color.BLACK, 0.38f)}));
        g.fill(edge);
        if (lit && on) {
            g.setPaint(new LinearGradientPaint(0, 0, 0, Math.max(1, h), new float[] {0.3f, 1}, new Color[] {new Color(255, 120, 30, 0), new Color(255, 120, 30, 88)}));
            g.fill(edge);
        }
        if (!on) g.setComposite(AlphaComposite.SrcOver.derive(0.35f));
        g.setStroke(new BasicStroke(2.6f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER));
        g.setColor(Depth.INK);
        g.draw(edge);
        Color top = focus || lit ? GOLD_LIGHT : GOLD, below = focus || lit ? GOLD : GOLD_DARK;
        g.setPaint(new LinearGradientPaint(0, 0, 0, Math.max(1, h), new float[] {0, 1}, new Color[] {top, below}));
        g.setStroke(new BasicStroke(focus ? 2.2f : 1.1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER));
        g.draw(edge);
        if (large) {
            // With the keyboard on it both lines are bright, on a light button dark, so it can be told from the others.
            Color thin = fill.getRed() > 160 ? GOLD_DARK : GOLD_LIGHT;
            g.setColor(focus ? thin : new Color(GOLD.getRed(), GOLD.getGreen(), GOLD.getBlue(), lit ? 120 : 38));
            g.setStroke(new BasicStroke(focus ? 2f : 1f));
            g.draw(cut(5.5, 5.5, w - 11.0, h - 11.0, corner - 2));
            for (int i = 0; i < 4; i++) knot(g, i % 2 == 0 ? 6 : w - 6, i < 2 ? 6 : h - 6, lit || focus ? GOLD_LIGHT : GOLD);
        }
        g.dispose();
    }

    /** A small gold stone in the corner of a frame. */
    private static void knot(Graphics2D g, double x, double y, Color c) {
        AffineTransform turn = AffineTransform.getRotateInstance(Math.PI / 4, x, y);
        g.setColor(Depth.INK);
        g.fill(turn.createTransformedShape(new Rectangle2D.Double(x - 3.6, y - 3.6, 7.2, 7.2)));
        g.setColor(c);
        g.fill(turn.createTransformedShape(new Rectangle2D.Double(x - 2.4, y - 2.4, 4.8, 4.8)));
    }

    /** A panel that is a stone plate in a gold frame. */
    static class Plate extends javax.swing.JPanel {
        private static final long serialVersionUID = 1L;

        Plate(java.awt.LayoutManager layout) {
            super(layout);
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics g) { plate((Graphics2D) g, getWidth(), getHeight(), Theme.PANEL, false, true, false); }
    }

    /** A spider on a web of gold, in the light of its color. */
    static final class Emblem extends javax.swing.JComponent {
        private static final long serialVersionUID = 1L;
        private final int size;
        private Color color;

        Emblem(int size) {
            this.size = size;
            setPreferredSize(new Dimension(size, size));
        }

        /** @param c the color of the spider, or null for an empty web */
        void show(Color c) {
            color = c;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.translate((getWidth() - size) / 2, (getHeight() - size) / 2);
            double m = size / 2.0;
            if (color != null) {
                g.setPaint(new java.awt.RadialGradientPaint((float) m, (float) m, (float) m, new float[] {0, 1}, new Color[] {see(color, 150), see(color, 0)}));
                g.fillOval(0, 0, size, size);
            }
            web(g, m, m, m, GOLD, 7);
            if (color != null) Depth.spider(g, m, m, size * 0.77, color, 0, false);
            g.dispose();
        }
    }

    /** @return the color, seen through */
    static Color see(Color c, int alpha) { return new Color(c.getRed(), c.getGreen(), c.getBlue(), alpha); }

    /**
     * Draws a web.
     *
     * @param r     how far its threads reach
     * @param rings how many rings it has
     */
    static void web(Graphics2D g, double x, double y, double r, Color color, int rings) {
        int threads = rings > 4 ? 14 : 10;
        g.setColor(color);
        for (int i = 0; i < threads; i++) {
            double a = 2 * Math.PI * i / threads, b = 2 * Math.PI * (i + 1) / threads, c = (a + b) / 2, end = r * 0.975;
            g.setStroke(new BasicStroke(rings > 4 ? 1.6f : 1.2f));
            g.draw(new java.awt.geom.Line2D.Double(x, y, x + end * Math.cos(a), y + end * Math.sin(a)));
            g.setStroke(new BasicStroke(rings > 4 ? 1.1f : 0.9f));
            for (int ring = 1; ring <= rings; ring++) {
                double q = r * 0.91 * ring / rings;
                g.draw(new java.awt.geom.QuadCurve2D.Double(x + q * Math.cos(a), y + q * Math.sin(a), x + 0.9 * q * Math.cos(c), y + 0.9 * q * Math.sin(c),
                        x + q * Math.cos(b), y + q * Math.sin(b)));
            }
        }
    }

    /** A title in old gold: bone above, bronze below, with a glow like hot metal behind it. */
    static final class Title extends JLabel {
        private static final long serialVersionUID = 1L;
        private static final int EDGE = 5;
        private final float size;

        /**
         * @param text the title
         * @param size the size of its letters
         */
        Title(String text, float size) {
            this.size = size;
            setForeground(Theme.TEXT);
            setText(text);
            setBorder(BorderFactory.createEmptyBorder(0, 0, EDGE, EDGE));
        }

        /** The title font has only English letters, so a player's name in another language gets the normal one. */
        @Override
        public void setText(String text) {
            java.awt.Font f = Theme.DISPLAY.canDisplayUpTo(text) < 0 ? Theme.DISPLAY : Theme.TITLE;
            setFont(f.deriveFont(size));
            super.setText(text);
        }

        @Override
        public Dimension getPreferredSize() { return Theme.roomy(super.getPreferredSize(), this, getText()); }

        @Override
        public Dimension getMaximumSize() { return getPreferredSize(); }

        @Override
        protected void paintComponent(Graphics g0) {
            if (getText().isBlank()) return;
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            double up = getFontMetrics(getFont()).getAscent();
            Shape letters = new TextLayout(getText(), getFont(), g.getFontRenderContext()).getOutline(AffineTransform.getTranslateInstance(1, up));
            Rectangle2D box = letters.getBounds2D();
            // A glow like hot metal behind the letters, then the shadow, then the gold itself.
            for (int glow = 9; glow >= 3; glow -= 3) {
                g.setColor(new Color(255, 120, 30, 13));
                g.setStroke(new BasicStroke(glow, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.draw(letters);
            }
            g.translate(0, 2.5);
            g.setColor(new Color(0, 0, 0, 200));
            g.fill(letters);
            g.translate(0, -2.5);
            g.setPaint(new LinearGradientPaint(0, (float) box.getMinY(), 0, (float) box.getMaxY(), new float[] {0, 0.48f, 0.52f, 1},
                    new Color[] {new Color(0xFFF3D6), new Color(0xE2C48C), new Color(0xB98A45), new Color(0x7E5525)}));
            g.fill(letters);
            g.dispose();
        }
    }

    /** A key of the keyboard. */
    static final class KeyCap extends JLabel {
        private static final long serialVersionUID = 1L;

        KeyCap(String key) {
            super(key, SwingConstants.CENTER);
            setFont(Theme.BODY_BOLD);
            setForeground(Theme.TEXT);
            setBorder(BorderFactory.createEmptyBorder(4, 10, 8, 10));
        }

        @Override
        public Dimension getPreferredSize() {
            Dimension d = super.getPreferredSize();
            return new Dimension(Math.max(d.width, 34), d.height);
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth(), h = getHeight();
            g.setColor(Depth.INK);
            g.fillRoundRect(0, 0, w, h, 10, 10);
            g.setColor(GOLD_DARK);
            g.fillRoundRect(1, 1, w - 2, h - 2, 9, 9);
            g.setPaint(new java.awt.GradientPaint(0, 0, Theme.mix(Theme.PANEL, Color.WHITE, 0.16f), 0, h, Theme.PANEL));
            g.fillRoundRect(2, 2, w - 4, h - 7, 8, 8);
            g.dispose();
            super.paintComponent(g0);
        }
    }
}
