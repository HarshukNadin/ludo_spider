package View;

import java.awt.BorderLayout;
import java.awt.Color;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

import Model.Difficulty;
import Model.Game;
import Model.Player;
import Model.PlayerColor;

/**
 * The board on the setup screen (CR-35). In the 3D window it is the real board of the chosen difficulty: the
 * spiders of a color come down when a player picks it, and a click on a castle picks its color.
 * The special squares are only an example, as every new game places them again. Without 3D it is a picture.
 */
class SetupBoard extends JPanel {
    private static final long serialVersionUID = 1L;
    private transient Board3D board3d;
    private transient Consumer<PlayerColor> onCastle = c -> { };
    private Difficulty shown;
    private Difficulty difficulty = Difficulty.EASY;
    private Set<Color> colors = Set.of();

    SetupBoard() {
        super(new BorderLayout());
        setOpaque(false);
        if (GameWindow.isReady()) {
            try {
                Board3D b = GameWindow.board();
                b.onCastle(c -> SwingUtilities.invokeLater(() -> pick(c)));
                GameWindow.cover(this, b.scene());
                board3d = b;
                addHierarchyListener(e -> { if (isShowing() && !equals(BoardPanel.shownBy)) draw(); });
            } catch (IOException | RuntimeException e) {
                Logger.getLogger(SetupBoard.class.getName()).log(Level.WARNING, "no 3D board, drawing the flat one", e);
            }
        }
        if (board3d == null) add(new BoardArt(), BorderLayout.CENTER);
    }

    /** @return true if the board can be turned and its castles can be clicked */
    boolean isIn3D() { return board3d != null; }

    /** @param l gets the color of a castle that is clicked */
    void onCastle(Consumer<PlayerColor> l) { onCastle = l; }

    private void pick(Color c) {
        if (GameWindow.isBlocked()) return;
        for (PlayerColor pc : PlayerColor.values()) if (Colors.of(pc).equals(c)) onCastle.accept(pc);
    }

    /**
     * @param d      the chosen difficulty, or null while nothing is chosen
     * @param chosen the colors the players picked so far
     */
    void show(Difficulty d, Set<PlayerColor> chosen) {
        difficulty = d == null ? Difficulty.EASY : d;
        colors = new HashSet<>();
        for (PlayerColor pc : chosen) colors.add(Colors.of(pc));
        if (board3d != null && isShowing()) draw();
    }

    private void draw() {
        Board3D b = board3d;
        Set<Color> now = colors;
        if (!equals(BoardPanel.shownBy) || shown != difficulty) {
            BoardPanel.shownBy = this;
            shown = difficulty;
            List<Player> players = new ArrayList<>();
            for (PlayerColor pc : PlayerColor.values()) players.add(new Player("Player " + (pc.ordinal() + 1), pc));
            BoardPanel example = new BoardPanel(false);
            Game game = new Game(difficulty, players, null, new Random(4));
            example.setGame(game);
            List<Board3D.Cell> cells = example.cells3D();
            List<Board3D.Spot> spots = example.spots3D();
            int rings = game.getBoard().getRoutes().size() - 1;
            Board3D.later(() -> {
                b.build(cells, BoardPanel.castles3D(), rings);
                b.show(spots, null, 100, true);
                b.setWaiting(false);
                b.setAlive(true);
            });
        }
        Board3D.later(() -> b.showOnly(now));
    }
}
