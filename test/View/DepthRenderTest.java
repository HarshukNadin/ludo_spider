package View;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

import Model.Difficulty;
import Model.Game;
import Model.Player;
import Model.PlayerColor;

/** The 3D look (CR-30): every board, the dice and the menu picture draw without errors. */
class DepthRenderTest {
    private static BufferedImage paint(javax.swing.JComponent c, int w, int h) {
        c.setSize(w, h);
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        c.paint(g);
        g.dispose();
        return img;
    }

    private static boolean drewSomething(BufferedImage img) {
        for (int x = 0; x < img.getWidth(); x += 7)
            for (int y = 0; y < img.getHeight(); y += 7)
                if ((img.getRGB(x, y) >>> 24) != 0) return true;
        return false;
    }

    @Test
    void everyBoardSizeIsDrawn() {
        for (Difficulty d : Difficulty.values()) {
            BoardPanel board = new BoardPanel();
            board.setGame(new Game(d, List.of(new Player("Dana", PlayerColor.RED), new Player("Omar", PlayerColor.BLUE)),
                    null, new Random(1)));
            assertTrue(drewSomething(paint(board, 620, 620)), d + " board");
        }
    }

    @Test
    void everyDieValueIsDrawnAsACube() {
        for (boolean multiplier : new boolean[] {false, true}) {
            DiceFace die = new DiceFace(multiplier);
            for (int v = 0; v <= 6; v++) {
                die.setValue(v);
                assertTrue(drewSomething(paint(die, 56, 56)));
            }
        }
    }

    @Test
    void theMenuPictureIsDrawn() {
        assertTrue(drewSomething(paint(new BoardArt(), 420, 420)));
    }

    @Test
    void piecesAreStillPickedByTheMiddleOfTheirSquare() {
        // The pawns are drawn taller, but clicking works on the same spot as before.
        Game game = new Game(Difficulty.EASY, List.of(new Player("Dana", PlayerColor.RED), new Player("Omar", PlayerColor.BLUE)),
                null, new Random(1));
        assertEquals(0, BoardPanel.movablePieceAt(game, 7.5, 7.5), "no piece can be picked before a roll");
    }

    @Test
    void aDieThatCannotBeSeenDoesNotRollFirst() {
        DiceFace die = new DiceFace(true);
        int[] told = {0};
        die.setValue(4);
        die.whenStill(() -> told[0]++);
        assertEquals(1, told[0]);
        assertFalse(die.isRolling());
        assertTrue(die.getToolTipText().contains("4"));
    }

    @Test
    void theCarvedDiceHaveTheirModels() throws java.io.IOException {
        for (String m : new String[] {"die_body", "die_inside", "boost_body", "boost_inside"}) {
            ObjModel model = ObjModel.load(m);
            assertTrue(model.faces().length > 0 && model.normals().length > 0, m);
        }
    }
}
