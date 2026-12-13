package Model;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The change log (FR-6.10) and the smallest bank size per level (FR-6.07). */
class QuestionLogTest {
    @TempDir Path dir;
    private QuestionLog log;
    private QuestionBank bank;

    @BeforeEach
    void setUp() throws Exception {
        Clock clock = Clock.fixed(Instant.parse("2026-12-13T10:15:30Z"), ZoneId.of("UTC"));
        log = new QuestionLog(dir.resolve("question_log.csv"), clock);
        bank = new QuestionBank(dir.resolve("questions.csv"));
        int id = 1;
        for (Difficulty d : Difficulty.values())
            for (int k = 0; k < QuestionRules.MIN_PER_LEVEL; k++) bank.add(q(id++, d, d + " question " + k), "setup");
        bank.setLog(log);
    }

    private static Question q(int id, Difficulty d, String text) {
        return new Question(id, d, "Testing", text, List.of("a", "b", "c", "d"), 2);
    }

    @Test
    void addEditAndDeleteAreLoggedWithTimeAdminAndValues() throws Exception {
        bank.add(q(100, Difficulty.EASY, "New one"), "Bothyna");
        bank.update(q(100, Difficulty.EASY, "Changed one"), "Mahmoud");
        bank.delete(100, "Nadin");
        List<List<String>> lines = log.read();
        assertEquals(3, lines.size());
        assertEquals(List.of("13/12/2026 10:15:30", "Bothyna", "ADD", "100", "-"), lines.get(0).subList(0, 5));
        assertTrue(lines.get(0).get(5).contains("New one"));
        assertTrue(lines.get(1).get(4).contains("New one") && lines.get(1).get(5).contains("Changed one"));
        assertEquals("Nadin", lines.get(2).get(1));
        assertEquals("-", lines.get(2).get(5));
    }

    @Test
    void logIsUtf8AndStartsWithTheHeader() throws Exception {
        bank.add(new Question(100, Difficulty.HARD, "בדיקות", "מהי בדיקת יחידה?", List.of("א", "ב", "ג", "ד"), 1), "בותינה");
        List<String> lines = Files.readAllLines(dir.resolve("question_log.csv"), StandardCharsets.UTF_8);
        assertEquals(QuestionLog.HEADER, lines.get(0));
        assertTrue(lines.get(1).contains("מהי בדיקת יחידה?"));
    }

    @Test
    void invalidQuestionIsNeitherSavedNorLogged() throws Exception {
        assertThrows(IllegalArgumentException.class, () -> bank.add(q(100, Difficulty.EASY, "EASY question 0"), "admin"));
        assertEquals(30, bank.getAll().size());
        assertTrue(log.read().isEmpty());
    }

    @Test
    void deleteCannotTakeALevelBelowTen() throws Exception {
        IllegalStateException e = assertThrows(IllegalStateException.class, () -> bank.delete(1, "admin"));
        assertTrue(e.getMessage().contains("at least 10"));
        bank.add(q(100, Difficulty.EASY, "Eleventh"), "admin");
        assertTrue(bank.delete(1, "admin"), "with 11 questions one can go");
        assertEquals(QuestionRules.MIN_PER_LEVEL, bank.count(Difficulty.EASY));
    }

    @Test
    void editCannotMoveTheTenthQuestionToAnotherLevel() {
        assertThrows(IllegalStateException.class, () -> bank.update(q(1, Difficulty.HARD, "Moved"), "admin"));
        assertEquals(Difficulty.EASY, bank.getAll().get(0).getDifficulty());
    }

    @Test
    void describeShowsEveryField() {
        assertEquals("MEDIUM | Testing | Q? | A: a | B: b | C: c | D: d | correct: B",
                QuestionLog.describe(q(1, Difficulty.MEDIUM, "Q?")));
        assertEquals("-", QuestionLog.describe(null));
    }

    @Test
    void readingAMissingLogGivesNoLines() throws Exception {
        assertEquals(new ArrayList<>(), new QuestionLog(dir.resolve("none.csv")).read());
    }
}
