package View;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.LayoutManager;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.ActionListener;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

import Model.ComputerLevel;
import Model.Difficulty;
import Model.Game;
import Model.GameMode;
import Model.Player;
import Model.PlayerColor;

/**
 * New game screen (FR-1.02, FR-1.03, prototype screen 1.2). Three steps on one page:
 * how many players, which difficulty, and who is playing with which color.
 * The "Your game" panel on the right repeats the choices. Start game is under the players.
 * The screen only collects the answers; the Controller checks them with the Model.
 */
public class SetupView extends JPanel {
    private static final long serialVersionUID = 1L;
    private static final int[] COUNTS = {2, 3, 4};

    private final ChoiceTile[] countTiles = new ChoiceTile[COUNTS.length];
    private final ChoiceTile[] difficultyTiles = new ChoiceTile[Difficulty.values().length];
    private final ButtonGroup countGroup = new ButtonGroup();
    private final ButtonGroup difficultyGroup = new ButtonGroup();
    private final ChoiceTile[] modeTiles = new ChoiceTile[GameMode.values().length];
    private final ButtonGroup modeGroup = new ButtonGroup();

    final List<JPanel> rows = new ArrayList<>();
    private final List<JTextField> names = new ArrayList<>();
    /** For each player the choice between a person and the computer (CR-36). */
    private final List<ChoiceTile> people = new ArrayList<>();
    private final List<ChoiceTile> computers = new ArrayList<>();
    /** The character of each computer player; another click on it takes the next one (CR-47). */
    private final ComputerLevel[] levels = new ComputerLevel[Game.MAX_PLAYERS];
    private final JLabel levelHint = Theme.label(" ", Theme.SMALL, Theme.MUTED);
    private final List<List<ColorSwatch>> swatches = new ArrayList<>();
    private final List<ButtonGroup> colorGroups = new ArrayList<>();
    final JLabel countError = errorLabel();
    final JLabel difficultyError = errorLabel();
    final List<JLabel> nameErrors = new ArrayList<>();
    final List<JLabel> colorErrors = new ArrayList<>();
    final List<JLabel> counters = new ArrayList<>();
    private final JLabel playersHint = Theme.label("Choose the number of players first. Then type a name and pick a color for each player.",
            Theme.BODY, Theme.MUTED);
    // Usability test (T-15.4): two testers were unsure about greyed-out colors.
    final JLabel colorsHint = Theme.label("Each player needs their own color. A color another player took is greyed out.",
            Theme.SMALL, Theme.MUTED);

    private final JLabel summaryPlayers = Theme.label("", Theme.BODY, Theme.TEXT);
    private final JLabel summaryDifficulty = Theme.label("", Theme.BODY, Theme.TEXT);
    private final JLabel summaryMode = Theme.label("", Theme.BODY, Theme.TEXT);
    private final JLabel message = Theme.label(" ", Theme.SMALL, Theme.ERROR);
    // Usability test (T-15.4): a tester looked for Start game under the players, so it is there.
    final JButton start = Theme.primary("Start game");
    private final JButton back = Theme.secondary("Back to menu");
    private final JScrollPane scroll;
    private final SetupBoard preview = new SetupBoard();

