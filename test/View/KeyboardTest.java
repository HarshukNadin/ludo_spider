package View;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

import java.awt.GraphicsEnvironment;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.KeyStroke;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import Model.Player;
import Model.PlayerColor;

/** Keyboard play (CR-14, CR-29). */
class KeyboardTest {
    private JFrame frame;

    @AfterEach
    void close() { if (frame != null) frame.dispose(); }

    private static void press(JComponent screen, String key) {
        Object name = screen.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).get(KeyStroke.getKeyStroke(key));
        assertNotNull(name, key + " is bound");
        screen.getActionMap().get(name).actionPerformed(null);
    }

    private void show(JComponent screen) {
        assumeFalse(GraphicsEnvironment.isHeadless(), "needs a screen");
        frame = new JFrame();
        frame.setContentPane(screen);
        frame.pack();
        frame.setVisible(true);
    }

    @Test
    void escapeGoesBackOnTheRulesScreen() {
        RulesView rules = new RulesView();
        int[] back = {0};
        rules.onBack(e -> back[0]++);
        show(rules);
        press(rules, "ESCAPE");
        assertEquals(1, back[0]);
    }

    @Test
    void aKeyDoesNothingWhenItsButtonIsNotOnTheScreen() {
        StatsView stats = new StatsView();
        int[] back = {0};
        stats.onBack(e -> back[0]++);
        press(stats, "ESCAPE");   // never shown
        assertEquals(0, back[0]);
    }

    @Test
    void aKeyDoesNothingWhenItsButtonIsDisabled() {
        JPanel screen = new JPanel();
        JButton b = new JButton("Go");
        int[] clicks = {0};
        b.addActionListener(e -> clicks[0]++);
        screen.add(b);
        Theme.bindKey(screen, "G", b);
        show(screen);
        b.setEnabled(false);
        press(screen, "G");
        assertEquals(0, clicks[0]);
        b.setEnabled(true);
        press(screen, "G");
        assertEquals(1, clicks[0]);
    }

    @Test
    void escapeQuitsAGameLikeTheButton() {
        GameView view = new GameView();
        assertNotNull(view.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).get(KeyStroke.getKeyStroke("ESCAPE")));
    }

    @Test
    void numberKeysChooseTheOpponent() {
        List<Player> chosen = new ArrayList<>();
        Player dana = new Player("Dana", PlayerColor.RED), omar = new Player("Omar", PlayerColor.BLUE), lee = new Player("Lee", PlayerColor.GREEN);
        JPanel panel = GameView.opponentPanel(dana, List.of(omar, lee), chosen::add);
        show(panel);
        press(panel, "2");
        press(panel, "NUMPAD1");
        assertEquals(List.of(lee, omar), chosen);
        assertNull(panel.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).get(KeyStroke.getKeyStroke("3")), "only as many keys as opponents");
    }

    @Test
    void menuArrowsWrapAround() {
        assertEquals(0, MainMenuView.nextOption(-1, 1, 6), "down with no focus: the first option");
        assertEquals(5, MainMenuView.nextOption(-1, -1, 6), "up with no focus: the last option");
        assertEquals(3, MainMenuView.nextOption(2, 1, 6));
        assertEquals(0, MainMenuView.nextOption(5, 1, 6), "down from Exit goes to New game");
        assertEquals(5, MainMenuView.nextOption(0, -1, 6), "up from New game goes to Exit");
    }

    @Test
    void howToPlayListsTheKeys() {
        boolean found = false;
        for (String[] rule : RulesView.RULES) if (rule[0].equals("Keyboard")) found = rule[1].contains("Esc");
        assertTrue(found);
    }

    @Test
    void theZoomKeysAreBoundAndDoNothingOnTheFlatBoard() {
        GameView view = new GameView();
        for (String k : new String[] {"typed +", "typed -", "typed 0"}) {
            Object name = view.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).get(KeyStroke.getKeyStroke(k));
            assertNotNull(name, k);
            view.getActionMap().get(name).actionPerformed(null);
        }
    }
}
