package View;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.Component;
import java.awt.Container;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.KeyStroke;
import org.junit.jupiter.api.Test;

/** The pop-ups in the style of the game, and the titles (EI-UI-9). */
class DialogsTest {
    private static <T> List<T> all(Container c, Class<T> kind) {
        List<T> found = new ArrayList<>();
        for (Component x : c.getComponents()) {
            if (kind.isInstance(x)) found.add(kind.cast(x));
            if (x instanceof Container y) found.addAll(all(y, kind));
        }
        return found;
    }

    @Test
    void everyButtonGivesItsNumber() {
        List<Integer> chosen = new ArrayList<>();
        JPanel p = Dialogs.panel("Leave?", "Really?", chosen::add, "Save", "Leave", "Cancel");
        for (JButton b : all(p, JButton.class)) b.doClick(0);
        assertEquals(List.of(0, 1, 2), chosen);
        assertNotNull(p.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).get(KeyStroke.getKeyStroke("ESCAPE")), "Esc cancels");
    }

    @Test
    void aNameCannotChangeHowTheTextLooks() {
        JPanel p = Dialogs.panel("Save", "Saved by <b>Dana</b> & Omar\nReplace?", n -> { }, "OK");
        String text = all(p, JLabel.class).stream().map(JLabel::getText).filter(t -> t.contains("Dana")).findFirst().orElseThrow();
        assertTrue(text.contains("&lt;b>Dana&lt;/b> &amp; Omar<br>Replace?"), text);
    }

    @Test
    void aTitleShowsNamesInEveryLanguage() {
        for (String name : new String[] {"Spider Ludo", "\u05d3\u05e0\u05d4 wins!", "\u0634\u0647\u062f wins!"}) {
            JLabel title = new Frame.Title(name, 46f);
            assertEquals(-1, title.getFont().canDisplayUpTo(name), name);
            assertEquals(46f, title.getFont().getSize2D());
        }
    }

    @Test
    void theLongestQuestionFitsOnTheSmallestScreen() {
        String text = "W".repeat(300), answer = "W".repeat(99);
        for (Model.Question q : List.of(
                new Model.Question(1, Model.Difficulty.HARD, "T".repeat(200), text, List.of(answer + 1, answer + 2, answer + 3, answer + 4), 1),
                new Model.Question(1, Model.Difficulty.HARD, "QA", "Which way is best? ".repeat(15), List.of("a", "b", "c", "d"), 1))) {
            java.awt.Dimension d = GameView.questionPanel(q, n -> { }).getPreferredSize();
            assertTrue(d.width <= 1280 && d.height <= 690, d.toString());
        }
    }

    @Test
    void onlyWordsLongerThanALineAreCut() {
        assertEquals("Which responsibilities does it have?", Theme.breakable("Which responsibilities does it have?", Theme.BODY, 200));
        String cut = Theme.breakable("W".repeat(40), Theme.BODY, 200);
        assertTrue(cut.contains("\n"));
        assertEquals("W".repeat(40), cut.replace("\n", ""));
    }

    @Test
    void anEnglishLineWithAHebrewNameStillGoesFromLeftToRight() {
        assertEquals("Dana has 4", Theme.english("Dana has 4"));
        assertTrue(new java.text.Bidi(Theme.english("\u05e0\u05d3\u05d9\u05df has 4"), java.text.Bidi.DIRECTION_DEFAULT_LEFT_TO_RIGHT).baseIsLeftToRight());
    }

    @Test
    void theWidestNameIsMadeSmallerUntilItFits() {
        javax.swing.JLabel wide = Theme.label("W".repeat(15), Theme.TITLE, Theme.TEXT), normal = Theme.label("Dana", Theme.TITLE, Theme.TEXT);
        float size = normal.getFont().getSize2D();
        Theme.fit(wide, 250);
        Theme.fit(normal, 250);
        assertTrue(wide.getFontMetrics(wide.getFont()).stringWidth(wide.getText()) <= 256);
        assertEquals(size, normal.getFont().getSize2D());
    }
}
