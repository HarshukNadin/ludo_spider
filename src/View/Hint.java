package View;

import javafx.animation.PauseTransition;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.SubScene;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Font;
import javafx.scene.text.Text;
import javafx.util.Duration;

/**
 * A short text next to the mouse that says what a square of the 3D board does (EI-UI-9). The 3D scene lies over
 * the Swing board, so the tips of the flat board cannot be seen there. It never stops a click.
 */
final class Hint {
    private static final double WIDEST = 260, PAD = 9;

    private final SubScene scene;
    private final Rectangle paper = new Rectangle();
    private final Text words = new Text();
    private final Group node = new Group(paper, words);
    private final PauseTransition wait = new PauseTransition(Duration.millis(350));
    private String text;

    /** @param scene the 3D scene it belongs to */
    Hint(SubScene scene) {
        this.scene = scene;
        paper.setFill(Color.web("#f3ead6"));
        paper.setStroke(Color.web("#1a0a1e"));
        paper.setStrokeWidth(1.5);
        paper.setArcWidth(12);
        paper.setArcHeight(12);
        words.setFont(Font.font(13));
        words.setFill(Color.web("#5c1a36"));
        node.setMouseTransparent(true);
        node.setVisible(false);
        wait.setOnFinished(e -> node.setVisible(text != null && scene.isVisible()));
        scene.visibleProperty().addListener(o -> show(null, 0, 0));
        scene.widthProperty().addListener(o -> show(null, 0, 0));
        scene.heightProperty().addListener(o -> show(null, 0, 0));
    }

    Node node() { return node; }

    /**
     * @param what what to say, or null for nothing
     * @param x    where the mouse is in the scene
     * @param y    where the mouse is in the scene
     */
    void show(String what, double x, double y) {
        if (java.util.Objects.equals(what, text)) return;   // it stays where it is while the mouse is on the same square
        text = what;
        node.setVisible(false);
        wait.stop();
        if (what == null) return;
        words.setY(0);   // or the measured place would still have the last one in it
        words.setWrappingWidth(0);
        words.setText(what);
        if (words.getLayoutBounds().getWidth() > WIDEST) words.setWrappingWidth(WIDEST);
        double w = words.getLayoutBounds().getWidth() + 2 * PAD, h = words.getLayoutBounds().getHeight() + 2 * PAD;
        paper.setWidth(w);
        paper.setHeight(h);
        words.setX(PAD);
        words.setY(PAD - words.getLayoutBounds().getMinY());
        node.relocate(scene.getLayoutX() + inside(x + 16, w, scene.getWidth()), scene.getLayoutY() + inside(y + 20, h, scene.getHeight()));
        wait.playFromStart();
    }

    /** @return the place nearest to the wanted one where the whole hint can be seen */
    static double inside(double wanted, double size, double room) { return Math.max(0, Math.min(wanted, room - size - 4)); }
}
