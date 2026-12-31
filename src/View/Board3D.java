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
import javafx.geometry.Point3D;
import javafx.scene.AmbientLight;
import javafx.scene.LightBase;
import javafx.scene.PointLight;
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
     * @param home    true if it reached the Final Home
     * @param walks   true if it only passes this square on its way
     */
    record Spot(int id, int number, java.awt.Color color, double x, double y, boolean movable, boolean castle, boolean home, boolean walks) {
        /** @return true if it stands on a square of the track, where others can stand too */
        boolean shares() { return !castle && !home && !walks; }
    }

    /** How big a spider in the Final Home is: up to 16 of them have to fit around the web in the middle. */
    static final double HOME_SIZE = 0.5;

    /** Camera angle down onto the board, in degrees. */
    private static final double PITCH = 47, FIELD = 32;
    private static final Color SILK = Color.web("#d8ccb0"), GOLD = Color.web("#d9a451"), INK = Color.web("#050406"), EMBER = Color.web("#ff9a3c"),
            STONE = Color.web("#0d0c0f"), SHADE = Color.rgb(0, 0, 0, 0.42);
    /** The legs' places and directions, front to back, for the small spiders and the queen, as in tools/blender/queen.py. */
    private static final double[][] LEGS = {{0.075, 0.185, 60}, {0.092, 0.135, 22}, {0.092, 0.075, -16}, {0.075, 0.025, -56}};
    /** How high the hips are, and where the knee is from there. */
    private static final double HIP = 0.22, KNEE_X = 0.26, KNEE_Y = -0.215;
    private static final double SMALL = 1.3;
    /** What the camera looks at: a little right of the middle, so the queen fits too. */
    private static final double LOOK_X = 0.7, LOOK_Z = 0.8;
    /** The table is this much longer in front, where the die lies. */
    private static final double APRON = 1.2;
    private static final long JUMP_MS = 460, ROLL_MS = 950, FLY_MS = 900;
    /** Everything stands still this long when the queen hits, so the eye can see the blow. */
    private static final double HIT_MS = 70;
    /** The queen has turned to the spider after TURN_MS, shoots after SHOOT_MS and hits after GRAB_MS; it is up after LIFTED_MS, and she lets go after THROW_MS. */
    private static final long TURN_MS = 260, SHOOT_MS = 380, LIFTED_MS = 1000, THROW_MS = 1540;
    /** The capture sound has its strike at this moment. */
    static final int GRAB_MS = 640;
    /** A thrown spider touches the ground at these times, after flying this high, with this part of its way left. */
    private static final double[] FLY_TIMES = {0.68, 0.89, 1}, FLY_HEIGHTS = {3.6, 0.55, 0.13}, FLY_LEFT = {0.13, 0.03, 0};
    /** The same for the die, with the turn it still has to make. */
    private static final double[] DIE_TIMES = {0.32, 0.69, 0.90, 1}, DIE_HEIGHTS = {3.4, 1.15, 0.32, 0.07}, DIE_LEFT = {0.44, 0.15, 0.035, 0};
    /** From the throw to the moment the spider hits the ground; the slam is heard then. */
    static final int SLAM_MS = (int) (FLY_MS * FLY_TIMES[0]);
    /** Where the stone lanterns stand, as in tools/blender/dark.py: x and z. */
    private static final double[][] LANTERNS = {{-12.2, 9.5}, {-12.6, -6}, {13, -5}};
    /** Black spiders that hang on their threads over the edge of the light: x, z, height and size. */
    private static final double[][] HANGING = {{-13.6, 13.2, 4.2, 2.6}, {16.4, 5.5, 3.2, 2.2}};
    /** The cold light comes from behind the board on the right, so shadows fall to the front and a little to the left. */
    private static final double CAST_X = -0.19, CAST_Z = -0.36;
    /** Mist in the dark around the board: x, height above the floor, z, width, height. */
    private static final double[][] MIST = {{-5, 1.6, 17, 22, 5}, {12, 1.6, 18, 16, 5}, {-15, 1.2, 4, 14, 3.4}, {16, 1.2, 1, 13, 3.4}};
    /** The floor is this far under the board. */
    private static final double FLOOR = 1.05;
    /** How high the threads begin on which the spiders come down. */
    private static final double SKY = 9;
    /** The small movements between the turns are drawn this often, and end when nobody has done anything for a while. */
    private static final double LIFE_MS = 16, SLEEP_MS = 120_000;

    private static final Map<String, java.lang.ref.WeakReference<Image>> PICTURES = new HashMap<>();
    private final Map<String, ObjModel> models = new HashMap<>();
    private final Map<String, TriangleMesh> meshes = new HashMap<>();
    private final Map<String, PhongMaterial> materials = new HashMap<>();
    private final Map<Integer, WritableImage> numbers = new HashMap<>();
    private final Map<Color, WritableImage> lights = new HashMap<>();
    private final WritableImage spiderShadow = Depth3D.spider(), dieShadow = Depth3D.block(), mistPicture = Depth3D.mist();
    private final Group board = new Group(), pieces = new Group();
    private final Burst burst = new Burst();
    private final Puffs puffs = new Puffs();
    private final Map<Long, Node> marks = new HashMap<>();
    private Map<Long, String> tips = Map.of();
    private final Hint hint;
    private final List<Node> glows = new ArrayList<>();
    private final List<Spider> spiders = new ArrayList<>();
    private final Dice dice;
    private final Queen queen;
    private final PerspectiveCamera camera = new PerspectiveCamera(true);
    private final Translate back = new Translate(0, 0, -30), look = new Translate(LOOK_X, 0, LOOK_Z);
    private final Rotate yaw = new Rotate(0, Rotate.Y_AXIS), pitch = new Rotate(-PITCH, Rotate.X_AXIS);
    private final View view = new View();
    private final Life life = new Life();
    private final SubScene scene;
    private final Drama drama;
    private double half = 7.5;
    private IntConsumer onPick = n -> { };
    private Runnable onDie = () -> { };
    private java.util.function.Consumer<java.awt.Color> onCastle = c -> { };
    /** What can be touched in the scene besides the spiders; made with the board. */
    private final List<Thing> things = new ArrayList<>();
    private final List<Castle> yards = new ArrayList<>();
    /** On the setup screen the board only shows what was chosen, and turns slowly. */
    private boolean preview;
    private double pressX, pressY;

    /** Something that answers to a click: where it is now, how big it is, and what it does. */
    private record Thing(java.util.function.Supplier<Point3D> at, double radius, Runnable touch) { }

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
            // What belongs to a move follows the speed of the game; the embers and the camera do not.
            double play = ms / Speed.current().factor();
            if (frozen > 0) {
                frozen -= play;
                burst.tick(play);
                drama.tick(ms);
                return;
            }
            boolean busy = drama.tick(ms) | puffs.tick(play) | dice.tick(play) | queen.tick(play) | view.tick(ms) | burst.tick(play);
            for (Spider s : spiders) busy |= s.tick(play);
            busy |= life.tick(ms) | queen.settle(ms);
            for (Spider s : spiders) busy |= s.settle(ms);
            if (!busy) {
                stop();
                running = false;
            }
        }
    };
    private boolean running;
    private double frozen;

    /**
     * Loads the models and builds the empty scene.
     *
     * @throws IOException if a model is missing or damaged
     */
    Board3D() throws IOException {
        for (String m : List.of("small_body", "small_upper", "small_lower", "queen_body", "queen_upper", "queen_lower", "props", "webs",
                "egg_sac", "egg_silk", "dewdrop", "web_small",
                "die_body", "die_inside", "boost_body", "boost_inside"))
            models.put(m, ObjModel.load(m));
        // A spider that stands still has all its legs in one mesh each, as every separate part costs time in every picture.
        for (String who : List.of("small", "queen")) {
            meshes.put(who + "_upper_still", models.get(who + "_upper").posed(hips(0, 0)).mesh());
            meshes.put(who + "_lower_still", models.get(who + "_lower").posed(hips(KNEE_X, KNEE_Y)).mesh());
        }
        dice = new Dice();
        queen = new Queen();
        // The light was worked out in Blender and is part of the pictures, so every color is drawn as it is.
        Group all = new Group(dice.daylight(), board, dice.node, queen.node, pieces, queen.silk, puffs.node, life.mist, life.embers, life.halos, burst.node, dice.air);
        scene = new SubScene(all, 600, 600, true, GameWindow.isFine() ? SceneAntialiasing.DISABLED : SceneAntialiasing.BALANCED);
        scene.setFill(Color.TRANSPARENT);
        drama = new Drama(scene);
        hint = new Hint(scene);
        camera.setFieldOfView(FIELD);
        camera.setNearClip(1);
        camera.setFarClip(200);
        camera.getTransforms().addAll(look, yaw, pitch, back);
        scene.setCamera(camera);
        scene.widthProperty().addListener(o -> aim());
        scene.heightProperty().addListener(o -> aim());
        scene.setOnMouseClicked(e -> {
            if (!e.isStillSincePress()) return;   // the end of a drag
            int n = pickable(e);
            if (n > 0) onPick.accept(n);
            else if (e.getClickCount() == 2) view.home();
            else touch(e);
        });
        scene.setOnMouseMoved(e -> {
            Point3D eye = eye(), way = way(e);
            boolean castle = preview && yardAt(Motion.meet(eye, way, 0)) != null;
            scene.setCursor(pickable(e) > 0 || castle || thingAt(eye, way) != null ? Cursor.HAND : Cursor.DEFAULT);
            view.lean(2 * e.getX() / scene.getWidth() - 1, 2 * e.getY() / scene.getHeight() - 1);
            life.mouse = Motion.meet(eye, way, 0);
            hint.show(tipAt(life.mouse), e.getX(), e.getY());
        });
        scene.setOnMousePressed(e -> {
            pressX = e.getX();
            pressY = e.getY();
        });
        // Dragging walks around the table, and the wheel comes closer.
        scene.setOnMouseDragged(e -> {
            if (!e.isStillSincePress()) scene.setCursor(Cursor.CLOSED_HAND);
            view.orbit(e.getX() - pressX, e.getY() - pressY);
            pressX = e.getX();
            pressY = e.getY();
        });
        scene.setOnMouseReleased(e -> scene.setCursor(Cursor.DEFAULT));
        scene.setOnScroll(e -> view.zoom(Math.exp(-0.0022 * e.getDeltaY()), Motion.meet(eye(), way(e.getX(), e.getY()), 0)));
        scene.setOnZoom(e -> view.zoom(1 / e.getZoomFactor(), Motion.meet(eye(), way(e.getX(), e.getY()), 0)));
        scene.setOnMouseExited(e -> {
            view.lean(0, 0);
            life.mouse = null;
            hint.show(null, 0, 0);
        });
        scene.visibleProperty().addListener(o -> { if (scene.isVisible()) wake(); });
    }

    SubScene scene() { return scene; }

    /** @return what is drawn flat over the scene */
    Node drama() { return drama.node(); }

    /** @return the text about the square under the mouse */
    Node hint() { return hint.node(); }

    /**
     * One step closer or farther, for the buttons and keys (EI-UI-12).
     *
     * @param step 1 closer, -1 farther, 0 back to the whole board
     */
    void zoom(int step) {
        if (step == 0) view.home();
        else view.zoom(step > 0 ? 0.78 : 1 / 0.78, null);
    }

    /** @param l gets the number of a glowing spider when it is clicked */
    void onPick(IntConsumer l) { onPick = l; }

    /** @param r runs when the die is clicked while it waits for a roll */
    void onDie(Runnable r) { onDie = r; }

    /** @param l gets the color of a castle that is clicked on the setup screen */
    void onCastle(java.util.function.Consumer<java.awt.Color> l) { onCastle = l; }

    private Point3D eye() { return camera.getLocalToSceneTransform().transform(0, 0, 0); }

    /** The direction from the camera to what is under the mouse. */
    private Point3D way(MouseEvent e) { return way(e.getX(), e.getY()); }

    private Point3D way(double x, double y) {
        return camera.getLocalToSceneTransform().deltaTransform(Motion.through(x, y, scene.getWidth(), scene.getHeight(), FIELD)).normalize();
    }

    private Thing thingAt(Point3D eye, Point3D way) {
        Thing best = null;
        double near = Double.MAX_VALUE;
        for (Thing t : things) {
            Point3D to = t.at.get().subtract(eye);
            double along = to.dotProduct(way);
            if (along < near && way.multiply(along).distance(to) < t.radius) {
                best = t;
                near = along;
            }
        }
        return best;
    }

    private Castle yardAt(Point3D p) {
        for (Castle c : yards) if (p != null && Math.hypot(worldX(c.x) - p.getX(), worldZ(c.y) - p.getZ()) < 2.4) return c;
        return null;
    }

    /** The scene answers: a spider hops, a lantern flares up, and the queen threatens. */
    private void touch(MouseEvent e) {
        wake();
        for (Node n = e.getPickResult().getIntersectedNode(); n != null; n = n.getParent()) {
            if (n.getUserData() instanceof Spider s) s.greet();
        }
        Point3D eye = eye(), way = way(e), table = Motion.meet(eye, way, 0);
        Castle c = preview ? yardAt(table) : null;
        if (c != null) {
            onCastle.accept(c.color);
            return;
        }
        Thing t = thingAt(eye, way);
        if (t != null) {
            t.touch.run();
            return;
        }
    }

    private static int pickable(MouseEvent e) {
        for (Node n = e.getPickResult().getIntersectedNode(); n != null; n = n.getParent())
            if (n.getUserData() instanceof Spider s) return s.movable ? s.number : 0;
        return 0;
    }

    /**
     * @param i    which of the spiders on one square, from 0
     * @param many how many spiders stand on it
     * @return how far it stands from the middle of the square, to the side and to the back, and its size
     */
    static double[] beside(int i, int many) {
        if (many <= 1) return new double[] {0, 0, 1};
        int across = (int) Math.ceil(Math.sqrt(many)), rows = (many + across - 1) / across, row = i / across;
        int inRow = Math.min(across, many - row * across);
        return new double[] {(i % across - (inRow - 1) / 2.0) / across, ((rows - 1) / 2.0 - row) / across, 1.16 / across};
    }

    /** The queen turns to one spider and threatens it, so everybody sees which one she means. */
    void pointAt(Model.PlayerColor color, int number) {
        later(() -> {
            for (Spider s : spiders)
                if (s.number == number && s.color.equals(Colors.of(color))) {
                    queen.watch(s);
                    s.greet();
                }
            wake();
        });
    }

    /** @param mood 0 for calm, up to 3 */
    void setMood(int mood) {
        later(() -> {
            if (mood > queen.mood) queen.threaten();
            queen.mood = mood;
            wake();
        });
    }

    /** @param t what each square does, by {@link #key}; shown when the mouse stays on it */
    void setTips(Map<Long, String> t) { tips = t; }

    /** @return what the square at this place of the table does, or null */
    private String tipAt(Point3D p) {
        return p == null ? null : tips.get(key((int) Math.floor(p.getX() - worldX(0)), (int) Math.floor(worldZ(0) - p.getZ())));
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
        tips = Map.of();
        hint.show(null, 0, 0);
        glows.clear();
        life.pulses.clear();
        yards.clear();
        yards.addAll(castles);
        things.clear();
        dice.begin(rings);
        for (Die d : dice.onTable()) things.add(new Thing(() -> new Point3D(d.at.getX(), -0.4, d.at.getZ()), 0.75, () -> { if (d.waits) onDie.run(); }));
        things.add(new Thing(() -> new Point3D(queen.at.getX(), -1.6, queen.at.getZ()), 2.1, () -> queen.threaten()));
        view.home();
        queen.sit();

        double size = 2 * half + 1.0;
        String level = List.of("easy", "medium", "hard").get(rings);
        Node place = place();
        Drawing still = new Drawing();
        still.flat(ObjModel.box(size, 1.1, size + APRON), STONE, new Translate(0, 0.56, -APRON / 2));
        still.flat(ObjModel.box(size + 0.05, 0.035, size + APRON + 0.05), GOLD.interpolate(STONE, 0.35), new Translate(0, 0.16, -APRON / 2));
        still.flat(ObjModel.box(size + 0.05, 0.015, size + APRON + 0.05), GOLD.interpolate(STONE, 0.6), new Translate(0, 0.26, -APRON / 2));
        Map<java.awt.Color, List<double[]>> tiles = new HashMap<>();
        for (Cell c : cells) {
            double[] at = {worldX(c.x + 0.5), worldZ(c.y + 0.5)};
            if (c.color != null) tiles.computeIfAbsent(c.color, k -> new ArrayList<>()).add(at);
            if (c.mark == Mark.WEB) still.flat(models.get("web_small"), GOLD, new Translate(at[0], -0.012, at[1]));
        }
        still.flat(models.get("web_small"), GOLD, new Translate(0, -0.016, 0), new Scale(3.1, 1, 3.1));
        ObjModel frame = frame(0.41, 0.035);
        for (Map.Entry<java.awt.Color, List<double[]>> e : tiles.entrySet()) still.flat(frame.repeated(e.getValue()), strong(e.getKey()));
        Group all = still.views(9000);
        all.setMouseTransparent(true);
        board.getChildren().addAll(place, lying(picture("board_" + level + ".jpg"), size, size + APRON, new Translate(0, 0, -APRON / 2)), all);
        // The squares with a color have light in them.
        for (Map.Entry<java.awt.Color, List<double[]>> e : tiles.entrySet()) {
            Color c = strong(e.getKey());
            MeshView v = new MeshView(ObjModel.box(0.8, 0.004, 0.8).repeated(e.getValue()).mesh());
            v.setMaterial(paint(veil(c, 0.34)));
            v.setTranslateY(-0.006);
            v.setMouseTransparent(true);
            board.getChildren().add(v);
        }
        for (Castle c : castles) castle(c);
        for (Cell c : cells) if (c.mark != Mark.NONE && c.mark != Mark.WEB) board.getChildren().add(mark(c));

        aim();
    }

    /** The colors of the squares are pale for the flat board; here they have to glow. */
    private static Color strong(java.awt.Color c) { return fx(c).deriveColor(0, 1.5, 1, 1); }

    /** A color to see through; the graphics card adds it to what is behind, so it has to be darker too. */
    private static Color veil(Color c, double much) { return Color.color(c.getRed() * much, c.getGreen() * much, c.getBlue() * much, much); }

    /** A thin square frame that lies on the board. */
    private static ObjModel frame(double r, double wide) {
        List<ObjModel> sides = new ArrayList<>();
        for (int side = -1; side <= 1; side += 2) {
            sides.add(ObjModel.box(2 * r + wide, 0.012, wide).posed(List.of(new Translate(0, -0.012, side * r))));
            sides.add(ObjModel.box(wide, 0.012, 2 * r - wide).posed(List.of(new Translate(side * r, -0.012, 0))));
        }
        return ObjModel.join(sides);
    }

    /** The dark hall around the board: the floor, pillars and lanterns, the webs between them, and what hangs there. */
    private Node place() {
        double s = half / 7.5;
        Scale big = new Scale(s, s, s);
        Group g = new Group(lying(picture("floor.jpg"), 68 * s, 68 * s, new Translate(0, FLOOR * s, 0)));
        MeshView props = view("props", skin("props_skin")), webs = view("webs", paint(veil(SILK, 0.34)));
        props.getTransforms().add(big);
        webs.getTransforms().add(big);
        webs.setCullFace(CullFace.NONE);
        g.getChildren().addAll(props, webs);
        life.swings.clear();
        life.halos.getChildren().clear();
        life.mist.getChildren().clear();
        life.drifts.clear();
        for (double[] m : MIST) {
            ImageView v = new ImageView(mistPicture);
            Translate drift = new Translate();
            v.getTransforms().addAll(big, new Translate(m[0], FLOOR - m[1], m[2]), drift, new Rotate(-PITCH, Rotate.X_AXIS),
                    new Scale(m[3] / mistPicture.getWidth(), m[4] / mistPicture.getHeight(), 1), new Translate(-mistPicture.getWidth() / 2, -mistPicture.getHeight() / 2, 0));
            life.mist.getChildren().add(v);
            life.drifts.add(drift);
        }
        for (double[] l : LANTERNS) {
            double x = l[0] * s, z = l[1] * s;
            life.halos.getChildren().add(halo(x, -1.48 * s, z, 6.5 * s));
            int lamp = life.halos.getChildren().size() - 1;
            things.add(new Thing(() -> new Point3D(x, -1.3 * s, z), 1.1 * s, () -> life.lit[lamp] = 1));
        }
        for (double[] h : HANGING) {
            javafx.scene.shape.Box thread = new javafx.scene.shape.Box(0.012, 6, 0.012);
            thread.setTranslateY(-3.2);
            thread.setMaterial(paint(SILK));
            Group legs = new Group(view("small_body", paint(INK)), view("small_upper_still", paint(INK)), view("small_lower_still", paint(INK)));
            legs.getTransforms().add(new Rotate(180, Rotate.X_AXIS));
            Rotate swing = new Rotate(0, 0, -6.2, 0, Rotate.Z_AXIS);
            Group one = new Group(thread, legs);
            one.getTransforms().addAll(big, new Translate(h[0], -h[2], h[1]), new Scale(h[3], h[3], h[3]), swing);
            life.swings.add(swing);
            g.getChildren().add(one);
        }
        life.scatter(s);
        g.setMouseTransparent(true);
        return g;
    }

    /** The pictures are the biggest things in memory, so a board that is built again uses the ones that are there. */
    private static Image picture(String file) {
        synchronized (PICTURES) {
            java.lang.ref.WeakReference<Image> known = PICTURES.get(file);
            Image im = known == null ? null : known.get();
            if (im == null) {
                im = new Image(Board3D.class.getResource("models/" + file).toExternalForm());
                PICTURES.put(file, new java.lang.ref.WeakReference<>(im));
            }
            return im;
        }
    }

    /** A picture that lies flat; its upper edge is at the back. */
    private static Node lying(Image im, double wide, double deep, Transform... place) {
        ImageView v = new ImageView(im);
        v.getTransforms().addAll(place);
        v.getTransforms().addAll(new Rotate(-90, Rotate.X_AXIS), new Scale(wide / im.getWidth(), deep / im.getHeight(), 1), new Translate(-im.getWidth() / 2, -im.getHeight() / 2, 0));
        v.setMouseTransparent(true);
        return v;
    }

    /** The glow around a lantern: a picture that looks at the camera. */
    private Node halo(double x, double y, double z, double size) {
        ImageView v = new ImageView(light(EMBER));
        v.getTransforms().addAll(new Translate(x, y, z), new Rotate(-PITCH, Rotate.X_AXIS), new Scale(size / 32, size / 32, size / 32),
                new Translate(-32, -32, -40));
        v.setMouseTransparent(true);
        return new Group(v);
    }

    /** A soft round light in this color. */
    private WritableImage light(Color c) {
        return lights.computeIfAbsent(c, k -> {
            WritableImage im = new WritableImage(64, 64);
            for (int y = 0; y < 64; y++)
                for (int x = 0; x < 64; x++) {
                    double left = Math.max(0, 1 - Math.hypot(x - 31.5, y - 31.5) / 32);
                    im.getPixelWriter().setColor(x, y, Color.color(c.getRed(), c.getGreen(), c.getBlue(), 0.6 * left * left));
                }
            return im;
        });
    }

    private Node mark(Cell c) {
        Group g = new Group();
        switch (c.mark) {
            case EGG -> g.getChildren().addAll(lying(light(fx(c.tint)), 1.7, 1.7, new Translate(0, -0.016, 0)),
                    new Drawing().cel(models.get("egg_sac"), fx(c.tint)).flat(models.get("egg_silk"), SILK).view());
            case DEW -> g.getChildren().addAll(lying(light(fx(c.tint)), 1.7, 1.7, new Translate(0, -0.016, 0)), new Drawing().cel(models.get("dewdrop"), fx(c.tint)).view());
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
        Color light = fx(c.color).interpolate(Color.WHITE, 0.25);
        MeshView edge = new Drawing().flat(frame(1.88, 0.07), light).view();
        Group glow = new Group(lying(light(light), 7.4, 7.4, new Translate(0, -0.012, 0)), edge);
        glow.getTransforms().add(at);
        glow.setMouseTransparent(true);
        glow.setVisible(false);
        glow.setUserData(c.color);
        glows.add(glow);
        board.getChildren().add(glow);
    }

    /**
     * Sends the spiders to their places.
     *
     * @param spots  every spider of the game, always in the same order
     * @param active the color of the player whose turn it is, or null; that castle lights up
     * @param stepMs how long a spider takes for one square
     * @param now    true to put them there at once
     */
    void show(List<Spot> spots, java.awt.Color active, int stepMs, boolean now) {
        for (Node g : glows) g.setVisible(g.getUserData().equals(active));
        if (spots.stream().anyMatch(Spot::walks)) dice.hurry();
        Map<Long, Integer> all = new HashMap<>(), here = new HashMap<>();
        for (Spot s : spots) if (s.shares()) all.merge(key((int) Math.floor(s.x), (int) Math.floor(s.y)), 1, Integer::sum);
        for (Spot s : spots) {
            if (s.id >= spiders.size()) {
                Spider made = new Spider(s);
                spiders.add(made);
                pieces.getChildren().add(made.node);
            }
            // Spiders that share a square stand next to each other and get smaller, so each one can be seen.
            long square = key((int) Math.floor(s.x), (int) Math.floor(s.y));
            int many = s.shares() ? all.get(square) : 1, before = s.shares() ? here.merge(square, 1, Integer::sum) - 1 : 0;
            double[] aside = beside(before, many);
            Spider spider = spiders.get(s.id);
            // A spider that goes back to its castle was captured: the queen throws it there.
            if (s.castle && !spider.castle && !now) queen.capture(spider);
            spider.castle = s.castle;
            spider.setHome(s.home);
            spider.setSize(s.home ? HOME_SIZE : aside[2]);
            spider.go(worldX(s.x) + aside[0], worldZ(s.y) + aside[1], stepMs, now);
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
     * Throws the dice over the board; they show their values in the air and then lie down in front of it.
     *
     * @param value 1 to 6
     * @param times the Boost or UltraBoost die, which only lies there on Medium and Hard
     */
    void roll(int value, int times) {
        dice.roll(value, times);
        wake();
    }

    void lightCastle(java.awt.Color active) {
        for (Node g : glows) g.setVisible(g.getUserData().equals(active));
        wake();
    }

    void sayStarter(String name, java.awt.Color color) {
        lightCastle(color);
        drama.say(name + " starts!", fx(color), 1250);
        view.shake(0.4);
        wake();
    }

    /** @param awake false while the game is paused: then nothing on the board moves by itself */
    void setWaiting(boolean waits) {
        dice.wait(waits);
        wake();
    }

    /**
     * Shows only the spiders of these colors; one that was not there yet comes down on its thread.
     *
     * @param colors the colors that were chosen, or null for everyone, in a game
     */
    void showOnly(java.util.Set<java.awt.Color> colors) {
        preview = colors != null;
        int late = 0;
        for (Spider s : spiders) {
            boolean here = colors == null || colors.contains(s.color);
            if (here && !s.here) s.arrive(60 * late++);
            s.here = here;
            s.node.setVisible(here);
        }
        wake();
    }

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

    static long key(int x, int y) { return x * 10_000L + y; }

    private static double worldX(double cell) { return cell - 7.5; }

    private static double worldZ(double cell) { return 7.5 - cell; }

    /** Where the same part of all eight legs is while a spider stands still. */
    private static List<Transform> hips(double kneeX, double kneeY) {
        List<Transform> places = new ArrayList<>();
        for (int side = -1; side <= 1; side += 2)
            for (double[] h : LEGS)
                places.add(new Translate(h[0] * side, -HIP, h[1])
                        .createConcatenation(new Rotate(-(side > 0 ? h[2] : 180 - h[2]), Rotate.Y_AXIS))
                        .createConcatenation(new Translate(kneeX, kneeY, 0)));
        return places;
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

    /** The colors and the light of a model, baked in Blender. */
    private PhongMaterial skin(String file) {
        return materials.computeIfAbsent("skin " + file, k -> {
            PhongMaterial m = new PhongMaterial(Color.WHITE);
            m.setDiffuseMap(picture(file + ".png"));
            m.setSpecularColor(Color.BLACK);
            return m;
        });
    }

    /** @return the color's name in the names of the pictures */
    private static String nameOf(java.awt.Color c) {
        for (Model.PlayerColor p : Model.PlayerColor.values()) if (Colors.of(p).equals(c)) return p.name().toLowerCase(java.util.Locale.ROOT);
        return "red";
    }

    // ---------- a spider ----------

    private record Hop(double x, double z, double ms, boolean jump, boolean thrown) { }

    /** How long a spider or the queen takes from one pose to the next. */
    private static final double SOFT_MS = 170;

    /** @return a copy that is drawn; it follows the angle of the pose softly */
    private static Rotate drawn(Rotate pose, Motion.Blend blend) {
        Rotate shown = new Rotate(pose.getAngle(), pose.getAxis());
        blend.add(pose.angleProperty(), shown.angleProperty());
        return shown;
    }

    private static Scale drawn(Scale pose, Motion.Blend blend) {
        Scale shown = new Scale(1, 1, 1);
        blend.add(pose.xProperty(), shown.xProperty());
        blend.add(pose.yProperty(), shown.yProperty());
        blend.add(pose.zProperty(), shown.zProperty());
        return shown;
    }

    /** One playing piece: it turns toward where it goes and walks on eight legs. */
    private final class Spider {
        private final int number;
        private final Group node = new Group(), body = new Group();
        private final Translate at = new Translate(), lift = new Translate();
        private final Rotate heading = new Rotate(180, Rotate.Y_AXIS), tumble = new Rotate(0, Rotate.X_AXIS);
        private final List<Rotate> swing = new ArrayList<>(), raise = new ArrayList<>(), knees = new ArrayList<>();
        /** The body gets flat and wide or long and thin, leans forward, and leans to its side. */
        private final Scale shape = new Scale(1, 1, 1);
        private final Rotate lean = new Rotate(0, Rotate.X_AXIS), roll = new Rotate(0, Rotate.Z_AXIS);
        private final Motion.Spring bounce = new Motion.Spring(4.2, 0.26), nod = new Motion.Spring(3.2, 0.3);
        /** What is drawn: the pose above, but with a soft way from one pose to the next. */
        private final Motion.Blend blend = new Motion.Blend();
        private final Translate liftNow = new Translate();
        private boolean onLegs;
        private final Cylinder shadow = new Cylinder(0.33, 0.004, 24);
        private final Translate thrown = new Translate(CAST_X, -0.036, CAST_Z);
        private final Scale thrownSize = new Scale(1, 1, 1);
        private int habit;
        private final Group legs = new Group(), stillLegs = new Group();
        private final Cylinder ring = new Cylinder(0.47, 0.03, 32);
        private final Deque<Hop> way = new ArrayDeque<>();
        private Hop hop;
        private double fromX, fromZ, fromTurn, toTurn, done, stride, goalX, goalZ;
        private boolean movable, castle, home, arriving;
        private final Scale size = new Scale(1, 1, 1);
        private ImageView label;
        /** The small movement it makes while it waits: how long it has lasted, or -1. */
        private double mood = -1, moodTurn, moodFrom;
        /** Waits for the queen; what comes after is kept in the way. When she has it, it is carried, and it is thrown from this height. */
        private boolean held, carried;
        private double fallFrom;
        /** How long it has waited for more squares, how fast it goes, and whether this square begins or ends the walk. */
        private double gathered, pace = 1;
        private boolean slowStart, slowEnd;

        private final java.awt.Color color;
        /** It is on the board, and not only made: on the setup screen most are not. */
        private boolean here;
        /** While it comes down on its thread: the time since then, below 0 while it waits for its turn; NaN when it is down. */
        private double down = Double.NaN;
        private final javafx.scene.shape.Box thread = new javafx.scene.shape.Box(0.03, SKY, 0.03);

        Spider(Spot s) {
            number = s.number;
            color = s.color;
            thread.setMaterial(paint(SILK));
            thread.setVisible(false);
            thread.translateYProperty().bind(liftNow.yProperty().subtract(SKY / 2 + 0.55));
            castle = s.castle;
            String name = nameOf(s.color);
            PhongMaterial trunk = skin("small_body_" + name), up = skin("small_upper_" + name), low = skin("small_lower_" + name);
            body.getChildren().addAll(view("small_body", trunk), legs, stillLegs);
            stillLegs.getChildren().addAll(view("small_upper_still", up), view("small_lower_still", low));
            legs(legs, "small", up, low, swing, raise, knees, blend);
            legs.setVisible(false);
            blend.add(lift.yProperty(), liftNow.yProperty());
            body.getTransforms().addAll(liftNow, drawn(heading, blend), drawn(roll, blend), drawn(lean, blend), drawn(shape, blend), new Translate(0, -0.25, 0), tumble, new Translate(0, 0.25, 0), new Scale(SMALL, SMALL, SMALL));
            shadow.setMaterial(paint(SHADE));
            shadow.setTranslateY(-0.033);   // above the floor of a castle
            ring.setMaterial(paint(GOLD.brighter()));
            ring.setTranslateY(-0.01);
            ring.setVisible(false);
            boolean letters = Settings.MARKS.isOn();
            Text t = new Text(letters ? name.substring(0, 1).toUpperCase(java.util.Locale.ROOT) + number : String.valueOf(number));
            t.setFont(Font.font("System", FontWeight.BLACK, 48));
            t.setFill(Color.WHITE);
            t.setStroke(Color.web("#2a0d17"));
            t.setStrokeWidth(5);
            t.setStrokeType(javafx.scene.shape.StrokeType.OUTSIDE);
            // Letters this small are not drawn in a 3D scene, so the number is a picture of a big one.
            SnapshotParameters clear = new SnapshotParameters();
            clear.setFill(Color.TRANSPARENT);
            label = new ImageView(numbers.computeIfAbsent(letters ? t.getText().hashCode() : number, n -> t.snapshot(clear, null)));
            double w = label.getImage().getWidth(), h = label.getImage().getHeight();
            label.getTransforms().addAll(new Translate(0, -0.80, 0.34), new Rotate(-PITCH, Rotate.X_AXIS),
                    new Scale(0.0068, 0.0068, 0.0068), new Translate(-w / 2, -h / 2, 0));
            label.translateYProperty().bind(liftNow.yProperty());   // or a hop would hide the number
            node.getChildren().addAll(shadow, lying(spiderShadow, 1.5, 1.7, thrown, thrownSize), ring, body, thread, label);
            node.getTransforms().addAll(at, drawn(size, blend));
            node.setUserData(this);
            goalX = Double.NaN;
        }

        void setMovable(boolean m) {
            if (movable && !m && isWaiting()) rest();
            if (m && !movable) blend.cut(SOFT_MS);
            movable = m;
            ring.setVisible(m);
        }

        private void celebrate() {
            arriving = false;
            boolean all = spiders.stream().filter(s -> s.color.equals(color)).allMatch(s -> s.home && !s.arriving);
            Sound.play(Sound.Effect.HOME);
            drama.say(all ? "WINNER!" : "HOME!", fx(color), all ? 1700 : 850);
            view.glance(at.getX(), at.getZ());
            burst.glow(at.getX(), at.getZ());
            life.storm(all ? 2.2 : 1);
            // Its brothers and sisters that are home already jump too.
            for (Spider s : spiders) if (s.home && s.color.equals(color)) s.greet();
        }

        /** In the Final Home its number is not needed any more. */
        private void setHome(boolean h) {
            if (home == h) return;
            home = h;
            label.setVisible(!h);
            if (h && !Double.isNaN(goalX)) arriving = true;
        }

        private void setSize(double big) {
            if (size.getX() == big) return;
            size.setX(big);
            size.setY(big);
            size.setZ(big);
            blend.cut(SOFT_MS);
        }

        private boolean isWaiting() { return hop == null && way.isEmpty() && !held && Double.isNaN(down); }

        void arrive(double wait) {
            down = -wait;
            lift.setY(-SKY);
            thread.setVisible(true);
            blend.jump();
        }

        /** It slides down its thread, slower toward the end, with its legs spread, and lets go. */
        private void descend(double ms) {
            down += ms;
            double k = Math.max(0, Math.min(1, down / 900));
            lift.setY(-SKY * Math.pow(1 - k, 2.4));
            heading.setAngle(180 + 200 * (1 - k) * (1 - k));
            hang(1 - 0.6 * k);
            shadow(-lift.getY());
            if (k < 1) return;
            down = Double.NaN;
            thread.setVisible(false);
            rest();
            bounce.push(0.35);
        }

        /** A click on it: it threatens. */
        void greet() {
            if (!isWaiting() || movable) return;
            mood = 0;
            moodFrom = heading.getAngle();
            habit = 3;
            blend.cut(SOFT_MS);
        }

        /** It turns to the mouse when that comes near. */
        void notice(Point3D p) {
            double turn = Math.IEEEremainder(Math.toDegrees(Math.atan2(p.getX() - at.getX(), p.getZ() - at.getZ())) - heading.getAngle(), 360);
            if (!isWaiting() || movable || mood >= 0 || Math.abs(turn) < 14) return;
            fidget(Math.max(-80, Math.min(80, turn)));
            habit = 0;
        }

        /** Looks around once, if it has nothing else to do. */
        void fidget(double turn) {
            if (!isWaiting() || movable || mood >= 0) return;
            mood = 0;
            moodTurn = turn;
            moodFrom = heading.getAngle();
            habit = (int) (3 * Math.random());
            blend.cut(SOFT_MS);
        }

        /** The small movements between the turns: all breathe, one that can be chosen threatens, others look around, feel with a leg or stretch. */
        void live(double ms, double now) {
            if (!isWaiting()) return;
            double breath = 0.022 * Math.sin(now * 0.0032 + 1.9 * number + at.getX());
            if (movable) menace(Motion.cycle(now / 1500 + 0.23 * number));
            else if (mood >= 0) habit(ms);
            else form(breath);
        }

        /** It rears up with its front legs high, trembles, and comes down again. */
        private void menace(double k) {
            double up = Motion.soft(k / 0.3) - Motion.soft((k - 0.72) / 0.2), shiver = Math.sin(k * 95) * up;
            hang(0);
            form(0.05 * up);
            lean.setAngle(-17 * up);
            for (int side = 0; side < 2; side++) {
                int front = 4 * side;
                raise.get(front).setAngle(-50 * up + 2 * shiver);
                knees.get(front).setAngle(-12 * up);
                swing.get(front).setAngle((side == 0 ? 1 : -1) * 8 * up);
                raise.get(front + 1).setAngle(-15 * up - shiver);
                for (int i = 2; i < 4; i++) raise.get(front + i).setAngle(9 * up);
            }
            ring.setScaleX(1 + 0.10 * up);
            ring.setScaleZ(1 + 0.10 * up);
        }

        private void habit(double ms) {
            mood += ms;
            double k = Math.min(1, mood / (habit == 0 ? 1300 : 1100));
            if (habit == 0) {
                // It looks to a side, waits, and looks back, a little faster than a machine would.
                double out = Motion.soft(k / 0.22) - Motion.soft((k - 0.74) / 0.22);
                stride += ms * 0.0042;
                step(k < 0.24 || k > 0.74 && k < 0.97 ? 0.55 : 0, Math.signum(moodTurn), true);
                heading.setAngle(moodFrom + moodTurn * out);
                form(0);
            } else if (habit == 1) {
                // It feels the air with a front leg.
                double up = Math.min(1, 5 * Math.min(k, 1 - k));
                int front = moodTurn > 0 ? 4 : 0;
                hang(0);
                raise.get(front).setAngle(-52 * up);
                knees.get(front).setAngle(up * (-14 + 26 * Math.sin(k * 32)));
                roll.setAngle((front == 0 ? -5 : 5) * up);
                form(0);
            } else if (habit == 3) {
                menace(k);
            } else {
                // It stretches: down, up on its toes, and back.
                double wave = Math.sin(2 * Math.PI * k) * (1 - 0.3 * k);
                form(0.15 * wave);
                hang(Math.max(0, -wave) * 0.35);
            }
            if (k >= 1) rest();
        }

        /** @param flat above 0 the body is flat and wide, below 0 long and thin; it always keeps its size */
        private void form(double flat) {
            double q = Math.max(-0.4, Math.min(0.45, flat + bounce.get()));
            shape.setY(1 - q);
            shape.setX(1 + 0.5 * q);
            shape.setZ(1 + 0.5 * q);
        }

        /** Under the spider it is darkest. The cold light throws a second shadow, which moves away while the spider is above the board. */
        private void shadow(double height) {
            double size = 1 / (1 + 0.45 * height);
            shadow.setScaleX(size);
            shadow.setScaleZ(size);
            thrown.setX(CAST_X * (1 + 2.2 * height));
            thrown.setZ(CAST_Z * (1 + 2.2 * height));
            thrownSize.setX(1 / (1 + 0.12 * height));
            thrownSize.setY(1 / (1 + 0.12 * height));
        }

        /** In the air the feet hang down under the body. */
        private void hang(double much) {
            show(true);
            for (int i = 0; i < swing.size(); i++) {
                swing.get(i).setAngle(0);
                raise.get(i).setAngle(16 * much);
                knees.get(i).setAngle(20 * much);
            }
        }

        private void show(boolean walking) { onLegs = walking; }

        /** Draws the pose of this moment. @return true while it still goes over to it */
        boolean settle(double ms) {
            blend.tick(ms);
            // The joined legs only fit the resting pose.
            boolean moving = onLegs || blend.isBusy();
            legs.setVisible(moving);
            stillLegs.setVisible(!moving);
            return blend.isBusy();
        }

        /**
         * Moves the eight legs, four at a time, each a little after the one behind it.
         *
         * @param size how long the steps are
         * @param way  1 forward; for a turn, the side it turns to
         * @param turn true if it turns on its place: then the legs of both sides go around the same way
         */
        private void step(double size, double way, boolean turn) {
            show(true);
            for (int i = 0; i < swing.size(); i++) {
                double p = Motion.cycle(stride + ((i + i / 4) % 2 == 0 ? 0 : 0.5) + 0.05 * (i % 4)), up = Motion.lift(p) * Math.min(1, size * 1.5);
                swing.get(i).setAngle((turn || i < 4 ? way : -way) * 22 * size * Motion.reach(p));
                raise.get(i).setAngle(-24 * up);
                knees.get(i).setAngle(15 * up);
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
                carried = false;
                tumble.setAngle(0);
                bounce.stop();
                nod.stop();
                arriving = false;
                at.setX(x);
                at.setZ(z);
                rest();
                blend.jump();
                return;
            }
            boolean jump = far > 1.9;
            if (held && way.isEmpty()) way.add(new Hop(x, z, FLY_MS, true, true));
            else way.add(new Hop(x, z, jump ? JUMP_MS : Math.max(stepMs, 1), jump, false));
        }

        /** @return true while it still moves */
        boolean tick(double ms) {
            boolean swings = bounce.tick(ms) | nod.tick(ms);
            if (!Double.isNaN(down)) {
                descend(ms);
                return true;
            }
            if (hop == null) {
                if (held) {
                    if (carried) struggle(ms, 1);
                    else cower(ms);
                    return true;
                }
                if (way.isEmpty()) {
                    if (swings) form(0);
                    if (swings) lean.setAngle(40 * nod.get());
                    return swings;
                }
                // The squares of a walk come one by one, not quite evenly. It waits for the second one before it
                // goes, so there is always one in reserve and it never stops on the way.
                Hop first = way.peek();
                gathered += ms;
                if (!first.jump && way.size() < 2 && gathered < 1.3 * first.ms) return true;
                gathered = 0;
                pace = 1;
                done = 0;
                blend.cut(first.thrown ? 0 : SOFT_MS);
                next(true);
                if (hop.thrown) bounce.push(-0.5);
            }
            // With many squares in reserve it hurries, but it never changes its speed at once.
            pace += ((way.size() > 2 && !hop.jump ? 1.5 : 1) - pace) * Math.min(1, ms / 150);
            done += ms * pace;
            while (done >= hop.ms && !hop.jump && !way.isEmpty() && !way.peek().jump) {
                // The time that is left over belongs to the next square.
                done -= hop.ms;
                place(1);
                sound();
                next(false);
            }
            double k = Math.min(1, done / hop.ms);
            if (hop.thrown) fly(k);
            else if (hop.jump) jump(k);
            else walk(k, ms);
            if (k >= 1) {
                boolean walked = !hop.jump;
                if (walked) sound();
                hop = null;
                if (castle || home) heading.setAngle(heading.getAngle() + Math.IEEEremainder(180 - heading.getAngle(), 360));
                if (way.isEmpty()) {
                    rest();
                    if (arriving) celebrate();
                    // It stops with its weight still going forward.
                    bounce.push(walked ? 0.13 : 0.26);
                    nod.push(walked ? 0.30 : 0.12);
                }
            }
            return true;
        }

        private void sound() { Sound.step(at.getX() / (half + 1), 0.5 + at.getZ() / (2 * half + 2)); }

        /** Takes the next square. @param stands true if it stood before */
        private void next(boolean stands) {
            Hop h = way.poll();
            slowStart = stands && !h.jump;
            slowEnd = !h.jump && way.isEmpty();
            hop = slowStart || slowEnd ? new Hop(h.x, h.z, h.ms * Motion.GENTLE, false, h.thrown) : h;
            fromX = at.getX();
            fromZ = at.getZ();
            mood = -1;
            if (h.jump && !h.thrown) Sound.play(Sound.Effect.LEAP);
            queen.watch(this);
            if (!h.thrown) view.accompany(h.x, h.z);
            fromTurn = heading.getAngle();
            double turn = Math.toDegrees(Math.atan2(hop.x - fromX, hop.z - fromZ));
            toTurn = fromTurn + Math.IEEEremainder(turn - fromTurn, 360);
        }

        /** One square: the feet stand still on the board while the body goes over them. */
        private void walk(double k, double ms) {
            double turn = toTurn - fromTurn, wasX = at.getX(), wasZ = at.getZ();
            place(slowStart && slowEnd ? Motion.soft(k) : slowStart ? Motion.start(k) : slowEnd ? 1 - Motion.start(1 - k) : k);
            double way = Math.hypot(at.getX() - wasX, at.getZ() - wasZ);
            heading.setAngle(fromTurn + turn * Motion.soft(k / 0.7));
            stride += Math.min(0.2, 0.62 * way);
            step(1, 1, false);
            lift.setY(-0.05 * Math.abs(Math.sin(2 * Math.PI * stride)));
            lean.setAngle(lean.getAngle() + (7 - lean.getAngle()) * Math.min(1, ms / 60));
            roll.setAngle(4 * Math.sin(2 * Math.PI * stride) + Math.max(-14, Math.min(14, turn * 0.16)) * Math.sin(Math.PI * k));
            form(-0.05);
        }

        /** It crouches, leaps with a long body, and lands on bent legs. */
        private void jump(double k) {
            double crouch = 0.24, t = Math.max(0, (k - crouch) / (1 - crouch));
            heading.setAngle(fromTurn + (toTurn - fromTurn) * Motion.soft(k / crouch));
            place(t);
            double up = 4 * t * (1 - t);
            lift.setY(-2.2 * up);
            shadow(2.2 * up);
            if (t == 0) {
                hang(0);
                form(0.32 * Motion.soft(k / crouch));
                lean.setAngle(-8 * Motion.soft(k / crouch));
            } else {
                form(0.32 - 0.58 * Motion.soft(6 * t) + 0.26 * t);
                lean.setAngle(-8 - 12 * Motion.soft(8 * t) + 38 * t);
                hang(Math.min(1, 5 * up));
            }
            if (k >= 1) puffs.at(hop.x, hop.z, 0.8);
        }

        /** Thrown: it spins through the air with loose legs, and bounces twice when it comes down in its castle. */
        private void fly(double k) {
            Motion.Fall f = Motion.fall(k, FLY_TIMES, FLY_HEIGHTS, FLY_LEFT, true);
            place(1 - f.left());
            boolean down = k >= FLY_TIMES[0];
            double high = f.height() + (down ? 0 : fallFrom * (1 - Math.pow(k / FLY_TIMES[0], 2)));
            lift.setY(-high);
            shadow(high);
            if (down && tumble.getAngle() != 0) {
                bounce.push(0.55);
                puffs.at(at.getX(), at.getZ(), 1.5);
                burst.at(at.getX(), at.getZ());
                life.blow(at.getX(), at.getZ());
                view.shake(1);
                drama.flash();
                frozen = HIT_MS;
            }
            tumble.setAngle(down ? 0 : -1080 * k / FLY_TIMES[0]);
            double end = toTurn + Math.IEEEremainder(180 - toTurn, 360);
            heading.setAngle(down ? toTurn + (end - toTurn) * Motion.soft((k - FLY_TIMES[0]) / (1 - FLY_TIMES[0])) : toTurn);
            form(0);
            stride += 14;
            struggle(0, down ? 0.4 : 1);
        }

        /** Its legs go everywhere. */
        private void struggle(double ms, double hard) {
            stride += ms;
            show(true);
            for (int i = 0; i < swing.size(); i++) {
                swing.get(i).setAngle(hard * 26 * Math.sin(stride * 0.046 + 1.7 * i));
                raise.get(i).setAngle(hard * (-16 + 24 * Math.sin(stride * 0.037 + 2.3 * i)));
                knees.get(i).setAngle(hard * 22 * Math.sin(stride * 0.041 + 0.9 * i));
            }
        }

        /** The queen has it in her front legs, here. */
        void carry(double x, double height, double z) {
            carried = true;
            at.setX(x);
            at.setZ(z);
            lift.setY(-height);
            shadow(height);
            form(0);
            lean.setAngle(24);
            roll.setAngle(7 * Math.sin(stride * 0.03));
            fallFrom = height;
        }

        void letGo() {
            held = false;
            carried = false;
            roll.setAngle(0);
            lean.setAngle(0);
            // From here the flight goes on from her legs, not from the ground.
            blend.jump();
        }

        /** The queen is coming: it makes itself small and shivers. */
        private void cower(double ms) {
            stride += ms;
            hang(0);
            form(0.24);
            roll.setAngle(2.6 * Math.sin(stride * 0.075));
            lean.setAngle(-6);
        }

        private void place(double k) {
            at.setX(fromX + (hop.x - fromX) * k);
            at.setZ(fromZ + (hop.z - fromZ) * k);
        }

        private void rest() {
            blend.cut(SOFT_MS);
            gathered = 0;
            mood = -1;
            lift.setY(0);
            tumble.setAngle(0);
            lean.setAngle(0);
            roll.setAngle(0);
            form(0);
            shadow(0);
            show(false);
            swing.forEach(t -> t.setAngle(0));
            raise.forEach(t -> t.setAngle(0));
            knees.forEach(t -> t.setAngle(0));
        }
    }

    /** Eight legs that move, for a small spider or the queen. */
    private void legs(Group to, String who, PhongMaterial upper, PhongMaterial lower, List<Rotate> swing, List<Rotate> raise, List<Rotate> knees, Motion.Blend blend) {
        for (int side = -1; side <= 1; side += 2) {
            for (double[] h : LEGS) {
                Rotate sweep = new Rotate(0, Rotate.Y_AXIS), up = new Rotate(0, Rotate.Z_AXIS), knee = new Rotate(0, Rotate.Z_AXIS);
                Group shin = new Group(view(who + "_lower", lower));
                shin.getTransforms().addAll(new Translate(KNEE_X, KNEE_Y, 0), drawn(knee, blend));
                Group leg = new Group(view(who + "_upper", upper), shin);
                leg.getTransforms().addAll(new Translate(h[0] * side, -HIP, h[1]), new Rotate(-(side > 0 ? h[2] : 180 - h[2]), Rotate.Y_AXIS), drawn(sweep, blend), drawn(up, blend));
                swing.add(sweep);
                raise.add(up);
                knees.add(knee);
                to.getChildren().add(leg);
            }
        }
    }

    // ---------- the queen ----------

    /**
     * The huge mother spider in her web behind the back right corner of the board. She throws every captured spider
     * home: she leaps next to it, takes it with her front legs, lifts it up, hisses, and throws it into its castle.
     * Several captured spiders are thrown one after the other.
     */
    private final class Queen {
        private static final double SIZE = 6.5;
        /** Where she sits, from the corner of the squares; far enough out that no square is hidden. */
        static final double OUT_X = 1.5, OUT_Z = 3.0;
        /** She looks at the middle of the board. */
        private static final double WATCH = 225;

        private final Node shade = new Group(lying(light(Color.BLACK), 1.3, 1.3));
        /** The red light under her that grows with her anger (CR-58). */
        private final Scale glowSize = new Scale(1, 1, 1);
        private final Node glow = new Group(lying(light(Color.web("#ff2a12")), 3.4, 3.4, new Translate(0, -0.010, 0)),
                lying(light(Color.web("#ff2a12")), 2.6, 2.6, new Translate(0, -0.013, 0)), lying(light(Color.web("#ff5a22")), 1.8, 1.8, new Translate(0, -0.016, 0)));
        private int mood;
        private double anger, breathing;
        private final Group node = new Group();
        private final Translate at = new Translate();
        private final Rotate heading = new Rotate(WATCH, Rotate.Y_AXIS), rear = new Rotate(0, Rotate.X_AXIS);
        private final List<Rotate> swing = new ArrayList<>(), raise = new ArrayList<>(), knees = new ArrayList<>();
        private final Translate lift = new Translate();
        private final Scale shape = new Scale(1, 1, 1);
        private final Motion.Spring bounce = new Motion.Spring(2.7, 0.27);
        private boolean onLegs;
        private final Motion.Blend blend = new Motion.Blend();
        private final Group legs = new Group(), stillLegs = new Group();
        private final Deque<Spider> waiting = new ArrayDeque<>();
        private Spider victim;
        private boolean struck;
        /** The thread from her front legs to the net, and the net: flat while it flies, around the spider when it has it. */
        private final Group silk = new Group(), net = new Group(), wrap = new Group();
        private final Cylinder thread = new Cylinder(0.05, 1, 6);
        private final Translate threadAt = new Translate(), netAt = new Translate();
        private final Rotate threadTurn = new Rotate(), netTurn = new Rotate(0, Rotate.Y_AXIS), netSpin = new Rotate(0, Rotate.Y_AXIS);
        private final Scale netSize = new Scale(1, 1, 1);
        private double caughtX, caughtZ;
        /** She breathes around the place where her legs meet her body. */
        private final Scale breath = new Scale(1, 1, 1, 0, -0.22, 0.1);
        /** Where she looks between the captures, and how long she has lifted her front legs, or -1. */
        private double watch = WATCH, threat = -1, stride;
        private double done, fromTurn, toTurn;

        Queen() {
            PhongMaterial up = skin("queen_upper_skin"), low = skin("queen_lower_skin");
            MeshView trunk = view("queen_body", skin("queen_body_skin"));
            trunk.getTransforms().add(breath);
            Group body = new Group(trunk, legs, stillLegs);
            shade.setTranslateY(-0.004);
            stillLegs.getChildren().addAll(view("queen_upper_still", up), view("queen_lower_still", low));
            legs(legs, "queen", up, low, swing, raise, knees, blend);
            body.getTransforms().addAll(lift, drawn(shape, blend), new Translate(0, 0, -0.2), drawn(rear, blend), new Translate(0, 0, 0.2));
            glow.getTransforms().add(glowSize);
            glow.setVisible(false);
            node.getChildren().addAll(glow, shade, lying(spiderShadow, 1.25, 1.4, new Translate(0.6 * CAST_X, -0.005, 0.6 * CAST_Z)), body);
            node.getTransforms().addAll(at, heading, new Scale(SIZE, SIZE, SIZE));
            node.setMouseTransparent(true);   // she never gets in the way of choosing a spider
            thread.setMaterial(paint(SILK));
            thread.getTransforms().addAll(threadAt, threadTurn);
            for (int i = 0; i < 3; i++) {
                MeshView v = new Drawing().flat(models.get("web_small"), SILK).view();
                v.getTransforms().addAll(new Rotate(60 * i, Rotate.Y_AXIS), new Rotate(90, Rotate.X_AXIS));
                wrap.getChildren().add(v);
            }
            MeshView open = new Drawing().flat(models.get("web_small"), SILK).view();
            open.setCullFace(CullFace.NONE);
            wrap.getChildren().forEach(n -> ((MeshView) n).setCullFace(CullFace.NONE));
            net.getChildren().addAll(open, wrap);
            net.getTransforms().addAll(netAt, netTurn, netSpin, netSize);
            silk.getChildren().addAll(thread, net);
            silk.setMouseTransparent(true);
            silk.setVisible(false);
        }

        /** Puts her on her place behind the board at once. */
        void sit() {
            waiting.clear();
            drama.stop();
            victim = null;
            silk.setVisible(false);
            at.setX(half + OUT_X);
            at.setY(FLOOR * half / 7.5);
            at.setZ(half + OUT_Z);
            watch = WATCH;
            heading.setAngle(WATCH);
            still();
            blend.jump();
        }

        void capture(Spider s) {
            s.held = true;
            s.way.clear();
            waiting.add(s);
        }

        /** She turns to a spider that starts to walk, but never her back to the board. */
        void watch(Spider s) { watch(s.at.getX(), s.at.getZ()); }

        void watch(double x, double z) {
            double to = Math.toDegrees(Math.atan2(x - half - OUT_X, z - half - OUT_Z));
            double turn = Math.max(-38, Math.min(38, Math.IEEEremainder(to - WATCH, 360)));
            if (Math.abs(WATCH + turn - watch) > 9) watch = WATCH + turn;
        }

        void threaten() {
            if (threat >= 0) return;
            threat = 0;
            blend.cut(SOFT_MS);
        }

        /** The small movements while she sits: breathing, turning to the spider that moves, a threat. */
        void live(double ms, double now) {
            breathing += ms * 0.0021 * (1 + 0.5 * anger);
            anger += (mood - anger) * Math.min(1, ms / 900);
            double wide = Math.sqrt(anger / 3) * (1 + 0.05 * Math.sin(2 * breathing));
            glowSize.setX(wide);
            glowSize.setZ(wide);
            glow.setVisible(anger > 0.02);
            double b = Math.sin(breathing);
            breath.setX(1 + 0.022 * b);
            breath.setY(1 + 0.035 * b);
            breath.setZ(1 + 0.012 * b);
            if (victim != null) {
                threat = -1;
                return;
            }
            double left = Math.IEEEremainder(watch - heading.getAngle(), 360);
            if (Math.abs(left) > 1) {
                if (!onLegs || threat >= 0) blend.cut(SOFT_MS);
                // Slower at the end of the turn; the feet go along with it.
                double turn = Math.min(Math.abs(left), ms * Math.min(0.045, 0.006 + 0.003 * Math.abs(left)));
                heading.setAngle(heading.getAngle() + Math.signum(left) * turn);
                stride += 0.0467 * turn;
                move(true);
                step(0.6, Math.signum(left));
                threat = -1;
            } else if (threat >= 0) {
                threat += ms;
                double k = Math.min(1, threat / 1900);
                move(true);
                pose(0.62 * Math.sin(Math.PI * k) + 0.08 * Math.sin(k * 40) * Math.sin(Math.PI * k), 0);
                if (k >= 1) still();
            } else if (onLegs) {
                still();
            }
        }

        /** She turns on her place: the feet that stand stay where they are. */
        private void step(double size, double way) {
            for (int i = 0; i < swing.size(); i++) {
                double p = Motion.cycle(stride + ((i + i / 4) % 2 == 0 ? 0 : 0.5) + 0.05 * (i % 4)), up = Motion.lift(p);
                swing.get(i).setAngle(way * 17 * size * Motion.reach(p));
                raise.get(i).setAngle(-19 * up);
                knees.get(i).setAngle(13 * up);
            }
        }

        private void form(double flat) {
            double f = Math.max(-0.3, Math.min(0.35, flat + bounce.get()));
            shape.setY(1 - f);
            shape.setX(1 + 0.45 * f);
            shape.setZ(1 + 0.45 * f);
        }

        private void move(boolean on) {
            onLegs = on;
        }

        /** Draws the pose of this moment. @return true while she still goes over to it */
        boolean settle(double ms) {
            blend.tick(ms);
            boolean moving = onLegs || blend.isBusy();
            legs.setVisible(moving);
            stillLegs.setVisible(!moving);
            return blend.isBusy();
        }

        boolean tick(double ms) {
            boolean swings = bounce.tick(ms);
            if (swings) form(0);
            if (victim == null) {
                victim = waiting.poll();
                if (victim == null) return swings;
                if (victim.held) aim(victim);
                else victim = null;
                return true;
            }
            done += ms;
            attack();
            return true;
        }

        /** She stays in her corner and only turns to the spider. */
        private void aim(Spider s) {
            caughtX = s.at.getX();
            caughtZ = s.at.getZ();
            fromTurn = heading.getAngle();
            toTurn = fromTurn + Math.IEEEremainder(Math.toDegrees(Math.atan2(caughtX - at.getX(), caughtZ - at.getZ())) - fromTurn, 360);
            done = 0;
            threat = -1;
            struck = false;
            still();
            move(true);
            view.both(caughtX, caughtZ);
            drama.tension(true);
        }

        /** Turn, shoot the net, catch, lift the spider on the thread, swing it around and throw it. */
        private void attack() {
            double turned = part(0, TURN_MS), way = Math.toRadians(toTurn);
            heading.setAngle(fromTurn + (toTurn - fromTurn) * Motion.soft(turned));
            if (done < SHOOT_MS) {
                // She rears up and takes aim.
                if (turned < 1) {
                    stride += 0.012 * Math.min(4, Math.abs(toTurn - fromTurn) / 12);
                    step(0.6, Math.signum(toTurn - fromTurn));
                }
                pose(0.95 * Motion.soft(part(TURN_MS * 0.5, SHOOT_MS)), 0);
                return;
            }
            double hx = at.getX() + 2.3 * Math.sin(way), hy = at.getY() - 3.1, hz = at.getZ() + 2.3 * Math.cos(way);
            if (done < GRAB_MS) {
                double k = part(SHOOT_MS, GRAB_MS), fly = k * (2 - k);
                if (!silk.isVisible()) {
                    silk.setVisible(true);
                    wrap.setVisible(false);
                    net.getChildren().get(0).setVisible(true);
                    bounce.push(0.16);
                }
                pose(0.95 - 1.55 * Motion.soft(k * 2.5), 0);
                net(hx + (caughtX - hx) * fly, hy + (-0.4 - hy) * fly - 1.6 * Math.sin(Math.PI * k), hz + (caughtZ - hz) * fly, 0.6 + 3 * k, 540 * k);
                thread(hx, hy, hz, 1);
                return;
            }
            if (!struck) {
                struck = true;
                wrap.setVisible(true);
                net.getChildren().get(0).setVisible(false);
                view.shake(0.6);
                puffs.at(caughtX, caughtZ, 1.2);
                burst.glow(caughtX, caughtZ);
                bounce.push(-0.10);
            }
            if (done < THROW_MS) {
                // Up on the thread, then around in a circle that gets wider and faster, and away.
                double up = Motion.soft(part(GRAB_MS, LIFTED_MS)), k = part(LIFTED_MS - 120, THROW_MS), round = 2 * Math.PI * k * k, wide = 1.5 * Math.sin(Math.PI * k);
                double x = caughtX + wide * Math.sin(round + way), high = 3.2 * up + 0.7 * k, z = caughtZ + wide * Math.cos(round + way), wriggle = up * (1 - k) * Math.sin(done * 0.09);
                pose(-0.6 + 1.5 * up - 0.5 * Math.sin(round), up);
                victim.carry(x + 0.06 * wriggle, high, z);
                net(x + 0.06 * wriggle, -high - 0.35, z, 2.3 + 0.08 * wriggle, 14 * wriggle + 360 * k * k);
                thread(hx, hy, hz, 1);
                return;
            }
            double after = part(THROW_MS, THROW_MS + 320);
            if (victim.carried) {
                Hop home = victim.way.peek();
                if (home != null) view.both(home.x, home.z);
                victim.letGo();
                wrap.setVisible(false);
                net.getChildren().get(0).setVisible(true);
                Sound.playFor(Sound.Effect.SLAM, SLAM_MS);
                bounce.push(0.14);
            }
            // The net opens and she draws it in again.
            pose(0.4 * (1 - Motion.soft(after)), 1 - after);
            if (after < 1) {
                double back = after * after, x0 = netAt.getX(), y0 = netAt.getY(), z0 = netAt.getZ();
                net(x0 + (hx - x0) * back, y0 + (hy - y0) * back, z0 + (hz - z0) * back, 2.8 * (1 - after), 14);
                thread(hx, hy, hz, 1 - after);
            } else silk.setVisible(false);
            if (done >= THROW_MS + FLY_MS) {
                victim = null;
                still();
                if (waiting.isEmpty()) {
                    view.release();
                    drama.tension(false);
                }
            }
        }

        private void net(double x, double y, double z, double size, double spin) {
            netAt.setX(x);
            netAt.setY(y);
            netAt.setZ(z);
            netTurn.setAngle(toTurn);
            netSpin.setAngle(spin);
            netSize.setX(size);
            netSize.setY(size);
            netSize.setZ(size);
        }

        /** Draws the thread from her front legs to the net. @param thick 1, or less while it goes away */
        private void thread(double x, double y, double z, double thick) {
            Point3D from = new Point3D(x, y, z), way = new Point3D(netAt.getX(), netAt.getY(), netAt.getZ()).subtract(from), up = new Point3D(0, 1, 0);
            double far = Math.max(0.01, way.magnitude());
            Point3D axis = up.crossProduct(way), middle = from.add(way.multiply(0.5));
            thread.setHeight(far);
            thread.setRadius(0.05 * Math.max(0.05, thick));
            threadAt.setX(middle.getX());
            threadAt.setY(middle.getY());
            threadAt.setZ(middle.getZ());
            threadTurn.setAxis(axis.magnitude() < 1e-6 ? Rotate.X_AXIS : axis);
            threadTurn.setAngle(up.angle(way));
        }

        /** @return how much of the time between two moments of the capture is over, 0 to 1 */
        private double part(double from, double to) { return Math.max(0, Math.min(1, (done - from) / (to - from))); }

        /** 1 is reared up with the front legs high, below 0 the front legs are stretched out in front. @param grip 1 if they hold something between them */
        private void pose(double up, double grip) {
            double high = Math.max(0, up), out = Math.max(0, -up);
            rear.setAngle(29 * high - 11 * out);
            for (int side = 0; side < 2; side++) {
                int front = side * 4;
                raise.get(front).setAngle(-52 * high - 20 * out);
                knees.get(front).setAngle(24 * high - 46 * out + 14 * grip * high);
                swing.get(front).setAngle((side == 0 ? 1 : -1) * ((6 + 18 * grip) * high + 46 * out));
                // The second pair helps, the others carry her and bend.
                raise.get(front + 1).setAngle(-24 * high);
                knees.get(front + 1).setAngle(12 * high);
                for (int i = 2; i < 4; i++) knees.get(front + i).setAngle(-5 * high);
            }
        }

        private void still() {
            blend.cut(SOFT_MS);
            lift.setY(0);
            threat = -1;
            move(false);
            form(0);
            shade.setScaleX(1);
            shade.setScaleZ(1);
            rear.setAngle(0);
            swing.forEach(t -> t.setAngle(0));
            raise.forEach(t -> t.setAngle(0));
            knees.forEach(t -> t.setAngle(0));
        }
    }

    // ---------- the camera ----------

    /** The camera leans with the mouse, goes nearer when the queen attacks, and shakes with the blow. */
    private final class View {
        private static final double NEAREST = 0.32, FARTHEST = 1.2, GLANCE_MS = 1100;
        private double far = 30, leanX, leanY, toLeanX, toLeanY, near = 1, toNear = 1, x, z, toX, toZ, shake;
        /** Where the player dragged the camera to: around the table, up or down, and how close. */
        private double around, toAround, high, toHigh, close = 1, toClose = 1;
        /** What it looks at when it is close, and how long a short look still takes. */
        private double panX, panZ, toPanX, toPanZ, glance;

        void orbit(double dx, double dy) {
            toAround = Math.max(-75, Math.min(75, toAround + 0.28 * dx));
            toHigh = Math.max(-26, Math.min(30, toHigh + 0.2 * dy));
            wake();
        }

        /**
         * @param by below 1 to come closer
         * @param to the point of the board that stays under the mouse, or null for the middle of the picture
         */
        void zoom(double by, Point3D to) {
            double was = toClose;
            toClose = Math.max(NEAREST, Math.min(FARTHEST, toClose * by));
            if (to != null) {
                double part = 1 - toClose / was, mx = to.getX() - LOOK_X, mz = to.getZ() - LOOK_Z;
                panTo(toPanX + (mx - toPanX) * part, toPanZ + (mz - toPanZ) * part);
            } else panTo(toPanX, toPanZ);
            glance = 0;
            wake();
        }

        /** The closer the camera is, the farther it may go from the middle; from far away the board is in the middle. */
        private void panTo(double px, double pz) {
            double most = half * Math.max(0, Math.min(1, 1.35 * (1 - toClose)));
            toPanX = Math.max(-most, Math.min(most, px));
            toPanZ = Math.max(-most, Math.min(most, pz));
        }

        /** A player who came closer sees the spider that moves. */
        void accompany(double wx, double wz) { if (toClose < 0.85) panTo(wx, wz); }

        /** Comes closer for a moment, by itself. */
        void glance(double wx, double wz) {
            if (preview || queen.victim != null) return;
            follow(wx, wz);
            glance = GLANCE_MS;
        }

        /** Back to where the whole board can be seen. */
        void home() {
            toAround = 0;
            toHigh = 0;
            toClose = 1;
            panTo(0, 0);
            wake();
        }

        /** @param mx,my the mouse, from -1 to 1 across the scene */
        void lean(double mx, double my) {
            toLeanX = mx;
            toLeanY = my;
            wake();
        }

        void follow(double wx, double wz) {
            if (Settings.CALM.isOn()) return;
            toX = 0.25 * wx;
            toZ = 0.25 * wz;
            toNear = 0.84;
            glance = 0;
            accompany(wx, wz);
        }

        /** Looks at a spider that is caught, but from so far that the queen in her corner can be seen too. */
        void both(double wx, double wz) {
            if (Settings.CALM.isOn()) return;
            follow(wx, wz);
            toX = 0.12 * wx + 0.5;
            toZ = 0.12 * wz + 1.1;
            toNear = 1;
        }

        void release() {
            toX = 0;
            toZ = 0;
            toNear = 1;
        }

        /** @param hard 1 for the slam, less for a landing */
        void shake(double hard) { if (!Settings.CALM.isOn()) shake = Math.max(shake, hard); }

        boolean tick(double ms) {
            if (glance > 0) {
                glance -= ms;
                if (glance <= 0) {
                    glance = 0;   // less than 0 would hide that the camera still has to go back
                    release();
                }
            }
            double gap = glance + Math.abs(toPanX - panX) + Math.abs(toPanZ - panZ) + Math.abs(toLeanX - leanX) + Math.abs(toLeanY - leanY) + Math.abs(toNear - near) + Math.abs(toX - x) + Math.abs(toZ - z)
                    + Math.abs(toAround - around) + Math.abs(toHigh - high) + Math.abs(toClose - close);
            if (gap < 0.004 && shake == 0 && !(preview && life.quiet < SLEEP_MS)) return false;
            double k = 1 - Math.exp(-ms / 170);
            leanX += (toLeanX - leanX) * k;
            leanY += (toLeanY - leanY) * k;
            near += (toNear - near) * k;
            x += (toX - x) * k;
            z += (toZ - z) * k;
            around += (toAround - around) * k;
            high += (toHigh - high) * k;
            close += (toClose - close) * k;
            panX += (toPanX - panX) * k;
            panZ += (toPanZ - panZ) * k;
            shake = shake < 0.02 ? 0 : shake * Math.exp(-ms / 110);
            place();
            return true;
        }

        void place() {
            yaw.setAngle(-6 * leanX + around + (preview ? 13 * Math.sin(life.now * 0.00035) : 0));
            pitch.setAngle(-PITCH + 4 * leanY - high + 0.7 * shake * Math.sin(shake * 37));
            look.setX(LOOK_X + x + panX + 0.13 * shake * Math.sin(shake * 53));
            look.setZ(LOOK_Z + z + panZ);
            back.setZ(-far * near * close);
        }
    }

    // ---------- the blow ----------

    /** Sparks that fly up from where a thrown spider hits the ground, and a ring of light that runs out from there. */
    private final class Burst {
        private static final double LAST = 720;
        private static final int SPARKS = 22;
        private final Group sparks = new Group(), node = new Group();
        /** In a group, so that it grows around its middle. */
        private final Node wave = new Group(lying(light(EMBER), 2, 2));
        private final Translate at = new Translate();
        private final double[] turn = new double[SPARKS], out = new double[SPARKS], high = new double[SPARKS];
        private double done = LAST, hard = 1;

        Burst() {
            for (int i = 0; i < SPARKS; i++) {
                javafx.scene.shape.Box b = new javafx.scene.shape.Box(0.05, 0.05, 0.05);
                b.setMaterial(paint(i % 3 == 0 ? Color.web("#ffe2a8") : i % 3 == 1 ? EMBER : Color.web("#ff5a1f")));
                sparks.getChildren().add(b);
            }
            node.getChildren().addAll(wave, sparks);
            node.getTransforms().add(at);
            node.setVisible(false);
            node.setMouseTransparent(true);
        }

        void at(double x, double z) { start(x, z, 1); }

        /** A smaller one, for something that is worth a look. */
        void glow(double x, double z) { if (done >= LAST) start(x, z, 0.6); }

        private void start(double x, double z, double much) {
            at.setX(x);
            at.setY(-0.05);
            at.setZ(z);
            hard = much;
            done = 0;
            for (int i = 0; i < SPARKS; i++) {
                turn[i] = 2 * Math.PI * (i + Math.random()) / SPARKS;
                out[i] = much * (1.2 + 2.8 * Math.random());
                high[i] = much * (0.8 + 2.6 * Math.random());
            }
        }

        boolean tick(double ms) {
            if (done >= LAST) return false;
            done += ms;
            double k = Math.min(1, done / LAST), far = 1 - Math.pow(1 - k, 2.2);
            for (int i = 0; i < SPARKS; i++) {
                Node b = sparks.getChildren().get(i);
                b.setTranslateX(out[i] * far * Math.cos(turn[i]));
                b.setTranslateZ(out[i] * far * Math.sin(turn[i]));
                b.setTranslateY(-4 * high[i] * k * (1 - k));
                double size = (1 - k) * (1.6 + i % 3 * 0.5);
                b.setScaleX(size);
                b.setScaleY(size);
                b.setScaleZ(size);
            }
            wave.setScaleX(hard * (0.6 + 4.2 * far));
            wave.setScaleZ(hard * (0.6 + 4.2 * far));
            wave.setOpacity(1 - k);
            node.setVisible(done < LAST);
            return true;
        }
    }

    // ---------- dust ----------

    /** Little clouds that jump up where something lands. */
    private final class Puffs {
        private static final int CLOUDS = 6, BALLS = 7;
        private static final double LAST = 380;
        private final Group node = new Group();
        private final double[] done = new double[CLOUDS], size = new double[CLOUDS];
        private int next;

        Puffs() {
            node.setMouseTransparent(true);
            for (int i = 0; i < CLOUDS; i++) {
                Group cloud = new Group();
                for (int b = 0; b < BALLS; b++) {
                    javafx.scene.shape.Sphere ball = new javafx.scene.shape.Sphere(0.15, 10);
                    ball.setMaterial(paint(b % 3 == 0 ? veil(Color.web("#6e6258"), 0.34) : veil(Color.web("#a39584"), 0.24)));
                    cloud.getChildren().add(ball);
                }
                cloud.setVisible(false);
                done[i] = LAST;
                node.getChildren().add(cloud);
            }
        }

        void at(double x, double z, double big) {
            Node cloud = node.getChildren().get(next);
            cloud.setTranslateX(x);
            cloud.setTranslateZ(z);
            size[next] = big;
            done[next] = 0;
            next = (next + 1) % CLOUDS;
        }

        boolean tick(double ms) {
            boolean busy = false;
            for (int i = 0; i < CLOUDS; i++) {
                if (done[i] >= LAST) continue;
                busy = true;
                done[i] += ms;
                double k = Math.min(1, done[i] / LAST), out = 1 - Math.pow(1 - k, 3), ball = 1.25 * Math.sin(Math.PI * Math.sqrt(k));
                Group cloud = (Group) node.getChildren().get(i);
                cloud.setVisible(k < 1);
                for (int b = 0; b < BALLS; b++) {
                    Node n = cloud.getChildren().get(b);
                    double a = 2 * Math.PI * b / BALLS + i, s = size[i] * ball * (0.7 + 0.3 * Math.sin(3.7 * b));
                    n.setTranslateX(size[i] * (0.2 + 0.55 * out) * Math.cos(a));
                    n.setTranslateZ(size[i] * (0.2 + 0.55 * out) * Math.sin(a));
                    n.setTranslateY(-size[i] * (0.05 + 0.3 * out * (0.5 + 0.5 * Math.sin(5.1 * b))));
                    n.setScaleX(s);
                    n.setScaleY(s);
                    n.setScaleZ(s);
                }
            }
            return busy;
        }
    }

    // ---------- life between the turns ----------

    /** What moves when nobody plays: breathing, looking around, the flames, the mist and the embers. */
    private final class Life {
        private static final int EMBERS = 40;
        /** An ember is a small bright chip. */
        private static final double[][] CHIP = {{0, 0, -0.05}, {0.035, 0, 0}, {0, 0, 0.05}, {-0.035, 0, 0}};
        private static final int[] CHIP_FACES = {0, 1, 2, 0, 2, 3};
        private final List<Scale> pulses = new ArrayList<>();
        private final List<Rotate> swings = new ArrayList<>();
        private final Group embers = new Group(), halos = new Group(), mist = new Group();
        private final List<Translate> drifts = new ArrayList<>();
        /** Of every ember: where it is, how it tumbles, and how fast it rises. */
        private final List<Translate> places = new ArrayList<>();
        private final Point3D[] axes = new Point3D[EMBERS];
        private final TriangleMesh drawn;
        private final float[] corners = new float[EMBERS * CHIP.length * 3];
        private final double[] speed = new double[EMBERS];
        private double wide = 1;
        /** Where each ember is blown to by a blow, in squares per millisecond. */
        private final double[] blownX = new double[EMBERS], blownZ = new double[EMBERS];
        private final Random random = new Random();
        private boolean on = true;
        /** The point of the board under the mouse, or null. */
        private Point3D mouse;
        /** How much each lantern still flares from a touch, from 1 down to 0. */
        private final double[] lit = new double[LANTERNS.length];
        private double nextNotice, quiet, now, waited, nextLook = 900, nextThreat = 9000;

        Life() {
            List<Color> colors = List.of(Color.web("#ffd08a"), EMBER, Color.web("#e0561c"));
            // All embers are one mesh that is drawn anew: many small things cost more than one that changes.
            int[] f = new int[EMBERS * CHIP_FACES.length * 3];
            for (int i = 0; i < EMBERS; i++) {
                places.add(new Translate());
                axes[i] = new Point3D(random.nextDouble() - 0.5, 0.4, random.nextDouble() - 0.5).normalize();
                speed[i] = 0.0004 + 0.0007 * random.nextDouble();
                for (int k = 0; k < CHIP_FACES.length; k++) {
                    f[3 * (i * CHIP_FACES.length + k)] = i * CHIP.length + CHIP_FACES[k];
                    f[3 * (i * CHIP_FACES.length + k) + 2] = i % 3;
                }
            }
            drawn = new ObjModel(corners, new float[] {0, -1, 0}, new float[] {0.5f, 1 / 6f, 0.5f, 0.5f, 0.5f, 5 / 6f}, f).mesh();
            MeshView v = new MeshView(drawn);
            v.setCullFace(CullFace.NONE);
            v.setMaterial(Cel.material(colors.stream().map(c -> new Cel.Tone(c, true)).toList()));
            embers.getChildren().add(v);
            embers.setMouseTransparent(true);
            halos.setMouseTransparent(true);
            mist.setMouseTransparent(true);
        }

        /** Spreads the embers over a board of this size. */
        void scatter(double size) {
            wide = 13 * size;
            for (Translate p : places) {
                begin(p);
                p.setY(FLOOR - 8 * random.nextDouble());
            }
        }

        private void begin(Translate p) {
            p.setX((2 * random.nextDouble() - 1) * wide);
            p.setY(FLOOR);
            p.setZ((2 * random.nextDouble() - 0.8) * wide);
        }

        /** The spider next to the mouse looks at it, and so does the queen. */
        private void notice() {
            if (mouse == null || now < nextNotice) return;
            nextNotice = now + 350;
            Spider near = null;
            double best = 2.2;
            for (Spider s : spiders) {
                double far = Math.hypot(s.at.getX() - mouse.getX(), s.at.getZ() - mouse.getZ());
                if (s.here && far > 0.25 && far < best) {
                    near = s;
                    best = far;
                }
            }
            if (near != null) near.notice(mouse);
            if (spiders.stream().allMatch(Spider::isWaiting)) queen.watch(mouse.getX(), mouse.getZ());
        }

        /** Puts the corners of an ember where they are after a turn around its axis. */
        private void turn(int ember, double angle) {
            Point3D a = axes[ember];
            Translate at = places.get(ember);
            double c = Math.cos(angle), s = Math.sin(angle);
            for (int k = 0; k < CHIP.length; k++) {
                double x = CHIP[k][0], y = CHIP[k][1], z = CHIP[k][2];
                double along = (a.getX() * x + a.getY() * y + a.getZ() * z) * (1 - c);
                int to = 3 * (ember * CHIP.length + k);
                corners[to] = (float) (at.getX() + x * c + (a.getY() * z - a.getZ() * y) * s + a.getX() * along);
                corners[to + 1] = (float) (at.getY() + y * c + (a.getZ() * x - a.getX() * z) * s + a.getY() * along);
                corners[to + 2] = (float) (at.getZ() + z * c + (a.getX() * y - a.getY() * x) * s + a.getZ() * along);
            }
        }

        /** The blow throws the embers away from it. */
        void blow(double x, double z) {
            for (int i = 0; i < EMBERS; i++) {
                double dx = places.get(i).getX() - x, dz = places.get(i).getZ() - z, far = Math.max(1, Math.hypot(dx, dz));
                blownX[i] += 0.05 * dx / far / far;
                blownZ[i] += 0.05 * dz / far / far;
            }
        }

        /** A gust that takes all embers up and around the middle of the board. */
        void storm(double hard) {
            for (int i = 0; i < EMBERS; i++) {
                double px = places.get(i).getX(), pz = places.get(i).getZ(), far = Math.max(2, Math.hypot(px, pz));
                blownX[i] += hard * 0.016 * (-pz - 0.5 * px) / far;
                blownZ[i] += hard * 0.016 * (px - 0.5 * pz) / far;
                places.get(i).setY(places.get(i).getY() - hard * 1.2 * Math.random());
            }
        }

        private void rise(double ms) {
            double calm = Math.exp(-ms / 420);
            for (int i = 0; i < EMBERS; i++) {
                Translate p = places.get(i);
                p.setY(p.getY() - speed[i] * ms);
                p.setX(p.getX() + ms * (blownX[i] - 0.0002 - 0.0007 * Math.sin(now * 0.0016 + i)));
                p.setZ(p.getZ() + ms * blownZ[i]);
                blownX[i] *= calm;
                blownZ[i] *= calm;
                if (p.getY() < -8) begin(p);
                turn(i, Math.toRadians(now * 0.06 * (0.6 + i % 5 * 0.2)));
            }
            drawn.getPoints().set(0, corners, 0, corners.length);
        }

        /** @return true while the board is alive, so the clock has to go on */
        boolean tick(double ms) {
            quiet += ms;
            if (!on || quiet > SLEEP_MS || !scene.isVisible()) return false;
            waited += ms;
            if (waited < LIFE_MS - 4) return true;
            now += waited;
            rise(waited);
            notice();
            dice.live(now);
            for (int i = 0; i < Math.min(lit.length, halos.getChildren().size()); i++) {   // none before the first board is built
                lit[i] *= Math.exp(-waited / 1100);
                Node glow = halos.getChildren().get(i);
                double flame = 1 + 0.05 * Math.sin(now * 0.011 + 2 * i) + 0.03 * Math.sin(now * 0.027 + i) + 0.8 * lit[i];
                glow.setScaleX(flame);
                glow.setScaleY(flame);
            }
            for (int i = 0; i < swings.size(); i++) swings.get(i).setAngle(2.4 * Math.sin(now * 0.0009 + 1.7 * i));
            halos.setOpacity(0.86 + 0.09 * Math.sin(now * 0.004) + 0.05 * Math.sin(now * 0.011));
            for (int i = 0; i < drifts.size(); i++) drifts.get(i).setX((i % 2 == 0 ? 0.9 : -0.9) * Math.sin(now * 0.00013 + 1.7 * i));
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
            for (Spider s : spiders) if (s.here) s.live(waited, now);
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

    /**
     * The Normal die, and on Medium and Hard the Boost or UltraBoost die. They wait on the table. A roll throws them past the player into a web
     * that hangs in the air close to the camera, whichever way it looks; there they show the values and then lie down on the table again.
     */
    private final class Dice {
        private static final int BITS = 48;
        private static final double BIT_MS = 560, HOLD_MS = 900, LEAVE_MS = 260, NEAR = 0.45;
        /** What lies on the table, and what is in the air. One unit in the air is half the height of the picture. */
        private final Group node = new Group(), air = new Group(), solid = new Group(), trail = new Group();
        private final Translate away = new Translate();
        private final Scale unit = new Scale(1, 1, 1);
        private final PhongMaterial ivory = shiny(Color.web("#cdb489"), 26), black = shiny(Color.web("#1b1c30"), 70);
        private final PhongMaterial pit = shiny(Color.web("#1c0507"), 10), shine = shiny(Color.web("#f2e8d2"), 10);
        private final Die normal = new Die(), extra = new Die();
        private final Flyer first = new Flyer(false), second = new Flyer(true);
        private final Node wave = new Group(lying(light(GOLD), 1.5, 1.5, new Rotate(90, Rotate.X_AXIS)));
        private final Group web = new Group();
        private final double[] age = new double[BITS], wayX = new double[BITS], wayY = new double[BITS];
        /** The time since the throw. */
        private double done = Double.MAX_VALUE, since, hit = 1000, hold = HOLD_MS;
        private int next, value, times, kind, touched;

        Dice() {
            WritableImage im = new WritableImage(4, 4);
            for (int i = 0; i < 16; i++) im.getPixelWriter().setColor(i % 4, i / 4, Color.web("#a89f8c"));
            shine.setSelfIlluminationMap(im);
            for (int i = 0; i < BITS; i++) {
                javafx.scene.shape.Box b = new javafx.scene.shape.Box(0.016, 0.016, 0.016);
                b.setMaterial(paint(i % 3 == 0 ? Color.web("#ffe2a8") : i % 3 == 1 ? EMBER : Color.web("#ff5a1f")));
                b.setVisible(false);
                b.setTranslateZ(-0.05);
                age[i] = BIT_MS;
                trail.getChildren().add(b);
            }
            Node dark = new Group(lying(light(INK), 2.5, 1.7, new Rotate(90, Rotate.X_AXIS))), dark2 = new Group(lying(light(INK), 1.9, 1.3, new Rotate(90, Rotate.X_AXIS)));
            MeshView threads = new Drawing().flat(models.get("web_small"), Color.web("#c0924c")).view();
            threads.getTransforms().add(new Rotate(90, Rotate.X_AXIS));
            web.getChildren().addAll(dark, dark2, wave, threads);
            web.setTranslateZ(0.25);
            node.getChildren().addAll(normal.node, extra.node);
            solid.getChildren().addAll(normal.thrown, extra.thrown);
            node.getChildren().add(solid);
            Group flying = new Group(first.node, second.node);
            // Everything else has its light in its pictures. The dice turn, so they get real lamps: a warm one from the lanterns and a cold one from behind.
            node.getChildren().addAll(lamp(new AmbientLight(Color.web("#4a4450")), solid, 0, 0, 0), lamp(new AmbientLight(Color.web("#4a4450")), flying, 0, 0, 0),
                    lamp(new PointLight(Color.web("#ffdcb0")), solid, -7, -13, -13));
            air.getChildren().addAll(web, flying, trail, lamp(new PointLight(Color.web("#ffe2bc")), flying, -1.6, -2.2, -2.4), lamp(new PointLight(Color.web("#4f74c8")), flying, 2.4, 0.6, -0.4));
            air.getTransforms().addAll(look, yaw, pitch, away, unit);
            air.setVisible(false);
            air.setMouseTransparent(true);
            daylight.getExclusionScope().addAll(solid, flying);
        }

        /** The even light for everything whose light is part of its picture, so for all but the dice. */
        private final AmbientLight daylight = new AmbientLight(Color.WHITE);

        AmbientLight daylight() { return daylight; }

        private Node lamp(LightBase l, Node lit, double x, double y, double z) {
            l.getScope().add(lit);
            l.getTransforms().add(new Translate(x, y, z));
            return l;
        }

        private PhongMaterial shiny(Color c, double gloss) {
            PhongMaterial m = new PhongMaterial(c);
            m.setSpecularColor(Color.web("#fff0d8"));
            m.setSpecularPower(gloss);
            return m;
        }

        /** @param most 3 for the Boost die, 6 for the UltraBoost die, 0 for the Normal die */
        private Group model(int most) {
            String name = most == 3 ? "boost" : "die";
            MeshView body = new MeshView(meshes.computeIfAbsent(name + "_body", n -> models.get(n).mesh()));
            MeshView dots = new MeshView(meshes.computeIfAbsent(name + "_inside", n -> models.get(n).mesh()));
            body.setMaterial(most == 0 ? ivory : black);
            dots.setMaterial(most == 0 ? pit : shine);
            return new Group(body, dots);
        }

        /** @param newKind 0 on Easy, 1 for the Boost die, 2 for the UltraBoost die */
        void begin(int newKind) {
            kind = newKind;
            normal.hide();
            extra.hide();
            normal.dress(0, kind > 0 ? -0.95 : 0, 18);
            first.dress(0);
            if (kind > 0) {
                extra.dress(kind == 1 ? 3 : 6, 0.95, -14);
                second.dress(kind == 1 ? 3 : 6);
            }
            second.node.setVisible(kind > 0);
            done = Double.MAX_VALUE;
            air.setVisible(false);
        }

        List<Die> onTable() { return kind > 0 ? List.of(normal, extra) : List.of(normal); }

        void wait(boolean waits) {
            if (waits && air.isVisible()) leave();
            onTable().forEach(d -> d.wait(waits));
        }

        void live(double now) { onTable().forEach(d -> d.live(now)); }

        void roll(int v, int t) {
            value = v;
            times = t;
            touched = 0;
            hold = HOLD_MS;
            since = 0;
            hit = 1000;
            first.cube.getTransforms().setAll(faceUp(v));
            second.cube.getTransforms().setAll(faceUp(t));
            normal.hide();
            extra.hide();
            if (Speed.current() == Speed.INSTANT) {
                leave();
                return;
            }
            done = 0;
            drama.hush();
            air.setVisible(true);
            place();
        }

        private void leave() {
            done = Double.MAX_VALUE;
            air.setVisible(false);
            normal.show(value);
            if (kind > 0) extra.show(times);
        }

        /** A spider begins to walk, so the dice make room; they still show their values for a moment. */
        void hurry() { hold = Math.min(hold, Math.max(150, done - ROLL_MS)); }

        /** Keeps the web in front of the camera, and as big as it is, wherever the camera goes. */
        private void place() {
            double far = -back.getZ() * NEAR;
            away.setZ(back.getZ() + far);
            double u = far * Math.tan(Math.toRadians(FIELD / 2));
            unit.setX(u);
            unit.setY(u);
            unit.setZ(u);
        }

        /** Every roll is told; a six, the highest Boost, and both of them together more loudly. */
        private void stopped() {
            int most = kind == 2 ? 6 : 3;
            boolean six = value == 6, high = kind > 0 && times == most;
            String sum = kind > 0 ? value + " \u00d7 " + times : String.valueOf(value);
            if (six || high) {
                drama.say(six && high ? sum + "!" : kind == 0 ? "SIX!" : sum, Color.web(six ? "#ffd36b" : "#ff9a4a"), HOLD_MS);
                view.shake(six && high ? 0.9 : 0.5);
                for (int i = 0; i < 26; i++) spark(kind > 0 && !six ? second : first, 2.2);
            } else drama.say(sum, Color.web("#f6e3b8"), INK, HOLD_MS);
        }

        boolean tick(double ms) {
            if (!air.isVisible()) return false;
            double was = done;
            done += ms;
            hit += ms;
            place();
            double k = Math.min(1, done / ROLL_MS), out = Motion.soft((done - ROLL_MS - hold) / LEAVE_MS);
            Motion.Fall f = Motion.fall(k, DIE_TIMES, DIE_HEIGHTS, DIE_LEFT, false);
            first.fly(f, k, out);
            if (kind > 0) second.fly(f, k, out);
            if (touched < 3 && k >= DIE_TIMES[touched]) {
                hit = 0;
                view.shake(touched == 0 ? 0.4 : 0.15);
                for (int i = 0; i < (touched == 0 ? 18 : 6); i++) spark(i % 2 == 0 || kind == 0 ? first : second, touched == 0 ? 1.8 : 1);
                touched++;
            }
            if (was < ROLL_MS && done >= ROLL_MS) {
                hit = 0;
                stopped();
            }
            if (k < DIE_TIMES[1]) for (since += ms; since > 16; since -= 16) {
                spark(first, 0.25);
                if (kind > 0) spark(second, 0.25);
            }
            for (int i = 0; i < BITS; i++) {
                if (age[i] >= BIT_MS) continue;
                age[i] += ms;
                double old = Math.min(1, age[i] / BIT_MS);
                Node b = trail.getChildren().get(i);
                b.setTranslateX(b.getTranslateX() + wayX[i] * ms);
                b.setTranslateY(b.getTranslateY() + (wayY[i] + 0.0009 * old) * ms);
                b.setScaleX(1.5 * (1 - old));
                b.setScaleY(1.5 * (1 - old));
                b.setVisible(old < 1);
            }
            // The web opens when the dice come, gives way at every touch, and closes behind them.
            double open = Motion.soft(done / 260) * (1 - out), give = Math.exp(-hit / 130) * Math.cos(hit * 0.035);
            web.setScaleX(open * (1 + 0.09 * give));
            web.setScaleY(open * (1 + 0.09 * give));
            web.setTranslateZ(0.25 + 0.12 * give);
            wave.setOpacity(0.25 + 0.75 * Math.exp(-hit / 220));
            if (done >= ROLL_MS + hold + LEAVE_MS) leave();
            return true;
        }

        private void spark(Flyer d, double wild) {
            Node b = trail.getChildren().get(next);
            double a = 2 * Math.PI * Math.random(), v = wild * 0.0006 * (0.4 + Math.random());
            b.setTranslateX(d.at.getX() + 0.09 * Math.cos(a));
            b.setTranslateY(d.at.getY() + 0.09 * Math.sin(a));
            wayX[next] = v * Math.cos(a);
            wayY[next] = v * Math.sin(a) - 0.0001;
            age[next] = 0;
            next = (next + 1) % BITS;
        }

        /** A die in the air. */
        private final class Flyer {
            /** How big it is when it lies still, and how far from the middle; one die alone lies in the middle. */
            private static final double SIZE = 0.24, SIDE = 0.17;
            private final Group node = new Group(), cube = new Group();
            private final Translate at = new Translate();
            private final Scale big = new Scale(SIZE, SIZE, SIZE);
            private final Rotate tumble, spin = new Rotate(0, new Point3D(0.3, 1, 0.2));
            private final boolean other;

            Flyer(boolean other) {
                this.other = other;
                tumble = new Rotate(0, new Point3D(1, other ? -0.5 : 0.35, 0.6));
                // The value is on top; this shows the top to the player, and a little of the side below it.
                node.getTransforms().addAll(at, big, new Rotate(other ? 9 : -9, Rotate.Y_AXIS), new Rotate(68, Rotate.X_AXIS), tumble, spin);
                node.getChildren().add(cube);
            }

            void dress(int most) { cube.getChildren().setAll(model(most)); }

            /** @param f the bounce, k the time from 0 to 1, out how far it is gone again */
            void fly(Motion.Fall f, double k, double out) {
                double left = f.left(), end = kind == 0 ? 0 : other ? SIDE : -SIDE;
                // It comes from beside the player, whirls around the other die, and slows down next to it.
                double turn = 7.5 * left + (other ? 0 : Math.PI), wide = SIDE + 0.32 * Math.sin(Math.PI * Math.min(1, left * 1.25)), come = Math.max(0, (left - 0.55) / 0.45);
                double x = kind == 0 ? 0.3 * left * Math.sin(turn) : wide * Math.cos(turn), y = 0.55 * wide * Math.sin(turn) * Math.min(1, left * 4);
                double calm = Motion.soft(1 - left / 0.12);
                at.setX(x + (end - x) * calm + (other ? 1.9 : 1.5) * come * come);
                at.setY(y * (1 - calm) - 0.5 * come * come - 0.04 * f.height() + 0.04);
                double s = SIZE * (1 + 0.3 * f.height()) * (1 - out);
                big.setX(s);
                big.setY(s);
                big.setZ(s);
                at.setZ(-0.16 * f.height());
                tumble.setAngle((other ? -1150 : 1350) * left);
                spin.setAngle((other ? 540 : -480) * left);
            }
        }
    }

    /** One die on the front edge of the table. */
    private final class Die {
        private static final double SIZE = 1.12, LOW = -SIZE / 2;
        /** What lies on the table, and the die itself, which has its own light. */
        private final Group node = new Group(), thrown = new Group(), cube = new Group();
        private final Translate at = new Translate(), lift = new Translate(0, LOW, 0);
        private final Rotate spin = new Rotate(0, Rotate.Y_AXIS), slant = new Rotate(0, Rotate.Y_AXIS);
        /** The light on the table around a die that waits to be thrown. */
        private final Node ring = new Group(lying(light(GOLD), 3.4, 3.4));
        /** It can be clicked to roll; then it hops now and then. */
        private boolean waits;

        Die() {
            ring.setTranslateY(-0.02);
            ring.setVisible(false);
            thrown.getChildren().add(cube);
            thrown.getTransforms().addAll(at, lift, spin, slant, new Scale(SIZE, SIZE, SIZE));
            Cylinder shade = new Cylinder(0.62, 0.004, 24);
            shade.setMaterial(paint(SHADE));
            shade.setTranslateY(-0.012);
            node.getChildren().addAll(ring, shade, lying(dieShadow, 2.2, 2.2, new Translate(CAST_X, -0.015, CAST_Z)));
            node.getTransforms().add(at);
            hide();
        }

        void dress(int most, double x, double turned) {
            cube.getChildren().setAll(dice.model(most));
            at.setX(x);
            at.setZ(-half - 0.95);
            slant.setAngle(turned);
        }

        void hide() {
            node.setVisible(false);
            thrown.setVisible(false);
        }

        void show(int value) {
            cube.getTransforms().setAll(faceUp(value));
            lift.setY(LOW);
            spin.setAngle(0);
            node.setVisible(true);
            thrown.setVisible(true);
        }

        void wait(boolean w) {
            waits = w;
            ring.setVisible(w);
            if (w && !node.isVisible()) show(6);
        }

        void live(double now) {
            if (!node.isVisible()) return;
            double t = waits ? Motion.cycle(now / 2200 + (at.getX() > 0 ? 0.9 : 0)) / 0.2 : 1, up = t < 1 ? 4 * t * (1 - t) : 0;
            lift.setY(LOW - 0.3 * up);
            spin.setAngle(t < 1 ? 90 * Motion.soft(t) : 0);
            if (waits) ring.setOpacity(0.7 + 0.3 * Math.sin(now / 420));
        }
    }

    /** Runs something on the JavaFX thread. */
    static void later(Runnable r) { Platform.runLater(r); }
}
