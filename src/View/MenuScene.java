package View;

import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import javafx.animation.AnimationTimer;
import javafx.application.Platform;
import javafx.scene.Group;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.RadialGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Circle;
import javafx.scene.transform.Rotate;
import javafx.scene.transform.Scale;
import javax.swing.JComponent;

/**
 * The mother spider in the main menu (CR-40). She lies over the picture of {@link Scenery}: she breathes, feels her way
 * with her two front legs, the lantern flickers and embers rise. It runs only while the menu can be seen.
 */
final class MenuScene {
    private static final int EMBERS = 26;
    /** A leg is lifted once in this many seconds, for this long, this many degrees high. */
    private static final double EVERY = 6.4, LIFT_S = 1.1, LIFT = 7;
    private final Group all = new Group(), spider = new Group(), sparks = new Group();
    private final ImageView body = part("body"), left = part("left"), right = part("right");
    private final Rotate leftTurn = new Rotate(), rightTurn = new Rotate();
    private final Scale breath = new Scale();
    private final Circle flame = glow(Color.web("#ff9a3c")), eyes = glow(Color.web("#ff2008"));
    private final List<Circle> embers = new ArrayList<>();
    private final double[][] flight = new double[EMBERS][];
    private Rectangle2D.Double at = new Rectangle2D.Double(0, 0, 1, 1);
    private long started;
    private final AnimationTimer clock = new AnimationTimer() {
        @Override
        public void handle(long now) {
            if (started == 0) started = now;
            draw((now - started) / 1e9);
        }
    };

    private MenuScene() {
        left.getTransforms().add(leftTurn);
        right.getTransforms().add(rightTurn);
        spider.getTransforms().add(breath);
        spider.getChildren().addAll(body, eyes, right, left);
        Random random = new Random();
        for (int i = 0; i < EMBERS; i++) {
            Circle c = new Circle(1, Color.web(i % 3 == 0 ? "#ffd9a0" : "#ff8f38"));
            embers.add(c);
            // Start across and up, seconds for its way up, sway, size.
            flight[i] = new double[] {0.38 + 0.62 * random.nextDouble(), random.nextDouble(), 9 + 12 * random.nextDouble(), random.nextDouble() * 6, 0.8 + 1.5 * random.nextDouble()};
        }
        sparks.getChildren().addAll(embers);
        all.getChildren().addAll(flame, spider, sparks);
        all.setMouseTransparent(true);
        all.setVisible(false);
    }

    /**
     * Puts the spider over the menu. Called on the Swing thread.
     *
     * @param menu the menu, which fills the window
     */
    static void over(JComponent menu) {
        MenuScene s = new MenuScene();
        GameWindow.add(s.all);
        Runnable follow = () -> {
            boolean shown = menu.isShowing() && menu.getWidth() > 0;
            int w = menu.getWidth(), h = menu.getHeight();
            Platform.runLater(() -> s.show(shown, w, h));
        };
        menu.addHierarchyListener(e -> follow.run());
        menu.addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent e) { follow.run(); }
        });
    }

    private void show(boolean shown, int w, int h) {
        all.setVisible(shown);
        if (!shown) {
            clock.stop();
            return;
        }
        at = Scenery.place(w, h, true);
        put(MenuPlaces.BODY, body);
        put(MenuPlaces.LEFT, left);
        put(MenuPlaces.RIGHT, right);
        pivot(MenuPlaces.LEFT, leftTurn);
        pivot(MenuPlaces.RIGHT, rightTurn);
        breath.setPivotX(x(MenuPlaces.LEFT[3] / 2 + MenuPlaces.RIGHT[3] / 2));
        breath.setPivotY(y(MenuPlaces.BODY[1] + 0.5));
        flame.setCenterX(x(MenuPlaces.FLAME[0]));
        flame.setCenterY(y(MenuPlaces.FLAME[1]));
        flame.setRadius(at.width * 0.13);
        eyes.setCenterX(x(MenuPlaces.EYES[0]));
        eyes.setCenterY(y(MenuPlaces.EYES[1]));
        eyes.setRadius(at.width * 0.045);
        clock.start();
    }

    private double x(double part) { return at.x + part * at.width; }

    private double y(double part) { return at.y + part * at.height; }

    private void put(double[] place, ImageView v) {
        v.setX(x(place[0]));
        v.setY(y(place[1]));
        v.setFitWidth(place[2] * at.width);
    }

    private void pivot(double[] place, Rotate r) {
        r.setPivotX(x(place[3]));
        r.setPivotY(y(place[4]));
    }

    private static ImageView part(String name) {
        ImageView v = new ImageView(new Image(MenuScene.class.getResource("models/scene_" + name + ".png").toExternalForm()));
        v.setPreserveRatio(true);
        return v;
    }

    private static Circle glow(Color c) {
        return new Circle(1, new RadialGradient(0, 0, 0.5, 0.5, 0.5, true, CycleMethod.NO_CYCLE,
                new Stop(0, c.deriveColor(0, 1, 1, 0.5)), new Stop(0.4, c.deriveColor(0, 1, 1, 0.16)), new Stop(1, c.deriveColor(0, 1, 1, 0))));
    }

    private void draw(double t) {
        double in = Math.sin(t * 1.5);
        breath.setY(1 + 0.007 * in);
        breath.setX(1 + 0.003 * in);
        leftTurn.setAngle(lift(t, 2.2));
        rightTurn.setAngle(-lift(t, 5.1));
        flame.setOpacity(0.72 + 0.14 * Math.sin(t * 9.1) + 0.12 * Math.sin(t * 5.3 + 1) * Math.sin(t * 2.1));
        eyes.setOpacity(0.35 + 0.3 * Math.sin(t * 1.5 + 0.6));
        for (int i = 0; i < EMBERS; i++) {
            double[] f = flight[i];
            double way = (f[1] + t / f[2]) % 1;
            Circle c = embers.get(i);
            c.setCenterX(x(f[0] + 0.012 * Math.sin(t * 0.7 + f[3])));
            c.setCenterY(y(1.02 - way));
            c.setRadius(f[4]);
            c.setOpacity(Math.sin(Math.PI * way) * (0.65 + 0.3 * Math.sin(t * 6 + f[3])));
        }
    }

    /**
     * @param t     seconds since the menu came up
     * @param first when this leg is lifted for the first time, in seconds
     * @return how far the leg is lifted, in degrees: always a little, and now and then it feels its way and taps
     */
    static double lift(double t, double first) {
        double since = ((t - first) % EVERY + EVERY) % EVERY, part = since / LIFT_S;
        double tap = part >= 1 ? 0 : part < 0.65 ? Math.sin(part / 0.65 * Math.PI / 2) : Math.cos((part - 0.65) / 0.35 * Math.PI / 2);
        return 0.7 * Math.sin(t * 0.8 + first) + LIFT * tap * tap * (3 - 2 * tap);
    }
}
