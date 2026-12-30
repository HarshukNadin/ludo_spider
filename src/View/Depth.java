package View;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.RadialGradientPaint;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.RoundRectangle2D;

/**
 * Drawing helpers that give the board, the pieces and the dice a 3D look: raised tiles, a thick
 * board, pawns with light and shadow, and dice drawn as cubes. The light always comes from the
 * top left. Everything is still drawn top-down on the same grid, so clicking a piece works as before.
 */
final class Depth {
    /** The dark edge around drawn things. */
    static final Color INK = new Color(0x060507);
    private Depth() {}

    private static final Color SHADOW = new Color(0, 0, 0, 70);

    /** @return the color lighter by t (0 to 1) */
    static Color light(Color c, float t) { return Theme.mix(c, Color.WHITE, t); }

    /** @return the color darker by t (0 to 1) */
    static Color dark(Color c, float t) { return Theme.mix(c, Color.BLACK, t); }

    /**
     * The board itself as a thick slab: a soft shadow, a darker side under it, and a top that is a
     * little lighter at the top left.
     *
     * @param x     left edge of the top
     * @param y     top edge of the top
     * @param size  width and height of the top
     * @param arc   corner rounding
     * @param depth how thick the board looks, in pixels
     */
    static void slab(Graphics2D g, int x, int y, int size, int arc, int depth) {
        g.setColor(new Color(0, 0, 0, 55));
        g.fill(new RoundRectangle2D.Double(x + depth * 0.6, y + depth * 1.8, size, size, arc, arc));
        g.setColor(dark(Theme.PAPER, 0.42f));
        g.fill(new RoundRectangle2D.Double(x, y + depth, size, size, arc, arc));
        g.setPaint(new GradientPaint(x, y, light(Theme.PAPER, 0.4f), x + size, y + size, dark(Theme.PAPER, 0.08f)));
        g.fill(new RoundRectangle2D.Double(x, y, size, size, arc, arc));
    }

    /**
     * A raised square tile: a 1-pixel gap around it, a lighter top-left edge and a darker
     * bottom-right edge.
     */
    static void tile(Graphics2D g, int x, int y, int c, Color fill) {
        int bevel = Math.max(1, c / 14);
        g.setColor(dark(Theme.PAPER, 0.3f));
        g.fillRect(x, y, c, c);
        g.setPaint(new GradientPaint(x, y, light(fill, 0.18f), x, y + c, dark(fill, 0.06f)));
        g.fillRect(x + 1, y + 1, c - 2, c - 2);
        g.setColor(new Color(255, 255, 255, 170));
        g.fillRect(x + 1, y + 1, c - 2, bevel);
        g.fillRect(x + 1, y + 1, bevel, c - 2);
        g.setColor(new Color(0, 0, 0, 45));
        g.fillRect(x + 1, y + c - 1 - bevel, c - 2, bevel);
        g.fillRect(x + c - 1 - bevel, y + 1, bevel, c - 2);
    }

    /**
     * A raised rounded block, used for the castles: a darker side under it and a top lit from the top left.
     *
     * @param lift how high the block stands, in pixels
     */
    static void block(Graphics2D g, int x, int y, int w, int h, int arc, Color col, int lift) {
        g.setColor(dark(col, 0.35f));
        g.fill(new RoundRectangle2D.Double(x, y + lift, w, h, arc, arc));
        g.setPaint(new GradientPaint(x, y, light(col, 0.22f), x + w, y + h, dark(col, 0.1f)));
        g.fill(new RoundRectangle2D.Double(x, y, w, h, arc, arc));
        g.setColor(new Color(255, 255, 255, 90));
        g.setStroke(new BasicStroke(1.5f));
        g.draw(new RoundRectangle2D.Double(x + 1, y + 1, w - 2, h - 2, arc, arc));
        g.setStroke(new BasicStroke(1f));
    }

    /** A sunken rounded area, used for the inside of the castles: shadow along the top and left inner edges. */
    static void well(Graphics2D g, int x, int y, int w, int h, int arc, Color col) {
        g.setColor(col);
        g.fill(new RoundRectangle2D.Double(x, y, w, h, arc, arc));
        Graphics2D s = (Graphics2D) g.create();
        s.clip(new RoundRectangle2D.Double(x, y, w, h, arc, arc));
        int d = Math.max(4, w / 14);
        s.setPaint(new GradientPaint(x, y, new Color(0, 0, 0, 70), x, y + d, new Color(0, 0, 0, 0)));
        s.fillRect(x, y, w, d);
        s.setPaint(new GradientPaint(x, y, new Color(0, 0, 0, 50), x + d, y, new Color(0, 0, 0, 0)));
        s.fillRect(x, y, d, h);
        s.dispose();
    }

