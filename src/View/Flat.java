package View;

import java.util.Arrays;
import java.util.function.DoubleBinaryOperator;

/**
 * Flat manga patterns that lie on the ground of the 3D board (CR-35): screentone dots, waves and stars. They
 * are shapes and not pictures, so their edges stay sharp at every size, and a whole pattern is one mesh.
 */
final class Flat {
    private float[] points = new float[96];
    private int[] faces = new int[96];
    private int corners, used;

    private int corner(double x, double z) {
        if (3 * corners + 3 > points.length) points = Arrays.copyOf(points, 2 * points.length);
        points[3 * corners] = (float) x;
        points[3 * corners + 2] = (float) z;
        return corners++;
    }

    private void face(int a, int b, int c) {
        if (used + 9 > faces.length) faces = Arrays.copyOf(faces, 2 * faces.length);
        faces[used] = a;
        faces[used + 3] = b;
        faces[used + 6] = c;
        used += 9;
    }

    Flat dot(double x, double z, double radius) {
        int first = corners, sides = radius > 1 ? 64 : radius > 0.15 ? 8 : 6;
        for (int i = 0; i < sides; i++) corner(x + radius * Math.cos(2 * Math.PI * i / sides), z + radius * Math.sin(2 * Math.PI * i / sides));
        for (int i = 1; i < sides - 1; i++) face(first, first + i, first + i + 1);
        return this;
    }

    /** Screentone: rows of dots, turned by 45 degrees; the size of each comes from its place, and none is drawn below 0.02. */
    Flat tone(double x0, double z0, double x1, double z1, double step, DoubleBinaryOperator radius) {
        int row = 0;
        for (double z = z0; z <= z1; z += step / 2, row++)
            for (double x = x0 + (row % 2) * step / 2; x <= x1; x += step) {
                double r = radius.applyAsDouble(x, z);
                if (r > 0.02) dot(x, z, Math.min(r, step * 0.48));
            }
        return this;
    }

    /** A part of a ring, from one angle to another. */
    Flat arc(double x, double z, double radius, double width, double from, double to, int parts) {
        for (int i = 0; i <= parts; i++) {
            double a = from + (to - from) * i / parts;
            corner(x + (radius - width / 2) * Math.cos(a), z + (radius - width / 2) * Math.sin(a));
            corner(x + (radius + width / 2) * Math.cos(a), z + (radius + width / 2) * Math.sin(a));
            if (i == 0) continue;
            face(corners - 4, corners - 3, corners - 1);
            face(corners - 4, corners - 1, corners - 2);
        }
        return this;
    }

    /**
     * Seigaiha, the Japanese wave pattern: rows of scales, each made of three arcs.
     *
     * @param width of the lines at a place; below 0.01 the scale is left out
     */
    Flat waves(double x0, double z0, double x1, double z1, double size, DoubleBinaryOperator width) {
        int row = 0;
        for (double z = z0; z <= z1; z += size / 2, row++)
            for (double x = x0 + (row % 2) * size; x <= x1; x += 2 * size) {
                double w = width.applyAsDouble(x, z);
                if (w < 0.01) continue;
                // Only the part that the next two rows leave free.
                arc(x, z, size, w, Math.PI / 6, Math.PI * 5 / 6, 6);
                arc(x, z, size * 0.7, w, Math.PI * 0.13, Math.PI * 0.87, 5);
                arc(x, z, size * 0.4, w, Math.PI * 0.06, Math.PI * 0.94, 4);
            }
        return this;
    }

    /** A sparkle with four points. */
    Flat sparkle(double x, double z, double size) {
        int first = corners;
        for (int i = 0; i < 8; i++) {
            double a = Math.PI * i / 4, r = i % 2 == 0 ? size * (i % 4 == 0 ? 0.7 : 1) : size * 0.13;
            corner(x + r * Math.cos(a), z + r * Math.sin(a));
        }
        for (int i = 1; i < 7; i++) face(first, first + i, first + i + 1);
        return this;
    }

    /** A wedge that points to the middle: one line of a manga speed drawing. */
    Flat ray(double angle, double from, double to, double width) {
        int a = corner(from * Math.cos(angle), from * Math.sin(angle));
        int b = corner(to * Math.cos(angle - width), to * Math.sin(angle - width)), c = corner(to * Math.cos(angle + width), to * Math.sin(angle + width));
        face(a, b, c);
        return this;
    }

    /** @return the pattern, lying at height 0 and facing up */
    ObjModel model() { return new ObjModel(Arrays.copyOf(points, 3 * corners), new float[] {0, -1, 0}, new float[] {0, 0}, Arrays.copyOf(faces, used)); }
}
