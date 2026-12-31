package View;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.ActionListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.Timer;

import Model.Chronicle;
import Model.Player;
import Model.Square;

/**
 * The report of a finished game (CR-53): the race as a chart, the awards, and the board at any
 * moment, step by step or as a replay. A click on the chart jumps to that moment.
 */
public class ReportView extends JPanel {
    private static final long serialVersionUID = 1L;
    private static final int STEP_MS = 700;

    private final JButton back = Theme.secondary("Back");
    private final JButton picture = Theme.secondary("Save picture"), tale = Theme.secondary("The queen's tale"), map = Theme.secondary("Web map");
    private boolean mapped;
    private final JButton first = Theme.secondary("Start"), previous = Theme.secondary("Step back"), play = Theme.primary("Play"), next = Theme.secondary("Step on"),
            chances = Theme.secondary("Who would win?");
    private final JLabel place = Theme.label(" ", Theme.SMALL, Theme.MUTED);
    private final JLabel message = Theme.label(" ", Theme.BODY_BOLD, Theme.TEXT);
    private final JLabel estimate = Theme.label(" ", Theme.SMALL, Theme.MUTED);
    private final JPanel awards = new JPanel();
    private final BoardPanel board = new BoardPanel(false);
    private final Race race = new Race();
    private final Timer replay = new Timer(STEP_MS, e -> play());
    private transient Chronicle chronicle;
    private transient IntConsumer onMoment = m -> { };
    private int moment;

