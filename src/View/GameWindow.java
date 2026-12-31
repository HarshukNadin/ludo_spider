package View;

import java.awt.Component;
import java.awt.Rectangle;
import java.awt.Window;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

import javafx.application.ConditionalFeature;
import javafx.application.Platform;
import javafx.embed.swing.SwingNode;
import javafx.scene.Scene;
import javafx.scene.SubScene;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

/**
 * The JavaFX window of the game (CR-35). All Swing screens are inside it, and the 3D board lies on top of
 * the place the game screen keeps for it. Drawing the board straight into a JavaFX window needs less than
 * half the processor time of a JavaFX panel inside a Swing window, which copies every picture.
 * If JavaFX or 3D is not available, {@link #start} returns false and the game uses the Swing window and
 * the flat board.
 */
final class GameWindow {
    private static final Logger LOG = Logger.getLogger(GameWindow.class.getName());
    /** Lies over the Swing screens. Made in {@link #start}, because without JavaFX it cannot even be created. */
    private static Pane layer;
    private static final int EDGE = 30;
    /** How much finer; more needs too much memory in a maximized window (PERF-6). */
    private static final double FINE = Boolean.getBoolean("spider.light") ? 1.25 : 1.5;
    private static boolean ready;
    /** Everything is drawn finer than the window shows it. */
    private static volatile boolean fine;
    private static JComponent root;
    /** The Swing screens as JavaFX shows them, the running timer of {@link #freshen}, and the waits between its pictures. */
    private static SwingNode picture;
    private static Timer freshen;
    private static final int[] FRESHEN_MS = {120, 200, 400, 800, 1500};
    /** The one 3D board of the program and the component it lies over now: a second one would cost twice the memory. */
    private static Board3D board;
    private static Component holder;

    private GameWindow() { }

