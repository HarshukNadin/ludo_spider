package Model;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** The "push an opponent" surprise (CR-06, FR-4.08, Table 3.2.4-A). */
class PushOpponentTest {
    private Player red, green, blue;
    private Game game;
    private final List<GameEvent> events = new ArrayList<>();

    @BeforeEach
    void setUp() {
        red = new Player("Dana", PlayerColor.RED);
        green = new Player("Omar", PlayerColor.GREEN);
        blue = new Player("Lior", PlayerColor.BLUE);
        game = new Game(Difficulty.EASY, List.of(red, green, blue), null, new Random(1));
        game.addListener((g, e) -> events.add(e));
        // Red has rolled a 3 and is in the middle of a move when the surprise comes up.
        red.getPiece(1).setProgress(5);
        game.roll(new DiceResult(3, 1));
    }

    private void pushWithDie(int die) { game.pushDie = () -> die; }

    private String lastMessage() { return events.get(events.size() - 1).message(); }

    @Test
    void theGameWaitsForAnOpponentToBeChosen() {
        green.getPiece(1).setProgress(10);
        game.startPush("Surprise: ");
        assertEquals(GamePhase.CHOOSING_OPPONENT, game.getPhase());
        assertEquals(GameEvent.Type.CHOOSE_OPPONENT, events.get(events.size() - 1).type());
        assertEquals(List.of(green), game.pushTargets(), "blue has no piece on the board");
    }

    @ParameterizedTest(name = "die {0} sends the piece {1} back")
    @CsvSource({"1, 1", "2, 1", "3, 2", "4, 2", "5, 3", "6, 3"})
    void halfTheDieRoundedUp(int die, int back) {
        green.getPiece(1).setProgress(20);
        game.startPush("Surprise: ");
        pushWithDie(die);
        game.chooseOpponent(green);
        assertEquals(20 - back, green.getPiece(1).getProgress());
    }

    @Test
    void theLeadingPieceGoesBack() {
        green.getPiece(1).setProgress(4);
        green.getPiece(2).setProgress(12);
        game.startPush("Surprise: ");
        pushWithDie(4);
        game.chooseOpponent(green);
        assertEquals(10, green.getPiece(2).getProgress());
        assertEquals(4, green.getPiece(1).getProgress());
    }

    @Test
    void anOpponentWithNothingOnTheBoardCannotBeChosen() {
        green.getPiece(1).setProgress(10);
        game.startPush("Surprise: ");
        assertThrows(IllegalArgumentException.class, () -> game.chooseOpponent(blue));
        assertEquals(GamePhase.CHOOSING_OPPONENT, game.getPhase(), "the player can still choose green");
    }

    @Test
    void withNoOpponentOnTheBoardNothingHappens() {
        game.startPush("Surprise: ");
        assertEquals(GamePhase.WAITING_FOR_ROLL, game.getPhase());
        assertEquals(green, game.getCurrentPlayer(), "the move ended and the turn passed");
        assertTrue(lastMessage().contains("nothing happens"));
    }

    @Test
    void otherActionsWaitForTheChoice() {
        green.getPiece(1).setProgress(10);
        game.startPush("Surprise: ");
        IllegalStateException e = assertThrows(IllegalStateException.class, () -> game.roll(new DiceResult(2, 1)));
        assertEquals("Dana has to choose an opponent to push back first.", e.getMessage());
    }

    @Test
    void goingBackStopsOnTheStartSquare() {
        green.getPiece(1).setProgress(1);
        game.startPush("Surprise: ");
        pushWithDie(6);
        game.chooseOpponent(green);
        assertEquals(0, green.getPiece(1).getProgress(), "never behind the start square (FR-3.13)");
    }

    @Test
    void pushingBackCanCapture() {
        green.getPiece(1).setProgress(20);
        Square landing = game.getBoard().squareAt(PlayerColor.GREEN, 17);
        assertFalse(landing.getType().isSafe(), "the test needs a square where capturing is allowed");
        int redProgress = game.getBoard().getPath(PlayerColor.RED).indexOf(landing);
        red.getPiece(2).setProgress(redProgress);
        game.startPush("Surprise: ");
        pushWithDie(5);
        game.chooseOpponent(green);
        assertEquals(PieceState.IN_CASTLE, red.getPiece(2).getState(), "green's piece landed on red's single piece");
        assertTrue(lastMessage().contains("Captured Dana's piece"));
    }

    @Test
    void afterThePushTheTurnGoesOn() {
        green.getPiece(1).setProgress(10);
        game.startPush("Surprise: ");
        pushWithDie(3);
        game.chooseOpponent(green);
        assertEquals(GamePhase.WAITING_FOR_ROLL, game.getPhase());
        assertEquals(green, game.getCurrentPlayer());
        assertTrue(lastMessage().contains("Dana pushes Omar: the die shows 3, so piece 1 goes back 2 squares."));
    }

    @Test
    void pausingWhileChoosingComesBackToTheChoice() {
        green.getPiece(1).setProgress(10);
        game.startPush("Surprise: ");
        game.pause();
        assertThrows(IllegalStateException.class, () -> game.chooseOpponent(green), "nothing works while paused");
        game.resume();
        assertEquals(GamePhase.CHOOSING_OPPONENT, game.getPhase());
    }
}
