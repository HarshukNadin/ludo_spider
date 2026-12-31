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
 * Black stone, bone and thin old gold (CR-40); the four player colors are the only bright colors.
 */
public final class Theme {
    private Theme() {}

    static {
        // Smooth gray edges. The colored edges for old LCD screens look dirty on a sharp display (CR-40).
        javax.swing.UIManager.put(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    }

    /** Screen background. */
    public static final Color INK = new Color(0x0B0A0C);
    /** Raised panels on the background. */
    public static final Color PANEL = new Color(0x17161A);
    /** Borders and separators on dark surfaces. */
    public static final Color LINE = new Color(0x453D30);
    /** Light surface: the board, form fields and the main button. */
    public static final Color PAPER = new Color(0xE6DCC6);
    /** Main text on dark surfaces. */
    public static final Color TEXT = new Color(0xF1E9D8);
    /** Secondary text on dark surfaces. */
    public static final Color MUTED = new Color(0xB3A994);
    /** Error text on dark surfaces. */
    public static final Color ERROR = new Color(0xF0806A);
    /** Keyboard focus ring. */
    public static final Color FOCUS = new Color(0xE0B25C);

    /** SansSerif maps to a clean system font on both Windows and macOS (EI-SW-1). */
    private static final String FAMILY = Font.SANS_SERIF;
    private static final String LEFT_TO_RIGHT = "\u200E";
    public static final Font TITLE = new Font(FAMILY, Font.BOLD, 34);
    /** For the fixed English titles only: Cinzel (SIL Open Font License, see fonts/OFL.txt) has only Latin letters. */
    public static final Font DISPLAY = display();
    public static final Font HEADING = new Font(FAMILY, Font.BOLD, 20);
    public static final Font BODY = new Font(FAMILY, Font.PLAIN, 16);
    public static final Font BODY_BOLD = new Font(FAMILY, Font.BOLD, 16);
    public static final Font SMALL = new Font(FAMILY, Font.PLAIN, 14);

    /** For what is short and important (Rajdhani), and for longer text (Barlow); null if they cannot be read. */
    private static final Font HUD = load("hud"), TEXT_FONT = load("text");

    private static Font display() {
        Font f = load("title");
        return f == null ? TITLE : f.deriveFont(40f);
    }

    private static Font load(String name) {
        try (java.io.InputStream in = Theme.class.getResourceAsStream("fonts/" + name + ".ttf")) {
            if (in == null) return null;
            Font f = Font.createFont(Font.TRUETYPE_FONT, in);
            java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().registerFont(f);   // so HTML labels find it too
            return f;
        } catch (java.io.IOException | java.awt.FontFormatException e) {
            java.util.logging.Logger.getLogger(Theme.class.getName()).log(java.util.logging.Level.INFO, "using the normal font", e);
            return null;
        }
    }

    /**
     * The fonts of the game have only Latin letters, so a name in Hebrew or Arabic keeps the normal font.
     *
     * @param text what is written
     * @param font one of the theme fonts
     * @return the game's font in that size, or the same font if it cannot write the text
     */
    static Font styled(String text, Font font) {
        if (text == null || !FAMILY.equals(font.getFamily()) && !FAMILY.equals(font.getName())) return font;
        Font f = font.isBold() ? HUD : TEXT_FONT;
        if (f == null || f.canDisplayUpTo(text.replace(LEFT_TO_RIGHT, "")) >= 0) return font;
        return f.deriveFont(font.getSize2D() * (font.isBold() ? 1.17f : 1.06f));
    }

    /**
     * @param text English text, maybe with several lines
     * @return the same text; a line with Hebrew or Arabic in it gets an invisible sign, so it still goes from left to right
     */
    static String english(String text) {
        StringBuilder out = new StringBuilder();
        for (String line : text.split("(?<=\n)")) {
            if (java.text.Bidi.requiresBidi(line.toCharArray(), 0, line.length())) out.append(LEFT_TO_RIGHT);
            out.append(line);
        }
        return out.toString();
    }

    /**
     * A label in HTML only starts a new line between words, so one very long word would make the window wider than the screen.
     *
     * @param text  the text
     * @param font  the theme font it is written in
     * @param width the room for one line
     * @return the same text, with new lines inside the words that are longer than one line
     */
    static String breakable(String text, Font font, int width) {
        Font f = styled(text, font);
        java.awt.font.FontRenderContext exact = new java.awt.font.FontRenderContext(null, true, true);
        StringBuilder out = new StringBuilder();
        for (String word : text.split("(?<=\\s)|(?=\\s)")) {
            String line = word;
            while (f.getStringBounds(line, exact).getWidth() > width) {
                int fits = line.length() - 1;
                while (fits > 1 && f.getStringBounds(line.substring(0, fits), exact).getWidth() > width) fits--;
                if (Character.isLowSurrogate(line.charAt(fits)) && fits > 1) fits--;
                out.append(line, 0, fits).append('\n');
                line = line.substring(fits);
            }
            out.append(line);
        }
        return out.toString();
    }

    /**
     * Makes the letters of a label smaller until its text fits, so the widest name of 15 letters can be read to its end.
     *
     * @param label the label, after its text was set
     * @param width the room it has
     */
    static void fit(JLabel label, int width) {
        Font f = label.getFont();
        double drawn = f.getStringBounds(label.getText(), new java.awt.font.FontRenderContext(null, true, true)).getWidth();
        if (drawn > width) label.setFont(f.deriveFont((float) (f.getSize2D() * width / drawn)));
    }

    /** Letters are placed exactly and not on whole pixels, so the words keep their shape. */
    static void sharpText(Graphics g) {
        if (g instanceof Graphics2D g2) {
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        }
    }

    /**
     * Swing measures text with whole pixels for every letter, but the game draws it finer, and then the same words can be
     * wider and lose their last letters.
     *
     * @param d    the size Swing wants
     * @param c    the label or button
     * @param text its text
     * @return the size with enough room for the text as it is drawn
     */
    static Dimension roomy(Dimension d, javax.swing.JComponent c, String text) {
        int extra = Math.max(3, d.width / 24);
        if (text != null && !text.startsWith("<html>")) {
            double drawn = c.getFont().getStringBounds(text, new java.awt.font.FontRenderContext(null, true, true)).getWidth();
            extra = Math.max(extra, (int) Math.ceil(drawn - c.getFontMetrics(c.getFont()).stringWidth(text)) + 3);
        }
        return new Dimension(d.width + extra, d.height);
    }

    /**
     * Writes a text field in the game's font as long as that font has all the letters.
     *
     * @param field the field
     * @param font  one of the theme fonts
     */
    static void typed(javax.swing.text.JTextComponent field, Font font) {
        field.setFont(styled(field.getText(), font));
        field.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            private void fit() { field.setFont(styled(field.getText(), font)); }

            @Override
            public void insertUpdate(javax.swing.event.DocumentEvent e) { fit(); }

            @Override
            public void removeUpdate(javax.swing.event.DocumentEvent e) { fit(); }

            @Override
            public void changedUpdate(javax.swing.event.DocumentEvent e) { fit(); }
        });
    }

    /** A label in the game's font, whatever is written on it later. */
    private static final class GameLabel extends JLabel {
        private static final long serialVersionUID = 1L;
        private final Font wanted;

        GameLabel(String text, Font font) {
            wanted = font;
            setText(text);
        }

        @Override
        public void setText(String text) {
            if (wanted != null) super.setFont(styled(text, wanted));
            super.setText(text);
        }

        @Override
        public Dimension getPreferredSize() { return isPreferredSizeSet() ? super.getPreferredSize() : roomy(super.getPreferredSize(), this, getText()); }

        /** Some layouts never make a component wider than this. */
        @Override
        public Dimension getMaximumSize() { return isMaximumSizeSet() ? super.getMaximumSize() : getPreferredSize(); }

        @Override
        protected void paintComponent(Graphics g) {
            sharpText(g);
            super.paintComponent(g);
        }
    }

    /**
     * @param text the label text
     * @param font one of the theme fonts
     * @param color one of the theme colors
     * @return a transparent label
     */
    public static JLabel label(String text, Font font, Color color) {
        JLabel l = new GameLabel(text, font);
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
        private Font wanted;

        /**
         * @param text   button text (HTML is allowed)
         * @param fill   background color
         * @param fg     text color
         */
        public RoundButton(String text, Color fill, Color fg) {
            super(text);
            this.fill = fill;
            setForeground(fg);
            wanted = BODY_BOLD;
            super.setFont(styled(text, wanted));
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
        public void setFont(Font font) {
            wanted = font;
            super.setFont(font == null ? null : styled(getText(), font));
        }

        @Override
        public void setText(String text) {
            super.setText(text);
            if (wanted != null) super.setFont(styled(text, wanted));
        }

        @Override
        public Dimension getPreferredSize() { return isPreferredSizeSet() ? super.getPreferredSize() : roomy(super.getPreferredSize(), this, getText()); }

        /** Some layouts never make a component wider than this. */
        @Override
        public Dimension getMaximumSize() { return isMaximumSizeSet() ? super.getMaximumSize() : getPreferredSize(); }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            Color bg = fill;
            if (!isEnabled()) bg = mix(fill, INK, 0.55f);
            else if (getModel().isPressed()) bg = mix(fill, INK, 0.25f);
            Frame.plate(g, getWidth(), getHeight(), bg, getModel().isRollover(), isEnabled(), isFocusOwner());
            g.dispose();
            sharpText(g0);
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
                setFont(styled(getText(), list.getFont()));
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
}
