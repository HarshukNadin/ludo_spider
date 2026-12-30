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
}
