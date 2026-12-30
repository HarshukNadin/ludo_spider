package Controller;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import Model.DiceResult;
import Model.Difficulty;
import Model.Game;
import Model.GameHistory;
import Model.GamePhase;
import Model.Piece;
import Model.PieceState;
import Model.Player;
import Model.PlayerColor;
import Model.SavedGame;
import View.GameView;

/** A single movable piece moves by itself (FR-3.14, CR-31). */
class GameControllerTest {
    @TempDir Path dir;
    Game game;
    Player red;
    GameController controller;

    @BeforeEach
    void setUp() {
        red = new Player("Dana", PlayerColor.RED);
        game = new Game(Difficulty.EASY, List.of(red, new Player("Omar", PlayerColor.BLUE)), null, new Random(1));
        controller = new GameController(null, new GameView(), new GameHistory(dir.resolve("history.csv")), new SavedGame(dir.resolve("saved_game.txt")));
        controller.open(game);
    }

    /** Rolls a 6 and brings piece 1 out; the 6 gives another roll. */
    private void bringPieceOneOut() {
        game.roll(new DiceResult(6, 1));
        assertFalse(controller.isAutoMoveWaiting(), "four pieces can leave the castle: the player chooses");
        game.move(red.getPiece(1));
        assertEquals(GamePhase.WAITING_FOR_ROLL, game.getPhase());
    }

    @Test
    void theOnlyMovablePieceMovesByItself() {
        bringPieceOneOut();
        Piece one = red.getPiece(1);
        int before = one.getProgress();
        game.roll(new DiceResult(3, 1));
        assertEquals(List.of(one), game.legalMoves());
        assertTrue(controller.isAutoMoveWaiting());
        controller.autoMoveNow();
        assertEquals(before + 3, one.getProgress());
        assertNotEquals(GamePhase.CHOOSING_PIECE, game.getPhase());
        assertFalse(controller.isAutoMoveWaiting());
    }

    @Test
    void withAChoiceNothingMovesByItself() {
        game.roll(new DiceResult(6, 1));
        assertEquals(4, game.legalMoves().size());
        assertFalse(controller.isAutoMoveWaiting());
        controller.autoMoveNow();
        assertEquals(GamePhase.CHOOSING_PIECE, game.getPhase(), "still waiting for the player");
        assertEquals(PieceState.IN_CASTLE, red.getPiece(1).getState());
    }

    @Test
    void pausingStopsTheAutomaticMoveAndResumeStartsItAgain() {
        bringPieceOneOut();
        game.roll(new DiceResult(3, 1));
        game.pause();
        assertFalse(controller.isAutoMoveWaiting());
        controller.autoMoveNow();
        assertEquals(GamePhase.PAUSED, game.getPhase(), "nothing moves while paused");
        game.resume();
        assertTrue(controller.isAutoMoveWaiting());
    }

    @Test
    void movingByHandFirstCancelsTheAutomaticMove() {
        bringPieceOneOut();
        game.roll(new DiceResult(3, 1));
        int before = red.getPiece(1).getProgress();
        game.move(red.getPiece(1));
        assertFalse(controller.isAutoMoveWaiting());
        controller.autoMoveNow();
        assertEquals(before + 3, red.getPiece(1).getProgress(), "moved once, not twice");
    }

    /** Opens a game in which the computer has the first turn. */
    private void openWithComputer() {
        red = new Player("Computer 1", PlayerColor.RED, true);
        game = new Game(Difficulty.EASY, List.of(red, new Player("Omar", PlayerColor.BLUE)), null, new Random(1));
        controller.open(game);
    }

    @Test
    void theComputerRollsMovesAndGivesTheTurnToThePerson() {
        openWithComputer();
        assertTrue(controller.isComputerThinking());
        for (int i = 0; i < 200 && game.getCurrentPlayer() == red; i++) controller.computerActs();
        assertEquals("Omar", game.getCurrentPlayer().getName());
        assertFalse(controller.isComputerThinking(), "now it waits for the person");
        controller.computerActs();
        assertEquals(GamePhase.WAITING_FOR_ROLL, game.getPhase(), "and never plays for a person");
        assertEquals("Omar", game.getCurrentPlayer().getName());
    }

    @Test
    void theComputersOnlyMoveIsNotDoneTwice() {
        openWithComputer();
        game.roll(new DiceResult(6, 1));
        game.move(red.getPiece(1));
        game.roll(new DiceResult(3, 1));
        assertFalse(controller.isAutoMoveWaiting());
        assertTrue(controller.isComputerThinking());
    }

    @Test
    void aPauseStopsTheComputerUntilResume() {
        openWithComputer();
        game.pause();
        assertFalse(controller.isComputerThinking());
        controller.computerActs();
        assertEquals(GamePhase.PAUSED, game.getPhase());
        game.resume();
        assertTrue(controller.isComputerThinking());
    }

    @Test
    void instantComputersPlayManyActionsAtOnceButNeverForAPerson() {
        View.Speed.setComputers(View.Speed.INSTANT);
        try {
            openWithComputer();
            for (int i = 0; i < 20 && game.getCurrentPlayer() == red; i++) controller.computerActs();
            assertEquals("Omar", game.getCurrentPlayer().getName());
            assertEquals(GamePhase.WAITING_FOR_ROLL, game.getPhase());
        } finally {
            View.Speed.setComputers(View.Speed.FAST);
            View.Speed.actionBy(false);
        }
    }
}
