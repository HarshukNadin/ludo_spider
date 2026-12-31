package View;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.event.ActionListener;
import java.util.List;
import java.util.function.IntConsumer;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;

import Model.Progress;
import Model.Question;

/** Practice (CR-54): one question after the other, right answers by topic, and the trophies. */
public class PracticeView extends JPanel {
    private static final long serialVersionUID = 1L;

    private final JButton back = Theme.secondary("Back to menu");
    private final JButton next = Theme.primary("Next question");
    private final JLabel left = Theme.label(" ", Theme.BODY, Theme.MUTED);
    private final JLabel topic = Theme.label(" ", Theme.SMALL, Theme.MUTED);
    private final JLabel text = Theme.label(" ", Theme.HEADING, Theme.TEXT);
    private final JLabel verdict = Theme.label(" ", Theme.BODY_BOLD, Theme.TEXT);
    private final JButton[] answers = new JButton[4];
    private final JPanel topics = column(), trophies = new JPanel(new GridLayout(0, 2, 14, 8));
    private transient IntConsumer onAnswer = n -> { };

    /** Builds the empty screen. */
    public PracticeView() {
        super(new BorderLayout(28, 18));
        Theme.bindKey(this, "ESCAPE", back);
        setBackground(Theme.INK);
        setBorder(BorderFactory.createEmptyBorder(24, 48, 28, 48));
        JPanel top = column();
        JPanel backRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        backRow.setOpaque(false);
        back.setFont(Theme.SMALL);
        back.setBorder(BorderFactory.createEmptyBorder(8, 14, 8, 14));
        backRow.add(back);
        add(top, backRow, 14);
        add(top, Theme.title("Practice"), 6);
        add(top, left, 0);
        add(top, BorderLayout.NORTH);

        JPanel card = new Frame.Plate(new BorderLayout(0, 16));
        card.setBorder(BorderFactory.createEmptyBorder(24, 28, 24, 28));
        JPanel question = column();
        add(question, topic, 8);
        add(question, text, 0);
        card.add(question, BorderLayout.NORTH);
        JPanel four = new JPanel(new GridLayout(4, 1, 0, 10));
        four.setOpaque(false);
        for (int i = 0; i < 4; i++) {
            int n = i + 1;
            answers[i] = Theme.secondary(" ");
            answers[i].setHorizontalAlignment(JButton.LEFT);
            answers[i].addActionListener(e -> onAnswer.accept(n));
            Theme.bindKey(this, String.valueOf((char) ('A' + i)), answers[i]);
            four.add(answers[i]);
        }
        card.add(four, BorderLayout.CENTER);
        JPanel under = new JPanel(new BorderLayout(16, 0));
        under.setOpaque(false);
        under.add(verdict, BorderLayout.CENTER);
        under.add(next, BorderLayout.EAST);
        card.add(under, BorderLayout.SOUTH);
        Theme.bindKey(this, "ENTER", next);
        JPanel middle = new JPanel(new BorderLayout());
        middle.setOpaque(false);
        middle.add(card, BorderLayout.NORTH);
        add(middle, BorderLayout.CENTER);

        JPanel side = column();
        side.setPreferredSize(new Dimension(470, 400));
        add(side, Theme.label("Right answers by topic", Theme.BODY_BOLD, Theme.TEXT), 8);
        add(side, topics, 22);
        add(side, Theme.label("Trophies", Theme.BODY_BOLD, Theme.TEXT), 8);
        trophies.setOpaque(false);
        add(side, trophies, 0);
        side.add(Box.createVerticalGlue());
        add(side, BorderLayout.EAST);
    }

    private static JPanel column() {
        JPanel p = new JPanel();
        p.setOpaque(false);
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        return p;
    }

    private static void add(JPanel to, JComponent c, int space) {
        c.setAlignmentX(LEFT_ALIGNMENT);
        to.add(c);
        to.add(Box.createVerticalStrut(space));
    }

    private static String wide(String s, int px) {
        return "<html><div style='width:" + px + "px'>" + s.replace("&", "&amp;").replace("<", "&lt;") + "</div></html>";
    }

    /**
     * Shows a question that waits for an answer.
     *
     * @param q    the question, or null if there is none at all
     * @param open how many questions still have to be learned
     */
    public void ask(Question q, int open) {
        left.setText(open == 0 ? "No mistakes are waiting, so here is a question from your weakest topic."
                : open + (open == 1 ? " question" : " questions") + " to learn. Two right answers in a row and it is done.");
        topic.setText(q == null ? " " : q.getTopic() + ", " + q.getDifficulty().csvName());
        text.setText(q == null ? "There are no questions." : wide(q.getText(), 430));
        verdict.setText(" ");
        next.setEnabled(false);
        for (int i = 0; i < 4; i++) {
            answers[i].setEnabled(q != null);
            answers[i].setForeground(Theme.TEXT);
            answers[i].setText(q == null ? " " : wide((char) ('A' + i) + ".  " + q.getAnswers().get(i), 400));
        }
    }

    /**
     * @param q      the question
     * @param chosen the answer, 1 to 4
     * @param why    why the right answer is right, or an empty text
     */
    public void showAnswer(Question q, int chosen, String why) {
        boolean right = q.isCorrect(chosen);
        String said = right ? "Right!" : "Not this one. The right answer is " + (char) ('A' + q.getCorrectAnswer() - 1) + ".";
        verdict.setText(why.isEmpty() ? said : wide(said + " " + why, 330));
        verdict.setForeground(right ? Frame.GOLD_LIGHT : Theme.ERROR);
        for (int i = 0; i < 4; i++) {
            if (i + 1 == q.getCorrectAnswer()) answers[i].setForeground(Frame.GOLD_LIGHT);
            else answers[i].setEnabled(false);
        }
        next.setEnabled(true);
        next.requestFocusInWindow();
    }

    /** @param p what was reached until now */
    public void showProgress(Progress p) {
        topics.removeAll();
        List<Progress.Topic> list = p.topics();
        if (list.isEmpty()) topics.add(Theme.label("Nothing answered yet.", Theme.SMALL, Theme.MUTED));
        for (Progress.Topic t : list.subList(0, Math.min(6, list.size())))
            topics.add(Theme.label(t.name() + ":  " + t.right() + " of " + t.all() + ",  " + Math.round(100 * t.share()) + "%", Theme.SMALL, Theme.TEXT));
        trophies.removeAll();
        for (Progress.Trophy t : Progress.Trophy.values()) {
            JPanel one = new JPanel(new GridLayout(2, 1));
            one.setOpaque(false);
            boolean won = p.has(t);
            one.add(Theme.label(t.getTitle() + (won ? "" : "  " + p.reached(t) + "/" + t.getNeeded()), Theme.SMALL.deriveFont(java.awt.Font.BOLD), won ? Frame.GOLD_LIGHT : Theme.MUTED));
            one.add(Theme.label(t.getAbout(), Theme.SMALL.deriveFont(12f), Theme.MUTED));
            trophies.add(one);
        }
        revalidate();
        repaint();
    }

    /** @param why what could not be saved */
    public void showError(String why) { left.setText(why); }

    /** @return the sentence after an answer */
    public String getVerdict() { return verdict.getText(); }

    /** @param l gets the answer, 1 to 4 */
    public void onAnswer(IntConsumer l) { onAnswer = l; }
    /** @param l runs when Next question is clicked */
    public void onNext(ActionListener l) { next.addActionListener(l); }
    /** @param l runs when Back to menu is clicked */
    public void onBack(ActionListener l) { back.addActionListener(l); }
}
