package View;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.KeyStroke;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.plaf.basic.BasicScrollBarUI;

/**
 * Colors, fonts and buttons shared by all screens, so the whole game looks like one product.
 * The screens are an ink-blue table; the four player colors are the only bright colors.
 */
public final class Theme {
    private Theme() {}

    /** Screen background. */
    public static final Color INK = new Color(0x24101A);
    /** Raised panels on the background. */
    public static final Color PANEL = new Color(0x371A27);
    /** Borders and separators on dark surfaces. */
    public static final Color LINE = new Color(0x66394A);
    /** Light surface: the board, form fields and the main button. */
    public static final Color PAPER = new Color(0xF6EFE2);
    /** Main text on dark surfaces. */
    public static final Color TEXT = new Color(0xFBF6EC);
    /** Secondary text on dark surfaces. */
    public static final Color MUTED = new Color(0xCDB3B0);
    /** Error text on dark surfaces. */
    public static final Color ERROR = new Color(0xFF8A80);
    /** Keyboard focus ring. */
    public static final Color FOCUS = new Color(0xE3BE6E);

    /** SansSerif maps to a clean system font on both Windows and macOS (EI-SW-1). */
    private static final String FAMILY = Font.SANS_SERIF;
    public static final Font TITLE = new Font(FAMILY, Font.BOLD, 34);
    /** For the fixed English titles only: Shippori Mincho B1 (SIL Open Font License, see fonts/OFL.txt) has no other letters here. */
    public static final Font DISPLAY = display();
    public static final Font HEADING = new Font(FAMILY, Font.BOLD, 20);
    public static final Font BODY = new Font(FAMILY, Font.PLAIN, 15);
    public static final Font BODY_BOLD = new Font(FAMILY, Font.BOLD, 15);
    public static final Font SMALL = new Font(FAMILY, Font.PLAIN, 13);

    private static Font display() {
        try (java.io.InputStream in = Theme.class.getResourceAsStream("fonts/title.ttf")) {
            if (in != null) return Font.createFont(Font.TRUETYPE_FONT, in).deriveFont(40f);
        } catch (java.io.IOException | java.awt.FontFormatException e) {
            java.util.logging.Logger.getLogger(Theme.class.getName()).log(java.util.logging.Level.INFO, "using the normal font for titles", e);
        }
        return TITLE;
    }

    /**
     * @param text the label text
     * @param font one of the theme fonts
     * @param color one of the theme colors
     * @return a transparent label
     */
    public static JLabel label(String text, Font font, Color color) {
        JLabel l = new JLabel(text);
        l.setFont(font);
        l.setForeground(color);
        return l;
    }

    /**
     * @param text a fixed English title
     * @return the title of a screen, in letters that look carved
     */
    public static JLabel title(String text) { return new Frame.Title(text, DISPLAY.getSize2D()); }

    /**
     * The main action of a screen: light button with dark text.
     *
     * @param text the button text, saying what happens when it is clicked
     * @return the button
     */
    public static JButton primary(String text) {
        return new RoundButton(text, PAPER, INK);
    }

    /**
     * Any other action: dark button in a gold frame.
     *
     * @param text the button text
     * @return the button
     */
    public static JButton secondary(String text) {
        return new RoundButton(text, PANEL, TEXT);
    }

    /** A button in a gold frame that paints itself, with hover, pressed, disabled and keyboard focus states. */
    public static class RoundButton extends JButton {
        private static final long serialVersionUID = 1L;
        private final Color fill;

