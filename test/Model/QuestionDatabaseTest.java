package Model;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Tests for the question database (CR-22, FR-6.08). */
class QuestionDatabaseTest {
    @TempDir Path dir;
    QuestionDatabase db;

    @BeforeEach
    void setUp() throws Exception {
        db = new QuestionDatabase(dir.resolve("questions.db"));
    }

    private static Question q(int id, Difficulty d, String text) {
        return new Question(id, d, "Testing", text, List.of("a", "b", "c", "d"), 2);
    }

    @Test
    void newDatabaseIsEmpty() throws Exception {
        assertEquals(0, db.count());
        assertTrue(db.loadAll().isEmpty());
        assertTrue(Files.exists(dir.resolve("questions.db")));
    }

    @Test
    void openDatabaseCopiesTheCsvQuestionsOnce() throws Exception {
        Files.copy(Path.of("data/questions.csv"), dir.resolve("questions.csv"));
        QuestionBank bank = QuestionBank.openDatabase(dir);
        assertEquals(42, bank.getAll().size());
        for (Difficulty d : Difficulty.values())
            assertEquals(14, bank.getAll().stream().filter(x -> x.getDifficulty() == d).count());
        assertEquals(42, QuestionBank.openDatabase(dir).getAll().size(), "a second start does not copy them again");
    }

    @Test
    void questionsStayAfterRestart() throws Exception {
        db.insert(q(1, Difficulty.EASY, "What is a unit test?"));
        QuestionDatabase again = new QuestionDatabase(dir.resolve("questions.db"));
        Question back = again.loadAll().get(0);
        assertEquals("What is a unit test?", back.getText());
        assertEquals(Difficulty.EASY, back.getDifficulty());
        assertEquals(List.of("a", "b", "c", "d"), back.getAnswers());
        assertEquals(2, back.getCorrectAnswer());
    }

    @Test
    void updateChangesTheStoredQuestion() throws Exception {
        db.insert(q(1, Difficulty.EASY, "Old text"));
        db.update(q(1, Difficulty.HARD, "New text"));
        Question back = db.loadAll().get(0);
        assertEquals("New text", back.getText());
        assertEquals(Difficulty.HARD, back.getDifficulty());
    }

    @Test
    void updateOrDeleteOfAMissingQuestionFails() {
        assertThrows(IOException.class, () -> db.update(q(7, Difficulty.EASY, "Nothing")));
        assertThrows(IOException.class, () -> db.delete(7));
    }

    @Test
    void deleteRemovesTheQuestion() throws Exception {
        db.insert(q(1, Difficulty.EASY, "One"));
        db.insert(q(2, Difficulty.EASY, "Two"));
        db.delete(1);
        assertEquals(1, db.count());
        assertEquals("Two", db.loadAll().get(0).getText());
    }

    @Test
    void failedAddLeavesTheBankUnchanged() throws Exception {
        QuestionBank bank = new QuestionBank(db);
        bank.add(q(1, Difficulty.EASY, "Same text"));
        assertThrows(IOException.class, () -> bank.add(q(2, Difficulty.MEDIUM, "Same text")),
                "the database refuses a second question with the same text");
        assertEquals(1, bank.getAll().size(), "the bank in memory did not change");
        assertEquals(1, db.count(), "the database did not change");
    }

    @Test
    void failedImportCopiesNothing() {
        List<Question> clash = List.of(q(1, Difficulty.EASY, "First"), q(2, Difficulty.EASY, "First"));
        assertThrows(IOException.class, () -> db.importAll(clash));
        assertDoesNotThrow(() -> assertEquals(0, db.count(), "the first question was rolled back too"));
    }

    @Test
    void importNeedsAnEmptyDatabase() throws Exception {
        db.insert(q(1, Difficulty.EASY, "Already here"));
        assertThrows(IOException.class, () -> db.importAll(List.of(q(2, Difficulty.EASY, "New"))));
        assertEquals(1, db.count());
    }

    @Test
    void bankChangesAreSavedInTheDatabase() throws Exception {
        QuestionBank bank = new QuestionBank(db);
        bank.add(q(bank.nextId(), Difficulty.EASY, "Added"));
        bank.update(q(1, Difficulty.MEDIUM, "Edited"));
        QuestionBank reopened = new QuestionBank(new QuestionDatabase(dir.resolve("questions.db")));
        reopened.load();
        assertEquals("Edited", reopened.getAll().get(0).getText());
        assertTrue(bank.delete(1));
        assertFalse(bank.delete(1), "deleting it twice does nothing");
        assertEquals(0, db.count());
    }
}
