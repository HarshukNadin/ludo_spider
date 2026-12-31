package View;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.ActionListener;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;

/** How to play: every rule on a card with a picture, for first-time players (CR-13, EI-UI-5). */
public class RulesView extends JPanel {
    private static final long serialVersionUID = 1L;

    static final String[][] RULES = {
        {"Goal", "Bring all four pieces from your castle to the Final Home in the center. "
                + "Places go by who finishes first, and the game ends when one player is left."},
        {"Getting out", "You need a 6 on the normal die to put a piece on your start square, the square in your color next to your castle. "
                + "If no piece is out and you roll 1 to 5, the turn passes."},
        {"Outer routes", "Medium adds a ring of 64 squares around the board, and Hard a second ring of 72. "
                + "Your start square is the outer corner next to your castle. Walk clockwise; at an arrow in your color, "
                + "step one ring inward and go around it, until the arrow that leads into your home path."},
        {"Moving", "Pick any piece that can move. On Medium you also roll a Boost die (1-3), on Hard an UltraBoost die (1-6): "
                + "pieces on the shared route move normal × boost. Pieces in your home path use the normal die only."},
        {"Rolling a 6", "A 6 gives you another roll. Three 6s in a row cancel the third roll and the turn passes."},
        {"Capturing", "Land on a square with one opponent piece and it goes back to its castle. "
                + "Start, protection squares (with a web) and surprise squares are safe."},
        {"Double Block", "Two of your pieces on one square make a wall. Opponents can't land on it or pass it, "
                + "forward or back, so they stop on the square before it."},
        {"Getting home", "You need the exact number to reach the Final Home. If it is too big, move another piece or the turn passes."},
        {"Question squares", "Answer a question about software engineering. Green squares ask easy questions, yellow medium "
                + "and red hard ones. They move you 1, 2 or 3 steps: forward if you are right, back if you are wrong. You have 30 seconds; "
                + "no answer counts as wrong."},
        {"Surprise squares", "Something random happens: a jump to the Final Home, a push for an opponent, back to the castle, "
                + "3 steps back, a lost turn, or an extra turn with the UltraBoost die."},
        {"Computer players", "On the New game screen choose Person or Computer for each player. The computer rolls, moves and answers by itself; "
                + "click Computer again for another character, from Spiderling to Black Widow. A game can also have only computers."},
        {"Speed", "The Speed button on the game screen makes everything slow, normal, fast or very fast. The 30 seconds for a question stay the same. Computer players have their own speed, up to instant."},
        {"Pause", "The game and its clock stop. Continue, save and stay, save and leave, or leave without saving."},
        {"The 3D board", "Keep the mouse on a square to read what it does. Drag to look around. Zoom in and out with the wheel, the + and - buttons or the keys + and -; 0 or a double click shows the whole board again. "
                + "Click the die to roll and a glowing spider to move it. Try the lanterns and the mother spider."},
        {"Ways to win", "Classic: all four spiders home. Quick: two spiders home. Knockout: every 10 rounds the last player is out. "
                + "2 against 2: partners sit in opposite corners and do not capture each other."},
        {"Help in a game", "Spider Sense tells the chances of your next roll. Ask the queen which spider she would move and why. You have each of them three times. "
                + "Step away lets the computer play for you, and the clock limits every action."},
        {"The queen's mood", "Every capture makes the mother spider angrier: a red light grows under her. Quiet turns calm her. She does not change the rules."},
        {"After the game", "The race shows the whole game again, with awards, spider titles, the queen's tale and a web map of the squares. "
                + "In the menu you can practice the questions you got wrong and collect trophies."},
    };

    /** The keys, separated by spaces, and what they do. */
    static final String[][] KEYS = {
        {"R Space", "Roll the dice"}, {"1 2 3 4", "Move that piece"},
        {"Enter N", "Pass the turn"}, {"A B C D", "Answer a question"},
        {"1 2 3", "Pick who to push"}, {"P", "Pause the game"},
        {"M", "Sound on or off"}, {"S", "Change the speed"}, {"C", "Speed of the computers"},
        {"V", "Spider Sense"}, {"Q", "Ask the queen"}, {"A", "Step away and come back"}, {"T", "Turn clock"},
        {"+ \u2212", "Zoom in and out"}, {"0", "See the whole board"},
        {"\u2191 \u2193 Enter", "Choose in the menu"}, {"Esc", "Go back; a game asks first"},
    };

    private static final int SIDE = 20;
    private final JButton back = Theme.secondary("Back to menu");

    private static JPanel keyboard() {
        JPanel all = new JPanel(new java.awt.GridLayout(0, 3, 8, 10));
        all.setOpaque(false);
        for (String[] k : KEYS) {
            JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
            row.setOpaque(false);
            for (String key : k[0].split(" ")) row.add(new Frame.KeyCap(key));
            row.add(Theme.label("  " + k[1], Theme.BODY, Theme.MUTED));
            all.add(row);
        }
        return all;
    }

