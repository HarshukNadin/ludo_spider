package View;

import java.awt.image.BufferedImage;
import java.awt.image.DataBufferByte;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;
import javafx.animation.AnimationTimer;
import javafx.application.Platform;
import javafx.event.EventHandler;
import javafx.scene.Scene;
import javafx.scene.image.ImageView;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import javafx.scene.input.InputEvent;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.Text;
import javax.imageio.ImageIO;

/**
 * The film when the game starts (CR-46): the mother spider wakes in her hall and comes up to the screen.
 * The pictures are rendered by tools/blender/opening.py. JavaFX's own video player would be one more library for every
 * system, so the game shows the pictures itself. Any key or click ends the film.
 */
final class Opening {
    /** How many pictures there are, and how many a second. */
    static final int PICTURES = 168, RATE = 24;
    /** The film goes over into the menu in this many seconds. */
    private static final double FADE = 0.9;
    /** So many pictures wait to be shown; each takes about 8 MB. */
    private static final int READY = 3;
    private static final Logger LOG = Logger.getLogger(Opening.class.getName());

    /** A picture and its place in the film. */
    private record Ready(int number, int[] points) { }

    private final BlockingQueue<Ready> ready = new ArrayBlockingQueue<>(READY);
    private final ImageView screen = new ImageView();
    private final StackPane all = new StackPane();
    private final Pane layer;
    private final Runnable after;
    private final EventHandler<InputEvent> skip = e -> {
        e.consume();   // while the film runs nothing below it gets a key or a click
        if (e.getEventType() == KeyEvent.KEY_PRESSED || e.getEventType() == MouseEvent.MOUSE_PRESSED) fade(System.nanoTime());
    };
    private WritableImage picture;
    private volatile boolean over;
    private int shown = -1;
    /** The picture that belongs to this moment; the ones before it are not even read any more. */
    private volatile int due;
    /** When the first picture was shown and when the film began to fade, in nanoseconds; 0 before that. */
    private long started, fading;
    private Scene scene;

    private final AnimationTimer clock = new AnimationTimer() {
        @Override
        public void handle(long now) { draw(now); }
    };

    private Opening(Pane layer, Runnable after) {
        this.layer = layer;
        this.after = after;
    }

    /**
     * Shows the film over the whole window. Called on the JavaFX thread when the window is open.
     *
     * @param layer what lies over the Swing screens
     * @param after runs when the film is over, or at once if it is switched off with -Dspider.opening=false
     */
    static void play(Pane layer, Runnable after) {
        if (!Settings.FILM.isOn() || "false".equals(System.getProperty("spider.opening"))) after.run();
        else new Opening(layer, after).begin();
    }

    private void begin() {
        Text hint = new Text("Press any key to skip");
        Font f = Font.loadFont(Opening.class.getResourceAsStream("fonts/text.ttf"), 15);
        hint.setFont(f == null ? Font.font(15) : f);
        hint.setFill(Color.web("#cfc6b8", 0.55));
        StackPane.setAlignment(hint, javafx.geometry.Pos.BOTTOM_RIGHT);
        StackPane.setMargin(hint, new javafx.geometry.Insets(0, 26, 20, 0));
        all.setStyle("-fx-background-color: black");
        screen.setSmooth(true);
        screen.setManaged(false);
        all.getChildren().addAll(screen, hint);
        all.prefWidthProperty().bind(layer.widthProperty());
        all.prefHeightProperty().bind(layer.heightProperty());
        layer.getChildren().add(all);
        scene = layer.getScene();
        scene.addEventFilter(KeyEvent.ANY, skip);
        scene.addEventFilter(MouseEvent.ANY, skip);
        Thread t = new Thread(this::load, "opening");
        t.setDaemon(true);
        t.start();
        clock.start();
    }

    /** Reads the pictures one after the other, so only a few are in memory. */
    private void load() {
        ImageIO.setUseCache(false);   // no files on the disk for them
        try {
            for (int i = 0; i < PICTURES && !over; i = Math.max(i + 1, due)) {
                Ready next = new Ready(i, read(i));
                while (!over && !ready.offer(next, 100, TimeUnit.MILLISECONDS)) Thread.onSpinWait();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (IOException | RuntimeException e) {
            LOG.log(Level.INFO, "The film cannot be shown; the game starts without it", e);
            Platform.runLater(() -> fade(System.nanoTime()));
        }
    }

    /** @return width, height and then the points of a picture */
    static int[] read(int number) throws IOException {
        String file = String.format(java.util.Locale.ROOT, "opening/f%03d.jpg", number);
        try (InputStream in = Opening.class.getResourceAsStream(file)) {
            if (in == null) throw new IOException(file + " is missing");
            BufferedImage im = ImageIO.read(in);
            int w = im.getWidth(), h = im.getHeight();
            int[] out = new int[w * h + 2];
            out[0] = w;
            out[1] = h;
            if (im.getType() == BufferedImage.TYPE_3BYTE_BGR) {
                // getRGB needs 76 ms for a picture, this 20; there are 41 ms until the next one.
                byte[] b = ((DataBufferByte) im.getRaster().getDataBuffer()).getData();
                for (int i = 0; i < w * h; i++)
                    out[i + 2] = 0xff000000 | (b[3 * i + 2] & 255) << 16 | (b[3 * i + 1] & 255) << 8 | b[3 * i] & 255;
            } else im.getRGB(0, 0, w, h, out, 2, w);
            return out;
        }
    }

    /** @return the picture that belongs to this moment */
    static int at(double seconds) { return Math.min(PICTURES - 1, (int) (seconds * RATE)); }

    private void draw(long now) {
        if (fading != 0) {
            double part = (now - fading) / 1e9 / FADE;
            all.setOpacity(Math.max(0, 1 - part));
            if (part >= 1) end();
            return;
        }
        if (started == 0) {
            if (ready.isEmpty()) return;
            started = now;
            Sound.play(Sound.Effect.OPENING);
        }
        due = at((now - started) / 1e9);
        Ready next = null;
        // A slow computer leaves pictures out, so the film and its sound stay together.
        while (!ready.isEmpty() && ready.peek().number() <= due) next = ready.poll();
        if (next != null) {
            shown = next.number();
            show(next.points());
        }
        if ((now - started) / 1e9 > PICTURES / (double) RATE && shown == PICTURES - 1) fade(now);
    }

    private void show(int[] p) {
        int w = p[0], h = p[1];
        if (picture == null) {
            picture = new WritableImage(w, h);
            screen.setImage(picture);
        }
        picture.getPixelWriter().setPixels(0, 0, w, h, PixelFormat.getIntArgbInstance(), p, 2, w);
        // It fills the window; what does not fit is cut off evenly.
        double k = Math.max(all.getWidth() / w, all.getHeight() / h);
        screen.setFitWidth(w * k);
        screen.setFitHeight(h * k);
        screen.relocate((all.getWidth() - w * k) / 2, (all.getHeight() - h * k) / 2);
    }

    private void fade(long now) {
        if (fading != 0) return;
        fading = now;
        over = true;
        Sound.stopOpening();
        after.run();
    }

    private void end() {
        clock.stop();
        ready.clear();
        scene.removeEventFilter(KeyEvent.ANY, skip);
        scene.removeEventFilter(MouseEvent.ANY, skip);
        layer.getChildren().remove(all);
    }
}
