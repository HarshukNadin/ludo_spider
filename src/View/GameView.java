package View;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dialog;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.LayoutManager;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.KeyStroke;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;

import Model.Difficulty;
import Model.Game;
import Model.GameMode;
import Model.GamePhase;
import Model.Piece;
import Model.PieceState;
import Model.Player;
import Model.Question;

/**
 * The game screen (prototype screens 2.1 and 2.2): the board on the left and, on the right,
 * a turn panel in the active player's color with the dice and the Roll dice button,
 * the list of players and what happened so far. It only shows the Model and passes clicks on.
 */
public class GameView extends JPanel {
    private static final long serialVersionUID = 1L;


    private final BoardPanel board = new BoardPanel();
    private final JLabel difficulty = Theme.label(" ", Theme.SMALL, Theme.MUTED);

    private final Card turnCard = new Card();
    /** How long the name of the first player stays before the game goes on. */
    private static final int STARTER_MS = 1300;
    /** The draw of the first player while it runs, and what comes after it. */
    private transient javax.swing.Timer draw;
    private transient Runnable afterDraw;
    /** The room for a name in the turn card, and in the list of players. */
    private static final int NAME_ROOM = 252, ROW_ROOM = 128;
    /** A question that would be taller than this gets a wider window. */
    private static final int TALLEST = 600;
    private final JLabel turnOf = Theme.label("Turn of", Theme.SMALL, Theme.TEXT);
    private final JLabel turnName = Theme.label(" ", Theme.TITLE.deriveFont(28f), Theme.TEXT);
    private final JLabel turnColor = Theme.label(" ", Theme.SMALL, Theme.TEXT);
    private final DiceFace normalDie = new DiceFace(false);
    private final JLabel times = Theme.label("×", Theme.HEADING, Theme.TEXT);
    private final DiceFace boostDie = new DiceFace(true);
    private final JLabel move = Theme.label(" ", Theme.HEADING, Theme.TEXT);
    private final JLabel instruction = Theme.label(" ", Theme.BODY_BOLD, Theme.TEXT);
    private final JButton roll = Theme.primary("Roll dice");
    private final JButton next = Theme.primary("Next player");
    private final JButton[] pieceButtons = new JButton[Player.PIECES];
    private final JPanel pieceRow = transparent(new GridLayout(1, Player.PIECES, 6, 0));
    private final JLabel shortcut = Theme.label(" ", Theme.SMALL, Theme.TEXT);

    private final JPanel playerRows = transparent(null);
    private final JTextArea log = new JTextArea();
    private final JButton quit = Theme.secondary("Quit to menu");
    private static final int LOG_LENGTH = 8000;
    private final JPanel side;
    private final JButton pause = Theme.secondary("Pause");
    private final JButton computers = Theme.secondary("Computers");
    /** The pause menu (CR-41): it takes the place of the turn while the game is paused. */
    private final JButton goOn = Theme.primary("Continue"), save = Theme.secondary("Save"),
            saveAndLeave = Theme.secondary("Save and leave"), leave = Theme.secondary("Leave without saving");
    private final JPanel pauseMenu = new JPanel(new GridLayout(0, 1, 0, 8)), diceRow = new JPanel(new BorderLayout());
    /** Turns the game sounds off and on; the choice is kept until the application closes (EI-UI-10). */
    private final SoundButton mute = new SoundButton();

    /** Bring the camera closer to the 3D board or farther away (EI-UI-12). */
    private final JButton closer = Theme.secondary("+"), farther = Theme.secondary("\u2212");
    /** Changes how fast the game goes; also kept until the application closes (CR-37). */
    private final JButton speed = Theme.secondary(" ");
    /** Spider Sense (CR-49), Step away (CR-50) and the turn clock (CR-51). */
    private final JButton sense = Theme.secondary("Spider Sense"), away = Theme.secondary("Step away"), clock = Theme.secondary("Clock: off");
    /** Ask the queen (CR-57); it takes the place of Spider Sense while a piece is chosen. */
    private final JButton queen = Theme.secondary("Ask queen");
    private final java.awt.CardLayout helps = new java.awt.CardLayout();
    private final JPanel help = new JPanel(helps);
    private int advicesLeft;
    private static final int[] CLOCKS = {0, 30, 60};
    private int clockAt;
    private int sensesLeft;
    /** Stands where the buttons are while the computer plays, so nothing jumps. */
    private final JLabel computerPlays = Theme.label("•  •  •", Theme.HEADING, Theme.TEXT);

