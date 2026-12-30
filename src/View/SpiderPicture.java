package View;

import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.imageio.ImageIO;
import javax.swing.JComponent;

/** The spider on its web for the main menu, rendered in Blender by tools/blender/make_assets.py (CR-35). */
class SpiderPicture extends JComponent {
    private static final long serialVersionUID = 1L;
    private final transient BufferedImage picture = load();

    SpiderPicture() { setPreferredSize(new Dimension(600, 400)); }

    private static BufferedImage load() {
        try (InputStream in = SpiderPicture.class.getResourceAsStream("models/spider_hero.png")) {
            return in == null ? null : faded(ImageIO.read(in));
        } catch (IOException e) {
            Logger.getLogger(SpiderPicture.class.getName()).log(Level.WARNING, "the menu picture cannot be read", e);
            return null;
        }
    }

    /** Lets the web fade into the background toward the picture's sides and bottom; the moon above stays sharp. */
    private static BufferedImage faded(BufferedImage from) {
        int w = from.getWidth(), h = from.getHeight();
        // The same picture is changed when its kind allows it: two of them would need 9 MB.
        BufferedImage to = from.getType() == BufferedImage.TYPE_4BYTE_ABGR ? from : new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                double r = Math.hypot((x - w / 2.0) / (w / 2.0), Math.max(0, (y - h * 0.62) / (h * 0.38)));
                double keep = Math.max(0, Math.min(1, (1 - r) / 0.3));
                int p = from.getRGB(x, y);
                to.setRGB(x, y, (int) ((p >>> 24) * keep) << 24 | p & 0xFFFFFF);
            }
        }
        return to;
    }

    @Override
    protected void paintComponent(Graphics g0) {
        if (picture == null) return;
        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        double k = Math.min(getWidth() / (double) picture.getWidth(), getHeight() / (double) picture.getHeight());
        int w = (int) (picture.getWidth() * k), h = (int) (picture.getHeight() * k);
        g.drawImage(picture, (getWidth() - w) / 2, (getHeight() - h) / 2, w, h, null);
        g.dispose();
    }
}
