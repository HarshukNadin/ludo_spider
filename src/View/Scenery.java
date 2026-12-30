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
    /** So far from the left edge the options of the menu reach. */
    static final int OPTIONS = 440;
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

    /**
     * @param menu true for the main menu, where the spider keeps off the options; in a narrow window she moves to the right
     * @return where the whole picture lies so that it fills the window; what does not fit is cut off on the left, where the text is
     */
    static Rectangle2D.Double place(double w, double h, boolean menu) {
        double wide = Math.max(w, h * SHAPE), high = wide / SHAPE, x = w - wide;
        if (menu) x = Math.max(x, OPTIONS - MenuPlaces.BODY[0] * wide);
        return new Rectangle2D.Double(x, (h - high) / 2, wide, high);
    }

    /**
     * @param menu true for the main menu, where only the left side is darker
     */
    static void paint(Graphics2D g0, int w, int h, boolean menu) {
        Graphics2D g = (Graphics2D) g0.create();
        g.setColor(Theme.INK);
        g.fillRect(0, 0, w, h);
        if (HALL != null) {
            Rectangle2D.Double r = place(w, h, menu);
            draw(g, HALL, r.x, r.y, r.width, r.height);
            if (r.x > 0) {   // the picture begins inside the window: let it fade in
                g.setPaint(new GradientPaint((float) r.x, 0, Theme.INK, (float) r.x + 200, 0, CLEAR));
                g.fillRect(0, 0, w, h);
            }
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

    /**
     * A part of the dark hall, kept as a finished picture. Behind the panel of the game screen it was made again for every
     * change of a text, which took most of the time of the Swing thread.
     */
    static final class Part {
        /** It is made again if Java needed the memory. */
        private java.lang.ref.SoftReference<BufferedImage> kept = new java.lang.ref.SoftReference<>(null);
        private java.awt.Rectangle at;
        private java.awt.Dimension of;

        /**
         * @param place  which part, seen from the corner of the window
         * @param window the size of the window
         */
        void paint(Graphics2D g, java.awt.Rectangle place, java.awt.Dimension window) {
            double fine = g.getTransform().getScaleX();
            int w = (int) Math.ceil(place.width * fine), h = (int) Math.ceil(place.height * fine);
            BufferedImage picture = kept.get();
            if (picture == null || picture.getWidth() != w || picture.getHeight() != h || !place.equals(at) || !window.equals(of)) {
                picture = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
                Graphics2D p = picture.createGraphics();
                p.scale(fine, fine);
                p.translate(-place.x, -place.y);
                Scenery.paint(p, window.width, window.height, false);
                p.dispose();
                kept = new java.lang.ref.SoftReference<>(picture);
                at = place;
                of = window;
            }
            g.drawImage(picture, new java.awt.geom.AffineTransform(1 / fine, 0, 0, 1 / fine, place.x, place.y), null);
        }
    }
}
