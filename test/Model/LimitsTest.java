package Model;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The sizes and times of PERF-1, PERF-2, PERF-4 and PERF-5, and the shares of Table 3.2.4-A. */
class LimitsTest {
    @TempDir Path dir;

    @Test
    void tenThousandGamesOpenAndGrowInTime() throws Exception {
        StringBuilder s = new StringBuilder(GameHistory.HEADER).append("\r\n");
        for (int i = 1; i <= 10_000; i++) s.append(i).append(",hard,19/10/2026;12:01:00,Mor,Noy,Safa,Muhammed,01:05:04\r\n");
        Path f = dir.resolve("game_history.csv");
        Files.writeString(f, s);
        GameHistory h = new GameHistory(f);
        List<GameRecord> all = assertTimeout(Duration.ofSeconds(2), h::load);
        assertEquals(10_000, all.size());
        GameRecord added = assertTimeout(Duration.ofSeconds(1),
                () -> h.append(Difficulty.EASY, LocalDateTime.of(2026, 12, 29, 12, 0), List.of("Dana", "Omar"), Duration.ofMinutes(9)));
        assertEquals(10_001, added.gameId());
    }

    @Test
    void fiveHundredQuestionsAreSavedReadAndAskedInTime() throws Exception {
        List<Question> many = new ArrayList<>();
        for (int i = 1; i <= 500; i++)
            many.add(new Question(i, Difficulty.values()[i % 3], "Testing", "Question " + i + "?", List.of("a" + i, "b", "c", "d"), 1 + i % 4));
        QuestionDatabase db = new QuestionDatabase(dir.resolve("questions.db"));
        db.importAll(many);
        QuestionBank bank = new QuestionBank(db);
        assertTimeout(Duration.ofSeconds(1), bank::load);
        assertEquals(500, bank.getAll().size());
        assertTimeout(Duration.ofMillis(500), () -> bank.randomQuestion(Difficulty.HARD, new Random(1)).orElseThrow());
        assertTimeout(Duration.ofSeconds(1), () -> db.delete(500));
    }

    @Test
    void everyBoardIsMadeInTime() {
        for (Difficulty d : Difficulty.values()) assertTimeout(Duration.ofSeconds(3), () -> BoardFactory.createBoard(d, new Random(1)));
    }

    @Test
    void surprisesComeAsOftenAsTheTableSays() {
        int[] drawn = new int[Surprise.values().length];
        Random random = new Random(1);
        for (int i = 0; i < 100_000; i++) drawn[Surprise.draw(random).ordinal()]++;
        for (Surprise s : Surprise.values()) assertEquals(s.getPercent(), drawn[s.ordinal()] / 1000.0, 0.6, s.name());
        assertEquals(100, java.util.Arrays.stream(Surprise.values()).mapToInt(Surprise::getPercent).sum());
    }
}
