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
 * The crafted parts of the screens (EI-UI-9): buttons in a gold frame with cut corners, titles that look carved,
 * and key caps. Everything is drawn here, without pictures, so it is sharp in every size.
 */
final class Frame {
    static final Color GOLD = new Color(0xE3BE6E), GOLD_LIGHT = new Color(0xFFE9B0), GOLD_DARK = new Color(0x8A5A34);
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
                new Color[] {Theme.mix(fill, Color.WHITE, 0.09f), fill, Theme.mix(fill, Color.BLACK, 0.16f)}));
        g.fill(edge);
        if (lit && on) {
            g.setPaint(new LinearGradientPaint(0, 0, 0, Math.max(1, h), new float[] {0.3f, 1}, new Color[] {new Color(227, 190, 110, 0), new Color(227, 190, 110, 92)}));
            g.fill(edge);
        }
        if (!on) g.setComposite(AlphaComposite.SrcOver.derive(0.35f));
        g.setStroke(new BasicStroke(3.2f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER));
        g.setColor(Depth.INK);
        g.draw(edge);
        Color top = focus || lit ? GOLD_LIGHT : GOLD, below = focus || lit ? GOLD : GOLD_DARK;
        g.setPaint(new LinearGradientPaint(0, 0, 0, Math.max(1, h), new float[] {0, 1}, new Color[] {top, below}));
        g.setStroke(new BasicStroke(focus ? 2.4f : 1.4f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER));
        g.draw(edge);
        if (large) {
            // With the keyboard on it both lines are bright, on a light button dark, so it can be told from the others.
            Color thin = fill.getRed() > 160 ? GOLD_DARK : GOLD_LIGHT;
            g.setColor(focus ? thin : new Color(GOLD.getRed(), GOLD.getGreen(), GOLD.getBlue(), lit ? 150 : 70));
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

    /** A title that looks carved: ivory above, gold below, with a dark edge and light on the upper side of the letters. */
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
        protected void paintComponent(Graphics g0) {
            if (getText().isBlank()) return;
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            double up = getFontMetrics(getFont()).getAscent();
            Shape letters = new TextLayout(getText(), getFont(), g.getFontRenderContext()).getOutline(AffineTransform.getTranslateInstance(1, up));
            Rectangle2D box = letters.getBounds2D();
            g.translate(0, 3);
            g.setColor(new Color(0, 0, 0, 90));
            g.setStroke(new BasicStroke(4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(letters);
            g.translate(0, -3);
            g.setColor(Depth.INK);
            g.draw(letters);
            g.setPaint(new LinearGradientPaint(0, (float) box.getMinY(), 0, (float) box.getMaxY(), new float[] {0, 0.45f, 0.72f, 1},
                    new Color[] {Color.WHITE, new Color(0xFBEFD4), GOLD, new Color(0xB98242)}));
            g.fill(letters);
            g.clip(letters);
            g.translate(0, 1.2);
            g.setColor(new Color(255, 255, 255, 150));
            g.setStroke(new BasicStroke(1f));
            g.draw(letters);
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
