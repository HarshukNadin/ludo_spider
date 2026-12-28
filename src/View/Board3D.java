package View;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.IntConsumer;

import javafx.animation.AnimationTimer;
import javafx.application.Platform;
import javafx.scene.AmbientLight;
import javafx.scene.Cursor;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.PerspectiveCamera;
import javafx.scene.SceneAntialiasing;
import javafx.scene.SnapshotParameters;
import javafx.scene.SubScene;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.image.WritableImage;
import javafx.scene.input.MouseEvent;
import javafx.scene.paint.Color;
import javafx.scene.paint.PhongMaterial;
import javafx.scene.shape.CullFace;
import javafx.scene.shape.Cylinder;
import javafx.scene.shape.MeshView;
import javafx.scene.shape.TriangleMesh;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import javafx.scene.transform.Rotate;
import javafx.scene.transform.Scale;
import javafx.scene.transform.Transform;
import javafx.scene.transform.Translate;

/**
 * The spider board in 3D (CR-35). It only draws: {@link BoardPanel} tells it which squares there are and
 * where each spider stands, and it walks the spiders there. Everything here runs on the JavaFX thread.
 * Nothing is redrawn while nothing moves, so a waiting game needs almost no processor time.
 */
final class Board3D {
    /** What stands on a square. */
    enum Mark { NONE, WEB, EGG, DEW, ARROW }

    /**
     * A square to draw.
     *
     * @param x     column, 0 is the left column of the 15 x 15 grid
     * @param y     row, 0 is the top row
     * @param color the tile's color, or null for plain silk
     * @param mark  what stands on it
     * @param tint  the mark's color, or null
     * @param turn  the direction of an arrow in degrees, 0 is right and 90 is down
     */
    record Cell(int x, int y, java.awt.Color color, Mark mark, java.awt.Color tint, double turn) { }

    /**
     * A castle.
     *
     * @param x     middle, in cells
     * @param y     middle, in cells
     * @param color its owner's color
     */
    record Castle(double x, double y, java.awt.Color color) { }

    /**
     * Where a spider is.
     *
     * @param id      its place in the list of all spiders
     * @param number  1 to 4
     * @param color   its owner's color
     * @param x       in cells
     * @param y       in cells
     * @param movable true if the player can choose it now
     * @param castle  true if it waits in its castle
     */
    record Spot(int id, int number, java.awt.Color color, double x, double y, boolean movable, boolean castle) { }

    /** Camera angle down onto the board, in degrees. */
    private static final double PITCH = 47, FIELD = 32;
    private static final Color SILK = Color.web("#f3ead6"), GOLD = Color.web("#f0be5c"), WINE = Color.web("#5c1a36"), INK = Color.web("#1a0a1e"),
            NIGHT = Color.web("#1a1338"), MOON = Color.web("#fff0c8"), SHADE = Color.rgb(20, 6, 30, 0.38);
    private static final double[][] HIPS = {{0.075, 0.165, 52}, {0.095, 0.125, 18}, {0.095, 0.08, -16}, {0.075, 0.035, -50}};
    /** What the camera looks at: a little right of the middle, so the queen fits too. */
    private static final double LOOK_X = 0.7, LOOK_Z = 0.8;
    /** The table is this much longer in front, where the die lies. */
    private static final double APRON = 1.2;
    private static final long JUMP_MS = 380, ROLL_MS = 800, FLY_MS = 750;
    /** The queen lands after LEAP_MS and hits after KICK_MS; capture.wav has its blow at the same moment. */
    private static final long LEAP_MS = 480, KICK_MS = 700;
    /** How far from the captured spider she lands. */
    private static final double REACH = 3.1;
    /** Where paper lanterns hang or stand, as in tools/blender/garden.py: x, z, height of the top, and 1 if it swings. */
    private static final double[][] LANTERNS = {{-5.5, 12.4, 1.5, 1}, {-3.3, 12.4, 1.5, 1}, {-9.4, 9.4, 1.9, 0}, {3.4, 10.6, 1.2, 0}};
    /** Height of the water. */
    private static final double WATER = 2.0;
    /** The small movements between the turns are drawn this often, and end when nobody has done anything for a while. */
    private static final double LIFE_MS = 33, SLEEP_MS = 120_000;

    private final Map<String, ObjModel> models = new HashMap<>();
    private final Map<String, TriangleMesh> meshes = new HashMap<>();
    private final Map<String, PhongMaterial> materials = new HashMap<>();
    private final Map<Integer, WritableImage> numbers = new HashMap<>();
    private final WritableImage glowPicture = glow();
    private final Group board = new Group(), pieces = new Group();
    private final Burst burst = new Burst();
    private final Map<Long, Node> marks = new HashMap<>();
    private final List<MeshView> glows = new ArrayList<>();
    private final List<Spider> spiders = new ArrayList<>();
    private final Die die;
    private final Queen queen;
    private final PerspectiveCamera camera = new PerspectiveCamera(true);
    private final Translate back = new Translate(0, 0, -30), look = new Translate(LOOK_X, 0, LOOK_Z);
    private final Rotate yaw = new Rotate(0, Rotate.Y_AXIS), pitch = new Rotate(-PITCH, Rotate.X_AXIS);
    private final View view = new View();
    private final Life life = new Life();
    private final SubScene scene;
    private double half = 7.5;
    private IntConsumer onPick = n -> { };

    private final AnimationTimer clock = new AnimationTimer() {
        private long last;

        @Override
        public void start() {
            last = 0;
            super.start();
        }

        @Override
        public void handle(long now) {
            double ms = last == 0 ? 0 : Math.min(100, (now - last) / 1e6);
            last = now;
            boolean busy = die.tick(ms) | queen.tick(ms) | view.tick(ms) | burst.tick(ms);
            for (Spider s : spiders) busy |= s.tick(ms);
            if (!life.tick(ms) && !busy) {
                stop();
                running = false;
            }
        }
    };
    private boolean running;

    /**
     * Loads the models and builds the empty scene.
     *
     * @throws IOException if a model is missing or damaged
     */
    Board3D() throws IOException {
        for (String m : List.of("spider_body", "spider_marking", "spider_eyes", "spider_iris", "spider_shine", "spider_blush",
                "leg_upper", "leg_lower", "tile", "egg_sac", "egg_silk", "dewdrop", "web_small", "web_large", "nest",
                "die_body", "die_pips", "queen_body", "queen_eyes", "queen_shine", "queen_crown", "queen_upper", "queen_lower",
                "rocks", "gate", "gate_cap", "lantern", "lantern_caps"))
            models.put(m, ObjModel.load(m));
        spiderModels();
        for (String part : List.of("queen_upper", "queen_lower")) {
            boolean lower = part.endsWith("lower");
            ObjModel still = models.get(part).posed(hips(Queen.LEGS, 0.22, lower ? 0.26 : 0, lower ? -0.215 : 0));
            meshes.put(part + "_still", still.mesh());
            meshes.put(part + "_still_ink", still.outline(0.0065).mesh());
        }
        die = new Die();
        queen = new Queen();
        // Anime has no soft light: every color is drawn as it is, and the shadows are part of the pictures.
        Group all = new Group(new AmbientLight(Color.WHITE), board, die.node, queen.node, pieces, burst.node, life.petals, life.halos);
        scene = new SubScene(all, 600, 600, true, SceneAntialiasing.BALANCED);
        scene.setFill(Color.TRANSPARENT);
        camera.setFieldOfView(FIELD);
        camera.setNearClip(1);
        camera.setFarClip(200);
        camera.getTransforms().addAll(look, yaw, pitch, back);
        scene.setCamera(camera);
        scene.widthProperty().addListener(o -> aim());
        scene.heightProperty().addListener(o -> aim());
        scene.setOnMouseClicked(e -> {
            int n = pickable(e);
            if (n > 0) onPick.accept(n);
        });
        scene.setOnMouseMoved(e -> {
            scene.setCursor(pickable(e) > 0 ? Cursor.HAND : Cursor.DEFAULT);
            view.lean(2 * e.getX() / scene.getWidth() - 1, 2 * e.getY() / scene.getHeight() - 1);
        });
        scene.setOnMouseExited(e -> view.lean(0, 0));
        scene.visibleProperty().addListener(o -> { if (scene.isVisible()) wake(); });
    }

