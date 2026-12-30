package View;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.List;
import javax.swing.JPanel;
import org.junit.jupiter.api.Test;

import Model.PieceState;

/** The lit window background and the small pawns in the players list (T-18.3). */
class DesignPolishTest {

    private static BufferedImage image(int w, int h) { return new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB); }

    @Test
    void theBackgroundIsLighterNearTheMiddleThanAtTheEdge() {
        BufferedImage img = image(400, 300);
        Graphics2D g = img.createGraphics();
        Theme.paintBackdrop(g, 400, 300);
        g.dispose();
        int middle = img.getRGB(132, 114) >> 16 & 0xFF, corner = img.getRGB(397, 297) >> 16 & 0xFF;
        assertTrue(middle > corner, "red channel " + middle + " should be above " + corner);
    }

    @Test
    void screensAddedToTheWindowAreSeeThrough() {
        MainFrame f = new MainFrame();
        JPanel screen = new JPanel();
        screen.setOpaque(true);
        f.addScreen("s", screen);
        assertFalse(screen.isOpaque(), "the window background must show behind every screen");
        f.dispose();
    }

    @Test
    void thePieceStripDrawsFourPawnsAndCountsThePiecesHome() {
        GameView.PieceStrip strip = new GameView.PieceStrip(Colors.of(Model.PlayerColor.RED),
                List.of(PieceState.FINISHED, PieceState.ON_TRACK, PieceState.IN_CASTLE, PieceState.FINISHED));
        assertEquals("2 of 4 pieces home", strip.getToolTipText());
        strip.setSize(strip.getPreferredSize());
        BufferedImage img = image(strip.getWidth(), strip.getHeight());
        Graphics2D g = img.createGraphics();
        strip.paint(g);
        g.dispose();
        int colored = 0;
        for (int x = 0; x < img.getWidth(); x++)
            for (int y = 0; y < img.getHeight(); y++)
                if ((img.getRGB(x, y) & 0xFFFFFF) != 0) colored++;
        assertTrue(colored > 200, "the pawns were drawn");
    }
}
