package View;

import java.awt.BorderLayout;
import java.awt.Component;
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
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.table.DefaultTableCellRenderer;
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

        JTable t = new JTable(table);
        t.setRowHeight(30);
        t.setFont(Theme.BODY);
        t.setForeground(Theme.TEXT);
        t.setBackground(Theme.PANEL);
        t.setGridColor(Theme.LINE);
        t.setShowVerticalLines(false);
        t.setSelectionBackground(Theme.LINE);
        t.setSelectionForeground(Theme.TEXT);
        t.setFillsViewportHeight(true);
        t.getTableHeader().setReorderingAllowed(false);
        t.setDefaultRenderer(Object.class, cells(false));
        t.getTableHeader().setDefaultRenderer(cells(true));
        int[] widths = {40, 260, 90, 90, 100, 90, 130};
        for (int i = 0; i < widths.length; i++) t.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
        JScrollPane scroll = new JScrollPane(t);
        scroll.setBorder(BorderFactory.createLineBorder(Theme.LINE));
        scroll.getViewport().setBackground(Theme.PANEL);
        Theme.darkScrollBars(scroll);
        add(scroll, BorderLayout.CENTER);
    }

    private static DefaultTableCellRenderer cells(boolean headerRow) {
        DefaultTableCellRenderer r = new DefaultTableCellRenderer() {
            private static final long serialVersionUID = 1L;

            @Override
            public Component getTableCellRendererComponent(JTable table, Object value, boolean selected, boolean focus, int row, int column) {
                super.getTableCellRendererComponent(table, value, selected, focus, row, column);
                setHorizontalAlignment(LEFT);
                setFont(Theme.styled(getText(), table.getFont()));
                if (headerRow) {
                    setBackground(Theme.INK);
                    setForeground(Theme.MUTED);
                    setFont(Theme.styled(getText(), Theme.BODY_BOLD));
                    setBorder(BorderFactory.createCompoundBorder(
                            BorderFactory.createMatteBorder(0, 0, 1, 0, Theme.LINE), BorderFactory.createEmptyBorder(8, 10, 8, 10)));
                } else {
                    setBorder(BorderFactory.createEmptyBorder(0, 10, 0, 10));
                }
                return this;
            }
        };
        r.setOpaque(true);
        return r;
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