    /** Builds the screen with nothing chosen yet. */
    public SetupView() {
        super(new BorderLayout());
        Theme.bindKey(this, "ESCAPE", back);   // Esc goes back (CR-29)
        setBackground(Theme.INK);
        setBorder(BorderFactory.createEmptyBorder(24, 48, 24, 48));

        JPanel top = transparent(new BorderLayout());
        back.setFont(Theme.SMALL);
        back.setBorder(BorderFactory.createEmptyBorder(8, 14, 8, 14));
        top.add(back, BorderLayout.WEST);
        // No key here: M is a letter in the players' names.
        SoundButton sound = new SoundButton();
        sound.setToolTipText("Turn the sounds off or on");
        top.add(sound, BorderLayout.EAST);
        add(top, BorderLayout.NORTH);

        JPanel steps = new Steps();
        steps.setLayout(new BoxLayout(steps, BoxLayout.Y_AXIS));
        steps.setBorder(BorderFactory.createEmptyBorder(8, 0, 10, 32));
        steps.add(left(Theme.title("New game")));
        steps.add(Box.createVerticalStrut(6));
        steps.add(left(Theme.label("Four quick steps. You can change anything before you start.", Theme.BODY, Theme.MUTED)));
        steps.add(Box.createVerticalStrut(20));

        steps.add(step(1, "How many players?"));
        JPanel countRow = transparent(new FlowLayout(FlowLayout.LEFT, 0, 0));
        for (int i = 0; i < COUNTS.length; i++) {
            ChoiceTile t = new ChoiceTile(String.valueOf(COUNTS[i]));
            t.setFont(Theme.HEADING);
            t.setHorizontalAlignment(SwingConstants.CENTER);
            t.setVerticalAlignment(SwingConstants.CENTER);
            t.setPreferredSize(new Dimension(72, 52));
            t.getAccessibleContext().setAccessibleName(COUNTS[i] + " players");
            t.addActionListener(e -> {
                fieldChanged(countError);
                updatePlayers();
            });
            countGroup.add(t);
            countTiles[i] = t;
            countRow.add(t);
            countRow.add(Box.createHorizontalStrut(10));
        }
        steps.add(indent(countRow));
        steps.add(indent(countError));
        steps.add(Box.createVerticalStrut(20));

        steps.add(step(2, "Choose difficulty"));
        JPanel diffRow = transparent(new GridLayout(1, 3, 12, 0));
        for (Difficulty d : Difficulty.values()) {
            ChoiceTile t = new ChoiceTile(describe(d));
            t.getAccessibleContext().setAccessibleName(title(d));
            t.addActionListener(e -> {
                fieldChanged(difficultyError);
                updateSummary();
            });
            difficultyGroup.add(t);
            difficultyTiles[d.ordinal()] = t;
            diffRow.add(t);
        }
        diffRow.setMaximumSize(new Dimension(760, 130));
        steps.add(indent(diffRow));
        steps.add(indent(difficultyError));
        steps.add(Box.createVerticalStrut(20));

        steps.add(step(3, "How is it won?"));
        JPanel modeRow = transparent(new GridLayout(1, 0, 12, 0));
        for (GameMode m : GameMode.values()) {
            ChoiceTile t = new ChoiceTile("<html><div style='font-size:13pt'><b>" + m.getTitle() + "</b></div><div style='font-size:11pt'>" + m.getAbout() + "</div></html>");
            t.getAccessibleContext().setAccessibleName(m.getTitle());
            t.addActionListener(e -> updateSummary());
            modeGroup.add(t);
            modeTiles[m.ordinal()] = t;
            modeRow.add(t);
        }
        modeRow.setMaximumSize(new Dimension(760, 92));
        steps.add(indent(modeRow));
        steps.add(Box.createVerticalStrut(20));

        steps.add(step(4, "Who is playing?"));
        steps.add(indent(playersHint));
        steps.add(Box.createVerticalStrut(4));
        steps.add(indent(colorsHint));
        steps.add(Box.createVerticalStrut(4));
        steps.add(indent(levelHint));
        steps.add(Box.createVerticalStrut(6));
        for (int i = 0; i < Game.MAX_PLAYERS; i++) {
            JPanel row = playerRow(i);
            rows.add(row);
            steps.add(indent(row));
        }
        steps.add(Box.createVerticalStrut(8));
        JPanel startRow = transparent(new FlowLayout(FlowLayout.LEFT, 0, 0));
        start.setPreferredSize(new Dimension(220, 46));
        startRow.add(start);
        startRow.add(Box.createHorizontalStrut(16));
        startRow.add(message);
        steps.add(indent(startRow));

        JPanel stepsHolder = new Column();
        stepsHolder.add(steps, BorderLayout.NORTH);
        scroll = new JScrollPane(stepsHolder);
        scroll.setBorder(null);
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        Theme.darkScrollBars(scroll);
        add(scroll, BorderLayout.CENTER);
        add(summaryCard(), BorderLayout.EAST);

        reset();
    }

