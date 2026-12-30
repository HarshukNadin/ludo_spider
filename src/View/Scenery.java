package View;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.GradientPaint;
import java.awt.RenderingHints;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.imageio.ImageIO;

/**
 * The hall of the mother spider behind all Swing screens (CR-40), rendered in Blender by tools/blender/menu_picture.py.
 * The menu shows it as it is; behind the other screens it is darker, so their text is easy to read.
 */
final class Scenery {
    /** Width of the picture divided by its height. */
    private static final double SHAPE = 1.6;
    private static final Color SHADE = new Color(9, 8, 11, 206), LEFT = new Color(6, 5, 8, 236), CLEAR = new Color(6, 5, 8, 0);
    private static final BufferedImage HALL = load("scene.jpg");

    private Scenery() { }

    static BufferedImage load(String name) {
        try (InputStream in = Scenery.class.getResourceAsStream("models/" + name)) {
            return in == null ? null : ImageIO.read(in);
        } catch (IOException e) {
            Logger.getLogger(Scenery.class.getName()).log(Level.WARNING, "a picture cannot be read", e);
            return null;
        }
    }

    /** @return where the whole picture lies so that it fills the window; what does not fit is cut off on the left, where the text is */
    static Rectangle2D.Double place(double w, double h) {
        double wide = Math.max(w, h * SHAPE), high = wide / SHAPE;
        return new Rectangle2D.Double(w - wide, (h - high) / 2, wide, high);
    }

    /**
     * @param menu true for the main menu, where only the left side is darker
     */
    static void paint(Graphics2D g0, int w, int h, boolean menu) {
        Graphics2D g = (Graphics2D) g0.create();
        g.setColor(Theme.INK);
        g.fillRect(0, 0, w, h);
        if (HALL != null) {
            Rectangle2D.Double r = place(w, h);
            draw(g, HALL, r.x, r.y, r.width, r.height);
        }
        if (menu) {
            g.setPaint(new GradientPaint(w * 0.12f, 0, LEFT, w * 0.62f, 0, CLEAR));
        } else {
            g.setColor(SHADE);
        }
        g.fillRect(0, 0, w, h);
        g.dispose();
    }

    static void draw(Graphics2D g, BufferedImage im, double x, double y, double w, double h) {
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(im, new java.awt.geom.AffineTransform(w / im.getWidth(), 0, 0, h / im.getHeight(), x, y), null);
    }
}
