package View;

import java.util.ArrayList;
import java.util.List;

import javafx.scene.Group;
import javafx.scene.paint.Color;
import javafx.scene.paint.PhongMaterial;
import javafx.scene.shape.MeshView;
import javafx.scene.shape.TriangleMesh;
import javafx.scene.transform.Transform;

/**
 * Many models in many colors as one mesh with one picture (CR-35). The graphics card is asked once for the
 * whole of it, and not once for every part and every ink line, which is what costs the processor time.
 */
final class Drawing {
    private static final Color INK = Color.web("#1a0a1e");
    private final List<ObjModel> parts = new ArrayList<>();
    private final List<Integer> lines = new ArrayList<>();
    private final List<Cel.Tone> tones = new ArrayList<>();

    private Drawing add(ObjModel m, Cel.Tone tone, Transform... way) {
        ObjModel at = m;
        for (int i = way.length - 1; i >= 0; i--) at = at.posed(List.of(way[i]));
        if (!tones.contains(tone)) tones.add(tone);
        parts.add(at);
        lines.add(tones.indexOf(tone));
        return this;
    }

    /** @param way where it goes, the outermost move first, as for a node */
    Drawing cel(ObjModel m, Color c, Transform... way) { return add(m, new Cel.Tone(c, false), way); }

    /** The same color everywhere. */
    Drawing flat(ObjModel m, Color c, Transform... way) { return add(m, new Cel.Tone(c, true), way); }

    Drawing ink(ObjModel m, double width, Transform... way) { return add(m.outline(width), new Cel.Tone(INK, true), way); }

    /** A model in the three tones of its color, with its ink line. */
    Drawing inked(ObjModel m, Color c, double width, Transform... way) { return cel(m, c, way).ink(m, width, way); }

    TriangleMesh mesh() {
        List<ObjModel> colored = new ArrayList<>();
        for (int i = 0; i < parts.size(); i++) colored.add(parts.get(i).cel(lines.get(i), tones.size()));
        return ObjModel.join(colored).mesh();
    }

    /**
     * The same as {@link #view}, but in several meshes: JavaFX keeps a work space as big as the biggest mesh it
     * has ever seen, 27 MB for the whole garden.
     *
     * @param most about how many triangles one mesh may have
     */
    Group views(int most) {
        Group all = new Group();
        PhongMaterial paint = material();
        List<ObjModel> some = new ArrayList<>();
        int count = 0;
        for (int i = 0; i < parts.size(); i++) {
            ObjModel m = parts.get(i);
            some.add(m.cel(lines.get(i), tones.size()));
            count += m.faces().length / 9;
            if (count < most && i < parts.size() - 1) continue;
            MeshView v = new MeshView(ObjModel.join(some).mesh());
            v.setMaterial(paint);
            all.getChildren().add(v);
            some.clear();
            count = 0;
        }
        return all;
    }

    PhongMaterial material() { return Cel.material(tones); }

    MeshView view() {
        MeshView v = new MeshView(mesh());
        v.setMaterial(material());
        return v;
    }
}
