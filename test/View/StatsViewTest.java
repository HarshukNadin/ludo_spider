package View;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

import Model.PlayerStats;

/** The player statistics screen (FR-5.13). */
class StatsViewTest {
    @Test
    void showsPlayersInOrderAndTheCounts() {
        StatsView v = new StatsView();
        v.showStats(List.of(new PlayerStats("Dana", 2, 2, 2, "00:10:00"), new PlayerStats("Omar", 2, 0, 2, "-")), 2);
        assertEquals(List.of("Dana", "Omar"), v.shownNames());
        assertEquals("2 players in 2 finished games. Most wins first.", v.getStatus());
    }

    @Test
    void emptyHistorySaysSo() {
        StatsView v = new StatsView();
        v.showStats(List.of(), 0);
        assertTrue(v.getStatus().startsWith("No games have been played yet."));
    }
}