    SubScene scene() { return scene; }

    /** @param l gets the number of a glowing spider when it is clicked */
    void onPick(IntConsumer l) { onPick = l; }

    private static int pickable(MouseEvent e) {
        for (Node n = e.getPickResult().getIntersectedNode(); n != null; n = n.getParent())
            if (n.getUserData() instanceof Spider s) return s.movable ? s.number : 0;
        return 0;
    }

    /** Moves the camera so that the whole board and the die in front of it fit. */
    private void aim() {
        view.far = distance(half + 0.8, scene.getWidth(), scene.getHeight());
        view.place();
    }

    /**
     * @param half   half the board's width
     * @param width  of the scene, in pixels
     * @param height of the scene, in pixels
     * @return how far back the camera has to stand to see the whole board
     */
    static double distance(double half, double width, double height) {
        if (width <= 0 || height <= 0) return 30;
        double a = Math.toRadians(PITCH), tall = Math.tan(Math.toRadians(FIELD / 2)), wide = tall * width / height;
        double need = 0;
        // The front and back edge of the table, and the queen in the back right corner.
        double[][] see = {{-half, 0, -half - APRON - 0.4}, {half, 0, -half - APRON - 0.4}, {-half, 0, half + 0.6},
            {half + Queen.OUT_X + 3.3, 0, half + Queen.OUT_Z}, {half + Queen.OUT_X + 2, 2.9, half + Queen.OUT_Z + 1.9}};
        for (double[] p : see) {
            // The point as the camera sees it: how far up the picture, and how much nearer than the middle.
            double up = (p[2] - LOOK_Z) * Math.sin(a) + p[1] * Math.cos(a), near = (LOOK_Z - p[2]) * Math.cos(a) + p[1] * Math.sin(a);
            need = Math.max(need, Math.max(Math.abs(up) / tall, Math.abs(p[0] - LOOK_X) / wide) + near);
        }
        return need * 1.02;
    }

    // ---------- showing a game ----------

    /** Builds the squares and castles of a new game and removes the old spiders. */
    void build(List<Cell> cells, List<Castle> castles, int rings) {
        half = 7.5 + rings;
        board.getChildren().clear();
        pieces.getChildren().clear();
        spiders.clear();
        marks.clear();
        glows.clear();
        life.pulses.clear();
        die.hide();
        queen.sit();

        double size = 2 * half + 1.0;
        MeshView table = solid(ObjModel.box(size, 0.9, size + APRON), WINE), edge = solid(ObjModel.box(size + 0.4, 0.34, size + APRON + 0.4), GOLD),
                foot = solid(ObjModel.box(1.7 * half, 1.6, 1.7 * half), WINE.interpolate(NIGHT, 0.5));
        table.getTransforms().add(new Translate(0, 0.72, -APRON / 2));
        edge.getTransforms().add(new Translate(0, 1.12, -APRON / 2));
        foot.getTransforms().add(new Translate(0, 2, 0));
        board.getChildren().add(foot);
        MeshView web = view("web_large", paint(GOLD.interpolate(WINE, 0.35)));
        double fit = half * 1.36 / 12;
        web.getTransforms().addAll(new Translate(0, 0.25, 0), new Scale(fit, 1, fit));
        // The web ends at the table's edge: the corners reach it, the rest is under the squares.
        board.getChildren().addAll(edge, table);
        if (rings == 0) board.getChildren().add(clipToTable(web));

        Map<java.awt.Color, List<double[]>> tiles = new HashMap<>();
        for (Cell c : cells) {
            tiles.computeIfAbsent(c.color == null ? java.awt.Color.WHITE : c.color, k -> new ArrayList<>())
                    .add(new double[] {worldX(c.x + 0.5), worldZ(c.y + 0.5)});
        }
        for (Map.Entry<java.awt.Color, List<double[]>> e : tiles.entrySet())
            board.getChildren().add(solid(models.get("tile").repeated(e.getValue()), e.getKey().equals(java.awt.Color.WHITE) ? SILK : fx(e.getKey())));
        for (Cell c : cells) if (c.mark != Mark.NONE) board.getChildren().add(mark(c));
        for (Castle c : castles) castle(c);

        // The queen's own web, tied to the back right corner of the table.
        MeshView lair = view("web_small", paint(GOLD.interpolate(WINE, 0.25)));
        lair.getTransforms().addAll(new Translate(half + Queen.OUT_X, 0.1, half + Queen.OUT_Z), new Rotate(22.5, Rotate.Y_AXIS), new Scale(9.5, 3.5, 9.5));
        board.getChildren().add(lair);

        MeshView home = view("web_small", paint(GOLD));
        home.getTransforms().addAll(new Translate(0, -0.01, 0), new Scale(3.6, 1.6, 3.6));
        board.getChildren().add(home);
        garden();
        aim();
    }

