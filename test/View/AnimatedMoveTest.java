package View;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import Model.DiceResult;
import Model.Difficulty;
import Model.Game;
import Model.GamePhase;
import Model.Piece;
import Model.Player;
import Model.PlayerColor;

/** A move on the game screen: the piece walks, the rules do not wait for it, Mute and M (EI-UI-10, CR-33). */
class AnimatedMoveTest {
    private Game game;
    private GameView view;
    private BoardPanel board;
    private Piece red1;

    @BeforeEach
    void setUp() throws Exception {
        game = new Game(Difficulty.EASY, List.of(new Player("Dana", PlayerColor.RED), new Player("Omar", PlayerColor.BLUE)),
                null, new Random(1));
        view = new GameView();
        board = new BoardPanel();
        game.addListener((g, e) -> { view.render(g, e.message()); board.setGame(g); });
        view.render(game, null);
        board.setGame(game);
        red1 = game.getCurrentPlayer().getPiece(1);
        // A 6 brings Dana's first piece out of the castle (one jump on the first tick).
        game.roll(new DiceResult(6, 1));
        if (game.getPhase() == GamePhase.CHOOSING_PIECE) game.move(red1);
        assertEquals(0, red1.getProgress(), "the piece is on its Start square");
        board.finishWalk();
        assertTrue(board.isStill());
    }

    @AfterEach
    void soundBackOn() { Sound.setMuted(false); }

    private void moveFive() {
        game.roll(new DiceResult(5, 1));
        if (game.getPhase() == GamePhase.CHOOSING_PIECE) game.move(red1);
    }

    @Test
    void theModelMovesAtOnceAndTheBoardFollows() {
        int from = red1.getProgress();
        moveFive();
        assertEquals(from + 5, red1.getProgress(), "the rules do not wait for the drawing");
        assertEquals(from, board.shownProgress(red1), "on the screen the piece has not walked yet");
        assertFalse(board.isStill());
        assertTrue(board.isWalking());
        board.finishWalk();
        assertEquals(from + 5, board.shownProgress(red1));
        assertFalse(board.isWalking());
    }

    @Test
    void somethingThatWaitsForTheWalkRunsWhenItEnds() throws Exception {
        moveFive();
        boolean[] ran = {false};
        board.whenStill(() -> ran[0] = true);
        javax.swing.SwingUtilities.invokeAndWait(() -> { });
        assertFalse(ran[0], "it waits while the piece walks");
        board.finishWalk();
        javax.swing.SwingUtilities.invokeAndWait(() -> { });
        assertTrue(ran[0]);
    }

    @Test
    void pauseStopsTheWalk() {
        moveFive();
        assertEquals(GamePhase.WAITING_FOR_ROLL, game.getPhase(), "Omar's turn, which can be paused");
        assertTrue(board.isWalking());
        game.pause();
        assertFalse(board.isWalking(), "Pause stops the piece where it is");
        game.resume();
        assertTrue(board.isWalking(), "Resume lets it walk on");
    }

    @Test
    void theWalkingPieceIsDrawnOnTheSquaresOfItsRoute() {
        int from = red1.getProgress();
        Player dana = red1.getOwner();
        moveFive();
        board.finishWalk();
        assertEquals(BoardPanel.placeAt(dana, 1, from + 5), BoardPanel.placeAt(dana, 1, red1.getProgress()));
        assertNotEquals(BoardPanel.placeAt(dana, 1, from), BoardPanel.placeAt(dana, 1, from + 1), "each step is a new square");
    }

    @Test
    void muteButtonAndTheMKey() {
        assertEquals("Mute", view.getMuteText());
        view.toggleSound();
        assertTrue(Sound.isMuted());
        assertEquals("Sound on", view.getMuteText());
        view.toggleSound();
        assertFalse(Sound.isMuted());
        boolean bound = view.getInputMap(javax.swing.JComponent.WHEN_IN_FOCUSED_WINDOW)
                .get(javax.swing.KeyStroke.getKeyStroke("M")) != null;
        assertTrue(bound, "M turns the sound on or off");
    }

    @Test
    void howToPlayMentionsTheMKey() {
        boolean found = false;
        for (String[] rule : RulesView.RULES) if (rule[0].equals("Keyboard")) found = rule[1].contains("M turns the sound");
        assertTrue(found);
    }
}
