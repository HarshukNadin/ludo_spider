package View;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
     */
    record Spot(int id, int number, java.awt.Color color, double x, double y, boolean movable) { }

    /** Camera angle down onto the board, in degrees. */
    private static final double PITCH = 63, FIELD = 26;
    private static final Color SILK = Color.web("#f3ead6"), GOLD = Color.web("#d9ae57"), WINE = Color.web("#4a1626"), WOOD = Color.web("#2a0d17");
    private static final double[][] HIPS = {{0.075, 0.165, 52}, {0.095, 0.125, 18}, {0.095, 0.08, -16}, {0.075, 0.035, -50}};
    /** The table is this much longer in front, where the die lies. */
    private static final double APRON = 1.3;
    private static final long JUMP_MS = 380, ROLL_MS = 800;

    private final Map<String, TriangleMesh> meshes = new HashMap<>();
    private final Map<String, PhongMaterial> materials = new HashMap<>();
    private final Map<Integer, WritableImage> numbers = new HashMap<>();
    private final Group board = new Group(), pieces = new Group();
    private final Map<Long, Node> marks = new HashMap<>();
    private final List<MeshView> glows = new ArrayList<>();
    private final List<Spider> spiders = new ArrayList<>();
    private final Die die;
    private final PerspectiveCamera camera = new PerspectiveCamera(true);
    private final Translate back = new Translate(0, 0, -30);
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
            boolean busy = die.tick(ms);
            for (Spider s : spiders) busy |= s.tick(ms);
            if (!busy) {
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
                "egg_silk", "dewdrop", "web_small", "web_large", "nest", "die_body", "die_pips"))
            meshes.put(m, ObjModel.load(m).mesh());
        die = new Die();
        PointLight sun = new PointLight(Color.web("#b3aea0"));
        sun.getTransforms().add(new Translate(-9, -20, -10));
        PointLight fill = new PointLight(Color.web("#383a40"));
        fill.getTransforms().add(new Translate(14, -12, 8));
        Group all = new Group(new AmbientLight(Color.web("#4c4a48")), sun, fill, board, die.node, pieces);
        scene = new SubScene(all, 600, 600, true, SceneAntialiasing.BALANCED);
        scene.setFill(Color.TRANSPARENT);
        camera.setFieldOfView(FIELD);
        camera.setNearClip(1);
        camera.setFarClip(200);
        camera.getTransforms().addAll(new Translate(0, 0, -0.45), new Rotate(-PITCH, Rotate.X_AXIS), back);
        scene.setCamera(camera);
        scene.widthProperty().addListener(o -> aim());
        scene.heightProperty().addListener(o -> aim());
        scene.setOnMouseClicked(e -> {
            int n = pickable(e);
            if (n > 0) onPick.accept(n);
        });
        scene.setOnMouseMoved(e -> scene.setCursor(pickable(e) > 0 ? Cursor.HAND : Cursor.DEFAULT));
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
        back.setZ(-distance(half + 0.7, scene.getWidth(), scene.getHeight()));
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
        for (double z : new double[] {-half - APRON, half + 0.4}) {
            // The corner as the camera sees it: how far up the picture, and how much nearer than the middle.
            double up = z * Math.sin(a), near = -z * Math.cos(a);
            need = Math.max(need, Math.max(Math.abs(up) / tall, half / wide) + near);
        }
        return need * 1.01;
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
        die.hide();

        double size = 2 * half + 1.0;
        javafx.scene.shape.Box table = new javafx.scene.shape.Box(size, 0.5, size + APRON);
        table.setTranslateY(0.42);
        table.setTranslateZ(-APRON / 2);
        table.setMaterial(paint(WINE, 0.35));
        javafx.scene.shape.Box edge = new javafx.scene.shape.Box(size + 0.35, 0.4, size + APRON + 0.35);
        edge.setTranslateY(0.6);
        edge.setTranslateZ(-APRON / 2);
        edge.setMaterial(paint(GOLD.interpolate(WOOD, 0.45), 0.5));
        MeshView web = view("web_large", paint(GOLD.interpolate(WINE, 0.35), 0.3));
        double fit = half * 1.36 / 12;
        web.getTransforms().addAll(new Translate(0, 0.15, 0), new Scale(fit, 1, fit));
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

        MeshView home = view("web_small", paint(GOLD, 0.6));
        home.getTransforms().addAll(new Translate(0, -0.01, 0), new Scale(3.6, 1.6, 3.6));
        board.getChildren().add(home);
        aim();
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
        if (c.mark == Mark.EGG || c.mark == Mark.DEW) marks.put(key(c.x, c.y), g);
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
        Cylinder yard = new Cylinder(2.1, 0.1, 48);
        yard.setMaterial(paint(fx(c.color).interpolate(SILK, 0.55), 0));
        yard.getTransforms().addAll(at, new Translate(0, 0.02, 0));
        MeshView nest = view("nest", paint(fx(c.color), 0.4));
        nest.getTransforms().add(at);
        MeshView glow = view("nest", paint(GOLD, 0.9));
        glow.getTransforms().addAll(at, new Translate(0, 0.06, 0), new Scale(1.15, 0.8, 1.15));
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
            spiders.get(s.id).go(worldX(s.x) + dx, worldZ(s.y) + dz, stepMs, now);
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

    private void wake() {
        if (running) return;
        running = true;
        clock.start();
    }

    private static long key(int x, int y) { return x * 10_000L + y; }

    private static double worldX(double cell) { return cell - 7.5; }

    private static double worldZ(double cell) { return 7.5 - cell; }

    private MeshView view(String mesh, PhongMaterial m) {
        MeshView v = new MeshView(meshes.get(mesh));
        v.setMaterial(m);
        return v;
    }

    private static Color fx(java.awt.Color c) { return Color.rgb(c.getRed(), c.getGreen(), c.getBlue()); }

    private PhongMaterial paint(Color c, double shine) {
        return materials.computeIfAbsent(c + " " + shine, k -> {
            PhongMaterial m = new PhongMaterial(c);
            m.setSpecularColor(Color.gray(shine * 0.75));
            m.setSpecularPower(28);
            return m;
        });
    }

    // ---------- a spider ----------

    private record Hop(double x, double z, double ms, boolean jump) { }

    /** One playing piece: it turns toward where it goes and walks on eight legs. */
    private final class Spider {
        private final int number;
        private final Group node = new Group(), body = new Group();
        private final Translate at = new Translate(), lift = new Translate();
        private final Rotate heading = new Rotate(180, Rotate.Y_AXIS);
        private final List<Rotate> swing = new ArrayList<>(), raise = new ArrayList<>();
        private final Cylinder ring = new Cylinder(0.47, 0.03, 32);
        private final Deque<Hop> way = new ArrayDeque<>();
        private Hop hop;
        private double fromX, fromZ, fromTurn, toTurn, done, stride, goalX, goalZ;
        private boolean movable;

        Spider(Spot s) {
            number = s.number;
            Color c = fx(s.color);
            PhongMaterial skin = paint(c, 0.8), leg = paint(c.interpolate(Color.BLACK, 0.06), 0.6);
            body.getChildren().addAll(view("spider_body", skin), view("spider_marking", paint(SILK, 0.3)),
                    view("spider_eyes", paint(Color.web("#140c12"), 1)));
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
                    body.getChildren().add(l);
                }
            }
            body.getTransforms().addAll(lift, heading, new Scale(1.3, 1.3, 1.3));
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
            movable = m;
            ring.setVisible(m);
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
                at.setX(x);
                at.setZ(z);
                rest();
                return;
            }
            boolean jump = far > 1.9;
            way.add(new Hop(x, z, jump ? JUMP_MS : Math.max(stepMs, 1), jump));
        }

        /** @return true while it still moves */
        boolean tick(double ms) {
            if (hop == null) {
                hop = way.poll();
                if (hop == null) return false;
                fromX = at.getX();
                fromZ = at.getZ();
                done = 0;
                fromTurn = heading.getAngle();
                double turn = Math.toDegrees(Math.atan2(hop.x - fromX, hop.z - fromZ));
                toTurn = fromTurn + Math.IEEEremainder(turn - fromTurn, 360);
            }
            done += ms * (way.size() > 2 ? 1.6 : 1);
            double k = Math.min(1, done / hop.ms);
            at.setX(fromX + (hop.x - fromX) * k);
            at.setZ(fromZ + (hop.z - fromZ) * k);
            heading.setAngle(fromTurn + (toTurn - fromTurn) * Math.min(1, k * 2));
            lift.setY(hop.jump ? -2.2 * 4 * k * (1 - k) : -0.02 * Math.abs(Math.sin(stride)));
            stride += ms * 0.03;
            for (int i = 0; i < swing.size(); i++) {
                double p = stride + ((i + i / 4) % 2 == 0 ? 0 : Math.PI);
                swing.get(i).setAngle((i < 4 ? -1 : 1) * 17 * Math.sin(p));
                raise.get(i).setAngle(hop.jump ? -14 : -16 * Math.max(0, Math.cos(p)));
            }
            if (k >= 1) {
                hop = null;
                if (way.isEmpty()) rest();
            }
            return true;
        }

        private void rest() {
            lift.setY(0);
            swing.forEach(r -> r.setAngle(0));
            raise.forEach(r -> r.setAngle(0));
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