    /** The moonlit water around the board, with rocks, a shrine gate and paper lanterns. */
    private void garden() {
        double s = half / 7.5;
        Group g = new Group();
        g.getTransforms().add(new Scale(s, s, s));
        Cylinder water = new Cylinder(70, 0.01, 48);
        water.setMaterial(paint(NIGHT));
        water.setTranslateY(WATER);
        g.getChildren().add(water);
        // The moon on the water, with rings of light around it and a few darker places on it.
        double mx = 2.6, mz = 14.6;
        double[][] rings = {{6.6, 0.10}, {5.3, 0.22}, {4.1, 1}};
        for (int i = 0; i < rings.length; i++) g.getChildren().add(onWater(mx, mz, rings[i][0], 0.02 * (i + 1), NIGHT.interpolate(MOON, rings[i][1])));
        for (double[] c : new double[][] {{-1.6, 0.9, 0.7}, {1.7, -0.6, 0.55}, {0.4, 2.3, 0.4}, {-0.7, -2.2, 0.45}})
            g.getChildren().add(onWater(mx + c[0], mz + c[1], c[2], 0.08, Color.web("#f6dca6")));
        // Waves cross the moon and glitter around it.
        life.waves.clear();
        for (int i = 0; i < 9; i++) {
            boolean across = i < 4;
            MeshView w = new MeshView(ObjModel.box(across ? 5.2 - i : 1.6 + 0.3 * (i % 3), 0.004, across ? 0.16 : 0.09).mesh());
            w.setMaterial(paint(across ? NIGHT : MOON.interpolate(NIGHT, 0.45)));
            Translate at = new Translate(mx + (across ? 0.6 * (i % 2) : (i % 2 == 0 ? -1 : 1) * (6.5 + i)), WATER - 0.1, across ? mz - 1.7 - 0.72 * i : mz - 8 + 2.2 * (i - 4));
            w.getTransforms().add(at);
            life.waves.add(at);
            g.getChildren().add(w);
        }
        MeshView rocks = view("rocks", skin("rocks"));
        g.getChildren().addAll(rocks, inked("rocks", 0.07));
        g.getChildren().addAll(cel("gate", Color.web("#c8313f")), inked("gate", 0.045), cel("gate_cap", Color.web("#3a1a46")), inked("gate_cap", 0.045));
        life.swings.clear();
        life.halos.getChildren().clear();
        for (double[] l : LANTERNS) {
            Rotate swing = new Rotate(0, Rotate.Z_AXIS);
            Group lantern = new Group(cel("lantern", Color.web("#ffc866")), inked("lantern", 0.035), cel("lantern_caps", Color.web("#3a1a46")));
            lantern.getTransforms().addAll(new Translate(l[0], -l[2], l[1]), swing);
            if (l[3] > 0) life.swings.add(swing);
            g.getChildren().add(lantern);
            life.halos.getChildren().add(halo(l[0] * s, (-l[2] + 0.72) * s, l[1] * s, 1.9 * s));
        }
        board.getChildren().add(g);
        life.scatter(s);
    }

    private Node onWater(double x, double z, double radius, double above, Color c) {
        Cylinder d = new Cylinder(radius, 0.002, 64);
        d.setMaterial(paint(c));
        d.getTransforms().add(new Translate(x, WATER - above, z));
        return d;
    }

    /** The glow around a lantern: a picture that looks at the camera. */
    private Node halo(double x, double y, double z, double size) {
        ImageView v = new ImageView(glowPicture);
        v.getTransforms().addAll(new Translate(x, y, z), new Rotate(-PITCH, Rotate.X_AXIS), new Scale(size / 32, size / 32, size / 32),
                new Translate(-32, -32, -40));
        v.setMouseTransparent(true);
        return v;
    }

    private static WritableImage glow() {
        WritableImage im = new WritableImage(64, 64);
        for (int y = 0; y < 64; y++)
            for (int x = 0; x < 64; x++) {
                double r = Math.hypot(x - 31.5, y - 31.5) / 32;
                im.getPixelWriter().setColor(x, y, Color.web("#ffb347", r > 1 ? 0 : 0.42 * (1 - r) * (1 - r)));
            }
        return im;
    }

    /** The big web only shows in the four corners, so its threads outside the table are left out. */
    private MeshView clipToTable(MeshView web) {
        TriangleMesh from = (TriangleMesh) web.getMesh(), to = new TriangleMesh(from.getVertexFormat());
        to.getPoints().setAll(from.getPoints());
        to.getNormals().setAll(from.getNormals());
        to.getTexCoords().setAll(from.getTexCoords());
        double fit = half * 1.36 / 12, limit = (half + 0.45) / fit;
        int[] f = from.getFaces().toArray(null);
        float[] p = from.getPoints().toArray(null);
        for (int i = 0; i < f.length; i += 9) {
            boolean inside = true;
            for (int k = 0; k < 9; k += 3)
                inside &= Math.abs(p[3 * f[i + k]]) <= limit && Math.abs(p[3 * f[i + k] + 2]) <= limit;
            if (inside) to.getFaces().addAll(f, i, 9);
        }
        web.setMesh(to);
        return web;
    }

    private Node mark(Cell c) {
        Group g = new Group();
        switch (c.mark) {
            case WEB -> g.getChildren().add(view("web_small", paint(GOLD.interpolate(WINE, 0.35))));
            case EGG -> g.getChildren().addAll(cel("egg_sac", fx(c.tint)), inked("egg_sac", 0.018), view("egg_silk", paint(GOLD)));
            case DEW -> g.getChildren().addAll(cel("dewdrop", fx(c.tint)), inked("dewdrop", 0.018));
            default -> g.getChildren().add(arrow(fx(c.tint), c.turn));
        }
        g.getTransforms().add(new Translate(worldX(c.x + 0.5), 0, worldZ(c.y + 0.5)));
        // A spider on the square covers its egg or drop, so that one is hidden meanwhile.
        if (c.mark == Mark.EGG || c.mark == Mark.DEW) {
            marks.put(key(c.x, c.y), g);
            Scale pulse = new Scale(1, 1, 1);
            g.getTransforms().add(pulse);
            life.pulses.add(pulse);
        }
        return g;
    }

    private Node arrow(Color color, double turn) {
        TriangleMesh m = new TriangleMesh();
        float y = -0.03f;
        m.getPoints().setAll(0.34f, y, 0, 0.02f, y, 0.27f, 0.02f, y, -0.27f, 0.02f, y, 0.1f, 0.02f, y, -0.1f, -0.32f, y, 0.1f, -0.32f, y, -0.1f);
        m.getTexCoords().setAll(0, 0);
        m.getFaces().setAll(0, 0, 1, 0, 2, 0, 3, 0, 5, 0, 6, 0, 3, 0, 6, 0, 4, 0);
        MeshView v = new MeshView(m);
        v.setCullFace(CullFace.NONE);
        v.setMaterial(paint(color));
        v.getTransforms().add(new Rotate(turn, Rotate.Y_AXIS));
        return v;
    }

    private void castle(Castle c) {
        Translate at = new Translate(worldX(c.x), 0, worldZ(c.y));
        Cylinder yard = new Cylinder(2.1, 0.3, 48);
        yard.setMaterial(paint(fx(c.color).interpolate(SILK, 0.55)));
        yard.getTransforms().addAll(at, new Translate(0, 0.12, 0));
        Group nest = new Group(cel("nest", fx(c.color)), inked("nest", 0.03));
        nest.getTransforms().addAll(at, new Scale(1, 1.5, 1));
        MeshView glow = cel("nest", GOLD);
        glow.getTransforms().addAll(at, new Translate(0, 0.06, 0), new Scale(1.15, 1.2, 1.15));
        glow.setVisible(false);
        glow.setUserData(c.color);
        glows.add(glow);
        Cylinder shade = new Cylinder(2.36, 0.004, 48);
        shade.setMaterial(paint(SHADE));
        shade.getTransforms().addAll(at, new Translate(0.14, 0.262, -0.16));
        board.getChildren().addAll(shade, yard, nest, glow);
    }