    private JPanel playerRow(int i) {
        JPanel row = transparent(new GridBagLayout());
        row.setBorder(BorderFactory.createEmptyBorder(6, 0, 6, 0));
        GridBagConstraints c = new GridBagConstraints();
        c.anchor = GridBagConstraints.WEST;
        c.insets = new Insets(0, 0, 0, 14);
        c.gridy = 0;

        JLabel label = Theme.label("Player " + (i + 1), Theme.BODY_BOLD, Theme.MUTED);
        label.setPreferredSize(new Dimension(66, 24));
        label.setMinimumSize(label.getPreferredSize());
        c.insets = new Insets(0, 0, 0, 8);
        row.add(label, c);
        row.add(seat(i), c);

        JTextField name = new JTextField(11);
        Theme.typed(name, Theme.BODY);
        name.setBackground(Theme.PAPER);
        name.setForeground(Theme.INK);
        name.setCaretColor(Theme.INK);
        name.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(Theme.LINE), BorderFactory.createEmptyBorder(8, 10, 8, 10)));
        name.getAccessibleContext().setAccessibleName("Name of player " + (i + 1));
        label.setLabelFor(name);
        names.add(name);
        // Letters of another language must not move the row.
        Dimension room = name.getPreferredSize();
        name.setColumns(0);
        name.setPreferredSize(room);
        name.setMinimumSize(new Dimension(110, room.height));
        c.weightx = 1;   // in a narrow window only the name gets shorter
        c.fill = GridBagConstraints.HORIZONTAL;
        row.add(name, c);
        c.weightx = 0;
        c.fill = GridBagConstraints.NONE;

        JLabel counter = Theme.label("", Theme.SMALL, Theme.MUTED);
        counter.setPreferredSize(new Dimension(44, 20));
        counter.setMinimumSize(counter.getPreferredSize());
        counters.add(counter);
        name.getDocument().addDocumentListener(onChange(() -> {
            updateCounter(i);
            fieldChanged(nameErrors.get(i));
        }));
        row.add(counter, c);

        c.gridx = 4;
        ButtonGroup group = new ButtonGroup();
        List<ColorSwatch> own = new ArrayList<>();
        c.insets = new Insets(0, 0, 0, 2);
        for (PlayerColor pc : PlayerColor.values()) {
            ColorSwatch s = new ColorSwatch(pc);
            s.addActionListener(e -> {
                fieldChanged(colorErrors.get(i));
                updateTakenColors();
            });
            group.add(s);
            own.add(s);
            row.add(s, c);
            c.gridx++;
        }

        // Second line: the message under the field it is about (EI-UI-4).
        // Each message spans the whole line, so a long one does not push the swatches aside.
        c.gridx = 2;
        c.gridwidth = GridBagConstraints.REMAINDER;
        c.insets = new Insets(0, 0, 0, 0);
        c.gridy = 1;
        JLabel nameError = errorLabel();
        nameErrors.add(nameError);
        row.add(nameError, c);
        c.gridy = 2;
        JLabel colorError = errorLabel();
        colorErrors.add(colorError);
        row.add(colorError, c);
        colorGroups.add(group);
        swatches.add(own);
        row.setMaximumSize(new Dimension(760, 120));
        return row;
    }

    /** Person or Computer, for one player. */
    private JPanel seat(int i) {
        JPanel both = transparent(new GridLayout(1, 2, 4, 0));
        ButtonGroup group = new ButtonGroup();
        for (boolean computer : new boolean[] {false, true}) {
            ChoiceTile t = new ChoiceTile(computer ? "Computer" : "Person");
            t.setFont(Theme.SMALL);
            t.setHorizontalAlignment(SwingConstants.CENTER);
            t.setVerticalAlignment(SwingConstants.CENTER);
            t.setBorder(BorderFactory.createEmptyBorder(9, 4, 9, 4));
            t.getAccessibleContext().setAccessibleName("Player " + (i + 1) + ": " + t.getText().toLowerCase(Locale.ROOT));
            if (computer) t.addActionListener(e -> nextLevel(i));
            t.addActionListener(e -> seatChosen(i));
            group.add(t);
            both.add(t);
            (computer ? computers : people).add(t);
        }
        people.get(i).setSelected(true);
        // As wide as the longest character, so the row does not move when it changes.
        both.setPreferredSize(new Dimension(184, both.getPreferredSize().height));
        both.setMinimumSize(both.getPreferredSize());
        return both;
    }

    /** The first click chooses the computer, every other one its next character. */
    private void nextLevel(int i) {
        ComputerLevel[] all = ComputerLevel.values();
        levels[i] = levels[i] == null ? ComputerLevel.WEAVER : all[(levels[i].ordinal() + 1) % all.length];
        showLevel(i);
        levelHint.setText(levels[i].getTitle() + ". " + levels[i].getAbout() + ". Click again for another character.");
    }

    private void showLevel(int i) { computers.get(i).setText(levels[i] == null ? "Computer" : levels[i].getTitle()); }

    /** A computer gets a name and a free color at once, which can still be changed; a person starts with an empty name. */
    private void seatChosen(int i) {
        String own = "Computer " + (i + 1);
        if (isComputer(i)) {
            if (getName(i).isBlank()) names.get(i).setText(own);
            if (getColor(i) == null) swatches.get(i).stream().filter(ColorSwatch::isEnabled).findFirst().ifPresent(s -> s.doClick(0));
        } else {
            if (getName(i).equals(own)) names.get(i).setText("");
            levels[i] = null;
            showLevel(i);
        }
        updateSummary();
    }

    /**
     * @param player 0 to 3
     * @return true if the computer plays this player (CR-36)
     */
    public boolean isComputer(int player) { return computers.get(player).isSelected(); }

    /**
     * @param player 0 to 3
     * @return how the computer plays this player, or null for a person (CR-47)
     */
    public ComputerLevel getLevel(int player) { return !isComputer(player) ? null : levels[player] == null ? ComputerLevel.WEAVER : levels[player]; }

    /** @return when the game is won (CR-48) */
    public GameMode getMode() {
        for (GameMode m : GameMode.values()) if (modeTiles[m.ordinal()].isSelected()) return m;
        return GameMode.CLASSIC;
    }

    private JPanel summaryCard() {
        JPanel card = new JPanel(new GridBagLayout()) {
            private static final long serialVersionUID = 1L;

            /** A wide window gives its extra room to the 3D board, and the steps keep theirs. */
            @Override
            public Dimension getPreferredSize() {
                int wide = SetupView.this.getWidth() - 96 - 745;
                return new Dimension(preview.isIn3D() ? Math.max(320, Math.min(760, wide)) : 320, 0);
            }

            @Override
            protected void paintComponent(Graphics g0) {
                Graphics2D g = (Graphics2D) g0.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(Theme.PANEL);
                g.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 20, 20);
                g.setColor(Theme.LINE);
                g.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 20, 20);
                g.dispose();
            }
        };
        card.setOpaque(false);
        card.setBorder(BorderFactory.createEmptyBorder(20, 22, 22, 22));

        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 1;
        card.add(Theme.label("Your game", Theme.HEADING, Theme.TEXT), c);

        preview.setPreferredSize(new Dimension(240, 240));
        preview.setMinimumSize(new Dimension(200, 200));
        preview.onCastle(this::giveColor);
        // The 3D board gets all the room there is; the picture keeps its size.
        c.insets = new Insets(8, 0, 8, 0);
        if (preview.isIn3D()) {
            c.weighty = 1;
            c.fill = GridBagConstraints.BOTH;
        }
        card.add(preview, c);
        c.fill = GridBagConstraints.HORIZONTAL;
        if (preview.isIn3D()) {
            c.weighty = 0;
            c.insets = new Insets(0, 0, 6, 0);
            card.add(Theme.label("<html>Click a castle to give its color to the next player. Drag to look around.</html>", Theme.SMALL, Theme.MUTED), c);
        }

        c.insets = new Insets(2, 0, 2, 0);
        card.add(summaryPlayers, c);
        card.add(summaryDifficulty, c);
        card.add(summaryMode, c);
        if (!preview.isIn3D()) {
            c.weighty = 1;
            card.add(Box.createVerticalGlue(), c);
        }

        JPanel holder = transparent(new BorderLayout());
        holder.setBorder(BorderFactory.createEmptyBorder(16, 0, 0, 0));
        holder.add(card, BorderLayout.CENTER);
        return holder;
    }

    /** Shows only the rows of the chosen number of players. */
    /**
     * Shows the player rows. Before a number is chosen, the first {@value Game#MIN_PLAYERS} rows are
     * shown greyed out, so a new player sees where the names go (usability test, T-15.4).
     */
    private void updatePlayers() {
        Integer n = getPlayerCount();
        playersHint.setVisible(n == null);
        for (int i = 0; i < rows.size(); i++) {
            rows.get(i).setVisible(n == null ? i < Game.MIN_PLAYERS : i < n);
            names.get(i).setEnabled(n != null);
            people.get(i).setEnabled(n != null);
            computers.get(i).setEnabled(n != null);
            names.get(i).setBackground(n != null ? Theme.PAPER : Theme.mix(Theme.PAPER, Theme.INK, 0.6f));
        }
        for (GameMode m : GameMode.values()) {
            String problem = n == null ? null : m.problemWith(n);
            modeTiles[m.ordinal()].setEnabled(problem == null);
            modeTiles[m.ordinal()].setToolTipText(problem);
            if (problem != null && getMode() == m) modeTiles[GameMode.CLASSIC.ordinal()].setSelected(true);
        }
        updateTakenColors();
        revalidate();
        repaint();
    }

    /** Disables in every row the colors that another visible player already picked (FR-1.05). */
    private void updateTakenColors() {
        Integer n = getPlayerCount();
        int active = n == null ? 0 : n;
        for (int row = 0; row < rows.size(); row++) {
            for (ColorSwatch s : swatches.get(row)) {
                int owner = 0;
                for (int other = 0; other < active; other++)
                    if (other != row && s.getColor() == getColor(other)) owner = other + 1;
                s.setTakenBy(owner);
                if (n == null) s.setEnabled(false);
            }
        }
        updateSummary();
    }

    /** A castle was clicked: the first player without a color gets it, if nobody has it yet. */
    void giveColor(PlayerColor color) {
        Integer n = getPlayerCount();
        for (int i = 0; n != null && i < n; i++) {
            if (getColor(i) != null) continue;
            for (ColorSwatch s : swatches.get(i)) if (s.getColor() == color && s.isEnabled()) s.doClick(0);
            return;
        }
    }

    private void updateSummary() {
        Integer n = getPlayerCount();
        Difficulty d = getDifficulty();
        summaryPlayers.setText(summaryLine("Players", n == null ? null : players(n)));
        summaryDifficulty.setText(summaryLine("Difficulty", d == null ? null : title(d)));
        summaryMode.setText(summaryLine("Won by", getMode().getTitle()));
        Set<PlayerColor> chosen = EnumSet.noneOf(PlayerColor.class);
        for (int i = 0; n != null && i < n; i++) if (getColor(i) != null) chosen.add(getColor(i));
        preview.show(d, chosen);
    }

    /** @return for example "4, 2 of them computers" */
    private String players(int n) {
        int robots = 0;
        for (int i = 0; i < n; i++) if (isComputer(i)) robots++;
        return robots == 0 ? String.valueOf(n) : robots == n ? n + ", all computers" : n + ", " + robots + (robots == 1 ? " is a computer" : " are computers");
    }

    private static String summaryLine(String what, String value) {
        String shown = value == null ? "<span style='color:#B3A994'>Not chosen</span>" : "<b>" + value + "</b>";
        return "<html><span style='color:#B3A994'>" + what + "</span>&nbsp;&nbsp;" + shown + "</html>";
    }

    private static String title(Difficulty d) {
        return d.name().charAt(0) + d.name().substring(1).toLowerCase(Locale.ROOT);
    }

    private static String describe(Difficulty d) {
        String dice = switch (d) {
            case EASY -> "Normal die";
            case MEDIUM -> "Normal die × Boost (1 to 3)";
            case HARD -> "Normal die × UltraBoost (1 to 6)";
        };
        String squares = d.getQuestionSquares() == 0 ? "No question squares"
                : d.getQuestionSquares() + " question squares, " + d.getSurpriseSquares() + " surprises";
        return "<html><div style='font-size:13pt'><b>" + title(d) + "</b></div>"
                + "<div style='font-size:11pt'>" + dice + "<br>" + squares + "<br>"
                + d.getProtectionSquares() + " protection squares</div></html>";
    }

    /**
     * Shows how many characters the name has out of the 15 allowed (FR-1.04).
     * The counter turns red once the name is too long, before Start game is clicked.
     */
    private void updateCounter(int player) {
        int length = Player.nameLength(Player.cleanName(getName(player)));
        JLabel counter = counters.get(player);
        counter.setText(length + "/" + Player.MAX_NAME_LENGTH);
        counter.setForeground(length > Player.MAX_NAME_LENGTH ? Theme.ERROR : Theme.MUTED);
    }

    /**
     * The player changed a field, so its old message no longer applies. Everything else the player
     * typed or picked stays as it is. When no message is left, the hint next to Start game goes too.
     */
    private void fieldChanged(JLabel error) {
        show(error, null);
        boolean anyLeft = countError.isVisible() || difficultyError.isVisible()
                || nameErrors.stream().anyMatch(JLabel::isVisible) || colorErrors.stream().anyMatch(JLabel::isVisible);
        if (!anyLeft) showError(" ");
    }

    private static DocumentListener onChange(Runnable r) {
        return new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) { r.run(); }

            @Override
            public void removeUpdate(DocumentEvent e) { r.run(); }

            @Override
            public void changedUpdate(DocumentEvent e) { r.run(); }
        };
    }

    private static JLabel errorLabel() {
        JLabel l = Theme.label(" ", Theme.SMALL, Theme.ERROR);
        l.setBorder(BorderFactory.createEmptyBorder(6, 0, 0, 0));
        l.setVisible(false);
        return l;
    }

    private static void show(JLabel label, String text) {
        boolean on = text != null && !text.isBlank();
        label.setText(on ? text : " ");
        label.setVisible(on);
    }

    /** The width of a step's number. */
    private static final int CIRCLE = 32;

    /** The steps, with a thread from each number to the next one and down to the Start button. */
    private static final class Steps extends JPanel {
        private static final long serialVersionUID = 1L;
        static final String STEP = "step";

        Steps() { setOpaque(false); }

        @Override
        protected void paintComponent(Graphics g0) {
            super.paintComponent(g0);
            Graphics2D g = (Graphics2D) g0.create();
            g.setPaint(new java.awt.Color(227, 190, 110, 110));
            int from = -1, x = getInsets().left + CIRCLE / 2 - 1;
            for (Component c : getComponents()) {
                if (!(c instanceof JComponent j) || j.getClientProperty(STEP) == null) continue;
                if (from >= 0) g.fillRect(x, from, 2, c.getY() - 4 - from);
                from = c.getY() + CIRCLE + 4;
            }
            if (from >= 0) g.fillRect(x, from, 2, getHeight() - getInsets().bottom - from);
            g.dispose();
        }
    }

    private static JPanel step(int number, String text) {
        JPanel p = transparent(new FlowLayout(FlowLayout.LEFT, 0, 0));
        JLabel n = new JLabel(String.valueOf(number), SwingConstants.CENTER) {
            private static final long serialVersionUID = 1L;

            @Override
            protected void paintComponent(Graphics g0) {
                Graphics2D g = (Graphics2D) g0.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(Depth.INK);
                g.fillOval(0, 0, getWidth(), getHeight());
                g.setColor(Frame.GOLD);
                g.fillOval(1, 1, getWidth() - 2, getHeight() - 2);
                g.setColor(Theme.LINE);
                g.fillOval(3, 3, getWidth() - 6, getHeight() - 6);
                g.dispose();
                super.paintComponent(g0);
            }
        };
        n.setFont(Theme.BODY_BOLD);
        n.setForeground(Theme.TEXT);
        n.setPreferredSize(new Dimension(CIRCLE, CIRCLE));
        p.putClientProperty(Steps.STEP, Boolean.TRUE);
        p.add(n);
        p.add(Box.createHorizontalStrut(12));
        p.add(Theme.label(text, Theme.HEADING, Theme.TEXT));
        p.setBorder(BorderFactory.createEmptyBorder(0, 0, 9, 0));
        return left(p);
    }

    private static JPanel transparent(LayoutManager layout) {
        JPanel p = layout == null ? new JPanel() : new JPanel(layout);
        p.setOpaque(false);
        return p;
    }

    private static <T extends JComponent> T left(T c) {
        c.setAlignmentX(Component.LEFT_ALIGNMENT);
        return c;
    }

    /** The steps: as wide as the room for them, so only the height ever scrolls. */
    private static final class Column extends JPanel implements javax.swing.Scrollable {
        private static final long serialVersionUID = 1L;

        Column() {
            super(new BorderLayout());
            setOpaque(false);
        }

        @Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
        @Override public int getScrollableUnitIncrement(Rectangle r, int orientation, int direction) { return 24; }
        @Override public int getScrollableBlockIncrement(Rectangle r, int orientation, int direction) { return r.height - 40; }
        @Override public boolean getScrollableTracksViewportWidth() { return true; }
        @Override public boolean getScrollableTracksViewportHeight() { return false; }
    }

    private static JComponent indent(JComponent c) {
        c.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createEmptyBorder(0, 42, 0, 0), c.getBorder()));
        return left(c);
    }

    /** Clears every answer, as on a fresh screen. */
    public void reset() {
        countGroup.clearSelection();
        difficultyGroup.clearSelection();
        colorGroups.forEach(ButtonGroup::clearSelection);
        names.forEach(f -> f.setText(""));
        people.forEach(t -> t.setSelected(true));
        java.util.Arrays.fill(levels, null);
        for (int i = 0; i < levels.length; i++) showLevel(i);
        levelHint.setText("The computer has four characters: click Computer again to change it.");
        modeTiles[GameMode.CLASSIC.ordinal()].setSelected(true);
        for (int i = 0; i < counters.size(); i++) updateCounter(i);
        showError(" ");
        clearFieldErrors();
        updatePlayers();
        scroll.getVerticalScrollBar().setValue(0);
    }

    /** @return the chosen number of players, or null if none is chosen yet */
    public Integer getPlayerCount() {
        for (int i = 0; i < countTiles.length; i++) if (countTiles[i].isSelected()) return COUNTS[i];
        return null;
    }

    /** @return the chosen difficulty, or null if none is chosen yet */
    public Difficulty getDifficulty() {
        for (Difficulty d : Difficulty.values()) if (difficultyTiles[d.ordinal()].isSelected()) return d;
        return null;
    }

    /**
     * @param player 0 to 3
     * @return the name typed for that player, as typed
     */
    public String getName(int player) { return names.get(player).getText(); }

    /**
     * @param player 0 to 3
     * @return the color picked by that player, or null if none is picked
     */
    public PlayerColor getColor(int player) {
        for (ColorSwatch s : swatches.get(player)) if (s.isSelected()) return s.getColor();
        return null;
    }

    /**
     * Shows a message next to the Start game button.
     *
     * @param text what is wrong and how to fix it, or a blank string to clear it
     */
    public void showError(String text) {
        message.setText("<html><body style='width:210px'>" + text + "</body></html>");
        if (!text.isBlank()) SwingUtilities.invokeLater(this::revealFirstProblem);
    }

    /** Scrolls the form so the first field with a message can be seen. */
    private void revealFirstProblem() {
        List<JLabel> order = new ArrayList<>(List.of(countError, difficultyError));
        for (int i = 0; i < nameErrors.size(); i++) {
            order.add(nameErrors.get(i));
            order.add(colorErrors.get(i));
        }
        for (JLabel l : order) {
            if (!l.isShowing()) continue;
            JComponent target = (JComponent) l.getParent();
            target.scrollRectToVisible(new Rectangle(0, l.getY() - 120, 1, l.getHeight() + 140));
            return;
        }
    }

    /** Hides every message under the fields. */
    public void clearFieldErrors() {
        show(countError, null);
        show(difficultyError, null);
        nameErrors.forEach(l -> show(l, null));
        colorErrors.forEach(l -> show(l, null));
    }

    /** @param text the problem with the number of players, or null to hide it */
    public void showCountError(String text) { show(countError, text); }

    /** @param text the problem with the difficulty, or null to hide it */
    public void showDifficultyError(String text) { show(difficultyError, text); }

    /**
     * @param player 0 to 3
     * @param text   the problem with that player's name, or null to hide it
     */
    public void showNameError(int player, String text) { show(nameErrors.get(player), text); }

    /**
     * @param player 0 to 3
     * @param text   the problem with that player's color, or null to hide it
     */
    public void showColorError(int player, String text) { show(colorErrors.get(player), text); }

    /** @param l runs when Start game is clicked */
    public void onStart(ActionListener l) {
        start.addActionListener(l);
    }

    /** @param l runs when Back to menu is clicked */
    public void onBack(ActionListener l) { back.addActionListener(l); }
}
