package View;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import javax.swing.JComponent;

/** The small picture on a card of How to play. It is drawn, not loaded, so it is sharp in every size. */
final class RulePicture extends JComponent {
    private static final long serialVersionUID = 1L;
    static final int SIZE = 84;
    private static final Color RED = new Color(0xD8324A), BLUE = new Color(0x3B78E7), GREEN = new Color(0x23A067), YELLOW = new Color(0xF0A020),
            PURPLE = new Color(0x8E4BD0), BONE = Theme.PAPER;

    /** What can be on a card. */
    enum Kind { GOAL, OUT, ROUTES, MOVING, SIX, CAPTURE, BLOCK, HOME, QUESTION, SURPRISE, COMPUTER, SPEED, PAUSE, BOARD, MODES, HELPERS, QUEEN, REPORT }

    private final Kind kind;

    RulePicture(Kind kind) {
        this.kind = kind;
        setPreferredSize(new Dimension(SIZE, SIZE));
    }

    @Override
    protected void paintComponent(Graphics g0) {
        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setPaint(new java.awt.RadialGradientPaint(42, 42, 42, new float[] {0, 1}, new Color[] {new Color(255, 150, 60, 46), new Color(255, 150, 60, 0)}));
        g.fillRect(0, 0, SIZE, SIZE);
        switch (kind) {
            case GOAL -> {
                Frame.web(g, 42, 42, 41, Frame.GOLD, 4);
                Depth.spider(g, 42, 42, 50, RED, 0, false);
            }
            case OUT -> {
                die(g, 2, 26, 50, 6, false);
                Depth.spider(g, 62, 22, 38, BLUE, 0, false);
            }
            case ROUTES -> routes(g);
            case MOVING -> {
                die(g, 0, 22, 40, 4, false);
                die(g, 44, 22, 40, 3, true);
            }
            case SIX -> {
                die(g, 21, 22, 44, 6, false);
                g.setColor(Frame.GOLD_LIGHT);
                g.setStroke(new BasicStroke(3.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.draw(new java.awt.geom.Arc2D.Double(5, 5, 74, 74, 60, 250, java.awt.geom.Arc2D.OPEN));
                arrow(g, 60, 10, 0.55, 7);
            }
            case CAPTURE -> {
                Depth.spider(g, 28, 54, 54, RED, 0, false);
                Depth.spider(g, 66, 20, 32, GREEN, 0, false);
                g.setColor(Frame.GOLD_LIGHT);
                g.setStroke(new BasicStroke(2.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1, new float[] {5, 6}, 0));
                g.draw(new java.awt.geom.QuadCurve2D.Double(40, 28, 44, 10, 54, 10));
            }
            case BLOCK -> {
                stone(g, 6, 14, 72, 56);
                Depth.spider(g, 27, 42, 40, BLUE, 0, false);
                Depth.spider(g, 57, 42, 40, BLUE, 0, false);
            }
            case MODES -> {
                Color[] all = {RED, GREEN, YELLOW, BLUE};
                for (int i = 0; i < 4; i++) Depth.spider(g, 22 + 40 * (i % 2), 22 + 40 * (i / 2), i == 3 ? 24 : 36, i == 3 ? Theme.mix(BLUE, Theme.INK, 0.5f) : all[i], 0, false);
            }
            case HELPERS -> {
                Frame.web(g, 42, 42, 38, Frame.GOLD, 3);
                g.setFont(Theme.HEADING.deriveFont(40f));
                g.setColor(BONE);
                g.drawString("?", 42 - g.getFontMetrics().stringWidth("?") / 2, 56);
            }
            case QUEEN -> {
                g.setPaint(new java.awt.RadialGradientPaint(42, 46, 40, new float[] {0, 1}, new Color[] {new Color(255, 42, 18, 190), new Color(255, 42, 18, 0)}));
                g.fillRect(0, 0, SIZE, SIZE);
                Depth.spider(g, 42, 42, 74, new Color(0x3A2420), 0, false);
            }
            case REPORT -> {
                Color[] lines = {BLUE, RED};
                int[][] ends = {{70, 52, 46, 30}, {72, 60, 28, 12}};
                g.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                for (int i = 0; i < 2; i++) {
                    g.setColor(lines[i]);
                    for (int k = 0; k < 3; k++) g.drawLine(10 + 22 * k, ends[i][k], 32 + 22 * k, ends[i][k + 1]);
                }
            }
            case HOME -> {
                for (int i = 0; i < 3; i++) stone(g, 4 + 20 * i, 32, 18, 20);
                Frame.web(g, 70, 42, 14, Frame.GOLD_LIGHT, 3);
                g.setColor(Frame.GOLD_LIGHT);
                g.setStroke(new BasicStroke(2.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.draw(new java.awt.geom.QuadCurve2D.Double(12, 24, 40, 2, 66, 20));
                arrow(g, 68, 23, 0.9, 7);
            }
            case QUESTION -> {
                egg(g, 20, 50, 15, GREEN);
                egg(g, 64, 50, 15, RED);
                egg(g, 42, 40, 20, YELLOW);
            }
            case SURPRISE -> {
                Path2D drop = new Path2D.Double();
                drop.moveTo(42, 6);
                drop.curveTo(48, 26, 68, 38, 68, 54);
                drop.curveTo(68, 70, 56, 78, 42, 78);
                drop.curveTo(28, 78, 16, 70, 16, 54);
                drop.curveTo(16, 38, 36, 26, 42, 6);
                round(g, drop, PURPLE);
                word(g, "!", 42, 56, 34);
            }
            case COMPUTER -> {
                g.setColor(Depth.INK);
                g.fill(Frame.cut(6, 10, 72, 52, 7));
                g.setColor(Frame.GOLD);
                g.setStroke(new BasicStroke(2f));
                g.draw(Frame.cut(6, 10, 72, 52, 7));
                Depth.spider(g, 42, 36, 42, GREEN, 0, false);
                g.setColor(Frame.GOLD);
                g.fill(new Rectangle2D.Double(36, 63, 12, 8));
                g.fill(Frame.cut(24, 71, 36, 6, 3));
            }
            case SPEED -> {
                for (int i = 0; i < 3; i++) {
                    Path2D p = new Path2D.Double();
                    p.moveTo(10 + 22 * i, 18);
                    p.lineTo(30 + 22 * i, 42);
                    p.lineTo(10 + 22 * i, 66);
                    g.setStroke(new BasicStroke(8f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER));
                    g.setColor(Theme.mix(Frame.GOLD_DARK, Frame.GOLD_LIGHT, i / 2f));
                    g.draw(p);
                }
            }
            case PAUSE -> {
                for (int i = 0; i < 2; i++) {
                    g.setPaint(new java.awt.GradientPaint(0, 14, Frame.GOLD_LIGHT, 0, 70, Frame.GOLD_DARK));
                    g.fill(Frame.cut(20 + 26 * i, 14, 18, 56, 4));
                }
            }
            case BOARD -> board(g);
        }
        g.dispose();
    }

    private static void die(Graphics2D g0, int x, int y, int size, int value, boolean boost) {
        DiceFace d = new DiceFace(boost);
        d.setSize(size, size);
        d.setValue(value);
        Graphics2D g = (Graphics2D) g0.create();
        double fit = size / (double) d.getPreferredSize().width;
        g.translate(x, y);
        g.scale(fit, fit);
        d.setSize(d.getPreferredSize());
        d.paint(g);
        g.dispose();
    }

    /** Three rings of stones, and the way inwards. */
    private static void routes(Graphics2D g) {
        for (int i = 0; i < 3; i++) {
            double a = 6 + 12.0 * i, w = SIZE - 2 * a;
            g.setColor(Depth.INK);
            g.setStroke(new BasicStroke(9f));
            g.draw(new Rectangle2D.Double(a, a, w, w));
            g.setColor(i == 2 ? Frame.GOLD_LIGHT : i == 1 ? Frame.GOLD : new Color(0x8A6536));
            g.setStroke(new BasicStroke(6f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 1, new float[] {8, 2.6f}, 0));
            g.draw(new Rectangle2D.Double(a, a, w, w));
        }
        g.setColor(RED);
        g.setStroke(new BasicStroke(4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new java.awt.geom.Line2D.Double(42, 4, 42, 34));
        arrow(g, 42, 42, Math.PI / 2, 9);
    }

    /** The board seen from the side, with the arrow of a camera around it. */
    private static void board(Graphics2D g) {
        Path2D top = shape(18, 24, 66, 24, 80, 56, 4, 56), front = shape(4, 56, 80, 56, 80, 64, 4, 64);
        round(g, top, new Color(0x5B4B52));
        round(g, front, new Color(0x2B2226));
        g.setColor(Frame.GOLD);
        g.setStroke(new BasicStroke(1.2f));
        for (int i = 1; i < 4; i++) {
            g.draw(new java.awt.geom.Line2D.Double(18 + 12 * i, 24, 4 + 19 * i, 56));
            double y = 24 + 32 * (i * i + 3.0 * i) / 28, in = 14 * (y - 24) / 32;
            g.draw(new java.awt.geom.Line2D.Double(18 - in, y, 66 + in, y));
        }
        Depth.spider(g, 42, 38, 30, RED, 0, false);
        g.setColor(Frame.GOLD_LIGHT);
        g.setStroke(new BasicStroke(2.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new java.awt.geom.QuadCurve2D.Double(14, 12, 42, 2, 68, 11));
        arrow(g, 72, 13, 0.45, 7);
    }

    private static Path2D shape(double... p) {
        Path2D s = new Path2D.Double();
        s.moveTo(p[0], p[1]);
        for (int i = 2; i < p.length; i += 2) s.lineTo(p[i], p[i + 1]);
        s.closePath();
        return s;
    }

    /** The head of an arrow. @param turn where it points, 0 is to the right */
    private static void arrow(Graphics2D g, double x, double y, double turn, double size) {
        Path2D p = shape(size, 0, -size * 0.8, -size * 0.8, -size * 0.8, size * 0.8);
        java.awt.geom.AffineTransform t = java.awt.geom.AffineTransform.getTranslateInstance(x, y);
        t.rotate(turn);
        g.fill(t.createTransformedShape(p));
    }

    private static void stone(Graphics2D g, double x, double y, double w, double h) {
        round(g, Frame.cut(x, y, w, h, 5), new Color(0x4C4248));
        g.setColor(Frame.GOLD_DARK);
        g.setStroke(new BasicStroke(1.2f));
        g.draw(Frame.cut(x + 2, y + 2, w - 4, h - 4, 4));
    }

    private static void egg(Graphics2D g, double x, double y, double r, Color c) {
        round(g, new Ellipse2D.Double(x - r, y - r * 1.15, 2 * r, 2.3 * r), c);
        word(g, "?", x, y, (float) (r * 1.5));
    }

    /** A shape with light from above and a dark edge. */
    private static void round(Graphics2D g, java.awt.Shape s, Color c) {
        Rectangle2D b = s.getBounds2D();
        g.setColor(Depth.INK);
        g.setStroke(new BasicStroke(4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(s);
        g.setPaint(new java.awt.GradientPaint(0, (float) b.getMinY(), Theme.mix(c, Color.WHITE, 0.3f), 0, (float) b.getMaxY(), Theme.mix(c, Color.BLACK, 0.45f)));
        g.fill(s);
    }

    private static void word(Graphics2D g, String s, double x, double y, float size) {
        g.setFont(Theme.styled(s, Theme.TITLE.deriveFont(size)));
        java.awt.FontMetrics m = g.getFontMetrics();
        g.setColor(BONE);
        g.drawString(s, (float) (x - m.stringWidth(s) / 2.0), (float) (y + (m.getAscent() - m.getDescent()) / 2.0));
    }
}
