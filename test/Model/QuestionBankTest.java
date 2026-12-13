package Model;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Unit tests for QuestionBank (T-15.3, Nadin Harshuk). */
class QuestionBankTest {
    @TempDir Path dir;
    private QuestionBank bank;

    private static Question q(int id, Difficulty d, String text) {
        return new Question(id, d, "Testing", text, List.of("a", "b", "c", "d"), 3);
    }

    @BeforeEach
    void setUp() throws Exception {
        bank = new QuestionBank(dir.resolve("questions.csv"));
        int id = 1;
        for (Difficulty d : Difficulty.values())
            for (int k = 0; k < 10; k++) bank.add(q(id++, d, d + " " + k), "test");
    }

    @Test
    void QB01_missingFileGivesAnEmptyBank() throws Exception {
        QuestionBank empty = new QuestionBank(dir.resolve("none.csv"));
        empty.load();
        assertTrue(empty.getAll().isEmpty());
    }

    @Test
    void QB02_saveAndLoadKeepEveryField() throws Exception {
        bank.add(new Question(31, Difficulty.HARD, "שאלות", "Comma, and \"quotes\"?", List.of("x, y", "b", "c", "d"), 4), "test");
        bank.save();
        QuestionBank again = new QuestionBank(dir.resolve("questions.csv"));
        again.load();
        Question back = again.getAll().get(30);
        assertEquals("Comma, and \"quotes\"?", back.getText());
        assertEquals("שאלות", back.getTopic());
        assertEquals("x, y", back.getAnswers().get(0));
        assertEquals(4, back.getCorrectAnswer());
    }

    @Test
    void QB03_nextIdIsOneMoreThanTheHighest() throws Exception {
        assertEquals(31, bank.nextId());
        bank.add(q(100, Difficulty.EASY, "far"), "test");
        assertEquals(101, bank.nextId());
    }

    @Test
    void QB04_countsPerLevel() {
        for (Difficulty d : Difficulty.values()) assertEquals(10, bank.count(d));
    }

    @Test
    void QB05_randomQuestionHasTheAskedLevel() {
        Random r = new Random(1);
        for (int i = 0; i < 20; i++) assertEquals(Difficulty.MEDIUM, bank.randomQuestion(Difficulty.MEDIUM, r).get().getDifficulty());
    }

    @Test
    void QB06_noRepeatUntilTheLevelIsUsedUp() {
        Random r = new Random(7);
        Set<Integer> seen = new HashSet<>();
        for (int i = 0; i < 10; i++) assertTrue(seen.add(bank.randomQuestion(Difficulty.EASY, r).get().getId()), "repeat at " + i);
        assertEquals(10, seen.size());
    }

    @Test
    void QB07_afterAllAreAskedTheLevelStartsAgain() {
        Random r = new Random(3);
        for (int i = 0; i < 10; i++) bank.randomQuestion(Difficulty.HARD, r);
        assertTrue(bank.randomQuestion(Difficulty.HARD, r).isPresent());
    }

    @Test
    void QB08_resetUsedAllowsEveryQuestionAgain() {
        Random r = new Random(5);
        int first = bank.randomQuestion(Difficulty.EASY, r).get().getId();
        bank.resetUsed();
        Set<Integer> seen = new HashSet<>();
        for (int i = 0; i < 10; i++) seen.add(bank.randomQuestion(Difficulty.EASY, r).get().getId());
        assertTrue(seen.contains(first));
    }

    @Test
    void QB09_emptyLevelGivesNoQuestion() throws Exception {
        QuestionBank only = new QuestionBank(dir.resolve("other.csv"));
        only.add(q(1, Difficulty.EASY, "only easy"), "test");
        assertTrue(only.randomQuestion(Difficulty.HARD, new Random()).isEmpty());
    }

    @Test
    void QB10_updateUnknownIdIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> bank.update(q(99, Difficulty.EASY, "nobody"), "test"));
    }

    @Test
    void QB11_deleteUnknownIdReturnsFalse() throws Exception {
        assertFalse(bank.delete(99, "test"));
        assertEquals(30, bank.getAll().size());
    }

    @Test
    void QB12_getAllCannotBeChangedFromOutside() {
        assertThrows(UnsupportedOperationException.class, () -> bank.getAll().clear());
    }

    @Test
    void QB13_csvSaveWritesTheHeader() throws Exception {
        bank.save();
        assertEquals(QuestionBank.HEADER, Files.readAllLines(dir.resolve("questions.csv")).get(0));
    }
}
