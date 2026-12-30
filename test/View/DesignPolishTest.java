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

    private static int light(boolean menu, int x, int y) {
        BufferedImage img = image(800, 500);
        Graphics2D g = img.createGraphics();
        Scenery.paint(g, 800, 500, menu);
        g.dispose();
        int sum = 0;
        for (int a = 0; a < 40; a++) for (int b = 0; b < 40; b++) {
            java.awt.Color c = new java.awt.Color(img.getRGB(x + a, y + b));
            sum += c.getRed() + c.getGreen() + c.getBlue();
        }
        return sum / 1600;
    }

    @Test
    void theHallIsDarkBehindTextAndBrightInTheMenu() {
        for (int x = 0; x < 760; x += 100) for (int y = 0; y < 460; y += 100)
            assertTrue(light(false, x, y) < 190, "behind the other screens at " + x + "," + y + ": " + light(false, x, y));
        assertTrue(light(true, 20, 250) < 60, "behind the options: " + light(true, 20, 250));
        assertTrue(light(true, 640, 380) > light(false, 640, 380), "the menu shows the picture as it is");
    }

    @Test
    void thePictureFillsEveryWindow() {
        for (int[] s : new int[][] {{1280, 800}, {1920, 1080}, {1180, 1000}}) {
            java.awt.geom.Rectangle2D.Double r = Scenery.place(s[0], s[1], false);
            assertTrue(r.contains(new java.awt.geom.Rectangle2D.Double(0.001, 0.001, s[0] - 0.002, s[1] - 0.002)), s[0] + "x" + s[1]);
        }
    }

    @Test
    void aLayoutCannotMakeATextNarrowerThanItIsDrawn() {
        for (String s : new String[] {"Answer the questions. Bring all four spiders home first.", "Back to menu"}) {
            for (javax.swing.JComponent c : new javax.swing.JComponent[] {Theme.label(s, Theme.BODY, Theme.TEXT), Theme.secondary(s)}) {
                double drawn = c.getFont().getStringBounds(s, new java.awt.font.FontRenderContext(null, true, true)).getWidth();
                assertTrue(c.getMaximumSize().width >= drawn, s);
                assertTrue(c.getPreferredSize().width >= drawn, s);
            }
        }
    }

    @Test
    void theSpiderKeepsOffTheOptionsInEveryWindow() {
        for (int[] s : new int[][] {{1470, 831}, {1920, 1080}, {1180, 720}, {1024, 697}, {1180, 1000}}) {
            java.awt.geom.Rectangle2D.Double r = Scenery.place(s[0], s[1], true);
            assertTrue(r.x + MenuPlaces.BODY[0] * r.width >= Scenery.OPTIONS - 0.01, s[0] + "x" + s[1]);
            assertTrue(r.getMaxX() >= s[0], "no gap on the right");
        }
    }

    @Test
    void herLegsMoveSmoothlyAndTapNowAndThen() {
        double most = 0;
        for (double t = 0; t < 20; t += 0.008) {
            assertTrue(Math.abs(MenuScene.lift(t + 0.008, 2.2) - MenuScene.lift(t, 2.2)) < 0.4, "no jump at " + t);
            most = Math.max(most, MenuScene.lift(t, 2.2));
        }
        assertTrue(most > 6 && most < 8, "highest " + most);
    }

    @Test
    void anOptionKeepsItsNameAndSaysWhatItDoes() {
        MainMenuView menu = new MainMenuView();
        assertFalse(menu.isResumeShown());
        menu.setSavedGame("Medium, 3 players");
        assertTrue(menu.isResumeShown());
        MenuItem item = new MenuItem("New game", "2 to 4 players");
        assertEquals("New game", item.getText());
        assertEquals("2 to 4 players", item.getAccessibleContext().getAccessibleDescription());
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
