package View;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.event.ActionListener;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.table.DefaultTableModel;

import Model.GameRecord;
import Model.HistoryOrder;

/** Shows finished games from the history CSV (SRS Feature 5), in the same look as the other screens. */
public class HistoryView extends JPanel {
    private static final long serialVersionUID = 1L;

    private final DefaultTableModel table = new DefaultTableModel(
            new String[] {"Game", "Difficulty", "Date and time", "1st", "2nd", "3rd", "4th", "Duration"}, 0) {
        private static final long serialVersionUID = 1L;

        @Override
        public boolean isCellEditable(int r, int c) { return false; }
    };
    private final JLabel status = Theme.label(" ", Theme.BODY, Theme.MUTED);
    private final JButton back = Theme.secondary("Back to menu");
    private final JComboBox<HistoryOrder> order = new JComboBox<>(HistoryOrder.values());

    /** Builds the screen with an empty table. */
    public HistoryView() {
        super(new BorderLayout(0, 16));
        Theme.paperList(order);
        Theme.bindKey(this, "ESCAPE", back);   // Esc goes back (CR-29)
        setBackground(Theme.INK);
        setBorder(BorderFactory.createEmptyBorder(24, 48, 32, 48));

        JPanel top = new JPanel();
        top.setOpaque(false);
        top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));
        JPanel backRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        backRow.setOpaque(false);
        back.setFont(Theme.SMALL);
        back.setBorder(BorderFactory.createEmptyBorder(8, 14, 8, 14));
        backRow.add(back);
        JPanel sortRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        sortRow.setOpaque(false);
        JLabel sortLabel = Theme.label("Sort by", Theme.BODY_BOLD, Theme.MUTED);
        sortLabel.setLabelFor(order);
        order.setFont(Theme.BODY);
        order.getAccessibleContext().setAccessibleName("Sort by");
        sortLabel.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 10));
        sortRow.add(sortLabel);
        sortRow.add(order);
        for (JComponent c : new JComponent[] {backRow, (JComponent) Box.createVerticalStrut(16),
                Theme.title("Game history"), (JComponent) Box.createVerticalStrut(6), status,
                (JComponent) Box.createVerticalStrut(12), sortRow}) {
            c.setAlignmentX(LEFT_ALIGNMENT);
            top.add(c);
        }
        add(top, BorderLayout.NORTH);

        CardTable t = new CardTable(table, 58, "The web is still empty",
                (cell, v, row) -> {
                    cell.setText("#" + v);
                    cell.setFont(row >= 0 && v.toString().length() > 3 ? Theme.BODY_BOLD : Theme.HEADING);
                    cell.setForeground(Frame.GOLD_LIGHT);
                },
                CardTable::level,
                (cell, v, row) -> cell.setForeground(Theme.MUTED),
                place(1), place(2), place(3), place(4), null);
        t.setRowSelectionAllowed(false);
        t.widths(92, 130, 170, 180, 160, 160, 160, 100);
        add(t.scroll(), BorderLayout.CENTER);
    }

    /** A name with its medal; the winner stands out. */
    private static CardTable.Look place(int n) {
        return (cell, v, row) -> {
            if (v.toString().isEmpty()) return;
            cell.setIcon(new CardTable.Medal(n));
            if (n == 1) cell.setFont(Theme.BODY_BOLD);
            else cell.setForeground(Theme.MUTED);
        };
    }

    /**
     * @param records the finished games to show, already in the chosen order
     */
    public void showRecords(List<GameRecord> records) {
        table.setRowCount(0);
        for (GameRecord r : records)
            table.addRow(new Object[] {r.gameId(), r.difficulty().csvName(), r.timestamp().replace(";", "  "), r.place(1), r.place(2), r.place(3), r.place(4), r.duration()});
        status.setForeground(Theme.MUTED);
        status.setText(records.isEmpty() ? "No games have been played yet. Finished games show up here."
                : records.size() == 1 ? "1 finished game."
                : records.size() + " finished games.");
    }

    /**
     * @param message what went wrong while reading the history file
     */
    public void showError(String message) {
        table.setRowCount(0);
        status.setForeground(Theme.ERROR);
        status.setText(message);
    }

    /** @return the order chosen in Sort by */
    public HistoryOrder getOrder() { return (HistoryOrder) order.getSelectedItem(); }

    /** @param o the order to choose; used by the tests */
    public void setOrder(HistoryOrder o) { order.setSelectedItem(o); }

    /** @param l runs when another order is chosen in Sort by */
    public void onOrder(ActionListener l) { order.addActionListener(l); }

    /** @return the game ids in the order the table shows them */
    public java.util.List<Integer> shownIds() {
        java.util.List<Integer> ids = new java.util.ArrayList<>();
        for (int r = 0; r < table.getRowCount(); r++) ids.add((Integer) table.getValueAt(r, 0));
        return ids;
    }

    /** @param l runs when Back to menu is clicked */
    public void onBack(ActionListener l) { back.addActionListener(l); }
}
