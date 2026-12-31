package Model;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

/** Ask the queen (CR-57) and her mood (CR-58). */
class AdviceTest {
    private final Player red = new Player("Dana", PlayerColor.RED), blue = new Player("Omar", PlayerColor.BLUE);
    private final Game game = new Game(Difficulty.EASY, List.of(red, blue), null, new Random(1));

    private void toRed() { game.restore(0, 0, false, List.of(), java.time.Duration.ZERO); }

    @Test
    void sheNamesTheCaptureAndChangesNothing() {
        toRed();
        red.getPiece(1).setProgress(2);
        red.getPiece(2).setProgress(20);
        Square goal = game.getBoard().squareAt(PlayerColor.RED, 5);
        goal.setType(SquareType.NORMAL);
        for (int k = 1; k < blue.getHomeStart(); k++) if (game.getBoard().squareAt(PlayerColor.BLUE, k) == goal) blue.getPiece(3).setProgress(k);
        int there = blue.getPiece(3).getProgress();
        assertTrue(there > 0);
        game.roll(new DiceResult(3, 1));
        Advice a = Advice.of(game);
        assertEquals(1, a.piece().getNumber());
        assertTrue(a.why().startsWith("it captures Omar's piece 3"), a.why());
        assertEquals(2, red.getPiece(1).getProgress());
        assertEquals(there, blue.getPiece(3).getProgress());
        assertEquals(GamePhase.CHOOSING_PIECE, game.getPhase());
    }

    @Test
    void sheNamesTheWayHomeAndTheWayOut() {
        toRed();
        game.roll(new DiceResult(6, 1));
        assertEquals("it gets out of the castle", Advice.of(game).why());
        toRed();
        red.getPiece(4).setProgress(red.getFinalIndex() - 6);
        game.roll(new DiceResult(6, 1));
        Advice a = Advice.of(game);
        assertEquals(4, a.piece().getNumber());
        assertEquals("it reaches the Final Home", a.why());
    }

    @Test
    void sheAlwaysNamesALegalMove() {
        for (int seed = 0; seed < 6; seed++) {
            Game g = new Game(Difficulty.HARD, List.of(new Player("A", PlayerColor.RED), new Player("B", PlayerColor.GREEN), new Player("C", PlayerColor.YELLOW)), null, new Random(seed));
            ComputerPlayer c = new ComputerPlayer(new Random(seed));
            for (int i = 0; i < 400 && g.getPhase() != GamePhase.GAME_OVER; i++)
                switch (g.getPhase()) {
                    case WAITING_FOR_ROLL -> g.roll();
                    case NO_MOVE -> g.passTurn();
                    case CHOOSING_OPPONENT -> g.chooseOpponent(c.chooseOpponent(g));
                    default -> {
                        Advice a = Advice.of(g);
                        assertTrue(g.legalMoves().contains(a.piece()));
                        assertFalse(a.why().isBlank());
                        g.move(a.piece());
                    }
                }
        }
    }

    @Test
    void capturesMakeHerAngryAndQuietTurnsCalmHer() {
        Chronicle c = new Chronicle(game);
        assertEquals(QueenMood.CALM, QueenMood.of(c));
        for (int i = 1; i <= 4; i++) {
            blue.getPiece(1).setProgress(10);
            c.gameChanged(game, new GameEvent(GameEvent.Type.TURN, "out", red));
            blue.getPiece(1).setProgress(-1);
            int by = c.getMoments().get(c.getMoments().size() - 1).next();
            c.gameChanged(game, new GameEvent(GameEvent.Type.TURN, "caught", red));
            // Only what somebody else did counts as a capture.
            assertEquals(game.getPlayers().get(by) == red ? Math.min(i, 3) : 0, QueenMood.of(c).ordinal());
        }
        for (int i = 0; i < QueenMood.MEMORY; i++) c.gameChanged(game, new GameEvent(GameEvent.Type.TURN, "quiet", red));
        assertEquals(QueenMood.CALM, QueenMood.of(c));
    }
}