    /**
     * Sends the spiders to their places.
     *
     * @param spots  every spider of the game, always in the same order
     * @param active the color of the player whose turn it is, or null; that castle gets a gold ring
     * @param stepMs how long a spider takes for one square
     * @param now    true to put them there at once
     */
    void show(List<Spot> spots, java.awt.Color active, int stepMs, boolean now) {
        for (MeshView g : glows) g.setVisible(g.getUserData().equals(active));
        Map<Long, Integer> here = new HashMap<>();
        for (Spot s : spots) {
            if (s.id >= spiders.size()) {
                Spider made = new Spider(s);
                spiders.add(made);
                pieces.getChildren().add(made.node);
            }
            // Spiders that share a square stand next to each other.
            int before = here.merge(key((int) Math.floor(s.x * 4), (int) Math.floor(s.y * 4)), 1, Integer::sum) - 1;
            double dx = before == 0 ? 0 : 0.24 * (before % 2 == 1 ? 1 : -1), dz = before == 0 ? 0 : 0.2 * (before > 1 ? 1 : -1);
            Spider spider = spiders.get(s.id);
            // A spider that goes back to its castle was captured: the queen kicks it there.
            if (s.castle && !spider.castle && !now) queen.kick(spider);
            spider.castle = s.castle;
            spider.go(worldX(s.x) + dx, worldZ(s.y) + dz, stepMs, now);
            spiders.get(s.id).setMovable(s.movable);
        }
        marks.values().forEach(m -> m.setVisible(true));
        for (Spot s : spots) {
            Node m = marks.get(key((int) Math.floor(s.x), (int) Math.floor(s.y)));
            if (m != null) m.setVisible(false);
        }
        wake();
    }

    /**
     * Rolls the die in front of the board.
     *
     * @param value 1 to 6
     */
    void roll(int value) {
        die.roll(value);
        wake();
    }

    /** @param awake false while the game is paused: then nothing on the board moves by itself */
    void setAlive(boolean awake) {
        life.on = awake;
        if (awake) wake();
    }

    private void wake() {
        life.quiet = 0;
        if (running) return;
        running = true;
        clock.start();
    }

    private static long key(int x, int y) { return x * 10_000L + y; }

    private static double worldX(double cell) { return cell - 7.5; }

    private static double worldZ(double cell) { return 7.5 - cell; }

    /** Where the same part of all eight legs is while a spider stands still. */
    private static List<Transform> hips(double[][] hips, double height, double kneeX, double kneeY) {
        List<Transform> places = new ArrayList<>();
        for (int side = -1; side <= 1; side += 2)
            for (double[] h : hips)
                places.add(new Translate(h[0] * side, -height, h[1])
                        .createConcatenation(new Rotate(-(side > 0 ? h[2] : 180 - h[2]), Rotate.Y_AXIS))
                        .createConcatenation(new Translate(kneeX, kneeY, 0)));
        return places;
    }

    /**
     * Joins the parts of a spider, because every separate part costs time in every picture: the body with the
     * face for a walking spider, and the whole spider for a standing one. The lines of the picture are in {@link Spider#tones}.
     */
    private void spiderModels() {
        List<ObjModel> body = new ArrayList<>();
        List<String> parts = List.of("spider_body", "spider_marking", "spider_eyes", "spider_iris", "spider_shine", "spider_blush");
        for (int i = 0; i < parts.size(); i++) body.add(models.get(parts.get(i)).cel(i, parts.size()));
        ObjModel upper = models.get("leg_upper"), lower = models.get("leg_lower");
        ObjModel legs = ObjModel.join(List.of(upper.posed(hips(HIPS, 0.17, 0, 0)), lower.posed(hips(HIPS, 0.17, 0.17, -0.13))));
        meshes.put("spider", ObjModel.join(body).mesh());
        meshes.put("spider_ink", models.get("spider_body").outline(0.014).mesh());
        body.add(legs.cel(0, parts.size()));
        meshes.put("spider_still", ObjModel.join(body).mesh());
        meshes.put("spider_still_ink", ObjModel.join(List.of(models.get("spider_body").outline(0.014), legs.outline(0.012))).mesh());
        meshes.put("upper", upper.cel(0, parts.size()).mesh());
        meshes.put("upper_ink", upper.outline(0.012).mesh());
        meshes.put("lower", lower.cel(0, parts.size()).mesh());
        meshes.put("lower_ink", lower.outline(0.012).mesh());
    }

    /** A model in the three tones of one color. */
    private MeshView cel(String model, Color c) {
        MeshView v = new MeshView(meshes.computeIfAbsent(model + " cel", k -> models.get(model).cel(0, 1).mesh()));
        v.setMaterial(tones(c));
        return v;
    }

    private MeshView solid(ObjModel m, Color c) {
        MeshView v = new MeshView(m.cel(0, 1).mesh());
        v.setMaterial(tones(c));
        return v;
    }

    private PhongMaterial tones(Color c) { return materials.computeIfAbsent("cel " + c, k -> Cel.material(List.of(new Cel.Tone(c, false)))); }

    /** The ink line around a model. */
    private MeshView inked(String model, double width) {
        MeshView v = new MeshView(meshes.computeIfAbsent(model + " ink", k -> models.get(model).outline(width).mesh()));
        v.setMaterial(paint(INK));
        v.setMouseTransparent(true);
        return v;
    }

    private MeshView view(String mesh, PhongMaterial m) {
        MeshView v = new MeshView(meshes.computeIfAbsent(mesh, k -> models.get(k).mesh()));
        v.setMaterial(m);
        return v;
    }

    private static Color fx(java.awt.Color c) { return Color.rgb(c.getRed(), c.getGreen(), c.getBlue()); }

    /** One plain color. */
    private PhongMaterial paint(Color c) {
        return materials.computeIfAbsent(c.toString(), k -> {
            PhongMaterial m = new PhongMaterial(c);
            m.setSpecularColor(Color.BLACK);
            return m;
        });
    }

    /** The flat colors and shadows of a big model, baked in Blender. */
    private PhongMaterial skin(String part) {
        return materials.computeIfAbsent("skin " + part, k -> {
            PhongMaterial m = new PhongMaterial(Color.WHITE);
            m.setDiffuseMap(new Image(Board3D.class.getResource("models/" + part + "_skin.png").toExternalForm()));
            m.setSpecularColor(Color.BLACK);
            return m;
        });
    }

    // ---------- a spider ----------

    private record Hop(double x, double z, double ms, boolean jump, boolean kicked) { }

    /** One playing piece: it turns toward where it goes and walks on eight legs. */
    private final class Spider {
        private final int number;
        private final Group node = new Group(), body = new Group();
        private final Translate at = new Translate(), lift = new Translate();
        private final Rotate heading = new Rotate(180, Rotate.Y_AXIS), tumble = new Rotate(0, Rotate.X_AXIS);
        private final List<Rotate> swing = new ArrayList<>(), raise = new ArrayList<>();
        private final Group legs = new Group(), stillLegs = new Group();
        private final Cylinder ring = new Cylinder(0.47, 0.03, 32);
        private final Deque<Hop> way = new ArrayDeque<>();
        private Hop hop;
        private double fromX, fromZ, fromTurn, toTurn, done, stride, goalX, goalZ;
        private boolean movable, castle;
        /** The small movement it makes while it waits: how long it has lasted, or -1. */
        private double mood = -1, moodTurn, moodFrom;
        /** Waits for the queen's kick; what comes after it is kept in the way. */
        private boolean held;

