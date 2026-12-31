package View;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import Model.Chronicle;
import Model.Difficulty;
import Model.Game;
import Model.GamePhase;
import Model.Player;
import Model.PlayerColor;

class ReportViewTest {
    private final ReportView view = new ReportView();
    private Chronicle chronicle;

    @BeforeEach
    void setUp() {
        Game game = new Game(Difficulty.EASY, List.of(new Player("Dana", PlayerColor.RED), new Player("עומר", PlayerColor.BLUE)), null, new Random(3));
        chronicle = new Chronicle(game);
        game.addListener(chronicle);
        for (int i = 0; i < 40; i++) {
            if (game.getPhase() == GamePhase.WAITING_FOR_ROLL) game.roll();
            else if (game.getPhase() == GamePhase.NO_MOVE) game.passTurn();
            else game.move(game.legalMoves().get(0));
        }
        view.show(chronicle);
    }

    private javax.swing.JButton button(java.awt.Container in, String text) {
        for (java.awt.Component c : in.getComponents()) {
            if (c instanceof javax.swing.JButton b && b.getText().equals(text)) return b;
            if (c instanceof java.awt.Container x && button(x, text) != null) return button(x, text);
        }
        return null;
    }

    @Test
    void itOpensAtTheEndAndStepsBackAndForward() {
        int last = chronicle.getMoments().size() - 1;
        assertEquals(last, view.getMoment());
        assertFalse(button(view, "Step on").isEnabled());
        button(view, "Step back").doClick(0);
        assertEquals(last - 1, view.getMoment());
        button(view, "Start").doClick(0);
        assertEquals(0, view.getMoment());
        assertFalse(button(view, "Step back").isEnabled());
        button(view, "Play").doClick(0);
        assertNotNull(button(view, "Stop"));
        view.stop();
        assertNotNull(button(view, "Play"));
    }

    @Test
    void anEstimateForAnotherMomentIsNotShown() {
        button(view, "Start").doClick(0);
        view.showChances(0, new double[] {0.25, 0.75});
        assertEquals("Estimate from here: Dana 25%, עומר 75%", view.getEstimate().replace("\u200E", ""));
        button(view, "Step on").doClick(0);
        view.showChances(0, new double[] {0.5, 0.5});
        assertTrue(view.getEstimate().isBlank());
    }

    @Test
    void thePictureShowsTheWholeScreen() {
        view.setSize(1200, 700);
        view.doLayout();
        assertEquals(2400, view.toPicture().getWidth());
    }

    @Test
    void theWebMapGoesAwayWhenAMomentIsChosen() {
        button(view, "Web map").doClick(0);
        assertTrue(view.isMapped());
        view.setSize(1200, 700);
        view.doLayout();
        assertEquals(2400, view.toPicture().getWidth());
        button(view, "Step back").doClick(0);
        assertFalse(view.isMapped());
        assertNotNull(button(view, "Web map"));
    }

    @Test
    void aHebrewNameStaysInFrontOfItsTitle() {
        Game game = new Game(Difficulty.EASY, List.of(new Player("עומר", PlayerColor.RED), new Player("Dana", PlayerColor.BLUE)), null, new Random(3));
        Chronicle c = new Chronicle(game);
        game.addListener(c);
        while (game.getPhase() != GamePhase.GAME_OVER) {
            if (game.getPhase() == GamePhase.WAITING_FOR_ROLL) game.roll();
            else if (game.getPhase() == GamePhase.NO_MOVE) game.passTurn();
            else game.move(game.legalMoves().get(0));
        }
        view.show(c);
        List<Model.SpiderTitle> titles = Model.SpiderTitle.of(c);
        assertFalse(titles.isEmpty());
        for (Model.SpiderTitle t : titles) assertTrue(has(view, Theme.english(t.who() + ", " + t.title())), t.who());
    }

    private static boolean has(java.awt.Container in, String text) {
        for (java.awt.Component c : in.getComponents())
            if (c instanceof javax.swing.JLabel l && text.equals(l.getText()) || c instanceof java.awt.Container x && has(x, text)) return true;
        return false;
    }
}
