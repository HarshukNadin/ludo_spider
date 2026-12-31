package View;

import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;
import javax.swing.JComponent;
import javax.swing.Timer;

/**
 * One die on the turn card, as a picture of the same die that rolls on the board. The Normal die is ivory with carved dots;
 * the Boost and UltraBoost die is black and its multiplier glows, so the two dice cannot be mixed up.
 */
public class DiceFace extends JComponent {
    private static final long serialVersionUID = 1L;
    /** dice.png is made by tools/blender/dice.py: the question mark, 1 to 6 and the turns, each this big. */
    private static final int CELL = 144, EDGE = 12, FIRST_TURN = 7, TURNS = 8;
    /** As long as the dice on the board roll, and then the glow. */
    private static final int ROLL_MS = 950, GLOW_MS = 450;
    private static final double[] TOUCH = {0.32, 0.69, 0.90, 1}, HIGH = {0, 0.30, 0.10, 0.03}, LEFT = {0.55, 0.2, 0.05, 0};
    private static BufferedImage pictures;

    private final boolean multiplier;
    private final transient List<Runnable> waiting = new ArrayList<>();
    private final Timer timer = new Timer(16, e -> step());
    private int value;
    private long began;
    /** The time since it was rolled, 0 to 1, and how strong the glow after it is. */
    private double rolled = 1, glow;

    /**
     * @param multiplier false for the Normal die, true for the Boost or UltraBoost die
     */
    public DiceFace(boolean multiplier) {
        this.multiplier = multiplier;
        setPreferredSize(new Dimension(60, 60));
        setMinimumSize(getPreferredSize());
        setMaximumSize(getPreferredSize());
    }

    /**
     * Shows a value. A new one rolls first if the die can be seen.
     *
     * @param value the rolled value, or 0 before the roll (shows "?")
     */
    public void setValue(int value) {
        boolean isNew = value != this.value;
        this.value = value;
        setToolTipText(value == 0 ? "Not rolled yet" : multiplier ? "Boost die: times " + value : "Normal die: " + value);
        if (value == 0 || isNew && !(isShowing() && Speed.current() != Speed.INSTANT)) stop();
        else if (isNew) {
            began = System.nanoTime();
            rolled = 0;
            glow = 0;
            timer.start();
        }
        repaint();
    }

    boolean isRolling() { return rolled < 1; }

    /** @param r runs when the die lies still, or now if it does */
    void whenStill(Runnable r) {
        if (rolled >= 1) r.run();
        else waiting.add(r);
    }

    private void stop() {
        timer.stop();
        glow = 0;
        still();
    }

    private void still() {
        rolled = 1;
        List<Runnable> now = List.copyOf(waiting);
        waiting.clear();
        now.forEach(Runnable::run);
    }

    private void step() {
        double ms = (System.nanoTime() - began) / 1e6 / Speed.current().factor();
        if (!isShowing() || ms >= ROLL_MS + GLOW_MS) stop();
        else if (ms < ROLL_MS) rolled = ms / ROLL_MS;
        else {
            glow = 1 - (ms - ROLL_MS) / GLOW_MS;
            if (rolled < 1) still();
        }
        repaint();
    }

    private static synchronized BufferedImage pictures() {
        if (pictures == null) {
            try (InputStream in = DiceFace.class.getResourceAsStream("models/dice.png")) {
                pictures = ImageIO.read(in);
            } catch (IOException e) {
                throw new java.io.UncheckedIOException("the pictures of the dice are missing", e);
            }
        }
        return pictures;
    }

    @Override
    protected void paintComponent(Graphics g0) {
        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        int size = Math.min(getWidth(), getHeight()), at = value, up = 0;
        if (rolled < 1) {
            Motion.Fall f = Motion.fall(rolled, TOUCH, HIGH, LEFT, false);
            up = (int) Math.round(size * f.height());
            int turn = (int) (3 * TURNS * f.left());
            if (turn > 0) at = FIRST_TURN + turn % TURNS;
        }
        if (glow > 0) {
            java.awt.Color c = multiplier ? new java.awt.Color(255, 130, 50, (int) (170 * glow)) : new java.awt.Color(255, 211, 107, (int) (150 * glow));
            g.setPaint(new RadialGradientPaint(size / 2f, size / 2f, size / 2f, new float[] {0.35f, 1}, new java.awt.Color[] {c, new java.awt.Color(c.getRGB() & 0xffffff, true)}));
            g.fillRect(0, 0, size, size);
        }
        int x = at * CELL + EDGE, y = (multiplier ? CELL : 0) + EDGE, part = CELL - 2 * EDGE;
        g.drawImage(pictures(), 0, -up, size, size - up, x, y, x + part, y + part, null);
        g.dispose();
    }
}