    /** A sunken round spot, where a piece waits in its castle. */
    static void hole(Graphics2D g, double cx, double cy, double d, Color col) {
        g.setPaint(new RadialGradientPaint(new Point2D.Double(cx - d * 0.15, cy - d * 0.2), (float) (d * 0.7),
                new float[] {0f, 1f}, new Color[] {dark(col, 0.25f), light(col, 0.35f)}));
        g.fill(new Ellipse2D.Double(cx - d / 2, cy - d / 2, d, d));
    }

    /**
     * The center as a low pyramid: each of the four triangles is shaded by the way it faces the light.
     *
     * @param facing 0 = faces up, 1 = left, 2 = right, 3 = down
     */
    static void face(Graphics2D g, Polygon p, Color col, int facing) {
        float[] shade = {0.28f, 0.12f, -0.12f, -0.24f};
        float t = shade[facing];
        g.setColor(t >= 0 ? light(col, t) : dark(col, -t));
        g.fillPolygon(p);
        g.setColor(new Color(255, 255, 255, 80));
        g.drawPolygon(p);
    }

    /** A small raised badge, used for the question marks on the board. */
    static void badge(Graphics2D g, int x, int y, int w, int arc, Color col, String text) {
        int lift = Math.max(1, w / 10);
        g.setColor(dark(col, 0.35f));
        g.fillRoundRect(x, y + lift, w, w, arc, arc);
        g.setPaint(new GradientPaint(x, y, light(col, 0.25f), x, y + w, col));
        g.fillRoundRect(x, y, w, w, arc, arc);
        g.setColor(Color.WHITE);
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, Math.max(10, w * 3 / 4)));
        FontMetrics fm = g.getFontMetrics();
        g.drawString(text, x + (w - fm.stringWidth(text)) / 2, y + (w + fm.getAscent()) / 2 - 2);
    }

    /**
     * A spider standing on its square, seen from above (CR-35): eight legs, a head, and an
     * abdomen with the piece number on it.
     *
     * @param cx      middle of the square
     * @param cy      middle of the square
     * @param d       how wide the spider is
     * @param number  the piece number, or 0 for none
     * @param movable true to draw a glowing ring around it, for a piece that can be picked
     */
    static void spider(Graphics2D g, double cx, double cy, double d, Color col, int number, boolean movable) {
        if (movable) {
            double r = d * 0.52;
            g.setColor(new Color(col.getRed(), col.getGreen(), col.getBlue(), 110));
            g.fill(new Ellipse2D.Double(cx - r, cy - r, 2 * r, 2 * r));
            g.setColor(Theme.FOCUS);
            g.setStroke(new BasicStroke(2.5f));
            g.draw(new Ellipse2D.Double(cx - r, cy - r, 2 * r, 2 * r));
        }
        g.setColor(SHADOW);
        g.fill(new Ellipse2D.Double(cx - d * 0.24, cy - d * 0.2, d * 0.56, d * 0.56));
        // Long thin legs with high knees, a small head and a big body with a glowing mark, like the 3D pieces.
        double[][] legs = {{0.25, 0.30, 0.20, 0.50}, {0.37, 0.16, 0.49, 0.33}, {0.38, -0.10, 0.50, -0.26}, {0.28, -0.30, 0.31, -0.50}};
        for (int pass = 0; pass < 2; pass++) {
            for (int side = -1; side <= 1; side += 2) {
                for (int i = 0; i < legs.length; i++) {
                    double[] l = legs[i];
                    double kx = cx + side * d * l[0], ky = cy + d * l[1];
                    java.awt.geom.Line2D thigh = new java.awt.geom.Line2D.Double(cx + side * d * 0.05, cy + d * (0.20 - 0.06 * i), kx, ky);
                    java.awt.geom.Line2D shin = new java.awt.geom.Line2D.Double(kx, ky, cx + side * d * l[2], cy + d * l[3]);
                    g.setColor(pass == 0 ? INK : Theme.mix(col, Color.BLACK, 0.12f));
                    g.setStroke(new BasicStroke((float) (d * (pass == 0 ? 0.095 : 0.055)), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                    g.draw(thigh);
                    g.setColor(pass == 0 ? INK : Theme.mix(col, Color.BLACK, 0.34f));
                    g.setStroke(new BasicStroke((float) (d * (pass == 0 ? 0.07 : 0.034)), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                    g.draw(shin);
                }
            }
        }
        g.setStroke(new BasicStroke(1f));
        shell(g, cx, cy + d * 0.17, d * 0.125, d * 0.14, col);
        shell(g, cx, cy - d * 0.14, d * 0.20, d * 0.245, col);
        g.setColor(light(col, 0.62f));
        if (number <= 0) for (int i = 0; i < 3; i++) {
            double r = d * (0.05 - 0.011 * i);
            Polygon mark = new Polygon(new int[] {(int) Math.round(8 * r), 0, (int) Math.round(-8 * r), 0},
                    new int[] {0, (int) Math.round(12 * r), 0, (int) Math.round(-12 * r)}, 4);
            Graphics2D m = (Graphics2D) g.create();
            m.translate(cx, cy - d * (0.02 + 0.115 * i));
            m.scale(0.125, 0.125);
            m.fill(mark);
            m.dispose();
        }
        for (int side = -1; side <= 1; side += 2) g.fill(new Ellipse2D.Double(cx + side * d * 0.05 - d * 0.02, cy + d * 0.25, d * 0.04, d * 0.04));

        // the piece number, so players can match it to the keys 1 to 4 (0 draws no number)
        if (number <= 0) return;
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, (int) Math.max(9, d * 0.36)));
        FontMetrics fm = g.getFontMetrics();
        String t = String.valueOf(number);
        float x = (float) (cx - fm.stringWidth(t) / 2.0), y = (float) (cy - d * 0.1 + fm.getAscent() / 2.0 - fm.getDescent() / 2.0);
        g.setColor(new Color(0, 0, 0, 150));
        g.drawString(t, x + 1, y + 1);
        g.setColor(Color.WHITE);
        g.drawString(t, x, y);
    }

    /** A round part of the shell: dark at the edge, with light from the upper left. */
    private static void shell(Graphics2D g, double cx, double cy, double rx, double ry, Color col) {
        g.setColor(INK);
        g.fill(new Ellipse2D.Double(cx - rx * 1.13, cy - ry * 1.11, 2.26 * rx, 2.22 * ry));
        g.setPaint(new RadialGradientPaint(new Point2D.Double(cx - rx * 0.35, cy - ry * 0.4), (float) (1.5 * ry), new float[] {0f, 0.35f, 1f},
                new Color[] {light(col, 0.45f), col, dark(col, 0.72f)}));
        g.fill(new Ellipse2D.Double(cx - rx, cy - ry, 2 * rx, 2 * ry));
    }

    /**
     * A die drawn as a cube: the front face, the top and the right side.
     *
     * @param s     the space for the whole cube
     * @param front color of the faces
     * @return the size of the front face; it starts at (0, depth) where depth = s - front size
     */
    static int cube(Graphics2D g, int s, Color front) {
        int depth = Math.max(5, s / 6), f = s - depth, arc = f / 5;
        g.setColor(new Color(0, 0, 0, 45));
        g.fillRoundRect(3, depth + 4, f, f, arc, arc);
        Polygon top = new Polygon(new int[] {arc / 2, depth + arc / 2, f + depth, f}, new int[] {depth, 0, 0, depth}, 4);
        Polygon side = new Polygon(new int[] {f, f + depth, f + depth, f}, new int[] {depth, 0, f, f + depth - arc / 2}, 4);
        g.setColor(light(front, 0.12f));
        g.fillPolygon(top);
        g.setColor(dark(front, 0.28f));
        g.fillPolygon(side);
        g.setPaint(new GradientPaint(0, depth, light(front, 0.06f), 0, s, dark(front, 0.05f)));
        g.fillRoundRect(0, depth, f, f, arc, arc);
        g.setColor(new Color(0, 0, 0, 40));
        g.drawRoundRect(0, depth, f - 1, f - 1, arc, arc);
        return f;
    }
}
