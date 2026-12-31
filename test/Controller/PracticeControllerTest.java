package Controller;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Random;
import javax.swing.JButton;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import Model.Progress;
import Model.Question;
import Model.QuestionBank;
import View.PracticeView;

class PracticeControllerTest {
    @TempDir Path dir;

    private static JButton button(java.awt.Container in, String part) {
        for (java.awt.Component c : in.getComponents()) {
            if (c instanceof JButton b && b.getText().contains(part)) return b;
            if (c instanceof java.awt.Container x && button(x, part) != null) return button(x, part);
        }
        return null;
    }

    @Test
    void mistakesComeBackUntilTheyAreKnown() throws Exception {
        Path csv = dir.resolve("q.csv");
        Files.writeString(csv, QuestionBank.HEADER + "\n1,EASY,Agile,One?,a,b,c,d,1\n2,EASY,MVC,Two?,a,b,c,d,2\n3,EASY,MVC,Three?,a,b,c,d,3\n");
        QuestionBank bank = new QuestionBank(csv);
        bank.load();
        Progress progress = new Progress(dir.resolve("p.txt"));
        List<Question> all = bank.getAll();
        progress.answered(all.get(0), false);
        progress.answered(all.get(1), false);
        PracticeView view = new PracticeView();
        PracticeController c = new PracticeController(view, bank, progress, new Model.Explanations(dir.resolve("none.csv")), new Random(1));
        c.open();
        assertEquals(1, c.getQuestion().getId());
        button(view, "A.").doClick(0);
        button(view, "A.").doClick(0);
        assertEquals(2, progress.toPractise(all).size(), "a second click does not count");
        button(view, "Next").doClick(0);
        assertEquals(2, c.getQuestion().getId(), "not the same one twice");
        button(view, "B.").doClick(0);
        button(view, "Next").doClick(0);
        assertEquals(1, c.getQuestion().getId());
        button(view, "A.").doClick(0);
        assertEquals(1, progress.toPractise(all).size());
    }

    @Test
    void theAnswerComesWithItsReason() throws Exception {
        Path csv = dir.resolve("q.csv"), why = dir.resolve("why.csv");
        Files.writeString(csv, QuestionBank.HEADER + "\n1,EASY,Agile,One?,a,b,c,d,1\n");
        Files.writeString(why, "question,answer,why\nOne?,a,It comes first.\n");
        QuestionBank bank = new QuestionBank(csv);
        bank.load();
        PracticeView view = new PracticeView();
        new PracticeController(view, bank, new Progress(dir.resolve("p.txt")), new Model.Explanations(why), new Random(1)).open();
        assertFalse(view.getVerdict().contains("It comes first."));
        button(view, "B.").doClick(0);
        assertTrue(view.getVerdict().contains("The right answer is A. It comes first."), view.getVerdict());
    }

    @Test
    void anEmptyBankAsksNothing() {
        PracticeView view = new PracticeView();
        PracticeController c = new PracticeController(view, new QuestionBank(dir.resolve("none.csv")), new Progress(dir.resolve("p.txt")), new Model.Explanations(dir.resolve("none.csv")), new Random(1));
        c.open();
        assertNull(c.getQuestion());
        button(view, "Next").doClick(0);
        assertNull(c.getQuestion());
    }
}
