package View;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.LinearGradientPaint;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import javax.swing.BorderFactory;
import javax.swing.Icon;
import javax.swing.JLabel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;

import Model.Difficulty;

/**
 * A table whose rows are stone cards in thin gold frames (EI-UI-9). It is still a table, so 10,000 games are no problem:
 * only the rows that can be seen are drawn.
 */
class CardTable extends JTable {
    private static final long serialVersionUID = 1L;
    private static final int GAP = 8;

    /** How the cells of a column look. */
    interface Look {
        /**
         * @param cell  shows the value; its text, font, color and icon can be changed
         * @param value the value of the cell
         * @param row   the row
         */
        void style(JLabel cell, Object value, int row);
    }

    private final transient Look[] looks;
    private final String empty;
    private int hover = -1;

    /**
     * @param model  the rows
     * @param height how high a card is
     * @param empty  what is shown when there are no rows
     * @param looks  how the columns look; null for normal text
     */
    CardTable(DefaultTableModel model, int height, String empty, Look... looks) {
        super(model);
        this.looks = looks;
        this.empty = empty;
        setOpaque(false);
        setRowHeight(height + GAP);
        setShowGrid(false);
        setIntercellSpacing(new java.awt.Dimension());
        setFillsViewportHeight(true);
        setFont(Theme.BODY);
        setForeground(Theme.TEXT);
        setSelectionForeground(Theme.TEXT);
        getTableHeader().setReorderingAllowed(false);
        getTableHeader().setOpaque(false);
        getTableHeader().setDefaultRenderer(cells(true));
        for (Class<?> type : new Class<?>[] {Object.class, Number.class}) setDefaultRenderer(type, cells(false));
        MouseAdapter mouse = new MouseAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) { over(rowAtPoint(e.getPoint())); }

