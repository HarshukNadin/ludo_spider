package View;

import javafx.scene.Node;
import javafx.scene.SubScene;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.RadialGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.StrokeLineJoin;
import javafx.scene.shape.StrokeType;
import javafx.scene.text.Font;
import javafx.scene.text.Text;

/**
 * The dramatic moments, drawn flat over the 3D scene like a film (EI-UI-14): black bars and dark edges while the
 * queen attacks, one short flash for the slam, and big words for a six, a spider that gets home and a winner.
 * It never stops a click and hides itself when nothing happens.
 */
final class Drama {
    private static final Color INK = Color.web("#050406"), CREAM = Color.web("#f6e3b8");
    /** How high a bar is, as a part of the scene, and how long everything takes to come and go. */
    private static final double BAR = 0.075, COME_MS = 90, FLASH_MS = 130, OUT_MS = 180;

    private final Pane node = new Pane();
    private final Rectangle top = new Rectangle(), below = new Rectangle(), edges = new Rectangle(), flash = new Rectangle();
    private final Text word = new Text();
    private final Rectangle clip = new Rectangle();
    /** Bars: how far they are in, 0 to 1, and where they go. The others: the time since they began, or their end. */
    private double bars, toBars, light = FLASH_MS, said = 1, last, glow;
    private Color edge = INK;
    private final SubScene scene;

    /** @param scene the 3D scene; this always covers the same place */
    Drama(SubScene scene) {
        this.scene = scene;
        Font f = Font.loadFont(Drama.class.getResourceAsStream("fonts/title.ttf"), 120);
        word.setFont(f == null ? Font.font(120) : f);
        word.setStrokeWidth(5);
        word.setStrokeType(StrokeType.OUTSIDE);
        word.setStrokeLineJoin(StrokeLineJoin.ROUND);
        word.setStroke(INK);
        top.setFill(INK);
        below.setFill(INK);
        flash.setFill(CREAM);
        node.getChildren().addAll(edges, flash, top, below, word);
        node.setMouseTransparent(true);
        node.setVisible(false);
        node.setClip(clip);
        node.layoutXProperty().bind(scene.layoutXProperty());
        node.layoutYProperty().bind(scene.layoutYProperty());
        for (Rectangle r : new Rectangle[] {top, below, edges, flash, clip}) r.widthProperty().bind(scene.widthProperty());
        for (Rectangle r : new Rectangle[] {edges, flash, clip}) r.heightProperty().bind(scene.heightProperty());
        scene.visibleProperty().addListener(o -> { if (!scene.isVisible()) stop(); });
        paintEdges(INK);
    }

    Node node() { return node; }

    /** @param on true while the queen attacks: the bars come in and the edges get dark */
    void tension(boolean on) {
        if (Settings.CALM.isOn()) return;
        toBars = on ? 1 : 0;
        if (on) paintEdges(INK);
    }

    /** The moment of the slam. One flash and not more: a flickering picture is bad for some people. */
    void flash() { if (!Settings.CALM.isOn()) light = 0; }

    /**
     * @param what  the word
     * @param color its color
     * @param ms    how long it stays
     */
    void say(String what, Color color, double ms) { say(what, color, color, ms); }

    /** @param around the color of the edges of the picture meanwhile */
    void say(String what, Color color, Color around, double ms) {
        if (Speed.current() == Speed.INSTANT) return;
        word.setText(what);
        word.setFill(color.interpolate(CREAM, 0.25));
        said = 0;
        last = ms;
        if (toBars == 0) paintEdges(around);
    }

    /** The word of the last roll must not hang over the next dice. */
    void hush() { said = Math.max(said, last); }

    /** Everything is gone at once, for example when a new game begins. */
    void stop() {
        bars = 0;
        toBars = 0;
        light = FLASH_MS;
        last = 0;
        said = 1;
        node.setVisible(false);
    }

    private void paintEdges(Color c) {
        if (c.equals(edge) && edges.getFill() instanceof RadialGradient) return;
        edge = c;
        Color clear = new Color(c.getRed(), c.getGreen(), c.getBlue(), 0);
        edges.setFill(new RadialGradient(0, 0, 0.5, 0.5, 0.72, true, CycleMethod.NO_CYCLE, new Stop(0.45, clear), new Stop(1, c)));
    }

    /**
     * How big a word is: it comes too big, hits its size like a stamp, and goes away.
     *
     * @param time since it was said
     * @param last how long it stays
     */
    static double size(double time, double last) {
        if (time >= last) return 0;
        double in = time < COME_MS ? 2.2 - 1.2 * time / COME_MS : 1 + 0.06 * Math.exp(-(time - COME_MS) / 120) * Math.cos((time - COME_MS) * 0.05);
        return in * (1 - Motion.soft((time - last + OUT_MS) / OUT_MS));
    }

    /** @return true while something is shown */
    boolean tick(double ms) {
        // Something can still begin just after the board was hidden, for example the word for the winner.
        if (!scene.isVisible()) stop();
        if (bars == toBars && bars == 0 && light >= FLASH_MS && said >= last) {
            if (node.isVisible()) node.setVisible(false);
            return false;
        }
        double w = clip.getWidth(), h = clip.getHeight();
        bars += Math.signum(toBars - bars) * Math.min(Math.abs(toBars - bars), ms / 200);
        light = Math.min(FLASH_MS, light + ms);
        said = Math.min(last, said + ms);
        double size = size(said, last), high = h * BAR * Motion.soft(bars);
        glow = said < last ? 0.62 * Math.min(1, Math.min(said / COME_MS, (last - said) / OUT_MS)) : 0;
        top.setHeight(high);
        below.setHeight(high);
        below.setY(h - high);
        edges.setOpacity(Math.max(glow, 0.8 * Motion.soft(bars)));
        flash.setOpacity(light < FLASH_MS ? 0.5 * (1 - light / FLASH_MS) : 0);
        flash.setVisible(light < FLASH_MS);
        word.setVisible(size > 0);
        if (size > 0) {
            double wide = word.getLayoutBounds().getWidth(), fit = Math.min(1, 0.8 * w / Math.max(1, wide));
            word.setScaleX(size * fit);
            word.setScaleY(size * fit);
            word.setX((w - wide) / 2);
            word.setY(0.36 * h);
        }
        node.setVisible(true);
        return true;
    }
}
