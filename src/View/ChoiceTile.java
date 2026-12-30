package View;

import java.awt.Cursor;
import java.awt.Graphics;
import java.awt.Graphics2D;
import javax.swing.BorderFactory;
import javax.swing.JToggleButton;
import javax.swing.SwingConstants;

/**
 * One choice in a group, like "3 players" or "Medium". The chosen tile turns light,
 * the others stay dark, so the current answer can be seen at a glance.
 * Put the tiles of one question in a {@link javax.swing.ButtonGroup}.
 */
public class ChoiceTile extends JToggleButton {
    private static final long serialVersionUID = 1L;

    /**
     * @param text tile text (HTML is allowed for a title and a short description)
     */
    public ChoiceTile(String text) {
        super(text);
        setFont(Theme.BODY);
        setForeground(Theme.TEXT);
        setHorizontalAlignment(SwingConstants.LEFT);
        setVerticalAlignment(SwingConstants.TOP);
        setContentAreaFilled(false);
        setBorderPainted(false);
        setFocusPainted(false);
        setOpaque(false);
        setBorder(BorderFactory.createEmptyBorder(12, 16, 12, 16));
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        addItemListener(e -> setForeground(isSelected() ? Theme.INK : Theme.TEXT));
    }

    @Override
    protected void paintComponent(Graphics g0) {
        Graphics2D g = (Graphics2D) g0.create();
        Frame.plate(g, getWidth(), getHeight(), isSelected() ? Theme.PAPER : Theme.PANEL, getModel().isRollover(), isEnabled(), isFocusOwner());
        g.dispose();
        super.paintComponent(g0);
    }

    /** In the game's font, if it can write the text. */
    @Override
    public void setFont(java.awt.Font font) { super.setFont(font == null ? null : Theme.styled(getText(), font)); }
}