        /**
         * @param text   button text (HTML is allowed)
         * @param fill   background color
         * @param fg     text color
         */
        public RoundButton(String text, Color fill, Color fg) {
            super(text);
            this.fill = fill;
            setForeground(fg);
            setFont(BODY_BOLD);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setMargin(new Insets(12, 18, 12, 18));
            setBorder(BorderFactory.createEmptyBorder(12, 18, 12, 18));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addActionListener(e -> Sound.play(Sound.Effect.CLICK));
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            Color bg = fill;
            if (!isEnabled()) bg = mix(fill, INK, 0.55f);
            else if (getModel().isPressed()) bg = mix(fill, INK, 0.25f);
            Frame.plate(g, getWidth(), getHeight(), bg, getModel().isRollover(), isEnabled(), isFocusOwner());
            g.dispose();
            super.paintComponent(g0);
        }
    }

    /**
     * Gives a drop-down list the light paper color of the text fields, the same on every system.
     *
     * @param list the drop-down list
     */
    static void paperList(javax.swing.JComboBox<?> list) {
        list.setUI(new javax.swing.plaf.basic.BasicComboBoxUI() {
            @Override
            protected JButton createArrowButton() {
                JButton b = new javax.swing.plaf.basic.BasicArrowButton(javax.swing.SwingConstants.SOUTH, PAPER, PAPER, PANEL, PAPER);
                b.setBorder(BorderFactory.createEmptyBorder());
                return b;
            }

            @Override
            public void paintCurrentValueBackground(Graphics g, java.awt.Rectangle r, boolean focus) {
                g.setColor(focus ? mix(PAPER, FOCUS, 0.35f) : PAPER);
                g.fillRect(r.x, r.y, r.width, r.height);
            }

            @Override
            public void paintCurrentValue(Graphics g, java.awt.Rectangle r, boolean focus) { super.paintCurrentValue(g, r, false); }
        });
        list.setRenderer(new javax.swing.DefaultListCellRenderer() {
            private static final long serialVersionUID = 1L;

            @Override
            public java.awt.Component getListCellRendererComponent(javax.swing.JList<?> all, Object value, int index, boolean selected, boolean focus) {
                super.getListCellRendererComponent(all, value, index, selected, false);
                setBorder(BorderFactory.createEmptyBorder(5, 10, 5, 10));
                setBackground(selected ? FOCUS : PAPER);
                setForeground(INK);
                return this;
            }
        });
        list.setBackground(PAPER);
        list.setForeground(INK);
        list.setBorder(BorderFactory.createLineBorder(LINE));
    }

    /**
     * Gives a scroll pane a thin dark scroll bar that fits the ink-blue screens,
     * instead of the light default one.
     *
     * @param scroll the scroll pane to style
     */
    public static void darkScrollBars(JScrollPane scroll) {
        javax.swing.JPanel corner = new javax.swing.JPanel();
        corner.setBackground(INK);
        scroll.setCorner(JScrollPane.UPPER_RIGHT_CORNER, corner);
        for (JScrollBar bar : new JScrollBar[] {scroll.getVerticalScrollBar(), scroll.getHorizontalScrollBar()}) {
            bar.setOpaque(false);
            bar.setUnitIncrement(16);
            bar.setPreferredSize(new Dimension(10, 10));
            bar.setUI(new BasicScrollBarUI() {
                @Override
                protected void configureScrollBarColors() {
                    thumbColor = LINE;
                    trackColor = INK;
                }

                @Override
                protected JButton createDecreaseButton(int orientation) { return noButton(); }

                @Override
                protected JButton createIncreaseButton(int orientation) { return noButton(); }

                private JButton noButton() {
                    JButton b = new JButton();
                    b.setPreferredSize(new Dimension(0, 0));
                    return b;
                }
            });
        }
    }

