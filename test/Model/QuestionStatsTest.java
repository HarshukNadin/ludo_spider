package Model;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Question statistics for the administrator (FR-6.14, CR-34). Unit tests (T-20.2, David Koliev). */
class QuestionStatsTest {
    @TempDir Path dir;
    private QuestionBank bank;

    @BeforeEach
    void setUp() throws Exception {
        bank = new QuestionBank(new QuestionDatabase(dir.resolve("questions.db")));
        int id = 1;
        for (Difficulty d : Difficulty.values())
            for (int k = 0; k < 11; k++)
                bank.add(new Question(id++, d, "Testing", d + " question " + k, List.of("a", "b", "c", "d"), 2), "test");
    }

    @Test
    void QS01_aNewQuestionWasNeverAsked() {
        assertEquals(QuestionStats.NONE, bank.statsOf(1));
        assertEquals(-1, bank.statsOf(1).percentCorrect(), "no share for a question never asked");
    }

    @Test
    void QS02_answersAreCountedAndTheShareRounded() {
        bank.recordAnswer(1, true);
        bank.recordAnswer(1, false);
        bank.recordAnswer(1, true);
        assertEquals(new QuestionStats(3, 2), bank.statsOf(1));
        assertEquals(67, bank.statsOf(1).percentCorrect());
        assertEquals(QuestionStats.NONE, bank.statsOf(2), "other questions are not touched");
    }

    @Test
    void QS03_theCountsSurviveARestart() throws Exception {
        bank.recordAnswer(5, false);
        bank.recordAnswer(5, false);
        bank.recordAnswer(7, true);
        QuestionBank again = new QuestionBank(new QuestionDatabase(dir.resolve("questions.db")));
        again.load();
        assertEquals(new QuestionStats(2, 0), again.statsOf(5));
        assertEquals(new QuestionStats(1, 1), again.statsOf(7));
    }

    @Test
    void QS04_deletingAQuestionDeletesItsCounts() throws Exception {
        bank.recordAnswer(3, true);
        assertTrue(bank.delete(3, "test"));
        assertEquals(QuestionStats.NONE, bank.statsOf(3));
        // A new question may get the same id later; it starts from nothing.
        QuestionBank again = new QuestionBank(new QuestionDatabase(dir.resolve("questions.db")));
        again.load();
        assertEquals(QuestionStats.NONE, again.statsOf(3));
    }

    @Test
    void QS05_aDatabaseFromAnOlderVersionGetsTheTable() throws Exception {
        Path old = dir.resolve("old.db");
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + old.toAbsolutePath()); Statement s = c.createStatement()) {
            s.executeUpdate("CREATE TABLE questions (id INTEGER PRIMARY KEY, difficulty TEXT NOT NULL, topic TEXT NOT NULL, "
                    + "text TEXT NOT NULL UNIQUE, answer1 TEXT NOT NULL, answer2 TEXT NOT NULL, answer3 TEXT NOT NULL, "
                    + "answer4 TEXT NOT NULL, correct INTEGER NOT NULL)");
        }
        QuestionDatabase db = new QuestionDatabase(old);
        assertTrue(db.loadStats().isEmpty());
        db.recordAnswer(1, true);
        assertEquals(new QuestionStats(1, 1), db.loadStats().get(1));
    }

    @Test
    void QS06_aFailedSaveDoesNotStopTheGame() throws Exception {
        QuestionBank broken = new QuestionBank(new QuestionDatabase(dir.resolve("broken.db")));
        Files.delete(dir.resolve("broken.db"));
        Files.createDirectory(dir.resolve("broken.db"));   // the database file can no longer be opened
        assertDoesNotThrow(() -> broken.recordAnswer(1, true));
        assertEquals(new QuestionStats(1, 1), broken.statsOf(1), "kept until the application closes");
    }

    @Test
    void QS07_countsCannotBeWrong() {
        assertThrows(IllegalArgumentException.class, () -> new QuestionStats(1, 2));
        assertThrows(IllegalArgumentException.class, () -> new QuestionStats(-1, 0));
        assertEquals(new QuestionStats(1, 0), QuestionStats.NONE.plus(false));
    }

    /** Puts red one step before a Question square and moves onto it, so the game asks a question. */
    private Game askQuestion() {
        Player red = new Player("Dana", PlayerColor.RED);
        Game game = new Game(Difficulty.HARD, List.of(red, new Player("Omar", PlayerColor.BLUE)), bank, new Random(3));
        List<Square> path = game.getBoard().getPath(PlayerColor.RED);
        int at = -1;
        for (int i = 10; i < path.size() - 10 && at < 0; i++) if (path.get(i).getType() == SquareType.QUESTION) at = i;
        assertTrue(at > 0);
        red.getPiece(1).setProgress(at - 1);
        game.roll(new DiceResult(1, 1));
        game.move(red.getPiece(1));
        assertEquals(GamePhase.ANSWERING_QUESTION, game.getPhase());
        return game;
    }

    @Test
    void QS08_theGameCountsEachAnswer() {
        Game game = askQuestion();
        int id = game.getPendingQuestion().getId();
        game.answerQuestion(2);   // the right answer in this bank
        assertEquals(new QuestionStats(1, 1), bank.statsOf(id));
    }

    @Test
    void QS09_runningOutOfTimeCountsAsWrong() {
        Game game = askQuestion();
        int id = game.getPendingQuestion().getId();
        game.answerQuestion(Game.TIME_UP);
        assertEquals(new QuestionStats(1, 0), bank.statsOf(id));
    }
}
