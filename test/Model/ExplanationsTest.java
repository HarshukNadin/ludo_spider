package Model;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ExplanationsTest {
    @TempDir
    Path dir;

    @Test
    void everyQuestionOfTheGameHasAShortExplanation() throws Exception {
        QuestionBank bank = new QuestionBank(Path.of("data/questions.csv"));
        bank.load();
        Explanations e = new Explanations(Path.of("data/explanations.csv"));
        assertEquals(bank.getAll().size(), e.size());
        for (Question q : bank.getAll()) {
            assertFalse(e.of(q).isEmpty(), "none for: " + q.getText());
            assertTrue(e.of(q).length() <= 170, "too long for the window: " + q.getText());
        }
    }

    @Test
    void anotherRightAnswerOrTextHidesTheOldExplanation() throws Exception {
        Path f = dir.resolve("e.csv");
        Files.writeString(f, "question,answer,why\n\"Which one, then?\",b,\"Because, well, it is.\"\n");
        Explanations e = new Explanations(f);
        List<String> four = new ArrayList<>(List.of("a", "b", "c", "d"));
        assertEquals("Because, well, it is.", e.of(new Question(1, Difficulty.EASY, "QA", "Which one, then?", four, 2)));
        assertEquals("", e.of(new Question(1, Difficulty.EASY, "QA", "Which one, then?", four, 3)));
        assertEquals("", e.of(new Question(1, Difficulty.EASY, "QA", "Which one?", four, 2)));
    }

    @Test
    void aMissingOrBrokenFileExplainsNothing() throws Exception {
        assertEquals(0, new Explanations(dir.resolve("none.csv")).size());
        Path f = dir.resolve("broken.csv");
        Files.write(f, new byte[] {(byte) 0xff, (byte) 0xfe, 0, 1, 2});
        assertEquals(0, new Explanations(f).size());
        Files.writeString(f, "");
        assertEquals(0, new Explanations(f).size());
    }
}