    /**
     * @param a first color
     * @param b second color
     * @param t 0 gives a, 1 gives b
     * @return the color between them
     */
    public static Color mix(Color a, Color b, float t) {
        return new Color(Math.round(a.getRed() + (b.getRed() - a.getRed()) * t),
                Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * t),
                Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * t));
    }

    /**
     * Binds a key to buttons on a screen (CR-14, CR-29): the key clicks the first of the buttons
     * that is on the screen and enabled, so a key never does what the mouse could not.
     *
     * @param screen  the screen that listens for the key while its window has the focus
     * @param stroke  the key, as {@link KeyStroke#getKeyStroke(String)} writes it, for example "ESCAPE"
     * @param buttons the buttons the key stands for, in order
     */
    public static void bindKey(JComponent screen, String stroke, JButton... buttons) {
        String name = "press " + stroke;
        screen.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(stroke), name);
        screen.getActionMap().put(name, new AbstractAction() {
            private static final long serialVersionUID = 1L;

            @Override
            public void actionPerformed(ActionEvent e) {
                for (JButton button : buttons) {
                    if (button.isShowing() && button.isEnabled()) {
                        button.doClick();
                        return;
                    }
                }
            }
        });
    }

    /**
     * The background behind every screen: a soft light from the upper left, like a lamp over a
     * table, darker towards the edges, with a faint spider web in the top-right corner for the
     * team's name. It is drawn once by the window; the screens are see-through.
     *
     * @param g the window's graphics
     * @param w width
     * @param h height
     */
    public static void paintBackdrop(Graphics2D g, int w, int h) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        float r = (float) Math.max(w, h);
        g.setPaint(new java.awt.RadialGradientPaint(new java.awt.geom.Point2D.Float(w * 0.33f, h * 0.38f), r * 0.85f,
                new float[] {0f, 0.55f, 1f},
                new Color[] {new Color(0x5A2046), new Color(0x2A1238), new Color(0x120C26)}));
        g.fillRect(0, 0, w, h);

        // A faint web, anchored in the top-right corner: threads from the corner and curved rings.
        Graphics2D web = (Graphics2D) g.create();
        web.translate(w, 0);
        web.setColor(new Color(227, 190, 110, 34));
        web.setStroke(new BasicStroke(1.2f));
        int threads = 7;
        double len = Math.min(w, h) * 0.45;
        double[] angles = new double[threads];
        for (int i = 0; i < threads; i++) {
            angles[i] = Math.PI / 2 + (Math.PI / 2) * i / (threads - 1);
            web.drawLine(0, 0, (int) (len * Math.cos(angles[i])), (int) (len * Math.sin(angles[i])));
        }
        for (int ring = 1; ring <= 6; ring++) {
            double rr = len * ring / 6.5;
            java.awt.geom.Path2D.Double p = new java.awt.geom.Path2D.Double();
            for (int i = 0; i < threads; i++) {
                double x = rr * Math.cos(angles[i]), y = rr * Math.sin(angles[i]);
                if (i == 0) p.moveTo(x, y);
                else {
                    // each strand sags a little towards the corner, like a real web
                    double mid = (angles[i] + angles[i - 1]) / 2, sag = rr * 0.86;
                    p.quadTo(sag * Math.cos(mid), sag * Math.sin(mid), x, y);
                }
            }
            web.draw(p);
        }
        web.dispose();
        paintPetals(g, w, h);
    }

    /** Cherry petals that drift over the screen, always at the same places. */
    private static void paintPetals(Graphics2D g, int w, int h) {
        java.util.Random random = new java.util.Random(11);
        java.awt.geom.Path2D.Double petal = new java.awt.geom.Path2D.Double();
        petal.moveTo(0, 8);
        petal.curveTo(-8, 2, -6, -7, -2, -8);
        petal.lineTo(0, -5);
        petal.lineTo(2, -8);
        petal.curveTo(6, -7, 8, 2, 0, 8);
        for (int i = 0; i < 26; i++) {
            Graphics2D p = (Graphics2D) g.create();
            p.translate(random.nextDouble() * w, random.nextDouble() * h);
            p.rotate(random.nextDouble() * 2 * Math.PI);
            double size = 0.5 + random.nextDouble();
            p.scale(size, size * (0.55 + 0.45 * random.nextDouble()));
            p.setColor(new Color(255, 205, 200, 40 + random.nextInt(70)));
            p.fill(petal);
            p.dispose();
        }
    }
}
