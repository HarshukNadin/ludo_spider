package View;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JLabel;
import javax.swing.table.DefaultTableModel;

import org.junit.jupiter.api.Test;

import Model.Difficulty;
import Model.GameRecord;

/** The lists and cards of the screens around the game (CR-40). */
class CardTableTest {
    private static void draw(javax.swing.JComponent c, int y) {
        BufferedImage im = new BufferedImage(1000, 400, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = im.createGraphics();
        g.translate(0, -y);
        g.setClip(0, y, 1000, 400);
        c.paint(g);
        g.dispose();
    }

    @Test
    void onlyTheRowsThatCanBeSeenAreDrawn() {
        DefaultTableModel m = new DefaultTableModel(new String[] {"Game"}, 0);
        for (int i = 0; i < 10_000; i++) m.addRow(new Object[] {i});
        List<Integer> drawn = new ArrayList<>();
        CardTable t = new CardTable(m, 52, "", (cell, v, row) -> drawn.add(row));
        t.setSize(1000, t.getPreferredSize().height);
        t.doLayout();
        draw(t, 60 * 5000);
        assertTrue(drawn.contains(5000) && drawn.contains(5005));
        assertTrue(drawn.size() < 20, "drew " + drawn.size());
    }

    @Test
    void anEmptyListAndEveryPictureCanBeDrawn() {
        CardTable t = new CardTable(new DefaultTableModel(new String[] {"Game"}, 0), 52, "Empty");
        t.setSize(1000, 400);
        draw(t, 0);
        for (RulePicture.Kind k : RulePicture.Kind.values()) {
            RulePicture p = new RulePicture(k);
            p.setSize(RulePicture.SIZE, RulePicture.SIZE);
            draw(p, 0);
        }
        BufferedImage im = new BufferedImage(200, 60, BufferedImage.TYPE_INT_RGB);
        for (int place : new int[] {1, 2, 3, 4, 12, 120}) new CardTable.Medal(place).paintIcon(null, im.createGraphics(), 0, 0);
        for (int percent : new int[] {0, 1, 100}) new CardTable.Bar(percent).paintIcon(null, im.createGraphics(), 0, 0);
    }

    @Test
    void everyRuleHasAPicture() { assertEquals(RulesView.RULES.length, RulePicture.Kind.values().length); }

    @Test
    void aLevelHasItsNameAndItsStones() {
        JLabel cell = new JLabel();
        CardTable.level(cell, "hard", 0);
        assertEquals("Hard", cell.getText());
        assertEquals(Difficulty.HARD, ((CardTable.Level) cell.getIcon()).level());
    }

    @Test
    void aGameOfTwoPlayersHasNoEmptyMedals() {
        HistoryView v = new HistoryView();
        v.showRecords(List.of(new GameRecord(1, Difficulty.EASY, "01/01/2026;10:00:00", List.of("A", "B"), "00:01:00")));
        CardTable t = find(v);
        for (int c = 3; c <= 6; c++) {
            JLabel cell = (JLabel) t.prepareRenderer(t.getCellRenderer(0, c), 0, c);
            assertEquals(c <= 4, cell.getIcon() != null, "place " + (c - 2));
        }
    }

    private static CardTable find(java.awt.Container c) {
        for (java.awt.Component x : c.getComponents()) {
            if (x instanceof CardTable t) return t;
            CardTable inside = x instanceof java.awt.Container k ? find(k) : null;
            if (inside != null) return inside;
        }
        return null;
    }
}
