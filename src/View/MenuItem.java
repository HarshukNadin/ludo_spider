package View;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.AffineTransform;
import java.awt.geom.Rectangle2D;
import javax.swing.JButton;
import javax.swing.Timer;

/** An option of the main menu: only words until it is chosen, then it moves forward, lights up and says what it does. */
final class MenuItem extends JButton {
    private static final long serialVersionUID = 1L;
    private static final int WIDTH = 470, HEIGHT = 56, STEP_MS = 16;
    /** How much of the way to its new look an option goes with every step. */
    private static final double EASE = 0.24;
    private static final Color GLOW = new Color(255, 120, 30, 74), NONE = new Color(255, 120, 30, 0);
    private final Timer change = new Timer(STEP_MS, e -> step());
    private String hint;
    /** 0 for one of many, 1 for the chosen one. */
    private double lit;

    MenuItem(String title, String hint) {
        super(title);
        this.hint = hint;
        setContentAreaFilled(false);
        setBorderPainted(false);
        setFocusPainted(false);
        setOpaque(false);
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        Dimension d = new Dimension(WIDTH, HEIGHT);
        setPreferredSize(d);
        setMaximumSize(d);
        setMinimumSize(d);
        getAccessibleContext().setAccessibleDescription(hint);
        addActionListener(e -> Sound.play(Sound.Effect.CLICK));
        // The mouse and the arrow keys choose the same option, so only one is ever lit.
        addMouseListener(new MouseAdapter() {
            @Override
            public void mouseEntered(MouseEvent e) { requestFocusInWindow(); }
        });
        addFocusListener(new java.awt.event.FocusAdapter() {
            @Override
            public void focusGained(java.awt.event.FocusEvent e) { change.start(); }

            @Override
            public void focusLost(java.awt.event.FocusEvent e) { change.start(); }
        });
    }

    void setHint(String text) {
        hint = text;
        getAccessibleContext().setAccessibleDescription(text);
        repaint();
    }

    String getHint() { return hint; }

    private void step() {
        double goal = isFocusOwner() ? 1 : 0;
        lit += (goal - lit) * EASE;
        if (Math.abs(goal - lit) < 0.01) {
            lit = goal;
            change.stop();
        }
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g0) {
        Graphics2D g = (Graphics2D) g0.create();
        Theme.sharpText(g);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        int w = getWidth(), h = getHeight();
        double x = 4 + 26 * lit;
        if (lit > 0) {
            g.setComposite(AlphaComposite.SrcOver.derive((float) lit));
            g.setPaint(new GradientPaint(0, 0, GLOW, w * 0.9f, 0, NONE));
            g.fill(new Rectangle2D.Double(0, 2, w, h - 4.0));
            // A thread above and below, and a small gold stone in front.
            g.setPaint(new GradientPaint(0, 0, Frame.GOLD_LIGHT, w * 0.9f, 0, new Color(255, 217, 147, 0)));
            g.setStroke(new BasicStroke(1f));
            g.draw(new java.awt.geom.Line2D.Double(0, 2, w * lit, 2));
            g.draw(new java.awt.geom.Line2D.Double(0, h - 2.0, w * lit, h - 2.0));
            g.setColor(Frame.GOLD_LIGHT);
            g.fill(AffineTransform.getRotateInstance(Math.PI / 4, 14, h / 2.0).createTransformedShape(new Rectangle2D.Double(10.5, h / 2.0 - 3.5, 7, 7)));
            g.setFont(Theme.styled(hint, Theme.SMALL));
            g.setColor(Theme.TEXT);
            g.drawString(hint, (float) x, h - 11f);
            g.setComposite(AlphaComposite.SrcOver);
        }
        Font f = Theme.DISPLAY.deriveFont(25f);
        g.setFont(f);
        float y = (float) (h / 2.0 + 9 - 9 * lit);
        g.setColor(new Color(0, 0, 0, 190));
        g.drawString(getText(), (float) x, y + 2);
        g.setColor(Theme.mix(new Color(0xD8CDB6), Frame.GOLD_LIGHT, (float) lit));
        g.drawString(getText(), (float) x, y);
        g.dispose();
    }
}
