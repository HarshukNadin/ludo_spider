package View;

import java.awt.BasicStroke;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Arc2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import javax.swing.BorderFactory;
import javax.swing.Icon;

/**
 * Turns the game sounds off and on (EI-UI-10). It is on the main menu, the setup and the game screen, and all
 * three always show the same: a loudspeaker with waves, or one that is crossed out.
 */
class SoundButton extends Theme.RoundButton {
    private static final long serialVersionUID = 1L;

    SoundButton() {
        super("", Theme.PANEL, Theme.TEXT, Theme.LINE);
        setFont(Theme.SMALL);
        setBorder(BorderFactory.createEmptyBorder(6, 12, 6, 12));
        setIcon(new Speaker());
        setIconTextGap(6);
        setToolTipText("Turn the sounds off or on (M)");
        getAccessibleContext().setAccessibleName("Sound on or off");
        addActionListener(e -> toggle());
        // Another screen may have changed it since this one was shown.
        addHierarchyListener(e -> { if (isShowing()) update(); });
        update();
    }

    /** Mute, or Sound on when the sound is off. */
    final void toggle() {
        Sound.setMuted(!Sound.isMuted());
        update();
    }

    private void update() {
        setText(Sound.isMuted() ? "Sound on" : "Mute");
        repaint();
    }

    /** The loudspeaker, in the color of the text. */
    private static final class Speaker implements Icon {
        @Override
        public int getIconWidth() { return 18; }

        @Override
        public int getIconHeight() { return 14; }

        @Override
        public void paintIcon(Component c, Graphics g0, int x, int y) {
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.translate(x, y);
            g.setColor(c.getForeground());
            Path2D box = new Path2D.Double();
            box.moveTo(0, 4.5);
            box.lineTo(3.5, 4.5);
            box.lineTo(8, 0.8);
            box.lineTo(8, 13.2);
            box.lineTo(3.5, 9.5);
            box.lineTo(0, 9.5);
            box.closePath();
            g.fill(box);
            g.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            if (Sound.isMuted()) {
                g.draw(new Line2D.Double(11, 4.2, 16.5, 9.8));
                g.draw(new Line2D.Double(16.5, 4.2, 11, 9.8));
            } else {
                g.draw(new Arc2D.Double(7, 3.8, 6.4, 6.4, -50, 100, Arc2D.OPEN));
                g.draw(new Arc2D.Double(5, 0.8, 12.4, 12.4, -50, 100, Arc2D.OPEN));
            }
            g.dispose();
        }
    }
}
