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
}