    /** Builds the screen; it shows a game once {@link #render} is called. */
    public GameView() {
        super(new BorderLayout(16, 0));
        setBackground(Theme.INK);
        setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 16));
        add(board, BorderLayout.CENTER);

        side = transparent(null);
        side.setLayout(new BoxLayout(side, BoxLayout.Y_AXIS));
        side.setPreferredSize(new Dimension(340, 0));

        JPanel top = transparent(new BorderLayout());
        JPanel topButtons = transparent(new GridLayout(1, 3, 6, 0));
        board.onCapture(() -> {
            if (Speed.current() != Speed.INSTANT) Sound.playFor(Sound.Effect.CAPTURE, Board3D.GRAB_MS);
        });
        board.onDieClick(() -> roll.doClick(0));   // does nothing while the button is off
        for (JButton b : List.of(quit, pause, mute)) {
            b.setFont(Theme.SMALL);
            b.setBorder(BorderFactory.createEmptyBorder(6, 12, 6, 12));
            topButtons.add(b);
        }
        // Three buttons fill the row; the board's level goes on the line under them (EI-UI-10 added Mute).
        top.add(topButtons, BorderLayout.CENTER);
        difficulty.setBorder(BorderFactory.createEmptyBorder(4, 2, 0, 0));
        speed.setFont(Theme.SMALL);
        speed.setBorder(BorderFactory.createEmptyBorder(6, 12, 6, 12));
        speed.setToolTipText("Slow, normal, fast or very fast (S)");
        speed.addActionListener(e -> {
            Speed.set(Speed.people().next());
            showSpeed();
        });
        showSpeed();
        JPanel second = transparent(new BorderLayout());
        second.setBorder(BorderFactory.createEmptyBorder(6, 0, 0, 0));
        second.add(difficulty, BorderLayout.WEST);
        JPanel tools = transparent(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        for (JButton b : List.of(farther, closer)) {
            b.setFont(Theme.BODY_BOLD);
            b.setBorder(BorderFactory.createEmptyBorder(4, 12, 4, 12));
            b.setVisible(board.canZoom());
            tools.add(b);
        }
        closer.setToolTipText("Closer to the board (+, or the mouse wheel)");
        closer.getAccessibleContext().setAccessibleName("Zoom in");
        closer.addActionListener(e -> board.zoom(1));
        farther.setToolTipText("Farther away (-); 0 shows the whole board again");
        farther.getAccessibleContext().setAccessibleName("Zoom out");
        farther.addActionListener(e -> board.zoom(-1));
        tools.add(speed);
        second.add(tools, BorderLayout.EAST);
        JPanel lines = transparent(new BorderLayout(0, 6));
        lines.add(second, BorderLayout.CENTER);
        computers.setFont(Theme.SMALL);
        computers.setBorder(BorderFactory.createEmptyBorder(6, 12, 6, 12));
        computers.setToolTipText("How fast the computer players play, up to instant (C)");
        computers.addActionListener(e -> {
            Speed.setComputers(Speed.computers().nextForComputers());
            showSpeed();
        });
        computers.setVisible(false);
        JPanel helpers = transparent(new GridLayout(1, 3, 6, 0));
        help.setOpaque(false);
        help.add(sense, "sense");
        help.add(queen, "queen");
        helpers.add(help);
        for (JButton b : List.of(sense, queen, away, clock)) {
            b.setFont(Theme.SMALL);
            b.setBorder(BorderFactory.createEmptyBorder(6, 4, 6, 4));
        }
        helpers.add(away);
        helpers.add(clock);
        sense.setToolTipText("The chances of your next roll, three times in a game (V)");
        queen.setToolTipText("Which piece the queen would move and why, three times in a game (Q)");
        away.setToolTipText("The computer plays for you until you are back (A)");
        clock.setToolTipText("How long an action may take: no limit, 30 or 60 seconds (T)");
        clock.addActionListener(e -> clockAt = (clockAt + 1) % CLOCKS.length);
        JPanel below = transparent(new BorderLayout(0, 6));
        below.add(helpers, BorderLayout.NORTH);
        below.add(computers, BorderLayout.SOUTH);
        lines.add(below, BorderLayout.SOUTH);
        top.add(lines, BorderLayout.SOUTH);
        top.setMaximumSize(new Dimension(Integer.MAX_VALUE, 148));
        side.add(top);
        side.add(Box.createVerticalStrut(10));
        side.add(buildTurnCard());
        side.add(Box.createVerticalStrut(10));
        side.add(buildPlayersCard());
        side.add(Box.createVerticalStrut(10));
        side.add(buildLogCard());
        for (Component c : side.getComponents()) ((JComponent) c).setAlignmentX(LEFT_ALIGNMENT);
        add(side, BorderLayout.EAST);
        bindKeys();
    }

    /**
     * R or Space rolls, 1 to 4 picks a piece, and Space, Enter or N goes to the next player
     * after a turn with no legal move (CR-14). P pauses, and Esc is Quit to menu, which asks
     * first (CR-29). The keys do the same as the buttons, so they only work when the matching
     * button is shown and enabled.
     */
    private void bindKeys() {
        setFocusable(true);
        key("R", roll);
        key("SPACE", roll, next);
        key("ENTER", next);
        key("N", next);
        key("P", pause);
        key("M", mute);
        key("S", speed);
        key("C", computers);
        key("V", sense);
        key("Q", queen);
        key("A", away);
        key("T", clock);
        for (String s : List.of("typed +", "typed =")) key(s, closer);
        key("typed -", farther);
        bindWholeBoard();
        key("ESCAPE", quit);
        for (int i = 0; i < Player.PIECES; i++) {
            // While the game is paused the numbers choose from the pause menu.
            key(String.valueOf(i + 1), pieceButtons[i], pauseButtons().get(i));
            key("NUMPAD" + (i + 1), pieceButtons[i], pauseButtons().get(i));
        }
    }

    private void bindWholeBoard() {
        getInputMap(WHEN_IN_FOCUSED_WINDOW).put(javax.swing.KeyStroke.getKeyStroke("typed 0"), "whole board");
        getActionMap().put("whole board", new javax.swing.AbstractAction() {
            private static final long serialVersionUID = 1L;

            @Override
            public void actionPerformed(java.awt.event.ActionEvent e) { board.zoom(0); }
        });
    }

    private void key(String stroke, JButton... buttons) { Theme.bindKey(this, stroke, buttons); }

    private JComponent buildTurnCard() {
        turnCard.setLayout(new BoxLayout(turnCard, BoxLayout.Y_AXIS));
        turnCard.setBorder(BorderFactory.createEmptyBorder(14, 18, 16, 18));
        turnCard.add(turnOf);
        turnCard.add(turnName);
        turnCard.add(turnColor);
        turnCard.add(Box.createVerticalStrut(12));

        diceRow.setOpaque(false);
        JPanel faces = transparent(new FlowLayout(FlowLayout.LEFT, 8, 0));
        faces.add(normalDie);
        faces.add(times);
        faces.add(boostDie);
        diceRow.add(faces, BorderLayout.WEST);
        diceRow.add(move, BorderLayout.EAST);
        turnCard.add(diceRow);
        turnCard.add(Box.createVerticalStrut(12));
        turnCard.add(instruction);
        turnCard.add(Box.createVerticalStrut(10));

        for (int i = 0; i < Player.PIECES; i++) {
            pieceButtons[i] = Theme.secondary("Piece " + (i + 1));
            pieceButtons[i].setFont(Theme.SMALL);
            pieceButtons[i].setBorder(BorderFactory.createEmptyBorder(8, 4, 8, 4));
            pieceRow.add(pieceButtons[i]);
        }
        turnCard.add(roll);
        turnCard.add(next);
        turnCard.add(computerPlays);
        turnCard.add(pieceRow);
        pauseMenu.setOpaque(false);
        pauseMenu.setVisible(false);
        for (JButton b : pauseButtons()) pauseMenu.add(b);
        goOn.addActionListener(e -> pause.doClick(0));
        turnCard.add(pauseMenu);
        turnCard.add(Box.createVerticalStrut(8));
        turnCard.add(shortcut);
        for (Component c : turnCard.getComponents()) ((JComponent) c).setAlignmentX(LEFT_ALIGNMENT);
        roll.setMaximumSize(new Dimension(Integer.MAX_VALUE, 48));
        next.setMaximumSize(new Dimension(Integer.MAX_VALUE, 48));
        computerPlays.setPreferredSize(roll.getPreferredSize());
        computerPlays.setMaximumSize(roll.getPreferredSize());
        pieceRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 40));
        diceRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 60));
        turnCard.setMaximumSize(new Dimension(Integer.MAX_VALUE, 330));
        return turnCard;
    }

    private JComponent buildPlayersCard() {
        Card card = new Card();
        card.setLayout(new BorderLayout(0, 8));
        card.setBorder(BorderFactory.createEmptyBorder(12, 16, 12, 16));
        card.add(Theme.label("Players", Theme.BODY_BOLD, Theme.TEXT), BorderLayout.NORTH);
        playerRows.setLayout(new BoxLayout(playerRows, BoxLayout.Y_AXIS));
        card.add(playerRows, BorderLayout.CENTER);
        card.setMaximumSize(new Dimension(Integer.MAX_VALUE, 230));
        return card;
    }

    private JComponent buildLogCard() {
        Card card = new Card();
        card.setLayout(new BorderLayout(0, 6));
        card.setBorder(BorderFactory.createEmptyBorder(12, 16, 12, 16));
        card.add(Theme.label("What happened", Theme.BODY_BOLD, Theme.TEXT), BorderLayout.NORTH);
        log.setEditable(false);
        log.setLineWrap(true);
        log.setWrapStyleWord(true);
        log.setFont(Theme.SMALL);
        log.setForeground(Theme.MUTED);
        log.setBackground(Theme.PANEL);
        log.setBorder(null);
        JScrollPane scroll = new JScrollPane(log);
        scroll.setBorder(null);
        Theme.darkScrollBars(scroll);
        card.add(scroll, BorderLayout.CENTER);
        return card;
    }

    /**
     * Redraws everything from the Model's current state.
     *
     * @param game    the game to show
     * @param message what just happened, added to the top of the log; may be null
     */
    public void render(Game game, String message) {
        endDraw();
        board.setGame(game);
        Player p = game.getCurrentPlayer();
        GamePhase phase = game.getPhase();
        boolean over = phase == GamePhase.GAME_OVER, robot = p.isComputer();
        Difficulty d = game.getDifficulty();
        difficulty.setText(name(d.name()) + (game.getMode() == GameMode.CLASSIC ? " board" : modeText(game)));

        turnCard.accent = over ? null : Colors.of(p.getColor());
        boolean paused = phase == GamePhase.PAUSED;
        turnOf.setText(over ? "Game over" : paused ? "Game paused, turn of" : "Turn of");
        turnName.setText(over ? game.getFinishOrder().get(0).getName() + " won" : p.getName());
        Theme.fit(turnName, NAME_ROOM);
        turnColor.setText(over ? " " : name(p.getColor().name()) + " pieces");

        boolean extraDie = d != Difficulty.EASY;
        times.setVisible(extraDie);
        boostDie.setVisible(extraDie);
        boolean rolled = phase != GamePhase.WAITING_FOR_ROLL && game.getLastRoll() != null;
        normalDie.setValue(rolled ? game.getLastRoll().normal() : 0);
        boostDie.setValue(rolled ? game.getLastRoll().multiplier() : 0);
        // The sum is told when the dice lie still, not before.
        String sum = rolled ? "Move " + game.getLastRoll().total() : " ";
        if (rolled && normalDie.isRolling()) move.setText(" ");
        normalDie.whenStill(() -> move.setText(sum));

        List<Piece> movable = phase == GamePhase.CHOOSING_PIECE ? game.legalMoves() : List.of();
        instruction.setText("<html><body style='width:225px'>" + switch (phase) {
            case WAITING_FOR_ROLL -> robot ? "The computer plays this turn." : "Roll the dice to start your turn.";
            case CHOOSING_PIECE -> robot ? "The computer chooses a piece." : movable.size() == 1 ? "Only one piece can move, so it moves by itself." : "Choose one of the " + movable.size() + " glowing pieces.";
            case NO_MOVE -> game.getNoMoveReason() + " The turn passes.";
            case ANSWERING_QUESTION -> robot ? "The computer thinks about a " + name(game.getPendingQuestion().getDifficulty().name()) + " question." : "Answer the question.";
            case CHOOSING_OPPONENT -> robot ? "The computer chooses an opponent." : "Choose the opponent to push back.";
            case GAME_OVER -> "Back to the menu to play again.";
            case PAUSED -> "The clock and the spiders are waiting.";
        } + "</body></html>");
        shortcut.setText(robot && !over && !paused ? "Press P to pause, or C to change their speed." : switch (phase) {
            case WAITING_FOR_ROLL -> GameWindow.isReady() ? "Or click the die, or press R or Space." : "Shortcut: press R or Space.";
            case NO_MOVE -> "Shortcut: press Enter or Space.";
            case PAUSED -> "Shortcut: press 1 to 4, or P to continue.";
            case CHOOSING_PIECE -> movable.size() == 1 ? " " : "Shortcut: press the piece number, or click it.";
            default -> " ";
        });
        // Pause stops the game time and every action until Resume (FR-5.11).
        pause.setText(paused ? "Resume" : "Pause");
        pause.setEnabled(!over && (robot || phase != GamePhase.ANSWERING_QUESTION));
        boolean watching = robot && !over && !paused;
        pauseMenu.setVisible(paused);
        for (JButton b : pauseButtons()) b.setEnabled(paused);
        diceRow.setVisible(!paused);
        computers.setVisible(game.getPlayers().stream().anyMatch(Player::isComputer));
        boolean gone = game.getPlayers().stream().anyMatch(Player::isAway);
        away.setText(gone ? "I'm back" : "Step away");
        away.setEnabled(gone || !over && !paused && !robot && phase != GamePhase.ANSWERING_QUESTION);
        sense.setEnabled(!paused && !robot && phase == GamePhase.WAITING_FOR_ROLL && sensesLeft > 0);
        helps.show(help, phase == GamePhase.CHOOSING_PIECE && !robot ? "queen" : "sense");
        queen.setEnabled(!paused && !robot && movable.size() > 1 && advicesLeft > 0);
        computerPlays.setVisible(watching);
        roll.setVisible(!watching && !paused && phase != GamePhase.CHOOSING_PIECE && phase != GamePhase.NO_MOVE);
        next.setVisible(!watching && phase == GamePhase.NO_MOVE);
        pieceRow.setVisible(!watching && phase == GamePhase.CHOOSING_PIECE);
        roll.setEnabled(phase == GamePhase.WAITING_FOR_ROLL && !robot);
        next.setEnabled(!robot);
        for (int i = 0; i < Player.PIECES; i++) {
            pieceButtons[i].setEnabled(!robot && movable.contains(p.getPiece(i + 1)));
        }
        turnCard.revalidate();
        turnCard.repaint();

        showPlayers(game);
        if (message != null && !message.isBlank()) log.insert(message + "\n\n", 0);
        // A long game would make the log, and every change of it, slower and slower.
        if (log.getDocument().getLength() > LOG_LENGTH) log.setText(log.getText().substring(0, log.getText().lastIndexOf("\n\n", LOG_LENGTH) + 2));
        log.setFont(Theme.styled(log.getText(), Theme.SMALL));
        log.setCaretPosition(0);
        // Keep the focus on the screen itself, so Space rolls instead of pressing a focused button.
        requestFocusInWindow();
    }

    /**
     * Shows the draw of the first player: the light runs from castle to castle, slower and slower, and stops at the player who starts.
     *
     * @param game a game in which nobody has rolled yet
     * @param done runs when the draw is over, or now if the screen cannot be seen
     */
    public void showDraw(Game game, Runnable done) {
        if (!isShowing() || Speed.current() == Speed.INSTANT) {
            done.run();
            return;
        }
        List<Player> all = game.getPlayers();
        int starter = all.indexOf(game.getCurrentPlayer());
        List<Integer> steps = drawSteps(all.size(), starter);
        afterDraw = done;
        turnOf.setText("Who starts first?");
        instruction.setText("The spiders draw the first player.");
        roll.setEnabled(false);
        computerPlays.setVisible(false);
        int[] at = {0};
        draw = new javax.swing.Timer(1, null);
        draw.addActionListener(e -> {
            if (at[0] > steps.size()) {
                render(game, null);
                return;
            }
            if (at[0] == steps.size()) {
                turnOf.setText("The first player is");
                board.sayStarter(all.get(starter));
                playSound(Sound.Effect.RIGHT);
                draw.setInitialDelay(Speed.current().of(STARTER_MS));
            } else {
                Player p = all.get(steps.get(at[0]));
                turnCard.accent = Colors.of(p.getColor());
                turnName.setText(p.getName());
                Theme.fit(turnName, NAME_ROOM);
                turnColor.setText(name(p.getColor().name()) + " pieces");
                turnCard.repaint();
                board.light(p);
                playSound(Sound.Effect.CLICK);
                double k = (at[0] + 1.0) / steps.size();
                draw.setInitialDelay(Speed.current().of((int) (70 + 330 * k * k * k)));
            }
            at[0]++;
            draw.restart();
        });
        draw.setRepeats(false);
        draw.start();
    }

    /** Whom the light passes: at least three times around, and it stops at the starter. */
    static List<Integer> drawSteps(int players, int starter) {
        int many = Math.max(12, 3 * players);
        while ((many - 1) % players != starter) many++;
        return java.util.stream.IntStream.range(0, many).mapToObj(i -> i % players).toList();
    }

    /** Ends the draw at once if it still runs, for example because the players pause or leave the game. */
    public void endDraw() {
        if (draw == null) return;
        draw.stop();
        draw = null;
        Runnable r = afterDraw;
        afterDraw = null;
        javax.swing.SwingUtilities.invokeLater(r);
    }

    /** @return for example ", quick", or in how many rounds the last player is out */
    static String modeText(Game game) {
        return switch (game.getMode()) {
            case CLASSIC -> "";
            case KNOCKOUT -> ", knockout in " + (GameMode.KNOCKOUT_ROUNDS - game.getRounds() % GameMode.KNOCKOUT_ROUNDS);
            default -> ", " + game.getMode().getTitle().toLowerCase(java.util.Locale.ROOT);
        };
    }

    private void showPlayers(Game game) {
        playerRows.removeAll();
        for (Player pl : game.getPlayers()) {
            long castle = count(pl, PieceState.IN_CASTLE), home = count(pl, PieceState.FINISHED);
            long onBoard = Player.PIECES - castle - home;
            boolean active = pl == game.getCurrentPlayer() && game.getPhase() != GamePhase.GAME_OVER;
            PlayerRow row = new PlayerRow(Colors.of(pl.getColor()), active);
            row.add(new Dot(Colors.of(pl.getColor()), active), BorderLayout.WEST);
            String counts = game.getKnockedOut().contains(pl) ? "out of the game" : castle + " in castle, " + onBoard + " on board, " + home + " home";
            row.add(nameAndCounts(pl, counts), BorderLayout.CENTER);
            if (pl.getLevel() != null) row.setToolTipText(pl.getLevel().getTitle() + ": " + pl.getLevel().getAbout());
            // The four pieces at a glance: faded in the castle, full color on the board, a gold ring when home.
            row.add(new PieceStrip(Colors.of(pl.getColor()), pl.getPieces().stream().map(Piece::getState).toList()), BorderLayout.EAST);
            row.setAlignmentX(LEFT_ALIGNMENT);
            playerRows.add(row);
        }
        playerRows.revalidate();
        playerRows.repaint();
    }

    /** Two labels, so that a name in Hebrew or Arabic changes neither the letters nor the order of the line under it. */
    private static JComponent nameAndCounts(Player pl, String counts) {
        boolean says = pl.isComputer() && !pl.getName().startsWith("Computer");
        JLabel name = Theme.label(pl.getName(), Theme.SMALL.deriveFont(java.awt.Font.BOLD), Theme.TEXT);
        Theme.fit(name, says ? ROW_ROOM - 52 : ROW_ROOM);
        JPanel first = transparent(new FlowLayout(FlowLayout.LEFT, 0, 0));
        first.add(name);
        if (says) {
            first.add(Box.createHorizontalStrut(6));
            first.add(Theme.label(pl.isAway() ? "away" : "computer", Theme.SMALL.deriveFont(11f), Theme.MUTED));
        }
        JPanel both = transparent(new GridLayout(2, 1));
        both.add(first);
        both.add(Theme.label(counts, Theme.SMALL.deriveFont(11f), Theme.MUTED));
        return both;
    }

    /** @param l runs when Spider Sense is clicked */
    public void onSense(ActionListener l) { sense.addActionListener(l); }
    /** @param l runs when Ask the queen is clicked */
    public void onQueen(ActionListener l) { queen.addActionListener(l); }
    /** @param l runs when Step away or I'm back is clicked */
    public void onAway(ActionListener l) { away.addActionListener(l); }
    /** @param l runs when the turn clock was changed; Swing calls the last listener first, so it runs after the change */
    public void onClock(ActionListener l) { clock.addActionListener(e -> javax.swing.SwingUtilities.invokeLater(() -> l.actionPerformed(e))); }

    private static long count(Player p, PieceState state) {
        return p.getPieces().stream().filter(x -> x.getState() == state).count();
    }

    private static String name(String upper) {
        return upper.charAt(0) + upper.substring(1).toLowerCase(Locale.ROOT);
    }

    private static JPanel transparent(LayoutManager layout) {
        JPanel p = layout == null ? new JPanel() : new JPanel(layout);
        p.setOpaque(false);
        return p;
    }

    /** @return the seconds for one action, or 0 without a limit (CR-51) */
    public int getClockSeconds() { return CLOCKS[clockAt]; }

    /** @param left the seconds that are left; it does nothing while the clock is off */
    public void showClock(int left) {
        clock.setText(getClockSeconds() == 0 ? "Clock: off" : "Clock: " + left);
        clock.setForeground(getClockSeconds() > 0 && left <= 5 ? Theme.ERROR : Theme.TEXT);
    }

    /** @param left how often the current player can still use Spider Sense */
    public void showSensesLeft(int left) {
        sensesLeft = left;
        sense.setText("Sense (" + left + ")");
        if (left <= 0) sense.setEnabled(false);
    }

    /** @param left how often the current player can still ask the queen */
    public void showAdvicesLeft(int left) {
        advicesLeft = left;
        queen.setText("Queen (" + left + ")");
        if (left <= 0) queen.setEnabled(false);
    }

    /**
     * Shows what the queen would do (CR-57).
     *
     * @param p the player who asked
     * @param a her advice
     * @return true if the player wants to do it at once
     */
    public boolean showAdvice(Player p, Model.Advice a) {
        board.pointAt(a.piece());
        return Dialogs.ask(this, "The queen says", p.getName() + ", move piece " + a.piece().getNumber() + ": " + a.why() + ".", "Move it", "I decide myself") == 0;
    }

    /** @param m the mood of the mother spider (CR-58) */
    public void showMood(Model.QueenMood m) { board.setMood(m); }

    /**
     * Shows what Spider Sense found (CR-49).
     *
     * @param p     the player who asked
     * @param lines the chances, one sentence each
     * @param left  how often this player can still use it
     */
    public void showSense(Player p, List<String> lines, int left) {
        showSensesLeft(left);
        Dialogs.ask(this, "Spider Sense", p.getName() + ", your next roll:\n\n" + String.join("\n", lines) + "\n\nThe chances of your roll are exact, the danger is an estimate.", "Close");
    }

    /**
     * Shows a person who is back what happened to them (CR-50).
     *
     * @param p     the person
     * @param lines the last events that name them
     */
    public void showMeanwhile(Player p, List<String> lines) {
        Dialogs.ask(this, "Welcome back, " + p.getName(), lines.isEmpty() ? "Nothing happened to you." : String.join("\n", lines), "Close");
    }

    /** Empties the log, for a new game. */
    public void clearLog() { log.setText(""); }

    /**
     * Shows a question and waits for an answer.
     *
     * @param q the question
     * @return the chosen answer, 1 to 4
     */
    public int askQuestion(Question q) {
        JDialog dialog = new JDialog(SwingUtilities.getWindowAncestor(this), "Question (" + q.getTopic() + ")",
                Dialog.ModalityType.APPLICATION_MODAL);
        int[] chosen = {0};
        JPanel panel = questionPanel(q, n -> {
            chosen[0] = n;
            dialog.dispose();
        });
        dialog.setContentPane(panel);
        // The question has to be answered; closing the window does nothing.
        dialog.setDefaultCloseOperation(JDialog.DO_NOTHING_ON_CLOSE);
        dialog.pack();
        dialog.setLocationRelativeTo(this);
        // Start with the focus on the panel, so no answer looks picked before the player chooses.
        dialog.addWindowListener(new WindowAdapter() {
            @Override
            public void windowOpened(WindowEvent e) { dialog.getContentPane().requestFocusInWindow(); }
        });
        // The countdown starts when the dialog is on the screen (FR-4.10).
        ((javax.swing.Timer) panel.getClientProperty(COUNTDOWN)).start();
        dialog.setVisible(true);
        return chosen[0];
    }

    /**
     * Shows the right answer and the reason for it (CR-56).
     *
     * @param q      the question that was answered
     * @param answer the given answer, or {@link Game#TIME_UP}
     * @param why    the reason, or an empty text
     */
    public void explain(Question q, int answer, String why) {
        String title = q.isCorrect(answer) ? "Right!" : answer == Game.TIME_UP ? "The time is up" : "Not this one";
        Dialogs.ask(this, title, explanation(q, why), "Go on");
    }

    static String explanation(Question q, String why) {
        int n = q.getCorrectAnswer();
        return "The answer is " + (char) ('A' + n - 1) + ": " + q.getAnswers().get(n - 1) + (why.isEmpty() ? "" : "\n\n" + why);
    }

    /** Client property of the question panel that holds its countdown timer. */
    static final String COUNTDOWN = "countdown";

    /**
     * Asks the current player which opponent the push surprise sends back (CR-06).
     * The choice has to be made; closing the window does nothing.
     *
     * @param chooser the current player
     * @param targets the opponents that can be pushed back
     * @return the chosen opponent
     */
    public Player askOpponent(Player chooser, List<Player> targets) {
        JDialog dialog = new JDialog(SwingUtilities.getWindowAncestor(this), "Push an opponent",
                Dialog.ModalityType.APPLICATION_MODAL);
        Player[] chosen = {targets.get(0)};
        dialog.setContentPane(opponentPanel(chooser, targets, pl -> {
            chosen[0] = pl;
            dialog.dispose();
        }));
        dialog.setDefaultCloseOperation(JDialog.DO_NOTHING_ON_CLOSE);
        dialog.pack();
        dialog.setLocationRelativeTo(this);
        dialog.setVisible(true);
        return chosen[0];
    }

    /**
     * The inside of the push dialog: one button per opponent that can be pushed back,
     * with the opponent's color.
     *
     * @param chooser the current player
     * @param targets the opponents to choose from
     * @param choice  gets the chosen opponent
     * @return the panel
     */
    static JPanel opponentPanel(Player chooser, List<Player> targets, Consumer<Player> choice) {
        JPanel panel = new JPanel(new BorderLayout(0, 16));
        panel.setBackground(Theme.INK);
        panel.setBorder(BorderFactory.createEmptyBorder(22, 24, 24, 24));
        panel.add(Theme.label(wrapped(Theme.english(chooser.getName()
                + ", choose an opponent. Their piece that is furthest along goes back half a Normal die roll, rounded up."), Theme.BODY_BOLD, 360),
                Theme.BODY_BOLD, Theme.TEXT), BorderLayout.NORTH);
        JPanel rows = transparent(new GridLayout(targets.size(), 1, 0, 8));
        int number = 1;
        for (Player pl : targets) {
            JPanel row = transparent(new BorderLayout(10, 0));
            row.add(new Dot(Colors.of(pl.getColor()), false), BorderLayout.WEST);
            JButton b = Theme.primary(number + "   " + pl.getName() + " (" + name(pl.getColor().name()) + ")");
            b.getAccessibleContext().setAccessibleName(pl.getName());
            b.addActionListener(e -> choice.accept(pl));
            // The number keys choose too (CR-29).
            Theme.bindKey(panel, String.valueOf(number), b);
            Theme.bindKey(panel, "NUMPAD" + number, b);
            row.add(b, BorderLayout.CENTER);
            rows.add(row);
            number++;
        }
        panel.add(rows, BorderLayout.CENTER);
        String keys = switch (targets.size()) {
            case 1 -> "Click the opponent or press 1.";
            case 2 -> "Click an opponent or press 1 or 2.";
            default -> "Click an opponent or press 1 to " + targets.size() + ".";
        };
        panel.add(Theme.label(keys, Theme.SMALL, Theme.MUTED), BorderLayout.SOUTH);
        return panel;
    }

    /**
     * The inside of the question dialog (EI-UI-3): the question and four answers labeled A to D,
     * picked with the mouse or the keys A to D. Long answers wrap, so the dialog stays narrow.
     * The correct answer is not shown here. A countdown of {@link Game#QUESTION_SECONDS} seconds
     * runs in the corner; when it reaches 0 the answer is {@link Game#TIME_UP} (FR-4.10, CR-27).
     * The countdown is a Swing timer kept as the panel's {@link #COUNTDOWN} client property; the
     * dialog starts it.
     *
     * @param q      the question
     * @param answer gets the chosen answer, 1 to 4
     * @return the panel
     */
    static JPanel questionPanel(Question q, IntConsumer given) {
        JPanel normal = questionPanel(q, given, 440, 190);
        return normal.getPreferredSize().height <= TALLEST ? normal : questionPanel(q, given, 660, 300);
    }

    /** The same window with this much room for the question and for one answer. */
    private static JPanel questionPanel(Question q, IntConsumer given, int width, int half) {
        JLabel clock = Theme.label(countdownText(Game.QUESTION_SECONDS), Theme.BODY_BOLD, Theme.TEXT);
        int[] left = {Game.QUESTION_SECONDS};
        boolean[] done = {false};
        javax.swing.Timer timer = new javax.swing.Timer(1000, null);
        // Only the first answer counts: a click, a key, or the time running out.
        IntConsumer answer = n -> {
            if (done[0]) return;
            done[0] = true;
            timer.stop();
            given.accept(n);
        };
        timer.addActionListener(e -> {
            left[0]--;
            clock.setText(countdownText(left[0]));
            if (left[0] <= 10) clock.setForeground(Theme.ERROR);
            if (left[0] <= 0) answer.accept(Game.TIME_UP);
        });
        JPanel panel = new JPanel(new BorderLayout(0, 18));
        panel.putClientProperty(COUNTDOWN, timer);
        panel.setFocusable(true);
        panel.setBackground(Theme.INK);
        panel.setBorder(BorderFactory.createEmptyBorder(22, 24, 24, 24));
        JPanel top = transparent(null);
        top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));
        top.add(Theme.label(wrapped(q.getTopic() + ", " + name(q.getDifficulty().name()), Theme.SMALL, width), Theme.SMALL, Theme.MUTED));
        top.add(Box.createVerticalStrut(6));
        top.add(Theme.label(wrapped(q.getText(), Theme.HEADING, width), Theme.HEADING, Theme.TEXT));
        panel.add(top, BorderLayout.NORTH);

        JPanel grid = transparent(new GridLayout(2, 2, 10, 10));
        List<String> answers = q.getAnswers();
        for (int i = 0; i < answers.size(); i++) {
            int n = i + 1;
            char letter = (char) ('A' + i);
            JButton b = Theme.secondary("<html><body style='width:" + half + "px'><b>" + letter + "</b>&nbsp;&nbsp;" + escape(Theme.breakable(answers.get(i), Theme.BODY, half + 15)) + "</body></html>");
            b.setFont(Theme.BODY);
            b.setHorizontalAlignment(SwingConstants.LEFT);
            b.getAccessibleContext().setAccessibleName(letter + ": " + answers.get(i));
            b.addActionListener(e -> answer.accept(n));
            grid.add(b);
            String key = String.valueOf(letter);
            panel.getInputMap(WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(key), "answer " + key);
            panel.getActionMap().put("answer " + key, new AbstractAction() {
                private static final long serialVersionUID = 1L;

                @Override
                public void actionPerformed(ActionEvent e) { b.doClick(); }
            });
        }
        panel.add(grid, BorderLayout.CENTER);
        JPanel bottom = transparent(new BorderLayout());
        bottom.add(Theme.label("Click an answer or press A, B, C or D.", Theme.SMALL, Theme.MUTED), BorderLayout.WEST);
        clock.getAccessibleContext().setAccessibleName("Time left");
        bottom.add(clock, BorderLayout.EAST);
        panel.add(bottom, BorderLayout.SOUTH);
        return panel;
    }

    /**
     * @param seconds seconds left to answer
     * @return for example "0:30 left"
     */
    static String countdownText(int seconds) {
        int s = Math.max(0, seconds);
        return s / 60 + ":" + String.format(Locale.ROOT, "%02d", s % 60) + " left";
    }


    private static String escape(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\n", "<br>");
    }

    /** A label with a fixed width, which is a little more in the window than in HTML. */
    private static String wrapped(String text, java.awt.Font font, int width) {
        return "<html><body style='width:" + width + "px'>" + escape(Theme.breakable(text, font, width * 5 / 4)) + "</body></html>";
    }

    /** @param text a message to show in a dialog */
    public void showMessage(String text) { Dialogs.ask(this, "Spider Ludo", text, "OK"); }

    /** @param l runs when Roll dice is clicked */
    public void onRoll(ActionListener l) { roll.addActionListener(l); }

    /** @param l gets the piece number (1-4) when a piece is picked with its button, its key or on the board */
    public void onPiece(IntConsumer l) {
        for (int i = 0; i < Player.PIECES; i++) {
            int n = i + 1;
            pieceButtons[i].addActionListener(e -> l.accept(n));
        }
        board.onPieceClick(l);
    }

    /** @param l runs when Next player is clicked after a turn with no legal move */
    public void onNext(ActionListener l) { next.addActionListener(l); }

    /** @param l runs when Quit to menu is clicked */
    public void onQuit(ActionListener l) { quit.addActionListener(l); }

    /** @param l runs when Pause or Resume is clicked, or P is pressed */
    public void onPause(ActionListener l) { pause.addActionListener(l); }

    /** @return where the panel on the right lies: the part of this screen that changes during a game */
    java.awt.Rectangle sidePlace() { return side.getBounds(); }

    private List<JButton> pauseButtons() { return List.of(goOn, save, saveAndLeave, leave); }

    /** @param l runs when Save is chosen in the pause menu; the players stay in the game */
    public void onSave(ActionListener l) { save.addActionListener(l); }

    /** @param l runs when Save and leave is chosen in the pause menu */
    public void onSaveAndLeave(ActionListener l) { saveAndLeave.addActionListener(l); }

    /** @param l runs when Leave without saving is chosen in the pause menu */
    public void onLeave(ActionListener l) { leave.addActionListener(l); }

    /** Says in the pause menu that the game is saved. */
    public void showSaved() { shortcut.setText("Saved. Continue, or leave and finish it later."); }

    /** @return the text on the pause button: Pause, or Resume while the game is paused */
    public String getPauseText() { return pause.getText(); }

    /** @return true when the pause button can be used */
    public boolean isPauseEnabled() { return pause.isEnabled(); }

    private void showSpeed() {
        computers.setText("Computers: " + Speed.computers().shown());
        computers.getAccessibleContext().setAccessibleName("Speed of the computer players: " + Speed.computers().shown());
        speed.setText("Speed: " + Speed.people().shown());
        speed.getAccessibleContext().setAccessibleName(speed.getText());
    }

    /** @return the text on the speed button, for example Speed: Fast */
    public String getSpeedText() { return speed.getText(); }

    /** Mute, or Sound on when the sound is off (EI-UI-10). */
    void toggleSound() {
        mute.toggle();
    }

    /** @return the text on the sound button: Mute, or Sound on while the sound is off */
    public String getMuteText() { return mute.getText(); }

    /**
     * Plays a game sound, unless the sound is off (EI-UI-10).
     *
     * @param effect which sound
     */
    public void playSound(Sound.Effect effect) {
        // With instant computers the sounds of many turns would come at the same time.
        if (Speed.current() != Speed.INSTANT || effect == Sound.Effect.WIN) Sound.play(effect);
    }

    /**
     * Runs something once the pieces on the board stopped walking, so a question or the end screen
     * opens after the piece arrived (EI-UI-10). If nothing walks, it runs right after the current event.
     *
     * @param r what to run
     */
    public void afterMoves(Runnable r) { board.whenStill(r); }

    /** @return true when no piece is walking on the board */
    public boolean areMovesDone() { return board.isStill(); }

    /** What the players chose when leaving a running game (FR-5.12, FR-5.15). */
    public enum LeaveChoice { SAVE, LEAVE, STAY }

    /**
     * Asks before leaving a game that is still running (FR-5.12), and offers to save it for later (FR-5.15).
     * Esc or closing the dialog means Cancel.
     *
     * @return save and leave, leave without saving, or stay in the game
     */
    public LeaveChoice askLeave() {
        int answer = Dialogs.ask(this, "Leave this game?", "It has not ended, so it will not go into the history. "
                + "Save it to finish it later with Resume game in the main menu.", "Save and leave", "Leave without saving", "Cancel");
        return answer == 0 ? LeaveChoice.SAVE : answer == 1 ? LeaveChoice.LEAVE : LeaveChoice.STAY;
    }

    /**
     * Asks before a new save replaces the game that is already saved (FR-5.15).
     *
     * @param saved the saved game, as the main menu describes it
     * @return true to replace it
     */
    public boolean confirmReplaceSave(String saved) {
        return Dialogs.ask(this, "Save the game", "Another game is already saved (" + saved + "). Replace it with this one?", "Replace it", "Cancel") == 0;
    }

    /**
     * Says that the game could not be saved; the players stay in the game.
     *
     * @param reason why the file could not be written
     */
    public void showSaveError(String reason) {
        Dialogs.ask(this, "Save the game", "The game could not be saved: " + reason + "\nYou are still in the game.", "OK");
    }

    /** A plate of black stone in a thin gold frame, with a web in its corner. With an accent it glows in that color. */
    private static class Card extends JPanel {
        private static final long serialVersionUID = 1L;
        private static final double CORNER = 12;
        /** The color of the player whose turn it is, or null. */
        Color accent;

        Card() { setOpaque(false); }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            int w = getWidth(), h = getHeight();
            java.awt.Shape plate = Frame.cut(1, 1, w - 2.0, h - 2.0, CORNER);
            g.setPaint(new java.awt.GradientPaint(0, 0, new Color(27, 26, 31, 236), 0, h, new Color(11, 10, 13, 236)));
            g.fill(plate);
            Graphics2D in = (Graphics2D) g.create();
            in.clip(plate);
            if (accent != null) {
                in.setPaint(new java.awt.RadialGradientPaint(0, 0, Math.max(w, h) * 1.05f, new float[] {0, 0.55f, 1},
                        new Color[] {clear(accent, 170), clear(accent, 60), clear(accent, 0)}));
                in.fillRect(0, 0, w, h);
                in.setColor(Depth.light(accent, 0.25f));
                in.fillRect(0, 0, 4, h);
            }
            web(in, w);
            in.dispose();
            g.setPaint(new java.awt.GradientPaint(0, 0, accent == null ? Frame.GOLD : Depth.light(accent, 0.4f), 0, h, Frame.GOLD_DARK));
            g.setStroke(new java.awt.BasicStroke(1.2f));
            g.draw(plate);
            g.dispose();
        }

        /** Threads from the upper right corner. */
        private static void web(Graphics2D g, int w) {
            g.setStroke(new java.awt.BasicStroke(0.9f));
            for (int i = 0; i <= 5; i++) {
                double a = Math.PI / 2 + Math.PI / 10 * i;
                g.setColor(new Color(236, 226, 204, 46));
                g.draw(new java.awt.geom.Line2D.Double(w, 0, w + 92 * Math.cos(a), 92 * Math.sin(a)));
                for (int ring = 1; ring <= 5 && i > 0; ring++) {
                    double r = 16.5 * ring, b = a - Math.PI / 10, m = a - Math.PI / 20;
                    g.setColor(new Color(236, 226, 204, 50 - 7 * ring));
                    g.draw(new java.awt.geom.QuadCurve2D.Double(w + r * Math.cos(b), r * Math.sin(b), w + 0.88 * r * Math.cos(m), 0.88 * r * Math.sin(m),
                            w + r * Math.cos(a), r * Math.sin(a)));
                }
            }
        }

        private static Color clear(Color c, int alpha) { return new Color(c.getRed(), c.getGreen(), c.getBlue(), alpha); }
    }

    /** One line of the players list; the active player's line is lit, with a bar in their color. */
    private static class PlayerRow extends JPanel {
        private static final long serialVersionUID = 1L;
        private final Color color;
        private final boolean active;

        PlayerRow(Color color, boolean active) {
            super(new BorderLayout(10, 0));
            this.color = color;
            this.active = active;
            setOpaque(false);
            setBorder(BorderFactory.createEmptyBorder(5, 8, 5, 8));
        }

        @Override
        protected void paintComponent(Graphics g0) {
            if (!active) return;
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(new Color(255, 255, 255, 18));
            g.fillRoundRect(0, 0, getWidth(), getHeight(), 12, 12);
            g.setColor(color);
            g.fillRoundRect(0, 4, 4, getHeight() - 8, 4, 4);
            g.dispose();
        }
    }

    /** A player's four pieces as small spiders, so the race can be read at a glance. */
    static class PieceStrip extends JComponent {
        private static final long serialVersionUID = 1L;
        private static final Color GOLD = new Color(0xE0B25C);
        private final Color color;
        private final List<PieceState> states;

        PieceStrip(Color color, List<PieceState> states) {
            this.color = color;
            this.states = states;
            setPreferredSize(new Dimension(4 * 24 + 4, 32));
            long home = states.stream().filter(s -> s == PieceState.FINISHED).count();
            setToolTipText(home + " of 4 pieces home");
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);   // no rounding to whole pixels
            int y = getHeight() / 2 + 1;
            for (int i = 0; i < states.size(); i++) {
                int x = 14 + i * 24;
                PieceState s = states.get(i);
                if (s == PieceState.FINISHED) {
                    g.setColor(GOLD);
                    g.setStroke(new java.awt.BasicStroke(2f));
                    g.drawOval(x - 11, y + 2, 22, 8);
                }
                Color c = s == PieceState.IN_CASTLE ? Theme.mix(color, Theme.PANEL, 0.38f) : color;
                Depth.spider(g, x, y, 24, c, 0, false);
            }
            g.dispose();
        }
    }

    /** The color dot in the players list; the active player's dot has a ring. */
    private static class Dot extends JComponent {
        private static final long serialVersionUID = 1L;
        private final Color color;
        private final boolean active;

        Dot(Color color, boolean active) {
            this.color = color;
            this.active = active;
            setPreferredSize(new Dimension(24, 24));
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int y = (getHeight() - 20) / 2;
            g.setColor(color);
            g.fillOval(2, y + 2, 16, 16);
            if (active) {
                g.setColor(Theme.TEXT);
                g.drawOval(0, y, 20, 20);
            }
            g.dispose();
        }
    }
}