        Spider(Spot s) {
            number = s.number;
            castle = s.castle;
            Color c = fx(s.color);
            PhongMaterial skin = materials.computeIfAbsent("spider " + c, k -> Cel.material(tones(c))), ink = paint(INK);
            body.getChildren().addAll(legs, stillLegs);
            stillLegs.getChildren().addAll(view("spider_still", skin), view("spider_still_ink", ink));
            legs.getChildren().addAll(view("spider", skin), view("spider_ink", ink));
            for (int side = -1; side <= 1; side += 2) {
                for (double[] h : HIPS) {
                    Rotate turn = new Rotate(-(side > 0 ? h[2] : 180 - h[2]), Rotate.Y_AXIS);
                    Rotate sweep = new Rotate(0, Rotate.Y_AXIS), up = new Rotate(0, Rotate.Z_AXIS);
                    Group lower = new Group(view("lower", skin), view("lower_ink", ink));
                    lower.getTransforms().add(new Translate(0.17, -0.13, 0));
                    Group l = new Group(view("upper", skin), view("upper_ink", ink), lower);
                    l.getTransforms().addAll(new Translate(h[0] * side, -0.17, h[1]), turn, sweep, up);
                    swing.add(sweep);
                    raise.add(up);
                    legs.getChildren().add(l);
                }
            }
            legs.setVisible(false);
            body.getTransforms().addAll(lift, heading, new Translate(0, -0.25, 0), tumble, new Translate(0, 0.25, 0), new Scale(1.55, 1.55, 1.55));
            Cylinder shadow = new Cylinder(0.33, 0.004, 24);
            shadow.setMaterial(paint(SHADE));
            shadow.setTranslateY(-0.006);
            ring.setMaterial(paint(GOLD.brighter()));
            ring.setTranslateY(-0.01);
            ring.setVisible(false);
            Text t = new Text(String.valueOf(number));
            t.setFont(Font.font("System", FontWeight.BLACK, 48));
            t.setFill(Color.WHITE);
            t.setStroke(Color.web("#2a0d17"));
            t.setStrokeWidth(5);
            t.setStrokeType(javafx.scene.shape.StrokeType.OUTSIDE);
            // Letters this small are not drawn in a 3D scene, so the number is a picture of a big one.
            SnapshotParameters clear = new SnapshotParameters();
            clear.setFill(Color.TRANSPARENT);
            ImageView label = new ImageView(numbers.computeIfAbsent(number, n -> t.snapshot(clear, null)));
            double w = label.getImage().getWidth(), h = label.getImage().getHeight();
            label.getTransforms().addAll(new Translate(0, -0.70, 0.30), new Rotate(-PITCH, Rotate.X_AXIS),
                    new Scale(0.0068, 0.0068, 0.0068), new Translate(-w / 2, -h / 2, 0));
            node.getChildren().addAll(shadow, ring, body, label);
            node.getTransforms().add(at);
            node.setUserData(this);
            goalX = Double.NaN;
        }

        /** The lines of the spider's picture: skin, marking, eyes, iris, the lights in the eyes, cheeks. */
        private static List<Cel.Tone> tones(Color c) {
            return List.of(new Cel.Tone(c, false), new Cel.Tone(SILK, true), new Cel.Tone(Color.web("#23102c"), true),
                    new Cel.Tone(Color.web("#ffb648"), true), new Cel.Tone(Color.WHITE, true), new Cel.Tone(Color.web("#ff9aa0"), true));
        }

        void setMovable(boolean m) {
            if (movable && !m && isWaiting()) rest();
            movable = m;
            ring.setVisible(m);
        }

        private boolean isWaiting() { return hop == null && way.isEmpty() && !held; }

        /** Looks around once, if it has nothing else to do. */
        void fidget(double turn) {
            if (!isWaiting() || movable || mood >= 0) return;
            mood = 0;
            moodTurn = turn;
            moodFrom = heading.getAngle();
        }

        /** The small movements between the turns: a spider that can be chosen bounces, others look around. */
        void live(double ms, double now) {
            if (!isWaiting()) return;
            if (movable) {
                stride += ms * 0.012;
                step(0.5);
                double up = Math.abs(Math.sin(now * 0.0042 + number));
                lift.setY(-0.22 * up);
                ring.setScaleX(1.12 - 0.12 * up);
                ring.setScaleZ(1.12 - 0.12 * up);
            } else if (mood >= 0) {
                mood += ms;
                double k = Math.min(1, mood / 1300);
                stride += ms * 0.02;
                step(k < 0.3 || k > 0.7 ? 0.6 : 0.1);
                heading.setAngle(moodFrom + moodTurn * Math.min(1, 3.3 * Math.min(k, 1 - k)));
                if (k >= 1) rest();
            }
        }

        /** Moves the eight legs, four at a time. */
        private void step(double size) {
            legs.setVisible(true);
            stillLegs.setVisible(false);
            for (int i = 0; i < swing.size(); i++) {
                double p = stride + ((i + i / 4) % 2 == 0 ? 0 : Math.PI);
                swing.get(i).setAngle((i < 4 ? -1 : 1) * 17 * size * Math.sin(p));
                raise.get(i).setAngle(-16 * size * Math.max(0, Math.cos(p)));
            }
        }

        void go(double x, double z, int stepMs, boolean now) {
            if (x == goalX && z == goalZ && !now) return;
            boolean first = Double.isNaN(goalX);
            double far = Math.hypot(x - goalX, z - goalZ);
            goalX = x;
            goalZ = z;
            if (first || now) {
                way.clear();
                hop = null;
                held = false;
                tumble.setAngle(0);
                at.setX(x);
                at.setZ(z);
                rest();
                return;
            }
            boolean jump = far > 1.9;
            if (held && way.isEmpty()) way.add(new Hop(x, z, FLY_MS, true, true));
            else way.add(new Hop(x, z, jump ? JUMP_MS : Math.max(stepMs, 1), jump, false));
        }

        /** @return true while it still moves */
        boolean tick(double ms) {
            if (hop == null) {
                if (held) return true;
                hop = way.poll();
                if (hop == null) return false;
                fromX = at.getX();
                fromZ = at.getZ();
                done = 0;
                mood = -1;
                queen.watch(this);
                fromTurn = heading.getAngle();
                double turn = Math.toDegrees(Math.atan2(hop.x - fromX, hop.z - fromZ));
                toTurn = fromTurn + Math.IEEEremainder(turn - fromTurn, 360);
            }
            done += ms * (way.size() > 2 && !hop.kicked ? 1.6 : 1);
            double k = Math.min(1, done / hop.ms);
            at.setX(fromX + (hop.x - fromX) * k);
            at.setZ(fromZ + (hop.z - fromZ) * k);
            // Back in its castle a spider looks at the players again.
            double end = hop.kicked ? toTurn + Math.IEEEremainder(180 - toTurn, 360) : toTurn;
            heading.setAngle(k < 0.5 ? fromTurn + (toTurn - fromTurn) * k * 2 : toTurn + (end - toTurn) * (k * 2 - 1));
            tumble.setAngle(hop.kicked ? 1080 * k : 0);
            lift.setY(hop.jump ? -(hop.kicked ? 3.6 : 2.2) * 4 * k * (1 - k) : -0.02 * Math.abs(Math.sin(stride)));
            stride += ms * 0.03;
            step(1);
            if (hop.jump) raise.forEach(r -> r.setAngle(-14));
            if (k >= 1) {
                hop = null;
                if (castle) heading.setAngle(180);
                if (way.isEmpty()) rest();
            }
            return true;
        }

        private void rest() {
            mood = -1;
            lift.setY(0);
            legs.setVisible(false);
            stillLegs.setVisible(true);
            swing.forEach(r -> r.setAngle(0));
            raise.forEach(r -> r.setAngle(0));
        }
    }

