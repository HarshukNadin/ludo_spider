package View;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.Component;
import java.awt.Container;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JTextField;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import Model.PlayerColor;

class SetupViewTest {
    private SetupView view;
    private final List<Component> parts = new ArrayList<>();

    @BeforeEach
    void setUp() {
        view = new SetupView();
        collect(view);
    }

    private void collect(Component c) {
        parts.add(c);
        if (c instanceof Container k) for (Component x : k.getComponents()) collect(x);
    }

    private JTextField nameField(int player) {
        return parts.stream().filter(c -> c instanceof JTextField).map(c -> (JTextField) c).toList().get(player);
    }

    private ColorSwatch swatch(int player, PlayerColor color) {
        return parts.stream().filter(c -> c instanceof ColorSwatch).map(c -> (ColorSwatch) c).toList()
                .get(player * PlayerColor.values().length + color.ordinal());
    }

    @Test
    void counterShowsLengthAndTurnsRedAfterFifteen() {
        nameField(0).setText("Bothyna");
        assertEquals("7/15", view.counters.get(0).getText());
        assertEquals(Theme.MUTED, view.counters.get(0).getForeground());

        nameField(0).setText("123456789012345");
        assertEquals("15/15", view.counters.get(0).getText());
        assertEquals(Theme.MUTED, view.counters.get(0).getForeground(), "15 is still allowed");

        nameField(0).setText("1234567890123456");
        assertEquals("16/15", view.counters.get(0).getText());
        assertEquals(Theme.ERROR, view.counters.get(0).getForeground());
    }

    @Test
    void everyColorCircleIsWholeEvenInTheSmallestWindow() {
        choosePlayers(4);
        for (int[] size : new int[][] {{1180, 690}, {1470, 835}, {1920, 1080}}) {
            view.setSize(size[0], size[1]);
            for (int pass = 0; pass < 3; pass++) layOut(view);
            for (int p = 0; p < 4; p++) for (PlayerColor c : PlayerColor.values()) {
                ColorSwatch s = swatch(p, c);
                String which = c + " of player " + (p + 1) + " at " + size[0];
                assertTrue(s.getWidth() >= 40 && s.getHeight() >= 40, which + " is " + s.getSize());
                assertTrue(s.getX() + s.getWidth() <= s.getParent().getWidth(), which + " hangs over the row");
                assertTrue(s.getParent().getComponent(0).getX() >= 0, which + ": the row starts too far left");
            }
        }
    }

    private static void layOut(Container c) {
        c.doLayout();
        for (Component x : c.getComponents()) if (x instanceof Container k) layOut(k);
    }

    @Test
    void messageGoesAwayWhenItsFieldChangesAndOtherInputStays() {
        choosePlayers(2);
        nameField(0).setText("Nadin");
        view.showNameError(1, "Enter a name or nickname.");
        view.showColorError(1, "Pick a color.");
        view.showError("Fix the fields marked in red to start the game.");

        nameField(1).setText("David");
        assertFalse(view.nameErrors.get(1).isVisible());
        assertTrue(view.colorErrors.get(1).isVisible(), "only the changed field loses its message");
        assertEquals("Nadin", view.getName(0), "valid input is kept");

        swatch(1, PlayerColor.GREEN).doClick();
        assertFalse(view.colorErrors.get(1).isVisible());
        assertEquals(PlayerColor.GREEN, view.getColor(1));
    }

    @Test
    void resetClearsMessagesAndAnswers() {
        view.showCountError("Choose how many people will play.");
        view.showDifficultyError("Choose Easy, Medium or Hard.");
        nameField(2).setText("Mahmoud");
        view.reset();
        assertFalse(view.countError.isVisible());
        assertFalse(view.difficultyError.isVisible());
        assertNull(view.getPlayerCount());
        assertNull(view.getDifficulty());
        assertEquals("", view.getName(2));
        assertEquals("0/15", view.counters.get(2).getText());
    }

    private void choosePlayers(int n) {
        parts.stream().filter(c -> c instanceof javax.swing.AbstractButton b && b.getText().equals(String.valueOf(n)))
                .map(c -> (javax.swing.AbstractButton) c).findFirst().orElseThrow().doClick();
    }

    @Test
    void beforeTheNumberIsChosenTwoGreyedRowsShowWhereTheNamesGo() {
        assertTrue(view.rows.get(0).isVisible());
        assertTrue(view.rows.get(1).isVisible());
        assertFalse(view.rows.get(2).isVisible());
        assertFalse(nameField(0).isEnabled());
        assertFalse(swatch(1, PlayerColor.RED).isEnabled());
    }

