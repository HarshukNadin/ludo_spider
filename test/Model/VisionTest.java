package Model;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

/** Spider Sense (CR-49). */
class VisionTest {
    private final Player red = new Player("Red", PlayerColor.RED), green = new Player("Green", PlayerColor.GREEN);
    private final Game game = new Game(Difficulty.EASY, List.of(red, green), null, new Random(1));

    /** Puts a green piece so many squares in front of a red one, on squares without any mark. */
    private Piece prey(int ahead) {
        for (Route r : game.getBoard().getRoutes()) for (Square s : r.getSquares()) if (s.getType() == SquareType.PROTECTION) s.setType(SquareType.NORMAL);
        for (int from = 2; from < 30; from++) {
            Square goal = game.getBoard().squareAt(PlayerColor.RED, from + ahead);
            if (goal.getType() != SquareType.NORMAL) continue;
            for (int k = 1; k < green.getHomeStart(); k++)
                if (game.getBoard().squareAt(PlayerColor.GREEN, k) == goal) {
                    red.getPiece(1).setProgress(from);
                    green.getPiece(1).setProgress(k);
                    return green.getPiece(1);
                }
        }
        throw new AssertionError("no place");
    }

    @Test
    void oneFaceOfSixCaptures() {
        Piece x = prey(4);
        Vision v = new Vision(game);
        assertEquals(1 / 6.0, v.captureChance(red, x), 1e-9);
        assertEquals(1 / 6.0, v.danger(x), 1e-9);
        assertTrue(v.tell().get(0).startsWith("17% to capture Green's piece 1"), v.tell().toString());
    }

    @Test
    void aDoubleBlockAndASafeSquareCannotBeCaptured() {
        Piece x = prey(4);
        x.getSquare().setType(SquareType.PROTECTION);
        assertEquals(0, new Vision(game).captureChance(red, x));
        x.getSquare().setType(SquareType.NORMAL);
        green.getPiece(2).setProgress(x.getProgress());
        assertEquals(0, new Vision(game).captureChance(red, x));
    }

    @Test
    void theChancesOfAPieceAddUpToAtMostOne() {
        prey(4);
        Vision v = new Vision(game);
        assertEquals(1, v.reach(red.getPiece(1)).values().stream().mapToDouble(d -> d).sum(), 1e-9);
        assertEquals(1 / 6.0, v.reach(red.getPiece(2)).values().stream().mapToDouble(d -> d).sum(), 1e-9, "only a 6 leaves the castle");
        assertEquals(1, v.moveChance(), 1e-9);
        assertEquals(36, Vision.rolls(Difficulty.HARD, false).size());
        assertEquals(18, Vision.rolls(Difficulty.MEDIUM, false).size());
    }

    @Test
    void lookingChangesNothing() {
        prey(3);
        List<Integer> before = game.getPlayers().stream().map(Player::getWay).toList();
        new Vision(game).tell();
        game.copy(new Random(1)).roll();
        assertEquals(before, game.getPlayers().stream().map(Player::getWay).toList());
        assertEquals(GamePhase.WAITING_FOR_ROLL, game.getPhase());
    }
}