    // ---------- the queen ----------

    /**
     * The huge queen on her web at the back right corner of the board. She kicks every captured spider
     * home: she leaps next to it, rears up, kicks it with her front legs, and leaps back. Several captured spiders are kicked one after the other.
     */
    private final class Queen {
        private static final double SIZE = 6.5;
        /** Where she sits, from the corner of the squares; far enough out that no square is hidden. */
        static final double OUT_X = 1.5, OUT_Z = 3.0;
        /** The legs' places and directions, as in tools/blender/queen.py. */
        private static final double[][] LEGS = {{0.075, 0.185, 60}, {0.092, 0.135, 22}, {0.092, 0.075, -16}, {0.075, 0.025, -56}};
        /** She looks at the middle of the board. */
        private static final double WATCH = 225;

        private final Group node = new Group();
        private final Translate at = new Translate();
        private final Rotate heading = new Rotate(WATCH, Rotate.Y_AXIS), rear = new Rotate(0, Rotate.X_AXIS);
        private final List<Rotate> swing = new ArrayList<>(), raise = new ArrayList<>();
        private final Group legs = new Group(), stillLegs = new Group();
        private final Deque<Spider> waiting = new ArrayDeque<>();
        private Spider victim;
        private boolean away, struck;
        /** She breathes around the place where her legs meet her body. */
        private final Scale breath = new Scale(1, 1, 1, 0, -0.22, 0.1);
        /** Where she looks between the kicks, and how long she has lifted her front legs, or -1. */
        private double watch = WATCH, threat = -1, stride;
        private double done, fromX, fromZ, toX, toZ, fromTurn, toTurn, kickTurn;

        Queen() {
            PhongMaterial upSkin = skin("queen_upper"), lowSkin = skin("queen_lower"), ink = paint(INK);
            Group trunk = new Group(view("queen_body", skin("queen_body")), inked("queen_body", 0.0065), cel("queen_eyes", Color.web("#ff3355")), inked("queen_eyes", 0.004),
                    view("queen_shine", paint(Color.WHITE)), cel("queen_crown", GOLD), inked("queen_crown", 0.004));
            trunk.getTransforms().add(breath);
            Group body = new Group(trunk, legs, stillLegs);
            Cylinder shade = new Cylinder(0.42, 0.002, 32);
            shade.setMaterial(paint(SHADE));
            shade.setTranslateY(-0.004);
            stillLegs.getChildren().addAll(view("queen_upper_still", upSkin), view("queen_upper_still_ink", ink),
                    view("queen_lower_still", lowSkin), view("queen_lower_still_ink", ink));
            for (int side = -1; side <= 1; side += 2) {
                for (double[] h : LEGS) {
                    Rotate sweep = new Rotate(0, Rotate.Y_AXIS), up = new Rotate(0, Rotate.Z_AXIS);
                    Group lower = new Group(view("queen_lower", lowSkin), inked("queen_lower", 0.0065));
                    lower.getTransforms().add(new Translate(0.26, -0.215, 0));
                    Group l = new Group(view("queen_upper", upSkin), inked("queen_upper", 0.0065), lower);
                    l.getTransforms().addAll(new Translate(h[0] * side, -0.22, h[1]),
                            new Rotate(-(side > 0 ? h[2] : 180 - h[2]), Rotate.Y_AXIS), sweep, up);
                    swing.add(sweep);
                    raise.add(up);
                    legs.getChildren().add(l);
                }
            }
            body.getTransforms().addAll(new Translate(0, 0, -0.2), rear, new Translate(0, 0, 0.2));
            node.getChildren().addAll(shade, body);
            node.getTransforms().addAll(at, heading, new Scale(SIZE, SIZE, SIZE));
            node.setMouseTransparent(true);   // she never gets in the way of choosing a spider
        }

        /** Puts her on her place behind the board at once. */
        void sit() {
            waiting.clear();
            victim = null;
            away = false;
            at.setX(half + OUT_X);
            at.setZ(half + OUT_Z);
            watch = WATCH;
            heading.setAngle(WATCH);
            still();
        }

        void kick(Spider s) {
            s.held = true;
            s.way.clear();
            waiting.add(s);
        }

        /** She turns to a spider that starts to walk, but never her back to the board. */
        void watch(Spider s) {
            double to = Math.toDegrees(Math.atan2(s.at.getX() - half - OUT_X, s.at.getZ() - half - OUT_Z));
            double turn = Math.max(-38, Math.min(38, Math.IEEEremainder(to - WATCH, 360)));
            if (Math.abs(WATCH + turn - watch) > 9) watch = WATCH + turn;
        }

        void threaten() { if (threat < 0) threat = 0; }

        /** The small movements while she sits: breathing, turning to the spider that moves, a threat. */
        void live(double ms, double now) {
            double b = Math.sin(now * 0.0021);
            breath.setX(1 + 0.022 * b);
            breath.setY(1 + 0.035 * b);
            breath.setZ(1 + 0.012 * b);
            if (victim != null || away) {
                threat = -1;
                return;
            }
            double left = Math.IEEEremainder(watch - heading.getAngle(), 360);
            if (Math.abs(left) > 1) {
                heading.setAngle(heading.getAngle() + Math.signum(left) * Math.min(Math.abs(left), ms * 0.045));
                stride += ms * 0.013;
                move(true);
                for (int i = 0; i < swing.size(); i++) {
                    double p = stride + ((i + i / 4) % 2 == 0 ? 0 : Math.PI);
                    swing.get(i).setAngle(9 * Math.sin(p));
                    raise.get(i).setAngle(-11 * Math.max(0, Math.cos(p)));
                }
                threat = -1;
            } else if (threat >= 0) {
                threat += ms;
                double k = Math.min(1, threat / 1900);
                move(true);
                pose(0.62 * Math.sin(Math.PI * k) + 0.08 * Math.sin(k * 40) * Math.sin(Math.PI * k));
                if (k >= 1) still();
            } else if (legs.isVisible()) {
                still();
            }
        }

        private void move(boolean on) {
            legs.setVisible(on);
            stillLegs.setVisible(!on);
        }

        boolean tick(double ms) {
            if (victim == null && !away) {
                victim = waiting.poll();
                if (victim == null) return false;
                if (victim.held) leapTo(victim);
                else victim = null;
                return true;
            }
            done += ms;
            if (victim != null) {
                attack();
                return true;
            }
            double k = Math.min(1, done / LEAP_MS);
            move(k);
            if (k >= 1) {
                away = false;
                still();
            }
            return true;
        }

        private void leapTo(Spider s) {
            Hop home = s.way.peek();
            double hx = home == null ? 0 : home.x, hz = home == null ? 0 : home.z;
            double dx = hx - s.at.getX(), dz = hz - s.at.getZ(), far = Math.max(0.01, Math.hypot(dx, dz));
            // She lands on the far side of the spider, so the kick sends it straight to its castle.
            start(s.at.getX() - dx / far * REACH, s.at.getZ() - dz / far * REACH);
            kickTurn = Math.toDegrees(Math.atan2(dx, dz));
            struck = false;
            view.follow(s.at.getX(), s.at.getZ());
        }

