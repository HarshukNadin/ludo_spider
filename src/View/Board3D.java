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
    private static final Color SILK = Color.web("#f3ead6"), GOLD = Color.web("#f0be5c"), WINE = Color.web("#5c1a36"), INK = Color.web("#1a0a1e"),
            NIGHT = Color.web("#1a1338"), MOON = Color.web("#fff0c8"), SHADE = Color.rgb(20, 6, 30, 0.38);
    private static final double[][] HIPS = {{0.075, 0.165, 52}, {0.095, 0.125, 18}, {0.095, 0.08, -16}, {0.075, 0.035, -50}};
    /** What the camera looks at: a little right of the middle, so the queen fits too. */
    private static final double LOOK_X = 0.7, LOOK_Z = 0.8;
    /** The table is this much longer in front, where the die lies. */
    private static final double APRON = 1.2;
    private static final long JUMP_MS = 460, ROLL_MS = 950, FLY_MS = 900;
    /** Everything stands still this long when the queen hits, so the eye can see the blow. */
    private static final double HIT_MS = 70;
    /** The queen lands after LEAP_MS and hits after KICK_MS; capture.wav has its blow at the same moment. */
    private static final long LEAP_MS = 480, KICK_MS = 700;
    /** From here to the blow the attack is slow, and by how much, so that it still comes after KICK_MS. */
    private static final double SLOW_FROM = 560, SLOW = (KICK_MS - SLOW_FROM) / (KICK_MS - SLOW_FROM / 1.25);
    /** A kicked spider touches the ground at these times, after flying this high, with this part of its way left. */
    private static final double[] FLY_TIMES = {0.68, 0.89, 1}, FLY_HEIGHTS = {3.6, 0.55, 0.13}, FLY_LEFT = {0.13, 0.03, 0};
    /** The same for the die, with the turn it still has to make. */
    private static final double[] DIE_TIMES = {0.32, 0.69, 0.90, 1}, DIE_HEIGHTS = {3.4, 1.15, 0.32, 0.07}, DIE_LEFT = {0.44, 0.15, 0.035, 0};
    /** How far from the captured spider she lands. */
    private static final double REACH = 3.1;
    /** Where paper lanterns hang or stand, as in tools/blender/garden.py: x, z, height of the top, and 1 if it swings. */
    private static final double[][] LANTERNS = {{-5.5, 12.4, 1.5, 1}, {-3.3, 12.4, 1.5, 1}, {-9.4, 9.4, 1.9, 0}, {3.4, 10.6, 1.2, 0}};
    /** The cherry trees: x, z and size. */
    private static final double[][] TREES = {{-10.7, 5.6, 0.84}, {12.3, 1.2, 0.78}};
    /** The moon stands behind the board on the right, so shadows fall to the front and a little to the left. */
    private static final double CAST_X = -0.19, CAST_Z = -0.36;
    /** Mist between the board and the mountains: x, height above the water, z, width, height. The first ones are behind the gate. */
    private static final double[][] MIST = {{-5, 1.9, 15.5, 19, 5}, {9.5, 1.9, 14.5, 13, 5}, {-13, 1.6, 6, 14, 4}, {14, 1.6, 4.5, 13, 4}, {-14.5, 1.3, -4, 12, 3.2}, {15, 1.3, -5, 12, 3.2}};
    private static final int MIST_BEHIND = 2;
    /** Height of the water. */
    private static final double WATER = 2.0;
    /** How high the threads begin on which the spiders come down. */
    private static final double SKY = 9;
    /** The small movements between the turns are drawn this often, and end when nobody has done anything for a while. */
    private static final double LIFE_MS = 16, SLEEP_MS = 120_000;

    private final Map<String, ObjModel> models = new HashMap<>();
    private final Map<String, TriangleMesh> meshes = new HashMap<>();
    private final Map<String, PhongMaterial> materials = new HashMap<>();
    private final Map<Integer, WritableImage> numbers = new HashMap<>();
    private final WritableImage glowPicture = glow(), spiderShadow = Depth3D.spider(), dieShadow = Depth3D.block(), mistPicture = Depth3D.mist();
    private final Group board = new Group(), pieces = new Group();
    private final Burst burst = new Burst();
    private final Puffs puffs = new Puffs();
    private final Map<Long, Node> marks = new HashMap<>();
    private Map<Long, String> tips = Map.of();
    private final Hint hint;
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
            // What belongs to a move follows the speed of the game; the garden and the camera do not.
            double play = ms / Speed.current().factor();
            if (frozen > 0) {
                frozen -= play;
                burst.tick(play);
                drama.tick(ms);
                return;
            }
            boolean busy = drama.tick(ms) | puffs.tick(play) | die.tick(play) | queen.tick(play) | view.tick(ms) | burst.tick(play);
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
        for (String m : List.of("spider_body", "spider_face", "spider_marking", "spider_eyes", "spider_iris", "spider_shine", "spider_blush",
                "leg_upper", "leg_lower", "tile", "egg_sac", "egg_silk", "dewdrop", "web_small", "web_large", "nest",
                "die_body", "die_pips", "queen_body", "queen_eyes", "queen_shine", "queen_crown", "queen_upper", "queen_lower",
                "rocks", "trunk", "blossom", "flowers", "snow", "cracks", "fall", "pine_wood", "pine_leaves", "reeds", "bark", "blossom_light", "blossom_shade", "flower_hearts", "island", "grass", "koi", "koi_patch", "koi_tail", "gate", "gate_cap", "lantern", "lantern_caps"))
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
        Group all = new Group(new AmbientLight(Color.WHITE), board, die.node, queen.node, pieces, puffs.node, life.farMist, life.petals, life.halos, life.nearMist, burst.node);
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

    /** The scene answers: a spider hops, a lantern swings, a tree loses petals, the queen threatens, and the water ripples. */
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
        double side = half + 0.7;
        if (table == null || Math.abs(table.getX()) < side && table.getZ() < side && table.getZ() > -side - APRON) return;
        Point3D water = Motion.meet(eye, way, WATER * half / 7.5);
        if (water != null) life.ripple(water.getX(), water.getZ(), true);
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
        things.add(new Thing(() -> new Point3D(die.at.getX(), -0.4, die.at.getZ()), 0.75, () -> { if (die.waits) onDie.run(); }));
        things.add(new Thing(() -> new Point3D(queen.at.getX(), -1.6, queen.at.getZ()), 2.1, () -> queen.threaten()));
        view.home();
        die.hide();
        queen.sit();
        burst.write();

        double size = 2 * half + 1.0;
        Drawing still = new Drawing();
        still.cel(ObjModel.box(1.7 * half, 1.6, 1.7 * half), WINE.interpolate(NIGHT, 0.5), new Translate(0, 2, 0));
        still.cel(ObjModel.box(size + 0.4, 0.34, size + APRON + 0.4), GOLD, new Translate(0, 1.12, -APRON / 2));
        still.cel(ObjModel.box(size, 0.9, size + APRON), WINE, new Translate(0, 0.72, -APRON / 2));
        double fit = half * 1.36 / 12;
        // The web ends at the table's edge: the corners reach it, the rest is under the squares.
        if (rings == 0) still.flat(models.get("web_large").within((half + 0.45) / fit), GOLD.interpolate(WINE, 0.35), new Translate(0, 0.25, 0), new Scale(fit, 1, fit));

        Map<java.awt.Color, List<double[]>> tiles = new HashMap<>();
        java.util.Set<Long> taken = new java.util.HashSet<>();
        for (Cell c : cells) {
            tiles.computeIfAbsent(c.color == null ? java.awt.Color.WHITE : c.color, k -> new ArrayList<>())
                    .add(new double[] {worldX(c.x + 0.5), worldZ(c.y + 0.5)});
            taken.add(key(c.x, c.y));
        }
        for (Map.Entry<java.awt.Color, List<double[]>> e : tiles.entrySet())
            still.cel(models.get("tile").repeated(e.getValue()), e.getKey().equals(java.awt.Color.WHITE) ? SILK : fx(e.getKey()));

        // Screentone that gets stronger toward the edges of the table, and waves between the castles. What lies under a square is left out.
        java.util.function.BiPredicate<Double, Double> hidden = (x, z) -> taken.contains(key((int) Math.floor(x + 7.5), (int) Math.floor(7.5 - z)))
                || castles.stream().anyMatch(c -> Math.hypot(worldX(c.x) - x, worldZ(c.y) - z) < 1.9);
        double wide = size / 2 - 0.12, front = -size / 2 - APRON + 0.12, behind = size / 2 - 0.12;
        still.flat(new Flat().tone(-wide, front, wide, behind, 0.42, (x, z) -> {
            double in = Math.min(wide - Math.abs(x), Math.min(behind - z, z - front));
            return in < 0.1 || hidden.test(x, z) ? 0 : 0.185 * (1 - in / 2.6);
        }).model(), WINE.interpolate(NIGHT, 0.5), new Translate(0, 0.262, 0));
        if (rings > 0) still.flat(new Flat().waves(-wide + 1, front + 1.2, wide - 1, behind - 1, 0.62,
                (x, z) -> hidden.test(x - 0.5, z + 0.3) && hidden.test(x + 0.5, z + 0.3) ? 0 : 0.03).model(), GOLD.interpolate(WINE, 0.72), new Translate(0, 0.258, 0));

        for (Cell c : cells) if (c.mark == Mark.WEB)
            still.flat(models.get("web_small"), GOLD.interpolate(WINE, 0.35), new Translate(worldX(c.x + 0.5), 0, worldZ(c.y + 0.5)));
        for (Castle c : castles) {
            Translate at = new Translate(worldX(c.x), 0, worldZ(c.y));
            still.flat(new Flat().dot(0, 0, 2.1).model(), fx(c.color).interpolate(SILK, 0.55), at, new Translate(0, -0.03, 0));
            still.inked(models.get("nest"), fx(c.color), 0.03, at, new Scale(1, 1.5, 1));
        }
        // The queen's own web, tied to the back right corner of the table, and the one in the middle.
        still.flat(models.get("web_small"), GOLD.interpolate(WINE, 0.25), new Translate(half + Queen.OUT_X, 0.1, half + Queen.OUT_Z), new Rotate(22.5, Rotate.Y_AXIS), new Scale(9.5, 3.5, 9.5));
        still.flat(models.get("web_small"), GOLD, new Translate(0, -0.01, 0), new Scale(3.6, 1.6, 3.6));
        Node moving = garden(still);
        Group all = still.views(9000);
        all.setMouseTransparent(true);
        board.getChildren().addAll(all, moving);
        for (Cell c : cells) if (c.mark != Mark.NONE && c.mark != Mark.WEB) board.getChildren().add(mark(c));
        for (Castle c : castles) castle(c);
        double s = half / 7.5;
        // The water shines around the moon, and the table stands above it in its own shadow.
        board.getChildren().add(1, lying(Depth3D.water(2.6 * s, 14.6 * s, size / 2, APRON), 2 * Depth3D.WIDE, 2 * Depth3D.WIDE, new Translate(0, WATER * s - 0.012, 0)));
        board.getChildren().add(lying(Depth3D.table(size / 2, APRON, castles.stream().map(c -> new double[] {worldX(c.x), worldZ(c.y)}).toList()),
                size, size + APRON, new Translate(0, -0.003, -APRON / 2)));

        aim();
    }

    /** The moonlit water around the board, with rocks, a shrine gate and paper lanterns. */
    private Node garden(Drawing still) {
        double s = half / 7.5;
        Scale big = new Scale(s, s, s);
        Group g = new Group();
        g.getTransforms().add(big);
        double mx = 2.6, mz = 14.6;
        still.flat(new Flat().dot(0, 0, 70).model(), NIGHT, big, new Translate(0, WATER, 0));
        still.flat(new Flat().dot(mx, mz, 4.1).model(), MOON, big, new Translate(0, WATER - 0.06, 0));
        for (double[] c : new double[][] {{-1.6, 0.9, 0.7}, {1.7, -0.6, 0.55}, {0.4, 2.3, 0.4}, {-0.7, -2.2, 0.45}})
            still.flat(new Flat().arc(mx + c[0], mz + c[1], c[2] / 2, c[2], 0, 2 * Math.PI, 28).model(), Color.web("#f6dca6"), big, new Translate(0, WATER - 0.08, 0));
        // Its light is drawn as screentone: big dots near the moon, small ones far away.
        still.flat(new Flat().tone(mx - 11, mz - 11, mx + 11, mz + 9, 0.66, (x, z) -> {
            double far = Math.hypot(x - mx, z - mz);
            return far < 4.2 ? 0 : 0.33 * (1 - (far - 4.2) / 6.2);
        }).model(), NIGHT.interpolate(MOON, 0.38), big, new Translate(0, WATER - 0.03, 0));
        still.flat(new Flat().waves(-22, -12, 22, 12, 0.95, (x, z) -> {
            double left = Math.hypot((x + 14) / 5.5, (z + 1) / 6.5), right = Math.hypot((x - 14.5) / 5, (z + 3) / 6);
            return 0.075 * (1 - Math.min(left, right));
        }).model(), NIGHT.interpolate(Color.web("#8f7fe0"), 0.42), big, new Translate(0, WATER - 0.02, 0));
        still.inked(models.get("rocks"), Color.web("#43347a"), 0.07, big).cel(models.get("snow"), Color.web("#cfc3f2"), big)
                .flat(models.get("cracks"), Color.web("#1d1440"), big).flat(models.get("fall"), Color.web("#efe9ff"), big)
                .inked(models.get("pine_wood"), Color.web("#4a2a45"), 0.03, big).inked(models.get("pine_leaves"), Color.web("#2f7468"), 0.035, big)
                .cel(models.get("reeds"), Color.web("#3c8a74"), big);
        still.inked(models.get("gate"), Color.web("#c8313f"), 0.045, big).inked(models.get("gate_cap"), Color.web("#3a1a46"), 0.045, big);

        // What moves: ripples across the moon and beside it, stars, trees, and the lanterns on the gate.
        life.waves.clear();
        life.twinkles.clear();
        life.sways.clear();
        life.swings.clear();
        life.halos.getChildren().clear();
        life.farMist.getChildren().clear();
        life.nearMist.getChildren().clear();
        life.drifts.clear();
        for (double[] m : MIST) {
            ImageView v = new ImageView(mistPicture);
            Translate drift = new Translate();
            v.getTransforms().addAll(big, new Translate(m[0], WATER - m[1], m[2]), drift, new Rotate(-PITCH, Rotate.X_AXIS),
                    new Scale(m[3] / mistPicture.getWidth(), m[4] / mistPicture.getHeight(), 1), new Translate(-mistPicture.getWidth() / 2, -mistPicture.getHeight() / 2, 0));
            (life.drifts.size() < MIST_BEHIND ? life.farMist : life.nearMist).getChildren().add(v);
            life.drifts.add(drift);
        }
        for (boolean across : new boolean[] {true, false}) {
            Drawing d = new Drawing();
            for (int i = 0; i < (across ? 4 : 5); i++)
                d.flat(ObjModel.box(across ? 5.2 - i : 1.6 + 0.3 * (i % 3), 0.004, across ? 0.16 : 0.09), across ? NIGHT : MOON.interpolate(NIGHT, 0.45),
                        new Translate(mx + (across ? 0.6 * (i % 2) : (i % 2 == 0 ? -1 : 1) * (10.5 + i)), WATER - 0.1, across ? mz - 1.7 - 0.72 * i : mz - 8 + 2.2 * i));
            MeshView v = d.view();
            Translate at = new Translate();
            v.getTransforms().add(at);
            life.waves.add(at);
            g.getChildren().add(v);
        }
        double[][] stars = {{-7.2, 13.6, 0.5}, {9.4, 15.6, 0.62}, {-13.5, 1.5, 0.45}, {-11.8, -4.5, 0.4}, {12.4, -6.2, 0.42}};
        for (double[] star : stars) {
            MeshView v = new Drawing().flat(new Flat().sparkle(0, 0, star[2]).model(), MOON).view();
            Scale twinkle = new Scale(1, 1, 1);
            v.getTransforms().addAll(new Translate(star[0], WATER - 0.05, star[1]), twinkle);
            life.twinkles.add(twinkle);
            g.getChildren().add(v);
        }
        Drawing tree = new Drawing().inked(models.get("trunk"), Color.web("#4a2a45"), 0.045).flat(models.get("bark"), Color.web("#a9808f"))
                .cel(models.get("island"), Color.web("#5a489a")).cel(models.get("grass"), Color.web("#3c8a74"))
                .inked(models.get("blossom"), Color.web("#f0b9bb"), 0.05).flat(models.get("blossom_light"), Color.web("#fde4dc"))
                .flat(models.get("blossom_shade"), Color.web("#c98399")).flat(models.get("flowers"), Color.web("#fffaf0")).flat(models.get("flower_hearts"), Color.web("#c8506a"));
        MeshView first = tree.view();
        for (double[] t : TREES) {
            MeshView v = new MeshView(first.getMesh());
            v.setMaterial(first.getMaterial());
            Rotate sway = new Rotate(0, Rotate.Z_AXIS);
            v.getTransforms().addAll(new Translate(t[0], 0, t[1]), new Scale(t[2], t[2], t[2]), sway);
            life.sways.add(sway);
            int n = life.sways.size() - 1;
            things.add(new Thing(() -> new Point3D(t[0] * s, -2.6 * t[2] * s, t[1] * s), 2 * s * t[2], () -> life.rustle(n, t[0] * s, -3 * t[2] * s, t[1] * s)));
            g.getChildren().add(v);
        }
        Color paper = Color.web("#ffc866"), cap = Color.web("#3a1a46");
        for (double[] l : LANTERNS) {
            Translate at = new Translate(l[0], -l[2], l[1]);
            life.halos.getChildren().add(halo(l[0] * s, (-l[2] + 0.72) * s, l[1] * s, 1.9 * s));
            int lamp = life.halos.getChildren().size() - 1;
            things.add(new Thing(() -> new Point3D(l[0] * s, (-l[2] + 0.72) * s, l[1] * s), 0.8 * s, () -> life.lit[lamp] = 1));
            if (l[3] == 0) {
                still.inked(models.get("lantern"), paper, 0.035, big, at).cel(models.get("lantern_caps"), cap, big, at);
                continue;
            }
            MeshView v = new Drawing().inked(models.get("lantern"), paper, 0.035).cel(models.get("lantern_caps"), cap).view();
            Rotate swing = new Rotate(0, Rotate.Z_AXIS);
            v.getTransforms().addAll(at, swing);
            life.swings.add(swing);
            g.getChildren().add(v);
        }
        g.getChildren().addAll(life.fish(), life.rings);
        life.scatter(s);
        g.setMouseTransparent(true);
        return g;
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


    private Node mark(Cell c) {
        Group g = new Group();
        switch (c.mark) {
            case EGG -> g.getChildren().add(new Drawing().inked(models.get("egg_sac"), fx(c.tint), 0.018).flat(models.get("egg_silk"), GOLD).view());
            case DEW -> g.getChildren().add(new Drawing().inked(models.get("dewdrop"), fx(c.tint), 0.018).view());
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
        MeshView glow = cel("nest", GOLD);
        glow.getTransforms().addAll(at, new Translate(0, 0.06, 0), new Scale(1.15, 1.2, 1.15));
        glow.setVisible(false);
        glow.setUserData(c.color);
        glows.add(glow);
        Cylinder shade = new Cylinder(2.36, 0.004, 48);
        shade.setMaterial(paint(SHADE));
        shade.getTransforms().addAll(at, new Translate(0.14, 0.254, -0.16));
        board.getChildren().addAll(shade, glow);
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
            // A spider that goes back to its castle was captured: the queen kicks it there.
            if (s.castle && !spider.castle && !now) queen.kick(spider);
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
     * Rolls the die in front of the board.
     *
     * @param value 1 to 6
     */
    void roll(int value) {
        die.roll(value);
        wake();
    }

    /** @param awake false while the game is paused: then nothing on the board moves by itself */
    void setWaiting(boolean waits) {
        die.wait(waits);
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
        // The lines of the picture after the parts of the body: lower legs, ink, and the light rim around the ink.
        int lines = parts.size() + 3;
        for (int i = 0; i < parts.size(); i++) body.add(models.get(parts.get(i)).cel(i, lines));
        ObjModel upper = models.get("leg_upper"), lower = models.get("leg_lower"), round = models.get("spider_body"),
                trunk = ObjModel.join(List.of(round, models.get("spider_face")));
        ObjModel uppers = upper.posed(hips(HIPS, 0.17, 0, 0)), lowers = lower.posed(hips(HIPS, 0.17, 0.17, -0.13));
        body.add(models.get("spider_face").cel(0, lines));
        ObjModel colors = ObjModel.join(body);
        meshes.put("spider", rimmed(colors, trunk, round, lines));
        meshes.put("spider_still", rimmed(ObjModel.join(List.of(colors, uppers.cel(0, lines), lowers.cel(lines - 3, lines))),
                ObjModel.join(List.of(trunk, uppers, lowers)), round, lines));
        meshes.put("upper", inked(upper.cel(0, lines), upper, lines));
        meshes.put("lower", inked(lower.cel(lines - 3, lines), lower, lines));
    }

    /** A colored part with its ink line, and a thin light line around the body, like a sticker: so it stands out on every square. The legs have no light line; between them it was only noise. */
    private static TriangleMesh rimmed(ObjModel colored, ObjModel shape, ObjModel rim, int lines) {
        return ObjModel.join(List.of(colored, shape.outline(0.014).cel(lines - 2, lines), rim.outline(0.030).cel(lines - 1, lines))).mesh();
    }

    private static TriangleMesh inked(ObjModel colored, ObjModel shape, int lines) {
        return ObjModel.join(List.of(colored, shape.outline(0.014).cel(lines - 2, lines))).mesh();
    }

    /** A model in the three tones of one color. */
    private MeshView cel(String model, Color c) {
        MeshView v = new MeshView(meshes.computeIfAbsent(model + " cel", k -> models.get(model).cel(0, 1).mesh()));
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
        private final List<MeshView> skins = new ArrayList<>();
        private final PhongMaterial open, shut;
        private double nextBlink = 600 + 5000 * Math.random(), blink = -1;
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
        /** Waits for the queen's kick; what comes after it is kept in the way. */
        private boolean held;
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
            Color c = fx(s.color);
            PhongMaterial skin = materials.computeIfAbsent("spider " + c, k -> Cel.material(tones(c, false)));
            open = skin;
            shut = materials.computeIfAbsent("asleep " + c, k -> Cel.material(tones(c, true)));
            body.getChildren().addAll(legs, stillLegs);
            skins.add(view("spider_still", skin));
            skins.add(view("spider", skin));
            stillLegs.getChildren().add(skins.get(0));
            legs.getChildren().add(skins.get(1));
            for (int side = -1; side <= 1; side += 2) {
                for (double[] h : HIPS) {
                    Rotate turn = new Rotate(-(side > 0 ? h[2] : 180 - h[2]), Rotate.Y_AXIS);
                    Rotate sweep = new Rotate(0, Rotate.Y_AXIS), up = new Rotate(0, Rotate.Z_AXIS);
                    Group lower = new Group(view("lower", skin));
                    Rotate knee = new Rotate(0, Rotate.Z_AXIS);
                    lower.getTransforms().addAll(new Translate(0.17, -0.13, 0), drawn(knee, blend));
                    knees.add(knee);
                    Group l = new Group(view("upper", skin), lower);
                    l.getTransforms().addAll(new Translate(h[0] * side, -0.17, h[1]), turn, drawn(sweep, blend), drawn(up, blend));
                    swing.add(sweep);
                    raise.add(up);
                    legs.getChildren().add(l);
                }
            }
            legs.setVisible(false);
            blend.add(lift.yProperty(), liftNow.yProperty());
            body.getTransforms().addAll(liftNow, drawn(heading, blend), drawn(roll, blend), drawn(lean, blend), drawn(shape, blend), new Translate(0, -0.25, 0), tumble, new Translate(0, 0.25, 0), new Scale(1.56, 1.56, 1.56));
            shadow.setMaterial(paint(SHADE));
            shadow.setTranslateY(-0.033);   // above the floor of a castle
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
            label = new ImageView(numbers.computeIfAbsent(number, n -> t.snapshot(clear, null)));
            double w = label.getImage().getWidth(), h = label.getImage().getHeight();
            label.getTransforms().addAll(new Translate(0, -0.80, 0.34), new Rotate(-PITCH, Rotate.X_AXIS),
                    new Scale(0.0068, 0.0068, 0.0068), new Translate(-w / 2, -h / 2, 0));
            label.translateYProperty().bind(liftNow.yProperty());   // or a hop would hide the number
            node.getChildren().addAll(shadow, lying(spiderShadow, 1.5, 1.7, thrown, thrownSize), ring, body, thread, label);
            node.getTransforms().addAll(at, drawn(size, blend));
            node.setUserData(this);
            goalX = Double.NaN;
        }

        /** The lines of the spider's picture: skin, marking, eyes, iris, the lights in the eyes, cheeks, lower legs. */
        private static List<Cel.Tone> tones(Color c, boolean asleep) {
            Color lid = Cel.tone(c, 0);
            return List.of(new Cel.Tone(c, false), new Cel.Tone(SILK, true), new Cel.Tone(asleep ? lid : Color.web("#23102c"), true),
                    new Cel.Tone(asleep ? lid : Color.web("#ffb648"), true), new Cel.Tone(asleep ? lid : Color.WHITE, true),
                    new Cel.Tone(Color.web("#ff9aa0"), true),
                    new Cel.Tone(c.interpolate(Color.web("#2a1038"), 0.16), false), new Cel.Tone(INK, true), new Cel.Tone(Color.web("#fff6e6"), true));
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
            burst.lines(at.getX(), at.getZ());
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

        /** A click on it: a happy hop. */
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

        /** The small movements between the turns: all blink and breathe, one that can be chosen hops, others look around, wave or stretch. */
        void live(double ms, double now) {
            blink(ms);
            if (!isWaiting()) return;
            double breath = 0.022 * Math.sin(now * 0.0032 + 1.9 * number + at.getX());
            if (movable) hopInPlace(Motion.cycle(now / 820 + 0.23 * number));
            else if (mood >= 0) habit(ms);
            else form(breath);
        }

        private void blink(double ms) {
            nextBlink -= ms;
            if (nextBlink < 0 && blink < 0) {
                blink = 120;
                skins.forEach(v -> v.setMaterial(shut));
            } else if (blink >= 0) {
                blink -= ms;
                if (blink >= 0) return;
                skins.forEach(v -> v.setMaterial(open));
                nextBlink = Math.random() < 0.2 ? 130 : 1800 + 4200 * Math.random();
            }
        }

        /** Crouch, jump, land: the weight goes down before it goes up. */
        private void hopInPlace(double k) {
            double up = 0, flat;
            if (k < 0.26) flat = 0.17 * Math.sin(Math.PI / 2 * k / 0.26);
            else if (k < 0.68) {
                double t = (k - 0.26) / 0.42;
                up = 4 * t * (1 - t);
                flat = 0.17 - 0.30 * Motion.soft(t * 4) + 0.10 * t;
            } else flat = 0.20 * Math.exp(-6 * (k - 0.68) / 0.32) * Math.cos(9 * (k - 0.68) / 0.32);
            lift.setY(-0.34 * up);
            form(flat);
            shadow(up * 0.34);
            hang(up);
            ring.setScaleX(1.12 - 0.12 * up);
            ring.setScaleZ(1.12 - 0.12 * up);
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
                // It waves with a front leg.
                double up = Math.min(1, 5 * Math.min(k, 1 - k));
                int front = moodTurn > 0 ? 4 : 0;
                hang(0);
                raise.get(front).setAngle(-52 * up);
                knees.get(front).setAngle(up * (-14 + 26 * Math.sin(k * 32)));
                roll.setAngle((front == 0 ? -5 : 5) * up);
                form(0);
            } else if (habit == 3) {
                hopInPlace(k);
                heading.setAngle(moodFrom + 360 * Motion.soft((k - 0.26) / 0.42));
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

        /** Under the spider it is darkest. The moon throws a second shadow, which moves away while the spider is above the board. */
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
                    cower(ms);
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
                blend.cut(first.kicked ? 0 : SOFT_MS);
                next(true);
                if (hop.kicked) bounce.push(-0.5);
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
            if (hop.kicked) fly(k);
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
            hop = slowStart || slowEnd ? new Hop(h.x, h.z, h.ms * Motion.GENTLE, false, h.kicked) : h;
            fromX = at.getX();
            fromZ = at.getZ();
            mood = -1;
            queen.watch(this);
            if (!h.kicked) view.accompany(h.x, h.z);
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

        /** Kicked: it spins through the air with loose legs, and bounces twice when it comes down in its castle. */
        private void fly(double k) {
            Motion.Fall f = Motion.fall(k, FLY_TIMES, FLY_HEIGHTS, FLY_LEFT, true);
            place(1 - f.left());
            lift.setY(-f.height());
            shadow(f.height());
            boolean down = k >= FLY_TIMES[0];
            if (down && tumble.getAngle() != 0) {
                bounce.push(0.55);
                puffs.at(at.getX(), at.getZ(), 1);
            }
            tumble.setAngle(down ? 0 : -1080 * k / FLY_TIMES[0]);
            double end = toTurn + Math.IEEEremainder(180 - toTurn, 360);
            heading.setAngle(down ? toTurn + (end - toTurn) * Motion.soft((k - FLY_TIMES[0]) / (1 - FLY_TIMES[0])) : toTurn);
            form(0);
            show(true);
            for (int i = 0; i < swing.size(); i++) {
                double loose = down ? 0.4 : 1;
                swing.get(i).setAngle(loose * 26 * Math.sin(k * 41 + 1.7 * i));
                raise.get(i).setAngle(loose * (-20 + 24 * Math.sin(k * 33 + 2.3 * i)));
                knees.get(i).setAngle(loose * 22 * Math.sin(k * 37 + 0.9 * i));
            }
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

        private final Cylinder shade = new Cylinder(0.42, 0.002, 32);
        private final Group node = new Group();
        private final Translate at = new Translate();
        private final Rotate heading = new Rotate(WATCH, Rotate.Y_AXIS), rear = new Rotate(0, Rotate.X_AXIS);
        private final List<Rotate> swing = new ArrayList<>(), raise = new ArrayList<>(), knees = new ArrayList<>();
        private final Translate lift = new Translate();
        private final Scale shape = new Scale(1, 1, 1);
        private final Motion.Spring bounce = new Motion.Spring(2.7, 0.27);
        private boolean landed, onLegs;
        private final Motion.Blend blend = new Motion.Blend();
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
            Group trunk = new Group(view("queen_body", skin("queen_body")), new Drawing().ink(models.get("queen_body"), 0.0065)
                    .inked(models.get("queen_eyes"), Color.web("#ff3355"), 0.004).flat(models.get("queen_shine"), Color.WHITE).inked(models.get("queen_crown"), GOLD, 0.004).view());
            trunk.getTransforms().add(breath);
            Group body = new Group(trunk, legs, stillLegs);
            shade.setMaterial(paint(SHADE));
            shade.setTranslateY(-0.004);
            stillLegs.getChildren().addAll(view("queen_upper_still", upSkin), view("queen_upper_still_ink", ink),
                    view("queen_lower_still", lowSkin), view("queen_lower_still_ink", ink));
            for (int side = -1; side <= 1; side += 2) {
                for (double[] h : LEGS) {
                    Rotate sweep = new Rotate(0, Rotate.Y_AXIS), up = new Rotate(0, Rotate.Z_AXIS);
                    Group lower = new Group(view("queen_lower", lowSkin), inked("queen_lower", 0.0065));
                    Rotate knee = new Rotate(0, Rotate.Z_AXIS);
                    lower.getTransforms().addAll(new Translate(0.26, -0.215, 0), drawn(knee, blend));
                    knees.add(knee);
                    Group l = new Group(view("queen_upper", upSkin), inked("queen_upper", 0.0065), lower);
                    l.getTransforms().addAll(new Translate(h[0] * side, -0.22, h[1]),
                            new Rotate(-(side > 0 ? h[2] : 180 - h[2]), Rotate.Y_AXIS), drawn(sweep, blend), drawn(up, blend));
                    swing.add(sweep);
                    raise.add(up);
                    legs.getChildren().add(l);
                }
            }
            body.getTransforms().addAll(lift, drawn(shape, blend), new Translate(0, 0, -0.2), drawn(rear, blend), new Translate(0, 0, 0.2));
            node.getChildren().addAll(shade, lying(spiderShadow, 1.25, 1.4, new Translate(0.6 * CAST_X, -0.005, 0.6 * CAST_Z)), body);
            node.getTransforms().addAll(at, heading, new Scale(SIZE, SIZE, SIZE));
            node.setMouseTransparent(true);   // she never gets in the way of choosing a spider
        }

        /** Puts her on her place behind the board at once. */
        void sit() {
            waiting.clear();
            drama.stop();
            victim = null;
            away = false;
            at.setX(half + OUT_X);
            at.setZ(half + OUT_Z);
            watch = WATCH;
            heading.setAngle(WATCH);
            still();
            blend.jump();
        }

        void kick(Spider s) {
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
                pose(0.62 * Math.sin(Math.PI * k) + 0.08 * Math.sin(k * 40) * Math.sin(Math.PI * k));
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
            if (victim == null && !away) {
                victim = waiting.poll();
                if (victim == null) return swings;
                if (victim.held) leapTo(victim);
                else victim = null;
                return true;
            }
            // The last moment before the blow is slow; what comes before is faster, so the sound still fits.
            done += ms * (victim == null || done >= KICK_MS ? 1 : done < SLOW_FROM ? 1.25 : SLOW);
            if (victim != null) {
                attack();
                return true;
            }
            double k = Math.min(1, done / LEAP_MS);
            move(k);
            if (k >= 1) {
                away = false;
                still();
                land(0.5);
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
            landed = false;
            view.follow(s.at.getX(), s.at.getZ());
            drama.tension(true);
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

        /** She crouches, shoots off, folds her legs in the air and reaches for the ground before she lands. */
        private void move(double k) {
            double crouch = 0.27, t = Math.max(0, (k - crouch) / (1 - crouch)), up = 4 * t * (1 - t);
            at.setX(fromX + (toX - fromX) * t);
            at.setZ(fromZ + (toZ - fromZ) * t);
            lift.setY(-3.0 * up / SIZE);
            shade.setScaleX(1 - 0.35 * up);
            shade.setScaleZ(1 - 0.35 * up);
            // She turns to where she leaps, and on the way to where she will look next.
            double look = victim == null ? WATCH : kickTurn;
            double end = toTurn + Math.IEEEremainder(look - toTurn, 360);
            heading.setAngle(t == 0 ? fromTurn + (toTurn - fromTurn) * Motion.soft(k / crouch) : toTurn + (end - toTurn) * Motion.soft((t - 0.15) / 0.75));
            double down = Motion.soft(k / crouch);
            form(t == 0 ? 0.24 * down : 0.24 - 0.42 * Motion.soft(t * 5) + 0.16 * t);
            rear.setAngle(t == 0 ? -5 * down : 17 * (1 - t) - 9 * t);
            double fold = Math.sin(Math.PI * Math.min(1, t * 1.15)), forward = Motion.soft((t - 0.55) / 0.4) * (t < 1 ? 1 : 0);
            for (int i = 0; i < raise.size(); i++) {
                boolean front = i % 4 < 2;
                raise.get(i).setAngle(-26 * fold);
                knees.get(i).setAngle(30 * fold * (1 - forward));
                swing.get(i).setAngle((i < 4 ? 1 : -1) * (front ? 26 : 10) * (forward - 0.8 * fold * (1 - forward)));
            }
        }

        private void land(double hard) {
            bounce.push(0.30 * hard);
            view.shake(0.45 * hard);
            for (int i = 0; i < 3; i++) puffs.at(at.getX() + 1.5 * Math.cos(2.1 * i + 0.5), at.getZ() + 1.5 * Math.sin(2.1 * i + 0.5), 1.7 * hard);
        }

        /** Leap, rear up, kick, and leave. */
        private void attack() {
            if (done < LEAP_MS) {
                move(done / LEAP_MS);
                return;
            }
            if (!landed) {
                landed = true;
                move(1);
                raise.forEach(l -> l.setAngle(0));
                swing.forEach(l -> l.setAngle(0));
                knees.forEach(l -> l.setAngle(0));
                blend.cut(90);
                land(1);
            }
            heading.setAngle(kickTurn);
            double k = (done - LEAP_MS) / (KICK_MS - LEAP_MS);
            if (k < 1) {
                // Slowly up, a moment of stillness, and down so fast that the eye only sees the end.
                pose(k < 0.72 ? 1.12 * Motion.soft(k / 0.55) : 1.12 - 1.5 * Math.pow((k - 0.72) / 0.28, 2));
                form(0);
                return;
            }
            if (!struck) {
                struck = true;
                pose(-0.62);
                view.shake(1);
                burst.at(victim.at.getX(), victim.at.getZ());
                life.blow(victim.at.getX(), victim.at.getZ());
                bounce.push(-0.14);
                victim.held = false;
                frozen = HIT_MS;
                drama.flash();
                return;
            }
            double after = Math.min(1, (done - KICK_MS) / 300);
            pose(-0.62 * (1 - Motion.soft(after)));
            if (after >= 1) {
                victim = null;
                Spider next = waiting.peek();
                if (next == null) {
                    view.release();
                    drama.tension(false);
                    start(half + OUT_X, half + OUT_Z);
                }
                else away = false;
            }
        }

        /** 1 is reared up with the front legs high, below 0 the front legs are stretched out in front. */
        private void pose(double up) {
            double high = Math.max(0, up), out = Math.max(0, -up);
            rear.setAngle(29 * high - 11 * out);
            for (int side = 0; side < 2; side++) {
                int front = side * 4;
                raise.get(front).setAngle(-52 * high - 20 * out);
                knees.get(front).setAngle(24 * high - 46 * out);
                swing.get(front).setAngle((side == 0 ? 1 : -1) * (6 * high + 46 * out));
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

    /** The camera leans with the mouse, goes nearer when the queen attacks, and shakes when she kicks. */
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
            if (preview || queen.victim != null || queen.away) return;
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
            toX = 0.25 * wx;
            toZ = 0.25 * wz;
            toNear = 0.84;
            glance = 0;
            accompany(wx, wz);
        }

        void release() {
            toX = 0;
            toZ = 0;
            toNear = 1;
        }

        /** @param hard 1 for the kick, less for a landing */
        void shake(double hard) { shake = Math.max(shake, hard); }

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

    /** The star and the speed lines of the queen's kick, as in an anime fight. */
    private final class Burst {
        private static final double LAST = 640, STAR = 340;
        private final Translate at = new Translate();
        private final Scale size = new Scale(1, 1, 1), loud = new Scale(1, 1, 1);
        private final Rotate turn = new Rotate(0, Rotate.Z_AXIS), flicker = new Rotate(0, Rotate.Z_AXIS);
        private final Group star = new Group(star(9, 1.55, 0.62, 0, Color.web("#ffffff")), star(9, 1.2, 0.5, -0.02, Color.web("#ffd36b")),
                star(9, 0.7, 0.32, -0.04, Color.web("#ff5a6e")), lines());
        /** Lines from the edges of the picture to the blow, and the sound as manga writes it. */
        private final Group focus = new Group(), word = new Group(), node = new Group(star, focus, word);
        private double done = LAST;
        private boolean blow;

        Burst() {
            star.getTransforms().addAll(turn, size);
            focus.getChildren().addAll(rays(0, INK), rays(0.5, Color.web("#fff6dc")));
            focus.getTransforms().add(flicker);
            word.getTransforms().addAll(new Translate(-3.1, -2.7, -0.5), new Rotate(-13, Rotate.Z_AXIS), loud);
            // They are drawn last and over everything, wherever the board is.
            focus.setDepthTest(javafx.scene.DepthTest.DISABLE);
            word.setDepthTest(javafx.scene.DepthTest.DISABLE);
            node.getTransforms().addAll(at, new Rotate(-PITCH, Rotate.X_AXIS));
            node.setVisible(false);
            node.setMouseTransparent(true);
        }

        private MeshView rays(double shift, Color c) {
            Flat f = new Flat();
            for (int i = 0; i < 40; i++) {
                double a = 2 * Math.PI * (i + shift) / 40 + 0.05 * Math.sin(9.7 * i + 5 * shift);
                f.ray(a, 6.2 + 1.6 * Math.sin(4.3 * i + shift), 34, 0.012 + 0.012 * Math.abs(Math.sin(2.9 * i)));
            }
            MeshView v = new Drawing().flat(f.model(), c).view();
            v.setCullFace(CullFace.NONE);
            v.getTransforms().add(new Rotate(-90, Rotate.X_AXIS));   // it is made lying on the ground
            return v;
        }

        /** Letters can be drawn only on the JavaFX thread, and the board is made on another one. */
        void write() { if (word.getChildren().isEmpty()) word.getChildren().add(don()); }

        /** "Don!", the sound of a heavy blow. */
        private static ImageView don() {
            Text t = new Text("\u30C9\u30F3!");
            Font f = Font.loadFont(Board3D.class.getResourceAsStream("fonts/title.ttf"), 150);
            t.setFont(f == null ? Font.font(150) : f);
            t.setFill(Color.web("#fff6e6"));
            t.setStroke(Color.web("#b3203f"));
            t.setStrokeWidth(16);
            t.setStrokeLineJoin(javafx.scene.shape.StrokeLineJoin.ROUND);
            t.setStrokeType(javafx.scene.shape.StrokeType.OUTSIDE);
            SnapshotParameters clear = new SnapshotParameters();
            clear.setFill(Color.TRANSPARENT);
            ImageView v = new ImageView(t.snapshot(clear, null));
            v.getTransforms().addAll(new Scale(0.0125, 0.0125, 0.0125), new Translate(-v.getImage().getWidth() / 2, -v.getImage().getHeight() / 2));
            return v;
        }

        void at(double x, double z) {
            at.setX(x);
            at.setY(-1.3);
            at.setZ(z - 0.9);
            turn.setAngle(360 * Math.random());
            done = 0;
            blow = true;
        }

        /** Only the lines, for something that is worth a look. */
        void lines(double x, double z) {
            if (done < LAST && blow) return;
            at(x, z);
            blow = false;
        }

        boolean tick(double ms) {
            if (done >= LAST) return false;
            done += ms;
            double k = Math.min(1, done / STAR), size = k < 0.35 ? 0.4 + 2.1 * k / 0.35 : 2.5 * (1 - 0.9 * (k - 0.35) / 0.65);
            this.size.setX(size);
            this.size.setY(size);
            star.setVisible(blow && k < 1);
            word.setVisible(blow);
            // Drawn anew a few times in a second, as by hand.
            flicker.setAngle(9 * ((int) (done / 55) % 3));
            focus.setVisible(done < 250);
            double w = done < 90 ? 1.7 - 0.7 * done / 90 : 1 + 0.03 * Math.sin(done * 0.09), out = Motion.soft((done - 500) / 140);
            loud.setX(w * (1 - out));
            loud.setY(w * (1 - out));
            node.setVisible(done < LAST);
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
                    ball.setMaterial(paint(b % 3 == 0 ? Color.web("#d9c3cf") : Color.web("#fff3e2")));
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

    /** What moves when nobody plays: breathing, looking around, flames and dust in the candle light. */
    private final class Life {
        private static final int PETALS = 34;
        /** A cherry petal, a little bent, with a notch at its tip. */
        private static final double[][] PETAL = {{0, 0, -0.13}, {0.09, -0.03, 0}, {0.055, -0.02, 0.12}, {0, 0, 0.07}, {-0.055, -0.02, 0.12}, {-0.09, -0.03, 0}};
        private static final int[] PETAL_FACES = {0, 1, 3, 1, 2, 3, 0, 3, 5, 3, 4, 5};
        private final List<Scale> pulses = new ArrayList<>();
        private final List<Rotate> swings = new ArrayList<>();
        private final List<Translate> waves = new ArrayList<>();
        private final List<Scale> twinkles = new ArrayList<>();
        private final List<Rotate> sways = new ArrayList<>();
        private final Group petals = new Group(), halos = new Group(), farMist = new Group(), nearMist = new Group();
        private final List<Translate> drifts = new ArrayList<>();
        /** Of every petal: where it is, how it tumbles, and how fast it falls. */
        private final List<Translate> places = new ArrayList<>();
        private final javafx.geometry.Point3D[] axes = new javafx.geometry.Point3D[PETALS];
        private final TriangleMesh drawn;
        private final float[] corners = new float[PETALS * PETAL.length * 3];
        private final double[] speed = new double[PETALS];
        private double wide = 1;
        /** Where each petal is blown to by the queen's blow, in squares per millisecond. */
        private final double[] blownX = new double[PETALS], blownZ = new double[PETALS];
        private final Random random = new Random();
        private boolean on = true;
        /** The point of the board under the mouse, or null. */
        private Point3D mouse;
        /** How much each lantern and tree still moves from a touch, from 1 down to 0. */
        private final double[] lit = new double[LANTERNS.length], shaken = new double[TREES.length];
        /** Of every koi: the middle of its round, its size in both directions, and which way it swims. */
        private static final double[][] ROUNDS = {{-12.6, -2.5, 1.7, 4.2, 1}, {-12.2, -3.5, 2.6, 2.6, 1}, {13.4, -4.6, 1.9, 3.4, -1}, {1.4, 13.2, 3.6, 1.1, -1}};
        private static final int RINGS = 4;
        private static final double RING_MS = 1300;
        private final Group rings = new Group();
        private final double[] ringAge = new double[RINGS], swum = new double[ROUNDS.length], hurry = new double[ROUNDS.length];
        private final List<Translate> koi = new ArrayList<>();
        private final List<Rotate> course = new ArrayList<>(), tails = new ArrayList<>();
        private int nextRing;
        private double nextNotice, nextRipple = 1500;
        /** Where the waterfall meets the water, and if the next ring is there. */
        private static final double[] FALL = {-9.0, 11.3};
        private boolean splash;
        private double quiet, now, waited, nextLook = 900, nextThreat = 9000;

        Life() {
            List<Color> colors = List.of(Color.web("#ffd9d2"), Color.web("#f7b7b5"), Color.web("#fff0dc"));
            // All petals are one mesh that is drawn anew: many small things cost more than one that changes.
            int[] f = new int[PETALS * PETAL_FACES.length * 3];
            for (int i = 0; i < PETALS; i++) {
                places.add(new Translate());
                axes[i] = new javafx.geometry.Point3D(random.nextDouble() - 0.5, 0.4, random.nextDouble() - 0.5).normalize();
                speed[i] = 0.0005 + 0.0005 * random.nextDouble();
                for (int k = 0; k < PETAL_FACES.length; k++) {
                    f[3 * (i * PETAL_FACES.length + k)] = i * PETAL.length + PETAL_FACES[k];
                    f[3 * (i * PETAL_FACES.length + k) + 2] = i % 3;
                }
            }
            drawn = new ObjModel(corners, new float[] {0, -1, 0}, new float[] {0.5f, 1 / 6f, 0.5f, 0.5f, 0.5f, 5 / 6f}, f).mesh();
            MeshView v = new MeshView(drawn);
            v.setCullFace(CullFace.NONE);
            v.setMaterial(Cel.material(colors.stream().map(c -> new Cel.Tone(c, true)).toList()));
            petals.getChildren().add(v);
            petals.setMouseTransparent(true);
            halos.setMouseTransparent(true);
            farMist.setMouseTransparent(true);
            nearMist.setMouseTransparent(true);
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

        /** Koi swim around in the water; made again with the garden, as its colors are part of one picture. */
        Group fish() {
            koi.clear();
            course.clear();
            tails.clear();
            Group all = new Group();
            Color[][] looks = {{Color.web("#fff6e6"), Color.web("#e2532f")}, {Color.web("#f0be5c"), Color.web("#fff6e6")},
                {Color.web("#fff6e6"), Color.web("#3a1a46")}, {Color.web("#e2532f"), Color.web("#fff6e6")}};
            for (int i = 0; i < ROUNDS.length; i++) {
                MeshView body = new Drawing().inked(models.get("koi"), looks[i][0], 0.03).cel(models.get("koi_patch"), looks[i][1]).view();
                MeshView tail = new Drawing().inked(models.get("koi_tail"), looks[i][0], 0.03).view();
                Rotate beat = new Rotate(0, Rotate.Y_AXIS), turn = new Rotate(0, Rotate.Y_AXIS);
                Translate at = new Translate();
                tail.getTransforms().addAll(new Translate(0, 0, -0.55), beat);
                Group one = new Group(body, tail);
                one.getTransforms().addAll(at, turn, new Scale(1.35, 1.35, 1.35));
                swum[i] = 2.1 * i;
                koi.add(at);
                course.add(turn);
                tails.add(beat);
                all.getChildren().add(one);
            }
            rings.getChildren().clear();
            for (int i = 0; i < RINGS; i++) {
                MeshView v = new Drawing().flat(new Flat().arc(0, 0, 1, 0.07, 0, 2 * Math.PI, 36).arc(0, 0, 0.66, 0.05, 0, 2 * Math.PI, 28).model(), MOON.interpolate(NIGHT, 0.3)).view();
                v.setVisible(false);
                ringAge[i] = RING_MS;
                rings.getChildren().add(v);
            }
            return all;
        }

        /**
         * Rings on the water.
         *
         * @param x,z    where, in squares of the scene
         * @param touched true for a click, which also frightens the koi near it
         */
        void ripple(double x, double z, boolean touched) {
            double s = half / 7.5;
            MeshView v = (MeshView) rings.getChildren().get(nextRing);
            v.setTranslateX(x / s);
            v.setTranslateY(WATER - 0.13);
            v.setTranslateZ(z / s);
            ringAge[nextRing] = 0;
            nextRing = (nextRing + 1) % RINGS;
            if (!touched) return;
            for (int i = 0; i < koi.size(); i++)
                if (Math.hypot(koi.get(i).getX() - x / s, koi.get(i).getZ() - z / s) < 5.5) hurry[i] = 1;
        }

        /** A touched tree shakes, and a third of the petals fall from it. */
        void rustle(int tree, double x, double y, double z) {
            shaken[tree] = 1;
            for (int i = tree; i < PETALS; i += 3) {
                double a = 2 * Math.PI * random.nextDouble(), out = 1.9 * random.nextDouble();
                places.get(i).setX(x + out * Math.cos(a));
                places.get(i).setY(y - random.nextDouble());
                places.get(i).setZ(z + out * Math.sin(a));
                blownX[i] = 0.004 * Math.cos(a);
                blownZ[i] = 0.004 * Math.sin(a);
            }
        }

        private void swim(double ms) {
            for (int i = 0; i < koi.size(); i++) {
                double[] r = ROUNDS[i];
                hurry[i] *= Math.exp(-ms / 900);
                double pace = 1 + 5 * hurry[i];
                swum[i] += ms * pace * 0.00095 / Math.max(r[2], r[3]);
                double a = r[4] * swum[i], x = -r[2] * Math.sin(a) * r[4], z = r[3] * Math.cos(a) * r[4];
                koi.get(i).setX(r[0] + r[2] * Math.cos(a));
                koi.get(i).setY(WATER - 0.16);
                koi.get(i).setZ(r[1] + r[3] * Math.sin(a));
                double beat = Math.sin(now * 0.006 + 2 * i + 30 * hurry[i]);
                course.get(i).setAngle(Math.toDegrees(Math.atan2(x, z)) + 5 * beat);
                tails.get(i).setAngle(-24 * beat);
            }
            for (int i = 0; i < rings.getChildren().size(); i++) {
                Node v = rings.getChildren().get(i);
                ringAge[i] = Math.min(RING_MS, ringAge[i] + ms);
                double k = ringAge[i] / RING_MS, size = 0.25 + 1.9 * (1 - (1 - k) * (1 - k));
                v.setVisible(k < 1);
                v.setScaleX(size);
                v.setScaleZ(size);
            }
            if (now > nextRipple && !koi.isEmpty()) {
                nextRipple = now + 1300 + random.nextInt(900);
                splash = !splash;
                if (splash) {
                    ripple(FALL[0] * half / 7.5, FALL[1] * half / 7.5, false);
                    return;
                }
                Translate at = koi.get(random.nextInt(koi.size()));
                ripple(at.getX() * half / 7.5, at.getZ() * half / 7.5, false);
            }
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

        /** Puts the corners of a petal where they are after a turn around its axis. */
        private void turn(int petal, double angle) {
            javafx.geometry.Point3D a = axes[petal];
            Translate at = places.get(petal);
            double c = Math.cos(angle), s = Math.sin(angle);
            for (int k = 0; k < PETAL.length; k++) {
                double x = PETAL[k][0] * 1.35, y = PETAL[k][1] * 1.35, z = PETAL[k][2] * 1.35;
                double along = (a.getX() * x + a.getY() * y + a.getZ() * z) * (1 - c);
                int to = 3 * (petal * PETAL.length + k);
                corners[to] = (float) (at.getX() + x * c + (a.getY() * z - a.getZ() * y) * s + a.getX() * along);
                corners[to + 1] = (float) (at.getY() + y * c + (a.getZ() * x - a.getX() * z) * s + a.getY() * along);
                corners[to + 2] = (float) (at.getZ() + z * c + (a.getX() * y - a.getY() * x) * s + a.getZ() * along);
            }
        }

        /** The blow throws the petals away from it. */
        void blow(double x, double z) {
            for (int i = 0; i < PETALS; i++) {
                double dx = places.get(i).getX() - x, dz = places.get(i).getZ() - z, far = Math.max(1, Math.hypot(dx, dz));
                blownX[i] += 0.05 * dx / far / far;
                blownZ[i] += 0.05 * dz / far / far;
            }
        }

        /** A gust that takes all petals up and around the middle of the board. */
        void storm(double hard) {
            for (int i = 0; i < PETALS; i++) {
                double px = places.get(i).getX(), pz = places.get(i).getZ(), far = Math.max(2, Math.hypot(px, pz));
                blownX[i] += hard * 0.016 * (-pz - 0.5 * px) / far;
                blownZ[i] += hard * 0.016 * (px - 0.5 * pz) / far;
                places.get(i).setY(places.get(i).getY() - hard * 1.2 * Math.random());
            }
        }

        private void fall(double ms) {
            double calm = Math.exp(-ms / 420);
            for (int i = 0; i < PETALS; i++) {
                Translate p = places.get(i);
                p.setY(p.getY() + speed[i] * ms);
                p.setX(p.getX() + ms * (blownX[i] - 0.0006 - 0.0009 * Math.sin(now * 0.0016 + i)));
                p.setZ(p.getZ() + ms * blownZ[i]);
                blownX[i] *= calm;
                blownZ[i] *= calm;
                if (p.getY() > WATER) drop(p);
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
            fall(waited);
            swim(waited);
            notice();
            die.live(now);
            for (int i = 0; i < lit.length; i++) {
                lit[i] *= Math.exp(-waited / 1100);
                Node glow = halos.getChildren().get(i);
                glow.setScaleX(1 + 0.8 * lit[i]);
                glow.setScaleY(1 + 0.8 * lit[i]);
            }
            for (int i = 0; i < shaken.length; i++) shaken[i] *= Math.exp(-waited / 500);
            for (int i = 0; i < swings.size(); i++) swings.get(i).setAngle(7 * Math.sin(now * 0.0013 + 1.3 * i) + 34 * lit[i] * Math.sin(now * 0.0062));
            for (int i = 0; i < sways.size(); i++)
                sways.get(i).setAngle(0.9 * Math.sin(now * 0.0009 + 2 * i) + 0.3 * Math.sin(now * 0.0023 + i) + 3.5 * shaken[i] * Math.sin(now * 0.024));
            for (int i = 0; i < twinkles.size(); i++) {
                double t = 0.45 + 0.55 * Math.pow(Math.abs(Math.sin(now * 0.0011 + 1.3 * i)), 3);
                twinkles.get(i).setX(t);
                twinkles.get(i).setZ(t);
            }
            halos.setOpacity(0.86 + 0.09 * Math.sin(now * 0.004) + 0.05 * Math.sin(now * 0.011));
            for (int i = 0; i < waves.size(); i++) waves.get(i).setX(waves.get(i).getX() + 0.0007 * waited * Math.cos(now * 0.0006 + i));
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

    /** The Normal die: it is thrown over the middle of the board and ends on the table's front edge. */
    private final class Die {
        private final Group node = new Group(), cube = new Group();
        private final Translate at = new Translate();
        private final Rotate tumble = new Rotate(0, new javafx.geometry.Point3D(1, 0.35, 0.6)), slant = new Rotate(18, Rotate.Y_AXIS);
        private final Translate lift = new Translate();
        private final Cylinder shade = new Cylinder(0.56, 0.004, 24);
        private final Translate cast = new Translate(CAST_X, -0.015, CAST_Z);
        private double done = ROLL_MS;
        private int touched;
        /** It can be clicked to roll; then it lies on the front edge and hops now and then. */
        private boolean waits;
        private final Cylinder ring = new Cylinder(0.74, 0.02, 32);

        void wait(boolean w) {
            waits = w;
            ring.setVisible(w);
            if (!w || node.isVisible()) return;
            cube.getTransforms().setAll(faceUp(6));
            at.setX(0);
            at.setZ(-half - 0.95);
            tumble.setAngle(0);
            lift.setY(-0.36);
            node.setVisible(true);
        }

        void live(double now) {
            if (done < ROLL_MS || !node.isVisible()) return;
            double t = waits ? Motion.cycle(now / 2200) / 0.2 : 1, up = t < 1 ? 4 * t * (1 - t) : 0;
            lift.setY(-0.36 - 0.3 * up);
            slant.setAngle(18 + (t < 1 ? 90 * Motion.soft(t) : 0));
        }

        Die() {
            ring.setMaterial(paint(GOLD));
            ring.setTranslateY(-0.008);
            ring.setVisible(false);
            // Only the pips turn to the value: the light is part of the body's colors, and its top has to stay bright.
            cube.getChildren().add(new Drawing().flat(models.get("die_pips"), Color.web("#b3203f")).view());
            Group thrown = new Group(new Drawing().inked(models.get("die_body"), Color.web("#fffaf0"), 0.035).view(), cube);
            thrown.getTransforms().addAll(lift, tumble, slant, new Scale(0.95, 0.95, 0.95));
            shade.setMaterial(paint(SHADE));
            shade.setTranslateY(-0.012);
            node.getChildren().addAll(ring, shade, lying(dieShadow, 1.9, 1.9, cast), thrown);
            node.getTransforms().add(at);
            node.setVisible(false);
        }

        void hide() {
            node.setVisible(false);
            done = ROLL_MS;
        }

        private boolean six;

        void roll(int value) {
            cube.getTransforms().setAll(faceUp(value));
            six = value == 6;
            node.setVisible(true);
            slant.setAngle(18);
            ring.setVisible(false);
            done = 0;
            touched = 0;
        }

        boolean tick(double ms) {
            if (done >= ROLL_MS) return false;
            done = Math.min(ROLL_MS, done + ms);
            if (done >= ROLL_MS && six) {
                drama.say("SIX!", Color.web("#ffd36b"), 620);
                burst.lines(at.getX(), at.getZ());
            }
            double k = done / ROLL_MS;
            Motion.Fall f = Motion.fall(k, DIE_TIMES, DIE_HEIGHTS, DIE_LEFT, false);
            at.setX(4.6 * f.left());
            at.setZ(-half - 0.95 + 8.5 * f.left());
            // It turns as fast as it rolls, and stands higher while it is on an edge.
            double turn = 1000 * f.left();
            tumble.setAngle(turn);
            lift.setY(-0.36 - f.height() - 0.2 * Math.abs(Math.sin(Math.toRadians(2 * turn))) * Math.min(1, turn / 30));
            double size = 1 / (1 + 0.3 * f.height());
            cast.setX(CAST_X * (1 + 2 * f.height()));
            cast.setZ(CAST_Z * (1 + 2 * f.height()));
            shade.setScaleX(size);
            shade.setScaleZ(size);
            if (touched < 2 && k >= DIE_TIMES[touched]) puffs.at(at.getX(), at.getZ(), touched++ == 0 ? 0.9 : 0.5);
            return true;
        }
    }

    /** Runs something on the JavaFX thread. */
    static void later(Runnable r) { Platform.runLater(r); }
}
