package View;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import javafx.geometry.Point3D;
import javafx.scene.shape.TriangleMesh;
import javafx.scene.transform.Transform;

/**
 * A 3D model read from an OBJ file made by tools/blender/make_assets.py (CR-35).
 * OBJ files have Y up and Z toward the viewer; JavaFX has Y down and Z away, so both are turned around.
 *
 * @param points  x, y, z of every corner
 * @param normals x, y, z of every normal
 * @param skin    x and y in the skin picture; one 0, 0 for a model without a picture
 * @param faces   for every corner of every triangle: point, normal, place in the picture
 */
record ObjModel(float[] points, float[] normals, float[] skin, int[] faces) {

    /**
     * @param name a model in the models folder, without ".obj"
     * @return the model
     * @throws IOException if it is missing or damaged
     */
    static ObjModel load(String name) throws IOException {
        try (InputStream in = ObjModel.class.getResourceAsStream("models/" + name + ".obj")) {
            if (in == null) throw new IOException("the 3D model " + name + " is missing");
            return parse(new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)));
        }
    }

    static ObjModel parse(BufferedReader in) throws IOException {
        List<Float> points = new ArrayList<>(), normals = new ArrayList<>(), skin = new ArrayList<>();
        List<Integer> faces = new ArrayList<>();
        try {
            for (String line = in.readLine(); line != null; line = in.readLine()) {
                String[] t = line.trim().split("\\s+");
                switch (t[0]) {
                    case "v" -> turned(t, points);
                    case "vn" -> turned(t, normals);
                    case "vt" -> {
                        skin.add(Float.parseFloat(t[1]));
                        skin.add(1 - Float.parseFloat(t[2]));   // pictures count from the top
                    }
                    case "f" -> {
                        if (t.length != 4) throw new IOException("only triangles are supported: " + line);
                        for (int i = 1; i <= 3; i++) {
                            String[] corner = t[i].split("/");
                            faces.add(Integer.parseInt(corner[0]) - 1);
                            faces.add(Integer.parseInt(corner[2]) - 1);
                            faces.add(corner[1].isEmpty() ? 0 : Integer.parseInt(corner[1]) - 1);
                        }
                    }
                    default -> { }
                }
            }
        } catch (NumberFormatException | ArrayIndexOutOfBoundsException e) {
            throw new IOException("the 3D model is damaged", e);
        }
        if (skin.isEmpty()) skin.addAll(List.of(0f, 0f));
        return new ObjModel(floats(points), floats(normals), floats(skin), faces.stream().mapToInt(Integer::intValue).toArray());
    }

    private static void turned(String[] t, List<Float> to) {
        to.add(Float.parseFloat(t[1]));
        to.add(-Float.parseFloat(t[2]));
        to.add(-Float.parseFloat(t[3]));
    }

    private static float[] floats(List<Float> list) {
        float[] a = new float[list.size()];
        for (int i = 0; i < a.length; i++) a[i] = list.get(i);
        return a;
    }

    /**
     * Copies the model to many places as one model. One big model is much cheaper to draw than hundreds
     * of small ones, so all squares of a color are one.
     *
     * @param places x and z of every copy
     * @return the copies together
     */
    ObjModel repeated(List<double[]> places) {
        float[] p = new float[points.length * places.size()];
        int[] f = new int[faces.length * places.size()];
        for (int n = 0; n < places.size(); n++) {
            double[] at = places.get(n);
            for (int i = 0; i < points.length; i += 3) {
                int to = n * points.length + i;
                p[to] = (float) (points[i] + at[0]);
                p[to + 1] = points[i + 1];
                p[to + 2] = (float) (points[i + 2] + at[1]);
            }
            for (int i = 0; i < faces.length; i++)
                f[n * faces.length + i] = i % 3 == 0 ? faces[i] + n * points.length / 3 : faces[i];
        }
        return new ObjModel(p, normals, skin, f);
    }

    /**
     * Like {@link #repeated}, but every copy can also be turned.
     *
     * @param places where every copy goes, and how big it is
     * @return the copies together
     */
    ObjModel posed(List<Transform> places) {
        float[] p = new float[points.length * places.size()], n = new float[normals.length * places.size()];
        int[] f = new int[faces.length * places.size()];
        for (int c = 0; c < places.size(); c++) {
            Transform t = places.get(c);
            for (int i = 0; i < points.length; i += 3)
                put(t.transform(points[i], points[i + 1], points[i + 2]), p, c * points.length + i);
            for (int i = 0; i < normals.length; i += 3)
                put(t.deltaTransform(normals[i], normals[i + 1], normals[i + 2]).normalize(), n, c * normals.length + i);
            for (int i = 0; i < faces.length; i++)
                f[c * faces.length + i] = faces[i] + switch (i % 3) {
                    case 0 -> c * points.length / 3;
                    case 1 -> c * normals.length / 3;
                    default -> 0;
                };
        }
        return new ObjModel(p, n, skin, f);
    }

    /**
     * Colors the model like an anime drawing: the picture place of every corner says how much it faces the
     * light, and {@link Cel} has a picture with a few flat tones, one line of it for each color.
     *
     * @param line  the color's line in the picture
     * @param lines how many lines the picture has
     * @return the same model with these picture places
     */
    ObjModel cel(int line, int lines) {
        float[] s = new float[normals.length / 3 * 2];
        for (int i = 0; i < normals.length / 3; i++) {
            double facing = normals[3 * i] * -0.30 + normals[3 * i + 1] * -0.88 + normals[3 * i + 2] * -0.37;
            s[2 * i] = (float) (0.5 + 0.46 * facing);
            s[2 * i + 1] = (line + 0.5f) / lines;
        }
        int[] f = faces.clone();
        for (int i = 0; i < f.length; i += 3) f[i + 2] = f[i + 1];
        return new ObjModel(points, normals, s, f);
    }

    /**
     * The ink line around a model: a slightly bigger copy turned inside out, so only its far side is seen.
     *
     * @param width of the line
     * @return the bigger copy
     */
    ObjModel outline(double width) {
        double[] out = new double[points.length];
        for (int i = 0; i < faces.length; i += 3)
            for (int k = 0; k < 3; k++) out[3 * faces[i] + k] += normals[3 * faces[i + 1] + k];
        float[] p = new float[points.length];
        for (int i = 0; i < p.length; i += 3) {
            double far = Math.max(1e-9, Math.sqrt(out[i] * out[i] + out[i + 1] * out[i + 1] + out[i + 2] * out[i + 2]));
            for (int k = 0; k < 3; k++) p[i + k] = (float) (points[i + k] + width * out[i + k] / far);
        }
        int[] f = faces.clone();
        for (int i = 0; i < f.length; i += 9)
            for (int k = 0; k < 3; k++) {
                f[i + 3 + k] = faces[i + 6 + k];
                f[i + 6 + k] = faces[i + 3 + k];
            }
        return new ObjModel(p, normals, skin, f);
    }

    /** @return the faces that are completely within this distance from the middle, to both sides */
    ObjModel within(double limit) {
        int[] f = new int[faces.length];
        int used = 0;
        for (int i = 0; i < faces.length; i += 9) {
            boolean inside = true;
            for (int k = 0; k < 9; k += 3) inside &= Math.abs(points[3 * faces[i + k]]) <= limit && Math.abs(points[3 * faces[i + k] + 2]) <= limit;
            if (!inside) continue;
            System.arraycopy(faces, i, f, used, 9);
            used += 9;
        }
        return new ObjModel(points, normals, skin, java.util.Arrays.copyOf(f, used));
    }

    /** @return the models as one */
    static ObjModel join(List<ObjModel> models) {
        List<float[]> p = new ArrayList<>(), n = new ArrayList<>(), s = new ArrayList<>();
        int size = 0, at = 0, points = 0, normals = 0, places = 0;
        for (ObjModel m : models) size += m.faces.length;
        int[] f = new int[size];
        for (ObjModel m : models) {
            for (int i = 0; i < m.faces.length; i += 3) {
                f[at++] = m.faces[i] + points;
                f[at++] = m.faces[i + 1] + normals;
                f[at++] = m.faces[i + 2] + places;
            }
            p.add(m.points);
            n.add(m.normals);
            s.add(m.skin);
            points += m.points.length / 3;
            normals += m.normals.length / 3;
            places += m.skin.length / 2;
        }
        return new ObjModel(chain(p), chain(n), chain(s), f);
    }

    private static float[] chain(List<float[]> parts) {
        int size = 0, at = 0;
        for (float[] a : parts) size += a.length;
        float[] all = new float[size];
        for (float[] a : parts) {
            System.arraycopy(a, 0, all, at, a.length);
            at += a.length;
        }
        return all;
    }

    /** @return a box around the middle, for the table */
    static ObjModel box(double w, double h, double d) {
        float x = (float) w / 2, y = (float) h / 2, z = (float) d / 2;
        float[] p = {-x, -y, -z, x, -y, -z, x, -y, z, -x, -y, z, -x, y, -z, x, y, -z, x, y, z, -x, y, z};
        float[] n = {0, -1, 0, 0, 1, 0, 0, 0, -1, 0, 0, 1, -1, 0, 0, 1, 0, 0};
        int[][] sides = {{0, 1, 2, 3}, {7, 6, 5, 4}, {4, 5, 1, 0}, {6, 7, 3, 2}, {7, 4, 0, 3}, {5, 6, 2, 1}};
        int[] f = new int[6 * 18];
        int at = 0;
        for (int s = 0; s < 6; s++)
            for (int k : new int[] {0, 1, 2, 0, 2, 3}) {
                f[at++] = sides[s][k];
                f[at++] = s;
                f[at++] = 0;
            }
        return new ObjModel(p, n, new float[] {0, 0}, f);
    }

    private static void put(Point3D from, float[] to, int at) {
        to[at] = (float) from.getX();
        to[at + 1] = (float) from.getY();
        to[at + 2] = (float) from.getZ();
    }

    /** @return the model as a JavaFX mesh */
    TriangleMesh mesh() {
        // Without the normals: the light is the same everywhere, and JavaFX keeps big tables for a mesh that has them.
        TriangleMesh m = new TriangleMesh();
        m.getPoints().setAll(points);
        m.getTexCoords().setAll(skin);
        int[] f = new int[faces.length / 3 * 2];
        for (int i = 0; i < faces.length / 3; i++) {
            f[2 * i] = faces[3 * i];
            f[2 * i + 1] = faces[3 * i + 2];
        }
        m.getFaces().setAll(f);
        return m;
    }
}
