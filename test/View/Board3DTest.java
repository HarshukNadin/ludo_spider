package View;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import Model.DiceResult;
import Model.Difficulty;
import Model.Game;
import Model.Player;
import Model.PlayerColor;
import Model.QuestionBank;
import java.nio.file.Path;
import javafx.geometry.Point3D;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** What the 3D board is told to draw (CR-35). The drawing itself is checked in the acceptance test. */
class Board3DTest {
    @TempDir
    Path dir;

    private BoardPanel board(Difficulty d) {
        BoardPanel b = new BoardPanel();
        b.setGame(new Game(d, List.of(new Player("Ann", PlayerColor.RED), new Player("Ben", PlayerColor.YELLOW)),
                new QuestionBank(dir.resolve("questions.csv")), new Random(1)));
        return b;
    }

    @Test
    void everyValueOfTheDieEndsOnTop() {
        // Where make_assets.py puts 1 to 6, in JavaFX's directions (up is -y).
        Point3D[] face = {null, new Point3D(0, -1, 0), new Point3D(0, 0, 1), new Point3D(1, 0, 0),
            new Point3D(-1, 0, 0), new Point3D(0, 0, -1), new Point3D(0, 1, 0)};
        for (int v = 1; v <= 6; v++) {
            Point3D up = Board3D.faceUp(v).transform(face[v]);
            assertEquals(0, up.distance(0, -1, 0), 1e-9, v + " is on top");
        }
        assertThrows(IllegalArgumentException.class, () -> Board3D.faceUp(7));
    }

    @Test
    void noSquareIsDrawnTwice() {
        for (Difficulty d : Difficulty.values()) {
            Set<String> seen = new HashSet<>();
            for (Board3D.Cell c : board(d).cells3D()) assertTrue(seen.add(c.x() + "," + c.y()), d + " " + c);
        }
    }

    @Test
    void theHardBoardHasItsQuestionsSurprisesAndWebs() {
        List<Board3D.Cell> cells = board(Difficulty.HARD).cells3D();
        assertEquals(9, cells.stream().filter(c -> c.mark() == Board3D.Mark.EGG).count());
        assertEquals(3, cells.stream().filter(c -> c.mark() == Board3D.Mark.DEW).count());
        assertEquals(12, cells.stream().filter(c -> c.mark() == Board3D.Mark.WEB).count());
    }

    @Test
    void everySpiderHasItsOwnPlaceInTheCastle() {
        List<Board3D.Spot> spots = board(Difficulty.EASY).spots3D();
        assertEquals(8, spots.size());
        assertEquals(8, spots.stream().map(s -> s.x() + "," + s.y()).distinct().count());
        for (int i = 0; i < 8; i++) assertEquals(i, spots.get(i).id());
    }

    @Test
    void theQueenIsToldWhoIsInTheCastle() {
        BoardPanel b = new BoardPanel();
        Game g = new Game(Difficulty.EASY, List.of(new Player("Ann", PlayerColor.RED), new Player("Ben", PlayerColor.YELLOW)),
                new QuestionBank(dir.resolve("questions.csv")), new Random(1));
        b.setGame(g);
        assertTrue(b.spots3D().stream().allMatch(Board3D.Spot::castle));
        g.roll(new DiceResult(6, 1));
        g.move(g.getCurrentPlayer().getPiece(1));
        b.setGame(g);
        b.finishWalk();
        assertEquals(1, b.spots3D().stream().filter(s -> !s.castle()).count(), "only the piece that left");
    }

    @Test
    void theCameraStandsFurtherBackForABiggerBoardOrANarrowerWindow() {
        double normal = Board3D.distance(8, 900, 800);
        assertTrue(Board3D.distance(10, 900, 800) > normal);
        assertTrue(Board3D.distance(8, 500, 800) > normal);
        assertTrue(Board3D.distance(8, 0, 0) > 0, "before the window has a size");
    }

    @Test
    void spidersOnOneSquareStandNextToEachOther() {
        assertArrayEquals(new double[] {0, 0, 1}, Board3D.beside(0, 1), 1e-9, "alone: in the middle, full size");
        for (int many = 2; many <= 16; many++) {
            for (int i = 0; i < many; i++) {
                double[] a = Board3D.beside(i, many);
                assertTrue(Math.abs(a[0]) + a[2] * 0.42 <= 0.56 && Math.abs(a[1]) + a[2] * 0.42 <= 0.56, i + " of " + many + " stays on its square");
                for (int k = 0; k < i; k++) {
                    double[] b = Board3D.beside(k, many);
                    assertTrue(Math.hypot(a[0] - b[0], a[1] - b[1]) >= 0.85 * a[2], k + " and " + i + " of " + many + " can both be seen");
                }
            }
        }
    }

    @Test
    void theThreeDBoardSaysWhatEverySpecialSquareDoes() {
        BoardPanel b = board(Difficulty.HARD);
        java.util.Map<Long, String> tips = b.tips3D();
        for (Board3D.Cell c : b.cells3D()) {
            String tip = tips.get(Board3D.key(c.x(), c.y()));
            if (c.mark() == Board3D.Mark.EGG) assertTrue(tip.contains("question square"), tip);
            if (c.mark() == Board3D.Mark.DEW) assertTrue(tip.contains("Surprise square"), tip);
            if (c.mark() == Board3D.Mark.WEB) assertTrue(tip.contains("Protection square"), tip);
        }
    }

    @Test
    void aHintStaysInsideTheScene() {
        assertEquals(116, Hint.inside(116, 200, 900));
        assertEquals(696, Hint.inside(880, 200, 900));
        assertEquals(0, Hint.inside(50, 400, 300));
    }
}
