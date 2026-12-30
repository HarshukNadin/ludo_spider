package View;

import javafx.scene.image.WritableImage;
import javafx.scene.paint.Color;

/**
 * Soft pictures that give the 3D board its depth: thrown shadows, the light on the water and mist (EI-UI-9).
 * They are calculated once and then only moved, so they cost almost nothing while the game runs.
 */
final class Depth3D {
    /** Half the width of the picture of the water, in squares. */
    private static final Color DARK = Color.BLACK, MIST = Color.web("#8a8f9e");

    private Depth3D() { }

    /** The color of one point; x and y go from 0 to 1, from the back left to the front right. */
    private interface Paint { Color at(double x, double y); }

    private static WritableImage picture(int w, int h, Paint p) {
        WritableImage im = new WritableImage(w, h);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) im.getPixelWriter().setColor(x, y, p.at((x + 0.5) / w, (y + 0.5) / h));
        return im;
    }

    private static Color veil(Color c, double much) { return Color.color(c.getRed(), c.getGreen(), c.getBlue(), Math.max(0, Math.min(1, much))); }

    /** @return 1 inside, 0 outside, and a soft edge between them */
    static double inside(double distance, double soft) { return Motion.soft(0.5 - distance / soft); }

    /** The shadow a spider throws: a body, a head and eight bent legs. */
    static WritableImage spider() {
        return picture(128, 128, (x, y) -> {
            double px = Math.abs(2 * x - 1), py = 2 * y - 1, d = Math.min(Math.hypot(px / 0.30, (py + 0.12) / 0.36) - 1, Math.hypot(px / 0.21, (py - 0.27) / 0.2) - 1) * 0.26;
            for (int i = 0; i < 4; i++) {
                double a = Math.toRadians(-48 + 32 * i), kx = 0.52 * Math.cos(a), ky = 0.5 * Math.sin(a), fx = 0.82 * Math.cos(1.12 * a), fy = 0.86 * Math.sin(1.12 * a);
                d = Math.min(d, Math.min(segment(px, py, 0.1, 0, kx, ky), segment(px, py, kx, ky, fx, fy)) - 0.045);
            }
            return veil(DARK, 0.52 * inside(d, 0.11));
        });
    }

    /** The shadow of the die. */
    static WritableImage block() {
        return picture(64, 64, (x, y) -> {
            double dx = Math.abs(2 * x - 1) - 0.42, dy = Math.abs(2 * y - 1) - 0.42;
            return veil(DARK, 0.5 * inside(Math.hypot(Math.max(dx, 0), Math.max(dy, 0)) + Math.min(0, Math.max(dx, dy)) - 0.08, 0.3));
        });
    }

    private static double segment(double x, double y, double ax, double ay, double bx, double by) {
        double dx = bx - ax, dy = by - ay, k = Math.max(0, Math.min(1, ((x - ax) * dx + (y - ay) * dy) / (dx * dx + dy * dy)));
        return Math.hypot(x - ax - k * dx, y - ay - k * dy);
    }

    /** A bank of mist: long, uneven, and without an edge. */
    static WritableImage mist() {
        return picture(192, 64, (x, y) -> {
            double u = 2 * x - 1, v = 2 * y - 1, wave = 0.22 * Math.sin(7 * u + 1) + 0.12 * Math.sin(17 * u);
            double body = Math.max(0, 1 - u * u) * Math.max(0, 1 - Math.pow(v + wave * (1 - Math.abs(v)), 2)) * Math.max(0, 1 - v * v);
            return veil(MIST, 0.46 * Math.pow(body, 1.4) * (0.85 + 0.15 * Math.sin(11 * u + 5 * v)));
        });
    }
}
