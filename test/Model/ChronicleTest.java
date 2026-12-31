package Model;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Arrays;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The report of a game (CR-53). */
class ChronicleTest {
    private Player red, blue;
    private Game game;
    private Chronicle chronicle;

    @BeforeEach
    void setUp() {
        red = new Player("Dana", PlayerColor.RED, ComputerLevel.HUNTER);
        blue = new Player("Omar", PlayerColor.BLUE, ComputerLevel.WEAVER);
        game = new Game(Difficulty.EASY, List.of(red, blue), null, new Random(3));
        chronicle = new Chronicle(game);
        game.addListener(chronicle);
    }

    private void playToTheEnd() {
        ComputerPlayer c = new ComputerPlayer(new Random(4));
        while (game.getPhase() != GamePhase.GAME_OVER)
            switch (game.getPhase()) {
                case WAITING_FOR_ROLL -> game.roll();
                case NO_MOVE -> game.passTurn();
                case CHOOSING_PIECE -> game.move(c.choosePiece(game));
                default -> game.chooseOpponent(c.chooseOpponent(game));
            }
    }

    private int[][] now() {
        return game.getPlayers().stream().map(p -> p.getPieces().stream().mapToInt(Piece::getProgress).toArray()).toArray(int[][]::new);
    }

    @Test
    void everyMomentCanBeShownAgainAsItWas() {
        for (int i = 0; i < 60; i++) {
            if (game.getPhase() == GamePhase.WAITING_FOR_ROLL) game.roll();
            else if (game.getPhase() == GamePhase.NO_MOVE) game.passTurn();
            else game.move(game.legalMoves().get(0));
            Game then = chronicle.at(chronicle.getMoments().size() - 1);
            for (int p = 0; p < 2; p++) {
                int[] same = then.getPlayers().get(p).getPieces().stream().mapToInt(Piece::getProgress).toArray();
                assertArrayEquals(now()[p], same);
            }
            assertEquals(game.getCurrentIndex(), then.getCurrentIndex());
        }
        int[][] real = now();
        chronicle.at(0);
        assertTrue(Arrays.deepEquals(real, now()), "looking back does not change the game");
    }

    @Test
    void theWinnerEndsAtTheTopOfTheRace() {
        playToTheEnd();
        int last = chronicle.getMoments().size() - 1, winner = game.getPlayers().indexOf(game.getFinishOrder().get(0));
        assertEquals(0, chronicle.raceAt(0, 0));
        assertEquals(1, chronicle.raceAt(last, winner), 1e-9);
        assertTrue(chronicle.raceAt(last, 1 - winner) < 1);
        assertFalse(chronicle.keyMoments().isEmpty());
        assertEquals(1, chronicle.chancesFrom(last, 5, new Random(1))[winner]);
    }

    /** Red stands three squares before blue, on squares without protection. */
    private void putBlueInFrontOfRed() {
        Board board = game.getBoard();
        for (int r = 0; r < 40; r++)
            for (int b = 0; b < 40; b++) {
                Square at = board.squareAt(PlayerColor.RED, r + 3);
                if (at != board.squareAt(PlayerColor.BLUE, b) || at.getType() != SquareType.NORMAL) continue;
                red.getPiece(1).setProgress(r);
                blue.getPiece(1).setProgress(b);
                return;
            }
        fail("no such square");
    }

    @Test
    void aSpiderSentBackCountsForTheOneWhoDidIt() {
        for (int i = 0; i < 2; i++) {
            putBlueInFrontOfRed();
            game.restore(0, 0, false, List.of(), java.time.Duration.ZERO);
            chronicle.gameChanged(game, new GameEvent(GameEvent.Type.TURN, "", red));
            game.roll(new DiceResult(3, 1));
            game.move(red.getPiece(1));
            assertEquals(PieceState.IN_CASTLE, blue.getPiece(1).getState());
        }
        assertEquals("Hunter of the night", chronicle.awards().get(0).title());
        assertSame(red, chronicle.awards().get(0).player());
        assertEquals("sent 2 back to the castle", chronicle.awards().get(0).why());
        assertEquals(2, chronicle.keyMoments().size());
    }

    @Test
    void whoeverIsFarAheadWinsMostSimulatedGames() {
        for (int k = 1; k <= 3; k++) red.getPiece(k).setProgress(red.getFinalIndex());
        red.getPiece(4).setProgress(red.getFinalIndex() - 6);
        chronicle.gameChanged(game, new GameEvent(GameEvent.Type.TURN, "", red));
        double[] share = chronicle.chancesFrom(1, 60, new Random(5));
        assertTrue(share[0] > 0.9, "was " + share[0]);
        assertEquals(1, share[0] + share[1], 1e-9);
        assertEquals(PieceState.IN_CASTLE, blue.getPiece(1).getState(), "the real game stays as it is");
    }
}
