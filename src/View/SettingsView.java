package View;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.event.ActionListener;
import java.io.IOException;
import java.util.EnumMap;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;

/** The settings (CR-55): one switch in a row for each of the {@link Settings}. */
public class SettingsView extends JPanel {
    private static final long serialVersionUID = 1L;

    private final JButton back = Theme.secondary("Back to menu");
    private final Map<Settings, ChoiceTile> tiles = new EnumMap<>(Settings.class);
    private final JLabel status = Theme.label(" ", Theme.SMALL, Theme.ERROR);

    /** Builds the screen with the choices of now. */
    public SettingsView() {
        super(new BorderLayout());
        Theme.bindKey(this, "ESCAPE", back);
        setBackground(Theme.INK);
        setBorder(BorderFactory.createEmptyBorder(24, 48, 32, 48));
        JPanel all = new JPanel();
        all.setOpaque(false);
        all.setLayout(new BoxLayout(all, BoxLayout.Y_AXIS));
        JPanel backRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        backRow.setOpaque(false);
        back.setFont(Theme.SMALL);
        back.setBorder(BorderFactory.createEmptyBorder(8, 14, 8, 14));
        backRow.add(back);
        add(all, backRow, 16);
        add(all, Theme.title("Settings"), 20);
        for (Settings s : Settings.values()) {
            JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 18, 0));
            row.setOpaque(false);
            ChoiceTile t = new ChoiceTile("Off");
            t.setPreferredSize(new Dimension(76, 46));
            t.setHorizontalAlignment(ChoiceTile.CENTER);
            t.setVerticalAlignment(ChoiceTile.CENTER);
            t.getAccessibleContext().setAccessibleName(s.getTitle());
            t.addActionListener(e -> change(s, t.isSelected()));
            tiles.put(s, t);
            row.add(t);
            JPanel text = new JPanel(new java.awt.GridLayout(2, 1));
            text.setOpaque(false);
            text.add(Theme.label(s.getTitle(), Theme.BODY_BOLD, Theme.TEXT));
            text.add(Theme.label(s.getAbout(), Theme.SMALL, Theme.MUTED));
            row.add(text);
            add(all, row, 14);
        }
        add(all, status, 0);
        add(all, BorderLayout.NORTH);
        update();
    }

    private static void add(JPanel to, JComponent c, int space) {
        c.setAlignmentX(LEFT_ALIGNMENT);
        to.add(c);
        to.add(Box.createVerticalStrut(space));
    }

    private void change(Settings s, boolean on) {
        try {
            s.set(on);
            status.setText(" ");
        } catch (IOException e) {
            status.setText("It counts only until the game closes, because it could not be saved: " + e.getMessage());
        }
        update();
    }

    /** Shows the choices as they are now. */
    public final void update() {
        tiles.forEach((s, t) -> {
            t.setSelected(s.isOn());
            t.setText(s.isOn() ? "On" : "Off");
        });
    }

    /** @param l runs when Back to menu is clicked */
    public void onBack(ActionListener l) { back.addActionListener(l); }
}
