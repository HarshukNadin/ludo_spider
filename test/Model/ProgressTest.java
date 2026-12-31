package Model;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ProgressTest {
    @TempDir Path dir;
    private Path file;
    private Progress progress;
    private final Question agile = question(1, "Agile"), mvc = question(2, "MVC");

    private static Question question(int id, String topic) { return new Question(id, Difficulty.EASY, topic, "Question " + id + "?", List.of("a", "b", "c", "d"), 1); }

    @BeforeEach
    void setUp() {
        file = dir.resolve("progress.txt");
        progress = new Progress(file);
    }

    @Test
    void aMistakeIsPractisedUntilTwoRightAnswersInARow() throws Exception {
        List<Question> all = List.of(agile, mvc);
        progress.answered(agile, false);
        progress.answered(mvc, false);
        assertEquals(List.of(agile, mvc), progress.toPractise(all));
        progress.answered(agile, true);
        progress.answered(agile, false);
        progress.answered(agile, true);
        assertEquals(List.of(mvc, agile), progress.toPractise(all), "one mistake starts it again, at the end");
        progress.answered(agile, true);
        assertEquals(List.of(mvc), progress.toPractise(all));
        assertEquals(List.of(), progress.toPractise(List.of(agile)), "a deleted question is left out");
        assertEquals(1, progress.reached(Progress.Trophy.MENDER));
    }

    @Test
    void everythingIsThereAfterARestart() throws Exception {
        progress.answered(agile, true);
        progress.answered(mvc, false);
        Progress again = new Progress(file);
        assertEquals(List.of(mvc), again.toPractise(List.of(agile, mvc)));
        assertEquals(List.of("MVC", "Agile"), again.topics().stream().map(Progress.Topic::name).toList(), "the weakest first");
        assertEquals(1, again.reached(Progress.Trophy.STUDENT));
    }

    @Test
    void aBrokenFileStartsFromZero() throws Exception {
        for (String text : new String[] {"count.right=many", "mistakes=5", "mistakes=x:1", "\\u00zz"}) {
            Files.writeString(file, text);
            Progress p = new Progress(file);
            assertEquals(0, p.reached(Progress.Trophy.STUDENT), text);
            assertTrue(p.toPractise(List.of(agile)).isEmpty(), text);
        }
    }

    private Game finished(Player first, Player second) {
        Game g = new Game(Difficulty.EASY, List.of(first, second), null, new Random(1));
        g.restore(0, 0, false, List.of(first, second), java.time.Duration.ZERO);
        return g;
    }

    @Test
    void onlyGamesWithAPersonCount() throws Exception {
        Player dana = new Player("Dana", PlayerColor.RED), widow = new Player("W", PlayerColor.BLUE, ComputerLevel.WIDOW);
        progress.finished(new Chronicle(finished(widow, new Player("H", PlayerColor.RED, ComputerLevel.HUNTER))));
        assertFalse(progress.has(Progress.Trophy.FIRST_WEB), "only watched");
        progress.finished(new Chronicle(finished(widow, dana)));
        assertTrue(progress.has(Progress.Trophy.FIRST_WEB));
        assertFalse(progress.has(Progress.Trophy.VICTOR));
        progress.finished(new Chronicle(finished(dana, widow)));
        assertTrue(progress.has(Progress.Trophy.VICTOR));
        assertTrue(progress.has(Progress.Trophy.WIDOW));
    }
}