        private void start(double x, double z) {
            fromX = at.getX();
            fromZ = at.getZ();
            toX = x;
            toZ = z;
            fromTurn = heading.getAngle();
            toTurn = fromTurn + Math.IEEEremainder(Math.toDegrees(Math.atan2(x - fromX, z - fromZ)) - fromTurn, 360);
            done = 0;
            away = true;
            threat = -1;
            still();
            move(true);
        }

        private void move(double k) {
            double soft = k * k * (3 - 2 * k);
            at.setX(fromX + (toX - fromX) * soft);
            at.setZ(fromZ + (toZ - fromZ) * soft);
            at.setY(-2.6 * 4 * k * (1 - k));
            // She turns to where she leaps, and on the way to where she will look next.
            double look = victim == null ? WATCH : kickTurn;
            double end = toTurn + Math.IEEEremainder(look - toTurn, 360);
            heading.setAngle(k < 0.4 ? fromTurn + (toTurn - fromTurn) * k / 0.4 : toTurn + (end - toTurn) * (k - 0.4) / 0.6);
            for (int i = 0; i < raise.size(); i++) raise.get(i).setAngle(-22 * Math.sin(Math.PI * k));
        }

        /** Leap, rear up, kick, and leave. */
        private void attack() {
            if (done < LEAP_MS) {
                move(done / LEAP_MS);
                return;
            }
            at.setX(toX);
            at.setY(0);
            at.setZ(toZ);
            heading.setAngle(kickTurn);
            double k = (done - LEAP_MS) / (KICK_MS - LEAP_MS);
            if (k < 1) {
                pose(k * k);
                return;
            }
            if (!struck) {
                struck = true;
                view.shake();
                burst.at(victim.at.getX(), victim.at.getZ());
                victim.held = false;
            }
            double after = Math.min(1, (done - KICK_MS) / 220);
            pose(1 - after * 1.6 + after * after * 0.6);
            if (after >= 1) {
                victim = null;
                Spider next = waiting.peek();
                if (next == null) {
                    view.release();
                    start(half + OUT_X, half + OUT_Z);
                }
                else away = false;
            }
        }

        /** 1 is reared up with the front legs high, below 0 the front legs reach forward. */
        private void pose(double up) {
            rear.setAngle(26 * Math.max(0, up));
            for (int side = 0; side < 2; side++) {
                raise.get(side * 4).setAngle(-48 * up);
                swing.get(side * 4).setAngle((side == 0 ? 1 : -1) * 24 * (1 - up));
            }
        }

        private void still() {
            at.setY(0);
            threat = -1;
            move(false);
            rear.setAngle(0);
            swing.forEach(r -> r.setAngle(0));
            raise.forEach(r -> r.setAngle(0));
        }
    }

    // ---------- the camera ----------

    /** The camera leans with the mouse, goes nearer when the queen attacks, and shakes when she kicks. */
    private final class View {
        private double far = 30, leanX, leanY, toLeanX, toLeanY, near = 1, toNear = 1, x, z, toX, toZ, shake;

        /** @param mx,my the mouse, from -1 to 1 across the scene */
        void lean(double mx, double my) {
            toLeanX = mx;
            toLeanY = my;
            wake();
        }

        void follow(double wx, double wz) {
            toX = 0.25 * wx;
            toZ = 0.25 * wz;
            toNear = 0.84;
        }

        void release() {
            toX = 0;
            toZ = 0;
            toNear = 1;
        }

        void shake() { shake = 1; }

        boolean tick(double ms) {
            double gap = Math.abs(toLeanX - leanX) + Math.abs(toLeanY - leanY) + Math.abs(toNear - near) + Math.abs(toX - x) + Math.abs(toZ - z);
            if (gap < 0.004 && shake == 0) return false;
            double k = 1 - Math.exp(-ms / 170);
            leanX += (toLeanX - leanX) * k;
            leanY += (toLeanY - leanY) * k;
            near += (toNear - near) * k;
            x += (toX - x) * k;
            z += (toZ - z) * k;
            shake = shake < 0.02 ? 0 : shake * Math.exp(-ms / 110);
            place();
            return true;
        }

        void place() {
            yaw.setAngle(-6 * leanX);
            pitch.setAngle(-PITCH + 4 * leanY + 0.7 * shake * Math.sin(shake * 37));
            look.setX(LOOK_X + x + 0.13 * shake * Math.sin(shake * 53));
            look.setZ(LOOK_Z + z);
            back.setZ(-far * near);
        }
    }

    // ---------- the blow ----------

    /** The star and the speed lines of the queen's kick, as in an anime fight. */
    private final class Burst {
        private static final double LAST = 340;
        private final Translate at = new Translate();
        private final Scale size = new Scale(1, 1, 1);
        private final Rotate turn = new Rotate(0, Rotate.Z_AXIS);
        private final Group node = new Group(star(9, 1.55, 0.62, 0, Color.web("#ffffff")), star(9, 1.2, 0.5, -0.02, Color.web("#ffd36b")),
                star(9, 0.7, 0.32, -0.04, Color.web("#ff5a6e")), lines());
        private double done = LAST;

        Burst() {
            node.getTransforms().addAll(at, new Rotate(-PITCH, Rotate.X_AXIS), turn, size);
            node.setVisible(false);
            node.setMouseTransparent(true);
        }

        void at(double x, double z) {
            at.setX(x);
            at.setY(-1.3);
            at.setZ(z - 0.9);
            turn.setAngle(360 * Math.random());
            done = 0;
        }

        boolean tick(double ms) {
            if (done >= LAST) return false;
            done += ms;
            double k = Math.min(1, done / LAST), big = k < 0.35 ? 0.4 + 2.1 * k / 0.35 : 2.5 * (1 - 0.9 * (k - 0.35) / 0.65);
            size.setX(big);
            size.setY(big);
            node.setVisible(k < 1);
            return true;
        }

        private MeshView star(int points, double far, double near, double front, Color c) {
            TriangleMesh m = new TriangleMesh();
            m.getTexCoords().setAll(0, 0);
            m.getPoints().addAll(0, 0, (float) front);
            for (int i = 0; i < 2 * points; i++) {
                double a = Math.PI * i / points, r = i % 2 == 0 ? far * (1 + 0.22 * Math.sin(5 * i)) : near;
                m.getPoints().addAll((float) (r * Math.cos(a)), (float) (r * Math.sin(a)), (float) front);
                m.getFaces().addAll(0, 0, 1 + i, 0, 1 + (i + 1) % (2 * points), 0);
            }
            return flat(m, c);
        }

        private MeshView lines() {
            TriangleMesh m = new TriangleMesh();
            m.getTexCoords().setAll(0, 0);
            for (int i = 0; i < 22; i++) {
                double a = 2 * Math.PI * i / 22 + 0.08 * Math.sin(7 * i), in = 1.9 + 0.3 * Math.sin(3 * i), out = 3.2 + 0.7 * Math.sin(5 * i), w = 0.022;
                m.getPoints().addAll((float) (in * Math.cos(a)), (float) (in * Math.sin(a)), 0, (float) (out * Math.cos(a - w)), (float) (out * Math.sin(a - w)), 0,
                        (float) (out * Math.cos(a + w)), (float) (out * Math.sin(a + w)), 0);
                m.getFaces().addAll(3 * i, 0, 3 * i + 1, 0, 3 * i + 2, 0);
            }
            return flat(m, Color.web("#fff6dc"));
        }