    @Test
    void choosingThreePlayersEnablesThreeRows() {
        choosePlayers(3);
        assertTrue(view.rows.get(2).isVisible());
        assertFalse(view.rows.get(3).isVisible());
        assertTrue(nameField(2).isEnabled());
        assertTrue(swatch(2, PlayerColor.RED).isEnabled());
    }

    @Test
    void theColorRuleIsWrittenOnTheScreen() {
        assertTrue(view.colorsHint.getText().contains("own color"));
        choosePlayers(2);
        swatch(0, PlayerColor.BLUE).doClick();
        assertFalse(swatch(1, PlayerColor.BLUE).isEnabled());
        assertEquals("Blue is taken by Player 1", swatch(1, PlayerColor.BLUE).getToolTipText());
    }

    @Test
    void thereIsOneStartButtonAndItStartsTheGame() {
        int[] clicks = {0};
        view.onStart(e -> clicks[0]++);
        assertEquals(1, startButtons(view));
        view.start.doClick();
        assertEquals(1, clicks[0]);
    }

    private static int startButtons(java.awt.Container in) {
        int n = 0;
        for (java.awt.Component c : in.getComponents()) {
            if (c instanceof javax.swing.JButton b && "Start game".equals(b.getText())) n++;
            if (c instanceof java.awt.Container inner) n += startButtons(inner);
        }
        return n;
    }

    @Test
    void aClickedCastleGivesItsColorToTheNextPlayerWithoutOne() {
        view.giveColor(PlayerColor.RED);
        assertNull(view.getColor(0), "nothing happens before the number of players is chosen");
        choosePlayers(2);
        view.giveColor(PlayerColor.BLUE);
        view.giveColor(PlayerColor.BLUE);
        assertEquals(PlayerColor.BLUE, view.getColor(0));
        assertNull(view.getColor(1), "a color belongs to one player");
        view.giveColor(PlayerColor.GREEN);
        view.giveColor(PlayerColor.RED);
        assertEquals(PlayerColor.GREEN, view.getColor(1), "everyone has a color, so nothing changes");
    }

    private void sit(int player, String who) {
        parts.stream().filter(c -> c instanceof ChoiceTile t && t.getText().equals(who)).map(c -> (ChoiceTile) c).toList().get(player).doClick();
    }

    @Test
    void aComputerGetsANameAndAFreeColorAndAPersonStartsEmpty() {
        choosePlayers(2);
        assertFalse(view.isComputer(0), "players are people at first");
        swatch(0, PlayerColor.RED).doClick();
        sit(1, "Computer");
        assertTrue(view.isComputer(1));
        assertEquals("Computer 2", view.getName(1));
        assertNotNull(view.getColor(1));
        assertNotEquals(PlayerColor.RED, view.getColor(1));
        sit(1, "Person");
        assertFalse(view.isComputer(1));
        assertEquals("", view.getName(1));
        view.reset();
        assertFalse(view.isComputer(1));
    }

    @Test
    void aNameThatWasTypedStaysWhenTheComputerTakesOver() {
        choosePlayers(2);
        nameField(0).setText("Robo");
        sit(0, "Computer");
        assertEquals("Robo", view.getName(0));
        sit(0, "Person");
        assertEquals("Robo", view.getName(0));
    }

    @Test
    void anotherClickOnTheComputerTakesTheNextCharacter() {
        choosePlayers(2);
        assertNull(view.getLevel(1), "a person has none");
        sit(1, "Computer");
        assertEquals(Model.ComputerLevel.WEAVER, view.getLevel(1));
        parts.stream().filter(c -> c instanceof ChoiceTile t && "Weaver".equals(t.getText())).map(c -> (ChoiceTile) c).findFirst().orElseThrow().doClick();
        assertEquals(Model.ComputerLevel.WIDOW, view.getLevel(1));
    }

    @Test
    void aModeThatNeedsMorePlayersCannotBeChosen() {
        choosePlayers(4);
        ChoiceTile teams = parts.stream().filter(c -> c instanceof ChoiceTile t && Model.GameMode.TEAMS.getTitle().equals(t.getAccessibleContext().getAccessibleName()))
                .map(c -> (ChoiceTile) c).findFirst().orElseThrow();
        teams.doClick();
        assertEquals(Model.GameMode.TEAMS, view.getMode());
        choosePlayers(2);
        assertFalse(teams.isEnabled());
        assertEquals(Model.GameMode.CLASSIC, view.getMode());
    }
}