    /** Builds the empty screen; {@link #show} fills it in. */
    public ReportView() {
        super(new BorderLayout(28, 14));
        Theme.bindKey(this, "ESCAPE", back);
        setBackground(Theme.INK);
        setBorder(BorderFactory.createEmptyBorder(24, 48, 28, 48));

        JPanel top = clear(new BorderLayout());
        JPanel left = clear(new FlowLayout(FlowLayout.LEFT, 0, 0));
        left.add(small(back));
        left.add(Box.createHorizontalStrut(20));
        left.add(Theme.title("The race"));
        top.add(left, BorderLayout.WEST);
        JPanel right = clear(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        for (JButton b : List.of(tale, map, picture)) {
            if (right.getComponentCount() > 0) right.add(Box.createHorizontalStrut(8));
            right.add(small(b));
        }
        tale.addActionListener(e -> {
            stop();
            Dialogs.ask(this, "The queen's tale", String.join("\n", Model.Tale.of(chronicle)), "Close");
        });
        map.setToolTipText("Where the spiders walked: the more often they came to a square, the redder it is");
        map.addActionListener(e -> showMap(!mapped));
        top.add(right, BorderLayout.EAST);
        add(top, BorderLayout.NORTH);

        awards.setOpaque(false);
        awards.setLayout(new BoxLayout(awards, BoxLayout.Y_AXIS));
        JPanel story = new Frame.Plate(new BorderLayout(0, 14));
        story.setBorder(BorderFactory.createEmptyBorder(22, 24, 20, 24));
        story.add(race, BorderLayout.CENTER);
        story.add(awards, BorderLayout.SOUTH);
        add(story, BorderLayout.CENTER);

        JPanel stage = clear(new BorderLayout(0, 10));
        board.setPreferredSize(new Dimension(470, 470));
        stage.add(board, BorderLayout.CENTER);
        JPanel under = clear(null);
        under.setLayout(new BoxLayout(under, BoxLayout.Y_AXIS));
        JPanel buttons = clear(new FlowLayout(FlowLayout.LEFT, 6, 0));
        for (JButton b : List.of(first, previous, play, next, chances)) buttons.add(small(b));
        for (JComponent c : new JComponent[] {place, message, (JComponent) Box.createVerticalStrut(10), buttons, (JComponent) Box.createVerticalStrut(8), estimate}) {
            c.setAlignmentX(LEFT_ALIGNMENT);
            under.add(c);
        }
        stage.add(under, BorderLayout.SOUTH);
        add(stage, BorderLayout.EAST);

        first.addActionListener(e -> go(0));
        previous.addActionListener(e -> go(moment - 1));
        next.addActionListener(e -> go(moment + 1));
        play.addActionListener(e -> playOrStop());
        Theme.bindKey(this, "LEFT", previous);
        Theme.bindKey(this, "RIGHT", next);
        Theme.bindKey(this, "SPACE", play);
    }

    private static JButton small(JButton b) {
        b.setFont(Theme.SMALL);
        b.setBorder(BorderFactory.createEmptyBorder(8, 12, 8, 12));
        return b;
    }

    private static JPanel clear(java.awt.LayoutManager layout) {
        JPanel p = new JPanel(layout);
        p.setOpaque(false);
        return p;
    }

    /** @param c the game to show, from its last moment */
    public void show(Chronicle c) {
        stop();
        chronicle = c;
        awards.removeAll();
        List<Chronicle.Award> list = c.awards();
        if (list.isEmpty()) awards.add(Theme.label("No awards this time: it was too close.", Theme.SMALL, Theme.MUTED));
        for (Chronicle.Award a : list) {
            JPanel row = clear(new FlowLayout(FlowLayout.LEFT, 8, 2));
            row.add(Theme.label(a.title(), Theme.BODY_BOLD, Frame.GOLD_LIGHT));
            row.add(Theme.label(a.player().getName(), Theme.BODY_BOLD, Theme.TEXT));
            row.add(Theme.label(a.why(), Theme.BODY, Theme.MUTED));
            row.setAlignmentX(LEFT_ALIGNMENT);
            awards.add(row);
        }
        List<Model.SpiderTitle> titles = Model.SpiderTitle.of(c);
        if (!titles.isEmpty()) {
            JPanel names = clear(new java.awt.GridLayout(0, 2, 14, 2));
            for (Model.SpiderTitle t : titles) {
                JLabel l = Theme.label(Theme.english(t.who() + ", " + t.title()), Theme.SMALL, Colors.of(t.owner().getColor()));
                l.setFont(Theme.styled(l.getText(), Theme.SMALL));
                l.setToolTipText(Theme.english(t.who() + " " + t.why()));
                names.add(l);
            }
            names.setAlignmentX(LEFT_ALIGNMENT);
            names.setBorder(BorderFactory.createEmptyBorder(8, 8, 0, 0));
            awards.add(names);
        }
        go(c.getMoments().size() - 1);
        revalidate();
    }

    /** The web map covers the pieces until a moment is chosen again (CR-61). */
    private void showMap(boolean on) {
        stop();
        mapped = on;
        map.setText(on ? "Spiders" : "Web map");
        Map<Square, Integer> visits = on ? chronicle.visits() : Map.of();
        board.setWeb(visits);
        if (!on) return;
        int most = visits.values().stream().mapToInt(n -> n).max().orElse(0);
        estimate.setText(most == 0 ? "No spider left its castle." : "The number is how often a spider came to the square, at most " + most + ".");
    }

    /** @return true while the web map is shown, for tests */
    boolean isMapped() { return mapped; }

    private void go(int to) {
        stop();
        showMoment(to);
    }

    private void showMoment(int to) {
        if (mapped) showMap(false);
        moment = Math.max(0, Math.min(to, chronicle.getMoments().size() - 1));
        board.setGame(chronicle.at(moment));
        place.setText("Moment " + (moment + 1) + " of " + chronicle.getMoments().size());
        String text = chronicle.getMoments().get(moment).message();
        message.setText(text.isBlank() ? " " : text);
        message.setToolTipText(text);
        Theme.fit(message, 470);
        estimate.setText(" ");
        previous.setEnabled(moment > 0);
        next.setEnabled(moment < chronicle.getMoments().size() - 1);
        onMoment.accept(moment);
        race.repaint();
    }

    private void playOrStop() {
        if (replay.isRunning()) {
            stop();
            return;
        }
        if (moment == chronicle.getMoments().size() - 1) showMoment(0);
        play.setText("Stop");
        replay.start();
    }

    private void play() {
        showMoment(moment + 1);
        if (moment == chronicle.getMoments().size() - 1) stop();
    }

    /** Stops the replay, for example when the screen is left. */
    public void stop() {
        replay.stop();
        play.setText("Play");
    }

    /** @return the moment on the board now */
    public int getMoment() { return moment; }

    /**
     * Shows how often each player won the simulated games from a moment.
     *
     * @param of    the moment they started from; an answer for another moment is dropped
     * @param share the share of wins of each player, or null while the games are still played
     */
    public void showChances(int of, double[] share) {
        chances.setEnabled(share != null);
        if (of != moment) return;
        if (share == null) {
            estimate.setText("Playing it many times…");
            return;
        }
        // The mark after a name keeps its number behind it, also after a Hebrew or Arabic name.
        StringBuilder s = new StringBuilder("Estimate from here: ");
        List<Player> players = chronicle.getGame().getPlayers();
        for (int i = 0; i < share.length; i++)
            s.append(i == 0 ? "" : ", ").append(players.get(i).getName()).append("\u200E ").append(Math.round(share[i] * 100)).append('%');
        estimate.setText(s.toString());
        Theme.fit(estimate, 470);
    }

    /** @return the estimate as shown, for tests */
    String getEstimate() { return estimate.getText(); }

    /** @return the whole screen as a picture */
    public BufferedImage toPicture() {
        BufferedImage i = new BufferedImage(Math.max(1, getWidth()) * 2, Math.max(1, getHeight()) * 2, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = i.createGraphics();
        g.scale(2, 2);
        g.setColor(Theme.INK);
        g.fillRect(0, 0, getWidth(), getHeight());
        printAll(g);
        g.dispose();
        return i;
    }

    /** @return the file for the picture, or null if the player changed their mind */
    public java.nio.file.Path choosePictureFile() {
        javax.swing.JFileChooser chooser = new javax.swing.JFileChooser();
        chooser.setSelectedFile(new java.io.File("spider_ludo_game.png"));
        if (chooser.showSaveDialog(this) != javax.swing.JFileChooser.APPROVE_OPTION) return null;
        java.nio.file.Path p = chooser.getSelectedFile().toPath();
        if (!p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".png")) p = p.resolveSibling(p.getFileName() + ".png");
        if (java.nio.file.Files.exists(p) && Dialogs.ask(this, "Save picture", p.getFileName() + " is already there. Replace it?", "Replace", "Cancel") != 0) return null;
        return p;
    }

    /** @param text what happened to the picture */
    public void showStatus(String text) { estimate.setText(text); }

    /** @param l runs when Back is clicked */
    public void onBack(ActionListener l) { back.addActionListener(l); }
    /** @param l runs when Save picture is clicked */
    public void onPicture(ActionListener l) { picture.addActionListener(l); }
    /** @param l gets the moment for which the chances are asked */
    public void onChances(Consumer<Integer> l) { chances.addActionListener(e -> l.accept(moment)); }
    /** @param l gets every moment that is shown; used by the tests */
    void onMoment(IntConsumer l) { onMoment = l; }

    /** The way of every player over the whole game, with a line at the moment on the board. */
    private final class Race extends JComponent {
        private static final long serialVersionUID = 1L;
        private static final int LEFT = 46, BOTTOM = 30, TOP = 14, RIGHT = 104;

        Race() {
            setPreferredSize(new Dimension(520, 330));
            setToolTipText("Click or drag to jump to a moment");
            MouseAdapter m = new MouseAdapter() {
                @Override public void mousePressed(MouseEvent e) { go(momentAt(e.getX())); }
                @Override public void mouseDragged(MouseEvent e) { go(momentAt(e.getX())); }
            };
            addMouseListener(m);
            addMouseMotionListener(m);
        }

        private int last() { return Math.max(1, chronicle.getMoments().size() - 1); }
        private int momentAt(int x) { return (int) Math.round((double) (x - LEFT) * last() / Math.max(1, getWidth() - LEFT - RIGHT)); }
        private double x(int m) { return LEFT + (double) m * (getWidth() - LEFT - RIGHT) / last(); }
        private double y(double share) { return getHeight() - BOTTOM - share * (getHeight() - BOTTOM - TOP); }

        @Override
        protected void paintComponent(Graphics g0) {
            if (chronicle == null) return;
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            g.setFont(Theme.SMALL.deriveFont(12f));
            for (int i = 0; i <= 4; i++) {
                int y = (int) y(i / 4.0);
                g.setColor(Theme.LINE);
                g.drawLine(LEFT, y, getWidth() - RIGHT, y);
                g.setColor(Theme.MUTED);
                g.drawString(i * 25 + "%", 6, y + 4);
            }
            g.drawString("The way home, from the first roll to the last", LEFT, getHeight() - 8);
            List<Player> players = chronicle.getGame().getPlayers();
            double[] names = new double[players.size()];
            for (int p = 0; p < players.size(); p++) {
                Color c = Colors.of(players.get(p).getColor());
                Path2D.Double line = new Path2D.Double();
                for (int m = 0; m <= chronicle.getMoments().size() - 1; m++) {
                    if (m == 0) line.moveTo(x(m), y(chronicle.raceAt(m, p)));
                    else line.lineTo(x(m), y(chronicle.raceAt(m, p)));
                }
                g.setStroke(new BasicStroke(2.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.setColor(c);
                g.draw(line);
                names[p] = y(chronicle.raceAt(chronicle.getMoments().size() - 1, p));
            }
            names(g, players, names);
            g.setColor(Frame.GOLD_LIGHT);
            for (int m : chronicle.keyMoments()) {
                int by = chronicle.getMoments().get(m).by();
                g.fill(new java.awt.geom.Ellipse2D.Double(x(m) - 3, y(chronicle.raceAt(m, by)) - 3, 6, 6));
            }
            g.setStroke(new BasicStroke(1.4f));
            g.setColor(Theme.PAPER);
            g.draw(new java.awt.geom.Line2D.Double(x(moment), TOP, x(moment), getHeight() - BOTTOM));
            g.dispose();
        }

        /** The names stand at the end of the lines, moved apart when two lines end at the same height. */
        private void names(Graphics2D g, List<Player> players, double[] at) {
            Integer[] order = new Integer[at.length];
            for (int i = 0; i < order.length; i++) order[i] = i;
            java.util.Arrays.sort(order, java.util.Comparator.comparingDouble(i -> at[i]));
            double low = TOP;
            for (int i : order) {
                double y = Math.max(low, at[i]);
                String name = players.get(i).getName();
                g.setFont(Theme.styled(name, Theme.SMALL.deriveFont(12f)));
                while (name.length() > 1 && g.getFontMetrics().stringWidth(name) > RIGHT - 12) name = name.substring(0, name.length() - 1);
                g.setColor(Colors.of(players.get(i).getColor()));
                g.drawString(name, getWidth() - RIGHT + 8, (int) y + 4);
                low = y + 16;
            }
        }
    }
}