    /** The texts of the cards; they are as wide as the window lets them be. */
    private final JLabel[] texts = new JLabel[RULES.length];
    private int fitted;

    private JPanel card(int i) {
        JPanel card = new Frame.Plate(new BorderLayout(20, 0));
        card.setBorder(BorderFactory.createEmptyBorder(16, 18, 16, SIDE));
        JPanel picture = new JPanel(new BorderLayout());
        picture.setOpaque(false);
        picture.add(new RulePicture(RulePicture.Kind.values()[i]), BorderLayout.NORTH);
        card.add(picture, BorderLayout.WEST);
        JPanel words = new JPanel(new BorderLayout(0, 4));
        words.setOpaque(false);
        words.add(Theme.label(RULES[i][0], Theme.HEADING, Frame.GOLD_LIGHT), BorderLayout.NORTH);
        texts[i] = Theme.label(" ", Theme.BODY, Theme.TEXT);
        texts[i].setVerticalAlignment(JLabel.TOP);
        words.add(texts[i], BorderLayout.CENTER);
        card.add(words, BorderLayout.CENTER);
        return card;
    }

    /** Breaks the lines so that two cards fit next to each other. */
    private void fit(int width) {
        int text = width / 2 - 14 - 18 - RulePicture.SIZE - 20 - SIDE - 16;
        int css = (int) (text / 1.3);   // a px of an HTML label is 1.3 times as wide as one of the screen
        if (css < 120 || css == fitted) return;
        fitted = css;
        for (int i = 0; i < texts.length; i++) texts[i].setText("<html><body style='width:" + css + "px'>" + RULES[i][1] + "</body></html>");
    }

    /** Builds the rules screen. */
    public RulesView() {
        super(new BorderLayout());
        Theme.bindKey(this, "ESCAPE", back);   // Esc goes back (CR-29)
        setBackground(Theme.INK);
        setBorder(BorderFactory.createEmptyBorder(40, 64, 32, 64));

        JPanel head = new JPanel(new BorderLayout());
        head.setOpaque(false);
        head.add(Theme.title("How to play"), BorderLayout.NORTH);
        head.add(Theme.label("Everything you need for your first game.", Theme.BODY, Theme.MUTED), BorderLayout.SOUTH);
        head.setBorder(BorderFactory.createEmptyBorder(0, 0, 24, 0));
        add(head, BorderLayout.NORTH);

        JPanel list = new JPanel(new GridBagLayout());
        list.setOpaque(false);
        GridBagConstraints c = new GridBagConstraints();
        c.fill = GridBagConstraints.BOTH;
        c.weightx = 1;
        c.insets = new Insets(0, 0, 14, 14);
        for (int i = 0; i < RULES.length; i++) {
            c.gridx = i % 2;
            c.gridy = i / 2;
            list.add(card(i), c);
        }
        c.gridx = 0;
        c.gridy++;
        c.gridwidth = 2;
        JPanel keys = new Frame.Plate(new BorderLayout(0, 14));
        keys.setBorder(BorderFactory.createEmptyBorder(18, 22, 20, 22));
        JLabel title = Theme.label("Keyboard", Theme.HEADING, Frame.GOLD_LIGHT);
        keys.add(title, BorderLayout.NORTH);
        keys.add(keyboard(), BorderLayout.CENTER);
        list.add(keys, c);
        // As wide as the window, so nothing is cut off on the right.
        class Page extends JPanel implements javax.swing.Scrollable {
            private static final long serialVersionUID = 1L;

            Page() { super(new BorderLayout()); }

            @Override
            public java.awt.Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }

            @Override
            public int getScrollableUnitIncrement(java.awt.Rectangle r, int orientation, int direction) { return 24; }

            @Override
            public int getScrollableBlockIncrement(java.awt.Rectangle r, int orientation, int direction) { return r.height - 40; }

            @Override
            public boolean getScrollableTracksViewportWidth() { return true; }

            @Override
            public boolean getScrollableTracksViewportHeight() { return false; }
        }
        JPanel wrap = new Page();
        wrap.setOpaque(false);
        wrap.add(list, BorderLayout.NORTH);
        JScrollPane scroll = new JScrollPane(wrap);
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.setBorder(null);
        scroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.getViewport().addComponentListener(new java.awt.event.ComponentAdapter() {
            @Override
            public void componentResized(java.awt.event.ComponentEvent e) { fit(scroll.getViewport().getWidth()); }
        });
        fit(1040);
        Theme.darkScrollBars(scroll);
        add(scroll, BorderLayout.CENTER);

        JPanel bottom = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        bottom.setOpaque(false);
        bottom.setBorder(BorderFactory.createEmptyBorder(16, 0, 0, 0));
        bottom.add(back);
        add(bottom, BorderLayout.SOUTH);
    }

    /** @param l runs when Back to menu is clicked */
    public void onBack(ActionListener l) { back.addActionListener(l); }
}
