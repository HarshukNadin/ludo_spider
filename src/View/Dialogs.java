package View;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dialog;
import java.awt.FlowLayout;
import java.util.function.IntConsumer;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

/** Questions to the players in the style of the game, instead of the system's grey ones (EI-UI-9). */
final class Dialogs {
    private Dialogs() { }

    /**
     * Shows a question and waits for the answer. Esc and closing the window choose the last option.
     *
     * @param over    the screen it belongs to
     * @param title   the title of the window
     * @param text    the question; new lines are kept
     * @param options the buttons; Enter chooses the first one, and the last one changes nothing
     * @return the number of the chosen option, from 0
     */
    static int ask(Component over, String title, String text, String... options) {
        JDialog dialog = new JDialog(SwingUtilities.getWindowAncestor(over), title, Dialog.ModalityType.APPLICATION_MODAL);
        int[] chosen = {options.length - 1};
        dialog.setContentPane(panel(title, text, n -> {
            chosen[0] = n;
            dialog.dispose();
        }, options));
        dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
        dialog.setResizable(false);
        dialog.pack();
        dialog.setLocationRelativeTo(over);
        dialog.setVisible(true);
        return chosen[0];
    }

    /** The inside of the dialog. @param choice gets the number of the option that is clicked */
    static JPanel panel(String title, String text, IntConsumer choice, String... options) {
        JPanel panel = new JPanel(new BorderLayout(0, 14));
        panel.setBackground(Theme.INK);
        panel.setBorder(BorderFactory.createEmptyBorder(22, 26, 22, 26));
        panel.add(Theme.label(title, Theme.HEADING, Theme.TEXT), BorderLayout.NORTH);
        String safe = Theme.breakable(Theme.english(text), Theme.BODY, 410).replace("&", "&amp;").replace("<", "&lt;").replace("\n", "<br>");
        panel.add(Theme.label("<html><body style='width:330px'>" + safe + "</body></html>", Theme.BODY, Theme.MUTED), BorderLayout.CENTER);
        JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        row.setOpaque(false);
        for (int i = 0; i < options.length; i++) {
            int n = i;
            JButton b = i == 0 ? Theme.primary(options[i]) : Theme.secondary(options[i]);
            b.addActionListener(e -> choice.accept(n));
            if (i > 0) row.add(javax.swing.Box.createHorizontalStrut(10));
            row.add(b);
            if (i == options.length - 1) Theme.bindKey(panel, "ESCAPE", b);
            // Enter presses the button that has the focus, on every system.
            b.getInputMap().put(javax.swing.KeyStroke.getKeyStroke("ENTER"), "pressed");
            b.getInputMap().put(javax.swing.KeyStroke.getKeyStroke("released ENTER"), "released");
        }
        panel.add(row, BorderLayout.SOUTH);
        return panel;
    }
}
