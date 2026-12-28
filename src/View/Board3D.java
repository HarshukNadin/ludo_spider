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
import javafx.scene.PointLight;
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
    private static final Color SILK = Color.web("#f3ead6"), GOLD = Color.web("#d9ae57"), WINE = Color.web("#4a1626"), WOOD = Color.web("#2a0d17");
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
    /** Where the candles stand in the cave, as STUMPS in tools/blender/cave.py: x, z and height. */
    private static final double[][] CANDLES = {{-9.4, 9.4, 0.9}, {-6.6, 10.6, 1.5}, {-4.0, 10.4, 0.6}};
    /** The small movements between the turns are drawn this often, and end when nobody has done anything for a while. */
    private static final double LIFE_MS = 33, SLEEP_MS = 120_000;

    private final Map<String, TriangleMesh> meshes = new HashMap<>();
    private final Map<String, PhongMaterial> materials = new HashMap<>();
    private final Map<Integer, WritableImage> numbers = new HashMap<>();
    private final Group board = new Group(), pieces = new Group();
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
            boolean busy = die.tick(ms) | queen.tick(ms) | view.tick(ms);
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
        for (String m : List.of("spider_body", "spider_marking", "spider_eyes", "leg_upper", "leg_lower", "tile", "egg_sac",
                "egg_silk", "dewdrop", "web_small", "web_large", "nest", "die_body", "die_pips",
                "queen_body", "queen_body_hair", "queen_eyes", "queen_crown", "queen_upper", "queen_upper_hair", "queen_lower",
                "queen_lower_hair", "cave", "ground", "candle", "flame"))
            meshes.put(m, ObjModel.load(m).mesh());
        still("leg_upper", HIPS, 0.17, 0, 0);
        still("leg_lower", HIPS, 0.17, 0.17, -0.13);
        for (String part : List.of("queen_upper", "queen_upper_hair")) still(part, Queen.LEGS, 0.22, 0, 0);
        for (String part : List.of("queen_lower", "queen_lower_hair")) still(part, Queen.LEGS, 0.22, 0.26, -0.215);
        die = new Die();
        queen = new Queen();
        PointLight sun = new PointLight(Color.web("#b3aea0"));
        sun.getTransforms().add(new Translate(-9, -20, -10));
        PointLight fill = new PointLight(Color.web("#383a40"));
        for (PointLight l : List.of(sun, fill)) l.getExclusionScope().addAll(life.flameGroup, life.motes);
        fill.getTransforms().add(new Translate(14, -12, 8));
        // Her own light, so the dark queen stands out from the dark room; it falls on nothing else.
        PointLight glow = new PointLight(Color.web("#b8a48e"));
        glow.getScope().add(queen.node);
        queen.follow(glow);
        life.light.getScope().addAll(board, pieces, die.node);
        // Flames and dust shine by themselves: only this light falls on them, and it shows their plain color.
        AmbientLight shine = new AmbientLight(Color.WHITE);
        shine.getScope().addAll(life.flameGroup, life.motes);
        AmbientLight dim = new AmbientLight(Color.web("#4c4a48"));
        dim.getScope().addAll(board, die.node, queen.node, pieces);
        Group all = new Group(glow, life.light, shine, life.flameGroup, life.motes, dim, sun, fill, board, die.node, queen.node, pieces);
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
        javafx.scene.shape.Box table = new javafx.scene.shape.Box(size, 0.9, size + APRON);
        table.setTranslateY(0.72);
        table.setTranslateZ(-APRON / 2);
        table.setMaterial(paint(WINE, 0.35));
        javafx.scene.shape.Box edge = new javafx.scene.shape.Box(size + 0.35, 0.3, size + APRON + 0.35);
        edge.setTranslateY(1.1);
        edge.setTranslateZ(-APRON / 2);
        edge.setMaterial(paint(GOLD.interpolate(WOOD, 0.45), 0.5));
        MeshView web = view("web_large", paint(GOLD.interpolate(WINE, 0.35), 0.3));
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
        try {
            ObjModel tile = ObjModel.load("tile");
            for (Map.Entry<java.awt.Color, List<double[]>> e : tiles.entrySet()) {
                MeshView v = new MeshView(tile.repeated(e.getValue()).mesh());
                v.setMaterial(paint(e.getKey().equals(java.awt.Color.WHITE) ? SILK : fx(e.getKey()), 0.15));
                board.getChildren().add(v);
            }
        } catch (IOException e) {
            throw new IllegalStateException(e);   // the constructor has loaded it already
        }
        for (Cell c : cells) if (c.mark != Mark.NONE) board.getChildren().add(mark(c));
        for (Castle c : castles) castle(c);

        // The queen's own web, tied to the back right corner of the table.
        MeshView lair = view("web_small", paint(GOLD.interpolate(WINE, 0.25), 0.4));
        lair.getTransforms().addAll(new Translate(half + Queen.OUT_X, 0.1, half + Queen.OUT_Z), new Rotate(22.5, Rotate.Y_AXIS), new Scale(9.5, 3.5, 9.5));
        board.getChildren().add(lair);

        MeshView home = view("web_small", paint(GOLD, 0.6));
        home.getTransforms().addAll(new Translate(0, -0.01, 0), new Scale(3.6, 1.6, 3.6));
        board.getChildren().add(home);
        cave();
        aim();
    }

    /** The rocks, a web hanging between two of them, and the candles. */
    private void cave() {
        double s = half / 7.5;
        MeshView rocks = view("cave", skin("cave"));
        rocks.getTransforms().add(new Scale(s, s, s));
        MeshView hanging = view("web_small", paint(GOLD.interpolate(WINE, 0.3), 0.5));
        hanging.getTransforms().addAll(new Scale(s, s, s), new Translate(-5.4, -2.6, 12.9), new Rotate(90, Rotate.X_AXIS), new Scale(7.5, 5, 7.5));
        MeshView ground = view("ground", skin("ground"));
        ground.getTransforms().add(new Scale(s, s, s));
        // What the table stands on.
        javafx.scene.shape.Box foot = new javafx.scene.shape.Box(1.6 * half, 2.4, 1.6 * half);
        foot.setTranslateY(2.3);
        foot.setMaterial(paint(WOOD, 0.1));
        board.getChildren().addAll(ground, foot, rocks, hanging);
        life.flames.clear();
        life.flameGroup.getChildren().clear();
        for (double[] c : CANDLES) {
            Translate at = new Translate(c[0] * s, -c[2] * s, c[1] * s);
            MeshView wax = view("candle", paint(SILK, 0.3)), flame = view("flame", life.fire);
            Scale size = new Scale(1.5, 1.5, 1.5);
            wax.getTransforms().addAll(at, new Scale(1.5, 1.5, 1.5));
            flame.getTransforms().addAll(at, new Translate(0, -1.3, 0), size);
            life.flames.add(size);
            board.getChildren().add(wax);
            life.flameGroup.getChildren().add(flame);
        }
        life.light.getTransforms().setAll(new Translate(-6.6 * s, -4 * s, 9 * s));
        life.motes.setScaleX(s);
        life.motes.setScaleZ(s);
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
            case WEB -> g.getChildren().add(view("web_small", paint(GOLD.interpolate(WINE, 0.35), 0.5)));
            case EGG -> g.getChildren().addAll(view("egg_sac", paint(fx(c.tint), 0.5)), view("egg_silk", paint(GOLD, 0.4)));
            case DEW -> g.getChildren().add(view("dewdrop", paint(fx(c.tint), 1)));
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
        v.setMaterial(paint(color, 0.1));
        v.getTransforms().add(new Rotate(turn, Rotate.Y_AXIS));
        return v;
    }

    private void castle(Castle c) {
        Translate at = new Translate(worldX(c.x), 0, worldZ(c.y));
        Cylinder yard = new Cylinder(2.1, 0.3, 48);
        yard.setMaterial(paint(fx(c.color).interpolate(SILK, 0.55), 0));
        yard.getTransforms().addAll(at, new Translate(0, 0.12, 0));
        MeshView nest = view("nest", paint(fx(c.color), 0.4));
        nest.getTransforms().addAll(at, new Scale(1, 1.5, 1));
        MeshView glow = view("nest", paint(GOLD, 0.9));
        glow.getTransforms().addAll(at, new Translate(0, 0.06, 0), new Scale(1.15, 1.2, 1.15));
        glow.setVisible(false);
        glow.setUserData(c.color);
        glows.add(glow);
        board.getChildren().addAll(yard, nest, glow);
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

    /**
     * Makes one model of the same part of all eight standing legs. A spider that stands still is drawn with
     * these, because every separate leg part costs time in every picture.
     */
    private void still(String part, double[][] hips, double height, double kneeX, double kneeY) throws IOException {
        List<Transform> places = new ArrayList<>();
        for (int side = -1; side <= 1; side += 2)
            for (double[] h : hips)
                places.add(new Translate(h[0] * side, -height, h[1])
                        .createConcatenation(new Rotate(-(side > 0 ? h[2] : 180 - h[2]), Rotate.Y_AXIS))
                        .createConcatenation(new Translate(kneeX, kneeY, 0)));
        meshes.put(part + "_still", ObjModel.load(part).posed(places).mesh());
    }

    private MeshView view(String mesh, PhongMaterial m) {
        MeshView v = new MeshView(meshes.get(mesh));
        v.setMaterial(m);
        return v;
    }

    private static Color fx(java.awt.Color c) { return Color.rgb(c.getRed(), c.getGreen(), c.getBlue()); }

    private PhongMaterial paint(Color c, double shine) {
        return materials.computeIfAbsent(c + " " + shine, k -> {
            PhongMaterial m = new PhongMaterial(c);
            m.setSpecularColor(Color.gray(Math.min(1, shine * 0.75)));
            m.setSpecularPower(28);
            return m;
        });
    }

    /** The skin of a part of the queen: its color and its bumps, both baked in Blender. */
    private static PhongMaterial skin(String part) {
        PhongMaterial m = new PhongMaterial(Color.WHITE);
        m.setDiffuseMap(new Image(Board3D.class.getResource("models/" + part + "_skin.png").toExternalForm()));
        m.setBumpMap(new Image(Board3D.class.getResource("models/" + part + "_bumps.png").toExternalForm()));
        m.setSpecularColor(Color.gray(0.42));
        m.setSpecularPower(22);
        return m;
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
            PhongMaterial skin = paint(c, 0.8), leg = paint(c.interpolate(Color.BLACK, 0.06), 0.6);
            body.getChildren().addAll(view("spider_body", skin), view("spider_marking", paint(SILK, 0.3)),
                    view("spider_eyes", paint(Color.web("#140c12"), 1)), legs, stillLegs);
            stillLegs.getChildren().addAll(view("leg_upper_still", leg), view("leg_lower_still", leg));
            for (int side = -1; side <= 1; side += 2) {
                for (double[] h : HIPS) {
                    Rotate yaw = new Rotate(-(side > 0 ? h[2] : 180 - h[2]), Rotate.Y_AXIS);
                    Rotate sweep = new Rotate(0, Rotate.Y_AXIS), up = new Rotate(0, Rotate.Z_AXIS);
                    MeshView lower = view("leg_lower", leg);
                    lower.getTransforms().add(new Translate(0.17, -0.13, 0));
                    Group l = new Group(view("leg_upper", leg), lower);
                    l.getTransforms().addAll(new Translate(h[0] * side, -0.17, h[1]), yaw, sweep, up);
                    swing.add(sweep);
                    raise.add(up);
                    legs.getChildren().add(l);
                }
            }
            body.getTransforms().addAll(lift, heading, new Translate(0, -0.25, 0), tumble, new Translate(0, 0.25, 0), new Scale(1.3, 1.3, 1.3));
            Cylinder shadow = new Cylinder(0.33, 0.004, 24);
            shadow.setMaterial(paint(Color.rgb(20, 5, 10, 0.32), 0));
            shadow.setTranslateY(-0.006);
            ring.setMaterial(paint(GOLD.brighter(), 1));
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
            label.getTransforms().addAll(new Translate(0, -0.62, 0.02), new Rotate(-PITCH, Rotate.X_AXIS),
                    new Scale(0.0082, 0.0082, 0.0082), new Translate(-w / 2, -h / 2, 0));
            node.getChildren().addAll(shadow, ring, body, label);
            node.getTransforms().add(at);
            node.setUserData(this);
            goalX = Double.NaN;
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
            PhongMaterial hair = paint(Color.web("#5a3028"), 0.25), up1 = skin("queen_upper"), low = skin("queen_lower");
            Group trunk = new Group(view("queen_body", skin("queen_body")), view("queen_body_hair", hair),
                    view("queen_eyes", paint(Color.web("#24060c"), 1.3)), view("queen_crown", paint(GOLD, 1.2)));
            trunk.getTransforms().add(breath);
            Group body = new Group(trunk, legs, stillLegs);
            Cylinder shade = new Cylinder(0.42, 0.002, 32);
            shade.setMaterial(paint(Color.rgb(10, 2, 6, 0.45), 0));
            shade.setTranslateY(-0.004);
            stillLegs.getChildren().addAll(view("queen_upper_still", up1), view("queen_upper_hair_still", hair),
                    view("queen_lower_still", low), view("queen_lower_hair_still", hair));
            for (int side = -1; side <= 1; side += 2) {
                for (double[] h : LEGS) {
                    Rotate sweep = new Rotate(0, Rotate.Y_AXIS), up = new Rotate(0, Rotate.Z_AXIS);
                    Group lower = new Group(view("queen_lower", low), view("queen_lower_hair", hair));
                    lower.getTransforms().add(new Translate(0.26, -0.215, 0));
                    Group l = new Group(view("queen_upper", up1), view("queen_upper_hair", hair), lower);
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

        /** Keeps a light above her, a little toward the players. */
        void follow(PointLight light) {
            light.translateXProperty().bind(at.xProperty().subtract(2));
            light.translateZProperty().bind(at.zProperty().subtract(5));
            light.setTranslateY(-9);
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

    // ---------- life between the turns ----------

    /** What moves when nobody plays: breathing, looking around, flames and dust in the candle light. */
    private final class Life {
        private final List<Scale> flames = new ArrayList<>(), pulses = new ArrayList<>();
        private final PhongMaterial fire = plain(Color.web("#ffd070"));
        private final PointLight light = new PointLight(Color.web("#ff9a4a"));
        private final Group motes = new Group(), flameGroup = new Group();
        private final Rotate drift = new Rotate(0, Rotate.Y_AXIS), counter = new Rotate(0, Rotate.Y_AXIS);
        private final Translate rise = new Translate(), sink = new Translate();
        private final Random random = new Random();
        private boolean on = true;
        private double quiet, now, waited, nextLook = 900, nextThreat = 9000;

        Life() {
            light.setLinearAttenuation(0.02);
            light.setQuadraticAttenuation(0.012);
            for (int i = 0; i < 2; i++) {
                MeshView v = new MeshView(dust());
                v.setMaterial(plain(Color.web("#d8ab5c")));
                v.getTransforms().addAll(i == 0 ? drift : counter, i == 0 ? rise : sink);
                motes.getChildren().add(v);
            }
            motes.setMouseTransparent(true);
        }

        private static PhongMaterial plain(Color c) {
            PhongMaterial m = new PhongMaterial(c);
            m.setSpecularColor(Color.BLACK);
            return m;
        }

        /** Specks of dust in one model: each is a tiny pyramid. */
        private TriangleMesh dust() {
            TriangleMesh m = new TriangleMesh();
            m.getTexCoords().setAll(0, 0);
            for (int i = 0; i < 22; i++) {
                double a = random.nextDouble() * 2 * Math.PI, far = 3 + 8 * random.nextDouble();
                float x = (float) (far * Math.cos(a)), y = (float) (-0.8 - 4 * random.nextDouble()), z = (float) (far * Math.sin(a)), s = 0.035f;
                m.getPoints().addAll(x, y - s, z, x - s, y + s, z - s, x + s, y + s, z - s, x, y + s, z + s);
                int p = 4 * i;
                m.getFaces().addAll(p, 0, p + 1, 0, p + 2, 0, p, 0, p + 2, 0, p + 3, 0, p, 0, p + 3, 0, p + 1, 0, p + 1, 0, p + 3, 0, p + 2, 0);
            }
            return m;
        }

        /** @return true while the board is alive, so the clock has to go on */
        boolean tick(double ms) {
            quiet += ms;
            if (!on || quiet > SLEEP_MS || !scene.isVisible()) return false;
            waited += ms;
            if (waited < LIFE_MS - 4) return true;
            now += waited;
            for (int i = 0; i < flames.size(); i++) {
                double f = Math.sin(now * 0.011 + 2 * i) * 0.12 + Math.sin(now * 0.027 + 5 * i) * 0.09;
                flames.get(i).setY(1.5 * (1 + f));
                flames.get(i).setX(1.5 * (1 - 0.5 * f));
            }
            light.setColor(Color.hsb(27, 0.70, 0.90 + 0.06 * Math.sin(now * 0.013) + 0.04 * Math.sin(now * 0.031)));
            for (int i = 0; i < pulses.size(); i++) {
                double p = 1 + 0.09 * Math.max(0, Math.sin(now * 0.003 + 1.7 * i));
                pulses.get(i).setX(p);
                pulses.get(i).setY(p);
                pulses.get(i).setZ(p);
            }
            drift.setAngle(now * 0.0021);
            counter.setAngle(-now * 0.0016);
            rise.setY(0.5 * Math.sin(now * 0.0004));
            sink.setY(0.5 * Math.cos(now * 0.0005));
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
            cube.getChildren().addAll(view("die_body", paint(Color.web("#fffaf0"), 0.6)), view("die_pips", paint(WINE, 0.4)));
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