    /**
     * Starts JavaFX. Called once, before any screen is made.
     *
     * @return true if the 3D window can be used
     */
    static boolean start() {
        if ("2d".equals(System.getProperty("spider.board"))) return false;
        // Up to 120 pictures a second (NFR of CR-35); a slower screen shows as many as it can.
        if (System.getProperty("javafx.animation.pulse") == null) System.setProperty("javafx.animation.pulse", "120");
        try {
            CountDownLatch up = new CountDownLatch(1);
            Platform.startup(up::countDown);
            if (up.await(15, TimeUnit.SECONDS) && Platform.isSupported(ConditionalFeature.SCENE3D)) {
                layer = new Pane();
                ready = true;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (RuntimeException | LinkageError e) {
            LOG.log(Level.INFO, "no JavaFX on this computer, using the flat board", e);
        }
        return ready;
    }

    /** @return true if edges get smooth because the whole picture is made smaller at the end */
    static boolean isFine() { return fine; }

    /** @return true if the game runs in the 3D window */
    static boolean isReady() { return ready; }

    /**
     * Shows the window.
     *
     * @param screens the panel with all Swing screens
     * @param title   the window's title
     * @param onClose runs on the Swing thread when the close button is clicked; the window stays open
     */
    static void show(JComponent screens, String title, Runnable onClose) {
        root = screens;
        screens.addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent e) { freshen(); }
        });
        screens.setMinimumSize(new java.awt.Dimension(1, 1));   // the window decides, or the screens hang over its edge
        Platform.runLater(() -> {
            Platform.setImplicitExit(false);
            SwingNode swing = new SwingNode();
            picture = swing;
            layer.setPickOnBounds(false);
            Stage stage = new Stage();
            stage.setTitle(title);
            stage.setScene(new Scene(new StackPane(swing, layer), 1280, 800));
            stage.setMinWidth(1180);   // the players' rows on the setup screen need this
            stage.setMinHeight(720);
            stage.setMaximized(true);   // fills the screen, but stays a window with its title bar
            stage.setOnCloseRequest(e -> {
                e.consume();
                SwingUtilities.invokeLater(() -> { if (!isBlocked()) onClose.run(); });
            });
            stage.maximizedProperty().addListener(o -> SwingUtilities.invokeLater(GameWindow::freshen));
            stage.iconifiedProperty().addListener(o -> SwingUtilities.invokeLater(GameWindow::freshen));
            stage.show();
            Opening.play(layer, Music::start);
            // Where the window has normal resolution, everything is drawn finer and made smaller at the end:
            // smooth edges for one bigger picture, and not for all the copies of the window that JavaFX keeps.
            fine = stage.getOutputScaleX() < 1.5;
            swing.requestFocus();
            if (fine) {
                // Never changed later: JavaFX would keep the old pictures too.
                stage.setRenderScaleX(FINE);
                stage.setRenderScaleY(FINE);
            }
            SwingUtilities.invokeLater(() -> {
                swing.setContent(screens);
                freshen();
            });
        });
    }

    /**
     * Shows the Swing screens again, a few times in the next seconds. On some Windows computers the window keeps an old or
     * empty picture after it opens or changes its size, until something is clicked (found in the review of PR #106).
     */
    static void freshen() {
        if (root == null) return;   // the window is not open yet
        if (freshen != null) freshen.stop();
        int[] left = {FRESHEN_MS.length};
        Timer t = new Timer(FRESHEN_MS[0], null);
        t.addActionListener(e -> {
            left[0]--;
            if (left[0] == 0) t.stop();
            else t.setDelay(FRESHEN_MS[FRESHEN_MS.length - left[0]]);
            root.revalidate();
            root.repaint();
            // The screens may be drawn already and only the window does not know it: a change too small to see tells it.
            Platform.runLater(() -> { if (picture != null) picture.setOpacity(left[0] % 2 == 0 ? 1 : 0.999); });
        });
        freshen = t;
        t.start();
    }

    /**
     * @return the 3D board, which the setup and the game screen share
     * @throws java.io.IOException if a model is missing or damaged
     */
    static Board3D board() throws java.io.IOException {
        if (board == null) {
            Board3D b = new Board3D();
            b.scene().setVisible(false);
            Platform.runLater(() -> layer.getChildren().addAll(b.scene(), b.drama(), b.hint()));
            board = b;
        }
        return board;
    }

    /** Lays something over the Swing screens. */
    static void add(javafx.scene.Node n) { Platform.runLater(() -> layer.getChildren().add(n)); }

    /** @return true while a pop-up waits for an answer; the board and the close button then do nothing */
    static boolean isBlocked() {
        for (Window w : Window.getWindows()) if (w instanceof JDialog d && d.isModal() && d.isShowing()) return true;
        return false;
    }

    /**
     * Keeps a 3D scene exactly over a Swing component, and hides it when the component is not on the screen.
     *
     * @param area  the component that keeps the place
     * @param scene the scene to show there
     */
    static void cover(JComponent area, SubScene scene) {
        area.addHierarchyListener(e -> follow(area, scene));
        // Every new size needs new pictures on the graphics card, so while the window is dragged it follows 25 times a second.
        Timer soon = new Timer(40, e -> follow(area, scene));
        soon.setRepeats(false);
        area.addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent e) { soon.start(); }

            @Override
            public void componentMoved(ComponentEvent e) { soon.start(); }
        });
    }

    private static void follow(Component area, SubScene scene) {
        boolean shown = root != null && area.isShowing() && area.getWidth() > 0;
        Rectangle r = shown ? SwingUtilities.convertRectangle(area.getParent(), area.getBounds(), root) : new Rectangle();
        int high = root == null ? 0 : root.getHeight();
        Platform.runLater(() -> {
            if (!shown) {
                if (area.equals(holder)) scene.setVisible(false);   // or another screen has it already
                return;
            }
            holder = area;
            scene.setVisible(true);
            // A narrow empty edge between the board and the window belongs to the scene too.
            int left = r.x < EDGE ? r.x : 0, top = r.y < EDGE ? r.y : 0, below = high - r.y - r.height;
            scene.relocate(r.x - left, r.y - top);
            scene.setWidth(r.width + left);
            scene.setHeight(r.height + top + (below < EDGE ? below : 0));
        });
    }
}