        private MeshView flat(TriangleMesh m, Color c) {
            MeshView v = new MeshView(m);
            v.setCullFace(CullFace.NONE);
            v.setMaterial(paint(c));
            return v;
        }
    }

    // ---------- life between the turns ----------

    /** What moves when nobody plays: breathing, looking around, flames and dust in the candle light. */
    private final class Life {
        private static final int PETALS = 30;
        private final List<Scale> pulses = new ArrayList<>();
        private final List<Rotate> swings = new ArrayList<>();
        private final List<Translate> waves = new ArrayList<>();
        private final Group petals = new Group(), halos = new Group();
        /** Of every petal: where it is, how it tumbles, and how fast it falls. */
        private final List<Translate> places = new ArrayList<>();
        private final List<Rotate> tumbles = new ArrayList<>();
        private final double[] speed = new double[PETALS];
        private double wide = 1;
        private final Random random = new Random();
        private boolean on = true;
        private double quiet, now, waited, nextLook = 900, nextThreat = 9000;

        Life() {
            PhongMaterial[] colors = {paint(Color.web("#ffd9d2")), paint(Color.web("#f7b7b5")), paint(Color.web("#fff0dc"))};
            TriangleMesh petal = new TriangleMesh();
            petal.getTexCoords().setAll(0, 0);
            // A cherry petal, a little bent, with a notch at its tip.
            petal.getPoints().setAll(0, 0, -0.13f, 0.09f, -0.03f, 0, 0.055f, -0.02f, 0.12f, 0, 0, 0.07f, -0.055f, -0.02f, 0.12f, -0.09f, -0.03f, 0);
            petal.getFaces().setAll(0, 0, 1, 0, 3, 0, 1, 0, 2, 0, 3, 0, 0, 0, 3, 0, 5, 0, 3, 0, 4, 0, 5, 0);
            for (int i = 0; i < PETALS; i++) {
                MeshView v = new MeshView(petal);
                v.setCullFace(CullFace.NONE);
                v.setMaterial(colors[i % 3]);
                Translate at = new Translate();
                Rotate tumble = new Rotate(0, new javafx.geometry.Point3D(random.nextDouble() - 0.5, 0.4, random.nextDouble() - 0.5));
                v.getTransforms().addAll(at, tumble, new Scale(1.35, 1.35, 1.35));
                places.add(at);
                tumbles.add(tumble);
                speed[i] = 0.0005 + 0.0005 * random.nextDouble();
                petals.getChildren().add(v);
            }
            petals.setMouseTransparent(true);
            halos.setMouseTransparent(true);
        }

        /** Spreads the petals over a board of this size. */
        void scatter(double size) {
            wide = 12 * size;
            for (Translate p : places) {
                drop(p);
                p.setY(-9 * random.nextDouble());
            }
        }

        private void drop(Translate p) {
            p.setX((2.2 * random.nextDouble() - 1) * wide);
            p.setY(-9);
            p.setZ((2 * random.nextDouble() - 0.8) * wide);
        }

        private void fall(double ms) {
            for (int i = 0; i < PETALS; i++) {
                Translate p = places.get(i);
                p.setY(p.getY() + speed[i] * ms);
                p.setX(p.getX() - ms * (0.0006 + 0.0006 * Math.sin(now * 0.0011 + i)));
                tumbles.get(i).setAngle(now * 0.06 * (0.6 + i % 5 * 0.2));
                if (p.getY() > WATER) drop(p);
            }
        }

        /** @return true while the board is alive, so the clock has to go on */
        boolean tick(double ms) {
            quiet += ms;
            if (!on || quiet > SLEEP_MS || !scene.isVisible()) return false;
            waited += ms;
            if (waited < LIFE_MS - 4) return true;
            now += waited;
            fall(waited);
            for (int i = 0; i < swings.size(); i++) swings.get(i).setAngle(7 * Math.sin(now * 0.0013 + 1.3 * i));
            halos.setOpacity(0.86 + 0.09 * Math.sin(now * 0.004) + 0.05 * Math.sin(now * 0.011));
            for (int i = 0; i < waves.size(); i++) waves.get(i).setX(waves.get(i).getX() + 0.0007 * waited * Math.cos(now * 0.0006 + i));
            for (int i = 0; i < pulses.size(); i++) {
                double p = 1 + 0.09 * Math.max(0, Math.sin(now * 0.003 + 1.7 * i));
                pulses.get(i).setX(p);
                pulses.get(i).setY(p);
                pulses.get(i).setZ(p);
            }
            if (now > nextLook && !spiders.isEmpty()) {
                nextLook = now + 500 + random.nextInt(1100);
                spiders.get(random.nextInt(spiders.size())).fidget((random.nextBoolean() ? 1 : -1) * (25 + random.nextInt(35)));
            }
            if (now > nextThreat) {
                nextThreat = now + 9000 + random.nextInt(9000);
                queen.threaten();
            }
            for (Spider s : spiders) s.live(waited, now);
            queen.live(waited, now);
            waited = 0;
            return true;
        }
    }

    // ---------- the die ----------

    /**
     * The turn that brings a value to the top of the die.
     *
     * @param value 1 to 6
     * @return the turn
     */
    static Rotate faceUp(int value) {
        return switch (value) {
            case 1 -> new Rotate(0, Rotate.X_AXIS);
            case 2 -> new Rotate(90, Rotate.X_AXIS);
            case 3 -> new Rotate(-90, Rotate.Z_AXIS);
            case 4 -> new Rotate(90, Rotate.Z_AXIS);
            case 5 -> new Rotate(-90, Rotate.X_AXIS);
            case 6 -> new Rotate(180, Rotate.X_AXIS);
            default -> throw new IllegalArgumentException("a die has no " + value);
        };
    }

    /** The Normal die: it is thrown over the middle of the board and ends on the table's front edge. */
    private final class Die {
        private final Group node = new Group(), cube = new Group();
        private final Translate at = new Translate();
        private final Rotate tumble = new Rotate(0, new javafx.geometry.Point3D(1, 0.35, 0.6)), slant = new Rotate(18, Rotate.Y_AXIS);
        private double done = ROLL_MS;

        Die() {
            cube.getChildren().addAll(cel("die_body", Color.web("#fffaf0")), inked("die_body", 0.035), view("die_pips", paint(Color.web("#b3203f"))));
            node.getChildren().add(cube);
            node.getTransforms().addAll(at, tumble, slant, new Scale(0.95, 0.95, 0.95));
            node.setVisible(false);
        }

        void hide() {
            node.setVisible(false);
            done = ROLL_MS;
        }

        void roll(int value) {
            cube.getTransforms().setAll(faceUp(value));
            node.setVisible(true);
            done = 0;
        }

        boolean tick(double ms) {
            if (done >= ROLL_MS) return false;
            done = Math.min(ROLL_MS, done + ms);
            double k = done / ROLL_MS, left = 1 - k;
            at.setX(3.2 * left * left);
            at.setZ(-half - 0.95 + 6 * left * left);
            at.setY(-0.36 - 3 * Math.abs(Math.cos(k * Math.PI * 2.5)) * left);
            tumble.setAngle(900 * left * left);
            return true;
        }
    }

    /** Runs something on the JavaFX thread. */
    static void later(Runnable r) { Platform.runLater(r); }
}
