package View;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.ActionListener;
import java.awt.event.KeyEvent;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.SwingConstants;

/**
 * The first screen (FR-1.01, EI-UI-1): New game, Game history, Question management and Exit,
 * plus How to play for first-time players. The mother spider waits on the right (CR-40).
 */
public class MainMenuView extends JPanel {
    private static final long serialVersionUID = 1L;

    private final MenuItem newGame = option("New game", "2 to 4 players, people or computers", KeyEvent.VK_N);
    /** Shown only while a game is saved (FR-5.15). */
    private final MenuItem resume = option("Resume game", "", KeyEvent.VK_R);
    private final JButton watch = option("Watch a game", "The four computer characters play each other", KeyEvent.VK_W);
    private final JButton history = option("Game history", "Winners, difficulty and time of past games", KeyEvent.VK_H);
    private final JButton stats = option("Player statistics", "Wins, top-3 places and fastest wins of each player", KeyEvent.VK_S);
    private final JButton practice = option("Practice", "The questions you got wrong, your topics and trophies", KeyEvent.VK_T);
    private final JButton settings = Theme.secondary("Settings");
    private final JButton rules = option("How to play", "The rules and the keyboard keys", KeyEvent.VK_P);
    private final JButton questions = option("Question management", "For the administrator: add, edit and delete questions", KeyEvent.VK_Q);
    private final JButton exit = option("Exit", "Close Spider Ludo", KeyEvent.VK_E);

    private final SoundButton sound = new SoundButton();

    /** Builds the menu. */
    public MainMenuView() {
        super(new BorderLayout());
        setBackground(Theme.INK);
        setBorder(BorderFactory.createEmptyBorder(40, 64, 36, 48));

        JPanel left = new JPanel();
        left.setOpaque(false);
        left.setLayout(new BoxLayout(left, BoxLayout.Y_AXIS));
        left.add(new Frame.Title("Spider Ludo", 74f));
        left.add(Box.createVerticalStrut(6));
        left.add(Theme.label("Answer the questions. Bring all four spiders home first.", Theme.BODY, Theme.TEXT));
        left.add(Box.createVerticalStrut(30));
        bindArrows();
        Theme.bindKey(this, "M", sound);
        resume.setVisible(false);
        for (JButton b : allOptions()) {
            b.setAlignmentX(LEFT_ALIGNMENT);
            left.add(b);
        }
        JPanel west = new JPanel(new GridBagLayout());
        west.setOpaque(false);
        west.add(left);
        add(west, BorderLayout.WEST);

        JPanel corner = new JPanel(new BorderLayout());
        corner.setOpaque(false);
        JPanel top = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.RIGHT, 0, 0));
        top.setOpaque(false);
        settings.setFont(Theme.SMALL);
        settings.setBorder(BorderFactory.createEmptyBorder(6, 12, 6, 12));
        top.add(settings);
        top.add(Box.createHorizontalStrut(8));
        top.add(sound);
        corner.add(top, BorderLayout.NORTH);
        add(corner, BorderLayout.CENTER);
        if (GameWindow.isReady()) MenuScene.over(this);
        else corner.add(new SpiderPicture(this), BorderLayout.CENTER);
    }

    private JButton[] allOptions() { return new JButton[] {newGame, resume, watch, history, stats, practice, rules, questions, exit}; }

    /** The options that are shown, in order; the arrow keys walk through them (CR-29). */
    private JButton[] options() {
        return java.util.Arrays.stream(allOptions()).filter(JButton::isVisible).toArray(JButton[]::new);
    }

    private void bindArrows() {
        getInputMap(WHEN_IN_FOCUSED_WINDOW).put(javax.swing.KeyStroke.getKeyStroke("ENTER"), "enter");
        getActionMap().put("enter", new javax.swing.AbstractAction() {
            private static final long serialVersionUID = 1L;

            @Override
            public void actionPerformed(java.awt.event.ActionEvent e) {
                for (JButton b : options()) if (b.isFocusOwner()) b.doClick();
            }
        });
        for (String[] k : new String[][] {{"UP", "-1"}, {"DOWN", "1"}}) {
            int step = Integer.parseInt(k[1]);
            getInputMap(WHEN_IN_FOCUSED_WINDOW).put(javax.swing.KeyStroke.getKeyStroke(k[0]), "arrow " + k[0]);
            getActionMap().put("arrow " + k[0], new javax.swing.AbstractAction() {
                private static final long serialVersionUID = 1L;

                @Override
                public void actionPerformed(java.awt.event.ActionEvent e) {
                    JButton[] all = options();
                    int at = -1;
                    for (int i = 0; i < all.length; i++) if (all[i].isFocusOwner()) at = i;
                    all[nextOption(at, step, all.length)].requestFocusInWindow();
                }
            });
        }
    }

    /**
     * @param at    the option that has the focus, or -1 if none has it
     * @param step  -1 for up, 1 for down
     * @param count how many options there are
     * @return the option to move to; the list wraps around at both ends
     */
    static int nextOption(int at, int step, int count) {
        if (at < 0) return step > 0 ? 0 : count - 1;
        return Math.floorMod(at + step, count);
    }

    private static MenuItem option(String title, String hint, int key) {
        MenuItem b = new MenuItem(title, hint);
        b.setMnemonic(key);
        return b;
    }

    /** @param l runs when New game is chosen */
    public void onNewGame(ActionListener l) { newGame.addActionListener(l); }

    /** @param l runs when Resume game is chosen */
    public void onResume(ActionListener l) { resume.addActionListener(l); }

    /**
     * Shows or hides Resume game (FR-5.15).
     *
     * @param saved the saved game, for example "Medium, 3 players, saved 26/12/2026 18:40", or null if none is saved
     */
    public void setSavedGame(String saved) {
        resume.setVisible(saved != null);
        if (saved != null) resume.setHint(saved);
        revalidate();
        repaint();
    }

    /** @return true while Resume game is shown */
    public boolean isResumeShown() { return resume.isVisible(); }

    /** @param l runs when Practice is chosen (CR-54) */
    public void onPractice(ActionListener l) { practice.addActionListener(l); }
    /** @param l runs when Settings is clicked (CR-55) */
    public void onSettings(ActionListener l) { settings.addActionListener(l); }

    /** @param l runs when Watch a game is chosen (CR-52) */
    public void onWatch(ActionListener l) { watch.addActionListener(l); }

    /** @param l runs when Game history is chosen */
    public void onHistory(ActionListener l) { history.addActionListener(l); }

    /** @param l runs when Player statistics is chosen */
    public void onStats(ActionListener l) { stats.addActionListener(l); }

    /** @param l runs when How to play is chosen */
    public void onRules(ActionListener l) { rules.addActionListener(l); }

    /** @param l runs when Question management is chosen */
    public void onQuestions(ActionListener l) { questions.addActionListener(l); }

    /** @param l runs when Exit is chosen */
    public void onExit(ActionListener l) { exit.addActionListener(l); }

    /** Puts the keyboard focus on New game, so Enter starts a game. */
    public void focusFirst() { newGame.requestFocusInWindow(); }
}
