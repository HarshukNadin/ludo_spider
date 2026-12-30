package Controller;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import Model.DiceResult;
import Model.Difficulty;
import Model.Game;
import Model.GameHistory;
import Model.GamePhase;
import Model.Piece;
import Model.Player;
import Model.PlayerColor;
import Model.Question;
import Model.QuestionBank;
import Model.QuestionDatabase;
import Model.SavedGame;
import Model.SquareType;
import View.GameView;
import View.Sound;

/** A question opens only after the piece has walked onto the Question square (EI-UI-10, CR-33). */
class QuestionAfterWalkTest {
    @TempDir Path dir;

    /** A game screen that answers every question correctly without showing it, and notes when it was asked. */
    private static class AnsweringView extends GameView {
        private static final long serialVersionUID = 1L;
        final List<Boolean> movesDoneWhenAsked = new ArrayList<>();

        @Override
        public int askQuestion(Question q) {
            movesDoneWhenAsked.add(areMovesDone());
            return q.getCorrectAnswer();
        }
    }

    private AnsweringView view;
    private GameController controller;
    private Game game;
    private Piece red1;
    private DiceResult roll;

    @BeforeEach
    void setUp() throws Exception {
        Sound.setMuted(true);
        QuestionBank bank = new QuestionBank(new QuestionDatabase(dir.resolve("questions.db")));
        int id = 1;
        for (Difficulty d : Difficulty.values())
            for (int k = 0; k < 5; k++)
                bank.add(new Question(id++, d, "Testing", d + " question " + k, List.of("a", "b", "c", "d"), 2), "setup");
        view = new AnsweringView();
        controller = new GameController(null, view, new GameHistory(dir.resolve("history.csv")),
                new SavedGame(dir.resolve("saved_game.txt")));
        // Special squares are placed at random: take the first fixed seed with a Question square in reach of Start.
        for (int seed = 1; roll == null; seed++) {
            game = new Game(Difficulty.MEDIUM, List.of(new Player("Dana", PlayerColor.RED), new Player("Omar", PlayerColor.BLUE)),
                    bank, new Random(seed));
            red1 = game.getCurrentPlayer().getPiece(1);
            roll = rollToAQuestion(0);
            assertTrue(seed < 1000, "no board with a Question square near Start");
        }
        SwingUtilities.invokeAndWait(() -> {
            controller.open(game);
            game.roll(new DiceResult(6, 1));
            if (game.getPhase() == GamePhase.CHOOSING_PIECE) game.move(red1);
        });
    }

    @AfterEach
    void soundBackOn() { Sound.setMuted(false); }

    /** @return a roll with no 6 that takes piece 1 from the given progress onto a Question square, or null */
    private DiceResult rollToAQuestion(int from) {
        Player dana = red1.getOwner();
        for (int m = 1; m <= 3; m++)
            for (int n = 1; n <= 5; n++) {
                int p = from + n * m;
                if (p < dana.getHomeStart() && dana.getBoard().squareAt(dana.getColor(), p).getType() == SquareType.QUESTION)
                    return new DiceResult(n, m);
            }
        return null;
    }

    @Test
    void theQuestionWaitsUntilThePieceArrives() throws Exception {
        assertEquals(0, red1.getProgress());
        SwingUtilities.invokeAndWait(() -> {
            game.roll(roll);
            if (game.getPhase() == GamePhase.CHOOSING_PIECE) game.move(red1);
        });
        assertEquals(GamePhase.ANSWERING_QUESTION, game.getPhase(), "the rules reached the question at once");
        assertTrue(view.movesDoneWhenAsked.isEmpty(), "but it is not shown while the piece walks");
        long end = System.currentTimeMillis() + 5000;
        while (view.movesDoneWhenAsked.isEmpty() && System.currentTimeMillis() < end) {
            Thread.sleep(50);
            SwingUtilities.invokeAndWait(() -> { });
        }
        assertEquals(List.of(true), view.movesDoneWhenAsked, "asked once, after the walk");
        SwingUtilities.invokeAndWait(() -> { });
        assertNotEquals(GamePhase.ANSWERING_QUESTION, game.getPhase(), "the answer went to the game");
    }

    private void walkToTheQuestion() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            game.roll(roll);
            if (game.getPhase() == GamePhase.CHOOSING_PIECE) game.move(red1);
        });
        assertEquals(GamePhase.ANSWERING_QUESTION, game.getPhase());
        assertTrue(view.movesDoneWhenAsked.isEmpty());
    }

    private void waitForTheWalk() throws Exception {
        long end = System.currentTimeMillis() + 5000;
        while (!view.areMovesDone() && System.currentTimeMillis() < end) Thread.sleep(50);
        Thread.sleep(300);
        SwingUtilities.invokeAndWait(() -> { });
    }

    @Test
    void aPauseDuringTheWalkKeepsTheQuestionForLater() throws Exception {
        walkToTheQuestion();
        SwingUtilities.invokeAndWait(() -> game.pause());
        waitForTheWalk();
        assertTrue(view.movesDoneWhenAsked.isEmpty(), "no question while the game is paused");
        SwingUtilities.invokeAndWait(() -> game.resume());
        waitForTheWalk();
        assertEquals(1, view.movesDoneWhenAsked.size(), "asked once after Continue");
        assertNotEquals(GamePhase.ANSWERING_QUESTION, game.getPhase(), "the game goes on");
    }

    @Test
    void aPauseThatEndsDuringTheWalkDoesNotAskTwice() throws Exception {
        walkToTheQuestion();
        SwingUtilities.invokeAndWait(() -> {
            game.pause();
            game.resume();
        });
        waitForTheWalk();
        assertEquals(1, view.movesDoneWhenAsked.size());
    }

    @Test
    void aQuestionThatArrivesDuringAPauseWaits() throws Exception {
        waitForTheWalk();   // the piece that came out in setUp
        assertTrue(view.areMovesDone());
        List<String> ran = new ArrayList<>();
        SwingUtilities.invokeAndWait(() -> {
            game.pause();
            view.afterMoves(() -> ran.add("asked"));   // the pieces stand still already
        });
        SwingUtilities.invokeAndWait(() -> { });
        assertTrue(ran.isEmpty(), "a paused game refuses the answer, so it must not ask");
        SwingUtilities.invokeAndWait(() -> game.resume());
        SwingUtilities.invokeAndWait(() -> { });
        assertEquals(List.of("asked"), ran);
    }

    @Test
    void aGameThatWasLeftDuringTheWalkAsksNothing() throws Exception {
        walkToTheQuestion();
        SwingUtilities.invokeAndWait(() -> controller.close());
        waitForTheWalk();
        assertTrue(view.movesDoneWhenAsked.isEmpty(), "no question over the main menu");
    }
}
