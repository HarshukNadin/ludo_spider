package Model;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** How the computer decides (CR-36). */
class ComputerPlayerTest {
    private final ComputerPlayer computer = new ComputerPlayer(new Random(5));
    private Player red, blue;
    private Game game;

    @BeforeEach
    void setUp() {
        red = new Player("Computer 1", PlayerColor.RED, true);
        blue = new Player("Omar", PlayerColor.BLUE);
        game = new Game(Difficulty.EASY, List.of(red, blue), null, new Random(1));
        game.getBoard().getRoutes().forEach(r -> r.getSquares().forEach(s -> { if (s.getType() == SquareType.PROTECTION) s.setType(SquareType.NORMAL); }));
    }

    /** @return blue's progress on the square where red has this progress */
    private int blueAt(int redProgress) {
        Square s = game.getBoard().squareAt(PlayerColor.RED, redProgress);
        return IntStream.range(0, blue.getHomeStart()).filter(i -> game.getBoard().squareAt(PlayerColor.BLUE, i) == s).findFirst().orElseThrow();
    }

    @Test
    void aPlayerIsAPersonUnlessSaidOtherwise() {
        assertTrue(red.isComputer());
        assertFalse(blue.isComputer());
    }

    @Test
    void itCapturesWhenItCan() {
        red.getPiece(1).setProgress(30);
        red.getPiece(2).setProgress(5);
        blue.getPiece(1).setProgress(blueAt(8));
        game.roll(new DiceResult(3, 1));
        assertEquals(red.getPiece(2), computer.choosePiece(game));
    }

    @Test
    void reachingTheFinalHomeComesFirst() {
        red.getPiece(1).setProgress(red.getFinalIndex() - 6);
        red.getPiece(2).setProgress(5);
        blue.getPiece(1).setProgress(blueAt(11));
        game.roll(new DiceResult(6, 1));
        assertEquals(red.getPiece(1), computer.choosePiece(game));
    }

    @Test
    void itLeavesTheCastleWithASix() {
        red.getPiece(1).setProgress(20);
        game.roll(new DiceResult(6, 1));
        assertEquals(PieceState.IN_CASTLE, computer.choosePiece(game).getState());
    }

    @Test
    void itRunsFromAnOpponentRightBehind() {
        red.getPiece(1).setProgress(40);
        red.getPiece(2).setProgress(30);
        blue.getPiece(1).setProgress(blueAt(27));
        game.roll(new DiceResult(5, 1));
        assertEquals(red.getPiece(2), computer.choosePiece(game));
    }

    @Test
    void withoutAMoveThereIsNothingToChoose() {
        game.roll(new DiceResult(3, 1));
        assertThrows(IllegalStateException.class, () -> computer.choosePiece(game));
    }

    @Test
    void itKnowsEasyQuestionsMoreOftenThanHardOnes() {
        int[] right = new int[3];
        for (Difficulty d : Difficulty.values()) {
            Question q = new Question(1, d, "Topic", "Text?", List.of("a", "b", "c", "d"), 3);
            for (int i = 0; i < 2000; i++) {
                int a = computer.answer(q, new Player("C", PlayerColor.RED, ComputerLevel.WEAVER));
                assertTrue(a >= 1 && a <= 4, "a real answer");
                if (q.isCorrect(a)) right[d.ordinal()]++;
            }
        }
        assertEquals(1600, right[0], 100);
        assertEquals(1200, right[1], 100);
        assertEquals(800, right[2], 100);
    }

    @Test
    void itPushesTheOpponentWhoIsFurthest() {
        Player green = new Player("Lina", PlayerColor.GREEN);
        Game three = new Game(Difficulty.EASY, List.of(red, blue, green), null, new Random(1));
        blue.getPiece(1).setProgress(10);
        green.getPiece(1).setProgress(12);
        assertEquals(green, computer.chooseOpponent(three));
    }

    @Test
    void onlyComputersCanFinishAWholeGameOnEveryLevel() {
        for (Difficulty d : Difficulty.values()) {
            Game g = new Game(d, List.of(new Player("A", PlayerColor.RED, true), new Player("B", PlayerColor.GREEN, true),
                    new Player("C", PlayerColor.YELLOW, true), new Player("D", PlayerColor.BLUE, true)), null, new Random(3));
            for (int i = 0; i < 20_000 && g.getPhase() != GamePhase.GAME_OVER; i++) {
                switch (g.getPhase()) {
                    case WAITING_FOR_ROLL -> g.roll();
                    case NO_MOVE -> g.passTurn();
                    case CHOOSING_PIECE -> g.move(computer.choosePiece(g));
                    case CHOOSING_OPPONENT -> g.chooseOpponent(computer.chooseOpponent(g));
                    default -> fail("unexpected " + g.getPhase());
                }
            }
            assertEquals(GamePhase.GAME_OVER, g.getPhase(), d + " ends");
        }
    }
}
