package Model;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The game must work the same on a computer set to any language.
 * In Turkish, "i".toUpperCase() is "İ" and "I".toLowerCase() is "ı", which broke "medium" before T-19.1.
 */
class LocaleTest {
    private static final Locale TURKISH = Locale.forLanguageTag("tr-TR");
    private Locale before;
    @TempDir Path dir;

    @BeforeEach
    void useTurkish() {
        before = Locale.getDefault();
        Locale.setDefault(TURKISH);
    }

    @AfterEach
    void restore() { Locale.setDefault(before); }

    @Test
    void levelNamesRoundTrip() {
        for (Difficulty d : Difficulty.values()) {
            assertEquals(d.name().toLowerCase(Locale.ROOT), d.csvName(), "written as in the course CSV");
            assertEquals(d, Difficulty.fromCsv(d.csvName()));
            assertEquals(d, Difficulty.fromCsv(d.name()));
        }
        assertEquals("medium", Difficulty.MEDIUM.csvName(), "no dotless ı");
    }

    @Test
    void mediumGameIsSavedAndReadBack() throws Exception {
        Path f = dir.resolve("game_history.csv");
        new GameHistory(f).append(Difficulty.MEDIUM, LocalDateTime.of(2026, 12, 25, 20, 0), List.of("Ilan", "Aya"), Duration.ofMinutes(9));
        assertTrue(Files.readAllLines(f).get(1).startsWith("1,medium,"));
        assertEquals(Difficulty.MEDIUM, new GameHistory(f).load().get(0).difficulty());
    }

    @Test
    void sameNameInOtherCaseIsStillTheSameName() {
        Player a = new Player("ALI", PlayerColor.RED);
        Player b = new Player("Ali", PlayerColor.GREEN);
        assertThrows(IllegalArgumentException.class, () -> new Game(Difficulty.EASY, List.of(a, b), null, new Random(1)),
                "the Model agrees with the setup screen (CR-15)");
    }
}
