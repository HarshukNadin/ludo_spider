package View;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.event.ActionListener;
import java.util.ArrayList;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.table.DefaultTableModel;

import Model.PlayerStats;

/** Player statistics from the game history (FR-5.13, CR-24), in the look of the history screen. */
public class StatsView extends JPanel {
    private static final long serialVersionUID = 1L;

    private final DefaultTableModel table = new DefaultTableModel(
            new String[] {"#", "Player", "Games", "Wins", "Win rate", "Top 3", "Fastest win"}, 0) {
        private static final long serialVersionUID = 1L;

        @Override
        public boolean isCellEditable(int r, int c) { return false; }
    };
    private final JLabel status = Theme.label(" ", Theme.BODY, Theme.MUTED);
    private final JButton back = Theme.secondary("Back to menu");

    /** Builds the screen with an empty table. */
    public StatsView() {
        super(new BorderLayout(0, 16));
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
        for (JComponent c : new JComponent[] {backRow, (JComponent) Box.createVerticalStrut(16),
                Theme.title("Player statistics"), (JComponent) Box.createVerticalStrut(6), status}) {
            c.setAlignmentX(LEFT_ALIGNMENT);
            top.add(c);
        }
        add(top, BorderLayout.NORTH);

        CardTable t = new CardTable(table, 58, "Nobody has won yet",
                (cell, v, row) -> {
                    cell.setText("");
                    cell.setIcon(new CardTable.Medal((Integer) v));
                },
                (cell, v, row) -> {
                    cell.setFont(Theme.HEADING);
                    if (row == 0) cell.setForeground(Frame.GOLD_LIGHT);
                },
                null, null,
                (cell, v, row) -> cell.setIcon(new CardTable.Bar(Integer.parseInt(v.toString().replace("%", "")))),
                null, null);
        t.setRowSelectionAllowed(false);
        t.widths(60, 300, 80, 80, 190, 80, 120);
        add(t.scroll(), BorderLayout.CENTER);
    }

    /**
     * @param stats one line per player, already in order
     * @param games how many games the history has
     */
    public void showStats(List<PlayerStats> stats, int games) {
        table.setRowCount(0);
        int rank = 1;
        for (PlayerStats s : stats)
            table.addRow(new Object[] {rank++, s.name(), s.games(), s.wins(), s.winRate() + "%", s.podiums(), s.bestWinTime()});
        status.setForeground(Theme.MUTED);
        status.setText(games == 0 ? "No games have been played yet. Statistics show up after the first finished game."
                : stats.size() + " players in " + games + (games == 1 ? " finished game." : " finished games.")
                        + " Most wins first.");
    }

    /** @param message what went wrong while reading the history file */
    public void showError(String message) {
        table.setRowCount(0);
        status.setForeground(Theme.ERROR);
        status.setText(message);
    }

    /** @return the player names in the order the table shows them */
    public List<String> shownNames() {
        List<String> out = new ArrayList<>();
        for (int r = 0; r < table.getRowCount(); r++) out.add((String) table.getValueAt(r, 1));
        return out;
    }

    /** @return the text above the table */
    public String getStatus() { return status.getText(); }

    /** @param l runs when Back to menu is clicked */
    public void onBack(ActionListener l) { back.addActionListener(l); }
}
