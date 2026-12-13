package View;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import javax.swing.JPanel;
import javax.swing.Timer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import Model.Difficulty;
import Model.Game;
import Model.Question;

/** The 30-second countdown in the question dialog (FR-4.10, CR-27). */
class QuestionTimerTest {
    private final List<Integer> answers = new ArrayList<>();
    private JPanel panel;
    private Timer timer;

    @BeforeEach
    void setUp() {
        Question q = new Question(1, Difficulty.EASY, "Testing", "What is a unit test?", List.of("a", "b", "c", "d"), 2);
        panel = GameView.questionPanel(q, answers::add);
        timer = (Timer) panel.getClientProperty(GameView.COUNTDOWN);
    }

    private void tick(int seconds) {
        for (int i = 0; i < seconds; i++) timer.getActionListeners()[0].actionPerformed(null);
    }

    @Test
    void countdownStartsAtThirtySeconds() {
        assertEquals("0:30 left", GameView.countdownText(Game.QUESTION_SECONDS));
        assertFalse(timer.isRunning(), "the dialog starts it when it is shown");
    }

    @Test
    void noAnswerBeforeTheTimeRunsOut() {
        tick(29);
        assertTrue(answers.isEmpty());
    }

    @Test
    void afterThirtySecondsTheAnswerIsTimeUp() {
        tick(30);
        assertEquals(List.of(Game.TIME_UP), answers);
    }

    @Test
    void onlyTheFirstAnswerCounts() {
        tick(30);
        tick(5);
        assertEquals(1, answers.size());
    }

    @Test
    void answeringStopsTheCountdown() {
        timer.start();
        javax.swing.JButton b = find(panel);
        b.doClick();
        assertFalse(timer.isRunning());
        tick(30);
        assertEquals(List.of(1), answers, "answer A, and no time-up after it");
    }

    private static javax.swing.JButton find(java.awt.Container c) {
        for (java.awt.Component x : c.getComponents()) {
            if (x instanceof javax.swing.JButton b) return b;
            if (x instanceof java.awt.Container k) {
                javax.swing.JButton b = find(k);
                if (b != null) return b;
            }
        }
        return null;
    }

    @Test
    void countdownText() {
        assertEquals("0:09 left", GameView.countdownText(9));
        assertEquals("1:05 left", GameView.countdownText(65));
        assertEquals("0:00 left", GameView.countdownText(-1));
    }
}