            @Override
            public void mouseExited(MouseEvent e) { over(-1); }
        };
        addMouseListener(mouse);
        addMouseMotionListener(mouse);
    }

    /** @param widths the width of each column, compared with the others */
    void widths(int... widths) {
        for (int i = 0; i < widths.length; i++) getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
    }

    /** @return the table in a scroll pane that lets the dark hall through */
    JScrollPane scroll() {
        JScrollPane scroll = new JScrollPane(this);
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.setBorder(BorderFactory.createEmptyBorder());   // without one a table brings its own line
        scroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        Theme.darkScrollBars(scroll);
        scroll.setColumnHeader(new javax.swing.JViewport());
        scroll.getColumnHeader().setOpaque(false);
        ((javax.swing.JComponent) scroll.getCorner(JScrollPane.UPPER_RIGHT_CORNER)).setOpaque(false);
        return scroll;
    }

    private void over(int row) {
        if (row == hover) return;
        int before = hover;
        hover = row;
        for (int r : new int[] {before, row}) if (r >= 0) repaint(0, r * getRowHeight(), getWidth(), getRowHeight());
    }

    private DefaultTableCellRenderer cells(boolean header) {
        DefaultTableCellRenderer r = new DefaultTableCellRenderer() {
            private static final long serialVersionUID = 1L;

            @Override
            public Component getTableCellRendererComponent(JTable table, Object value, boolean selected, boolean focus, int row, int column) {
                super.getTableCellRendererComponent(table, value, selected, false, row, column);
                setHorizontalAlignment(LEFT);
                setIcon(null);
                setIconTextGap(10);
                setForeground(header ? Theme.MUTED : Theme.TEXT);
                setBorder(BorderFactory.createEmptyBorder(header ? 4 : 0, column == 0 ? 18 : 8, header ? 8 : GAP, 4));
                setToolTipText(header || value == null || value.toString().isEmpty() ? null : value.toString());
                java.awt.Font f = header ? Theme.SMALL : table.getFont();
                setFont(f);
                if (!header && column < looks.length && looks[column] != null) looks[column].style(this, value, row);
                setFont(Theme.styled(getText(), getFont()));
                return this;
            }
        };
        r.setOpaque(false);
        return r;
    }

    @Override
    protected void paintComponent(Graphics g0) {
        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        Rectangle clip = g.getClipBounds();
        int high = getRowHeight(), last = Math.min(getRowCount() - 1, (clip.y + clip.height) / high);
        for (int r = Math.max(0, clip.y / high); r <= last; r++) card(g, r, r * high, high - GAP);
        if (getRowCount() == 0) nothing(g);
        g.dispose();
        super.paintComponent(g0);
    }

    private void card(Graphics2D g, int row, int y, int h) {
        boolean chosen = isRowSelected(row), lit = chosen || row == hover;
        Shape edge = Frame.cut(1, y + 1, getWidth() - 2.0, h - 2.0, 9);
        Color stone = lit ? new Color(44, 36, 30) : new Color(27, 26, 31);
        g.setPaint(new LinearGradientPaint(0, y, 0, y + h, new float[] {0, 1}, new Color[] {Frame.see(stone, 240), Frame.see(Theme.mix(stone, Color.BLACK, 0.5f), 240)}));
        g.fill(edge);
        g.setStroke(new BasicStroke(chosen ? 2f : 1f));
        g.setColor(chosen ? Frame.GOLD_LIGHT : lit ? Frame.GOLD : Frame.GOLD_DARK);
        g.draw(edge);
    }

    private void nothing(Graphics2D g) {
        int w = getWidth(), h = getHeight();
        // The text always fits under the web; in a low list there is only the text.
        double r = Math.min(150, (h - 60) / 2.0), x = w / 2.0, y = h < 200 ? h / 2.0 - 40 : (h - 50) / 2.0;
        if (h < 200) r = 10;
        else {
            Frame.web(g, x, y, r, Frame.see(Frame.GOLD, 110), 7);
            Depth.spider(g, x, y, r * 0.9, new Color(0x4A4038), 0, false);
        }
        Theme.sharpText(g);
        g.setFont(Theme.styled(empty, Theme.HEADING));
        g.setColor(Theme.MUTED);
        FontMetrics m = g.getFontMetrics();
        g.drawString(empty, (float) (x - m.stringWidth(empty) / 2.0), (float) (y + r + 36));
    }

    /** The look of a level: its stones and its name. */
    static void level(JLabel cell, Object value, int row) {
        String name = value.toString();
        cell.setIcon(new Level(Difficulty.valueOf(name.toUpperCase(java.util.Locale.ROOT))));
        cell.setText(Character.toUpperCase(name.charAt(0)) + name.substring(1));
    }

    // ---------- small pictures in the cells ----------

    /** A coin with the place: gold, silver, bronze, iron. */
    record Medal(int place) implements Icon {
        private static final int SIZE = 30;
        private static final Color[] METAL = {new Color(0xE7B04C), new Color(0xB9BEC6), new Color(0xB9763F), new Color(0x5E5A60)};

        @Override
        public int getIconWidth() { return SIZE; }

        @Override
        public int getIconHeight() { return SIZE; }

        @Override
        public void paintIcon(Component c, Graphics g0, int x, int y) {
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            Theme.sharpText(g);
            g.translate(x, y);
            Color metal = METAL[Math.min(place, METAL.length) - 1];
            g.setColor(Depth.INK);
            g.fillOval(0, 0, SIZE, SIZE);
            g.setPaint(new java.awt.GradientPaint(0, 2, Theme.mix(metal, Color.WHITE, 0.45f), 0, SIZE, Theme.mix(metal, Color.BLACK, 0.45f)));
            g.fillOval(2, 2, SIZE - 4, SIZE - 4);
            g.setPaint(new java.awt.GradientPaint(0, 5, Theme.mix(metal, Color.BLACK, 0.3f), 0, SIZE - 5, metal));
            g.fillOval(5, 5, SIZE - 10, SIZE - 10);
            String s = String.valueOf(place);
            g.setFont(Theme.styled(s, Theme.BODY_BOLD.deriveFont(place > 99 ? 10f : place > 9 ? 13f : 16f)));
            FontMetrics m = g.getFontMetrics();
            g.setColor(place > 3 ? Theme.TEXT : Depth.INK);
            g.drawString(s, (SIZE - m.stringWidth(s)) / 2f, (SIZE + m.getAscent() - m.getDescent()) / 2f);
            g.dispose();
        }
    }

    /** The level as one, two or three small stones in its color. */
    record Level(Difficulty level) implements Icon {
        @Override
        public int getIconWidth() { return 40; }

        @Override
        public int getIconHeight() { return 14; }

        @Override
        public void paintIcon(Component c, Graphics g0, int x, int y) {
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            for (int i = 0; i < 3; i++) {
                double mx = x + 6 + 13.0 * i, my = y + 7;
                Shape stone = java.awt.geom.AffineTransform.getRotateInstance(Math.PI / 4, mx, my).createTransformedShape(new java.awt.geom.Rectangle2D.Double(mx - 4, my - 4, 8, 8));
                g.setColor(i <= level.ordinal() ? BoardPanel.questionColor(level) : new Color(0x2E2A2C));
                g.fill(stone);
                g.setColor(Depth.INK);
                g.draw(stone);
            }
            g.dispose();
        }
    }

    /** A bar that is filled to a part. */
    record Bar(int percent) implements Icon {
        private static final int WIDE = 110;

        @Override
        public int getIconWidth() { return WIDE; }

        @Override
        public int getIconHeight() { return 12; }

        @Override
        public void paintIcon(Component c, Graphics g0, int x, int y) {
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(Depth.INK);
            g.fill(Frame.cut(x, y, WIDE, 12, 4));
            int w = (WIDE - 4) * Math.max(0, Math.min(100, percent)) / 100;
            if (w > 0) {
                g.setPaint(new java.awt.GradientPaint(x, 0, Frame.GOLD_DARK, x + WIDE, 0, Frame.GOLD_LIGHT));
                g.fill(Frame.cut(x + 2, y + 2, w, 8, 3));
            }
            g.setColor(Frame.GOLD_DARK);
            g.draw(Frame.cut(x + 0.5, y + 0.5, WIDE - 1, 11, 4));
            g.dispose();
        }
    }
}
