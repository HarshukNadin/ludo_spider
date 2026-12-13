package Model;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

/** Player statistics from the history (FR-5.13, CR-24). */
class PlayerStatsTest {
    private static GameRecord r(int id, String time, String... places) {
        return new GameRecord(id, Difficulty.EASY, "01/12/2026;10:00:00", List.of(places), time);
    }

    private static PlayerStats of(List<PlayerStats> all, String name) {
        return all.stream().filter(s -> s.name().equals(name)).findFirst().orElseThrow();
    }

    @Test
    void emptyHistoryGivesNoPlayers() {
        assertTrue(PlayerStats.from(List.of()).isEmpty());
    }

    @Test
    void countsGamesWinsAndTopThree() {
        List<PlayerStats> s = PlayerStats.from(List.of(
                r(1, "00:20:00", "Dana", "Omar", "Lee", "Noy"),
                r(2, "00:15:00", "Omar", "Dana")));
        assertEquals(new PlayerStats("Dana", 2, 1, 2, "00:20:00"), of(s, "Dana"));
        assertEquals(new PlayerStats("Omar", 2, 1, 2, "00:15:00"), of(s, "Omar"));
        assertEquals(new PlayerStats("Noy", 1, 0, 0, PlayerStats.NO_WIN), of(s, "Noy"));
    }

    @Test
    void fastestWinIsTheShortestGameWon() {
        List<PlayerStats> s = PlayerStats.from(List.of(
                r(1, "01:05:00", "Dana", "Omar"), r(2, "00:09:59", "Dana", "Omar"), r(3, "00:30:00", "Dana", "Omar")));
        assertEquals("00:09:59", of(s, "Dana").bestWinTime());
    }

    @Test
    void namesAreMatchedWithoutCapitals() {
        List<PlayerStats> s = PlayerStats.from(List.of(r(1, "00:10:00", "Dana", "Omar"), r(2, "00:10:00", "dana", "Omar")));
        assertEquals(2, s.size());
        assertEquals(2, of(s, "Dana").wins(), "the first spelling is kept");
    }

    @Test
    void mostWinsComeFirstThenTopThreeThenGamesThenName() {
        List<PlayerStats> s = PlayerStats.from(List.of(
                r(1, "00:10:00", "Bea", "Avi", "Cid"),
                r(2, "00:10:00", "Bea", "Cid", "Avi"),
                r(3, "00:10:00", "Dov", "Avi", "Cid", "Eli")));
        assertEquals(List.of("Bea", "Dov", "Avi", "Cid", "Eli"), s.stream().map(PlayerStats::name).toList());
    }

    @Test
    void winRateIsRoundedToWholePercent() {
        assertEquals(33, new PlayerStats("A", 3, 1, 1, "00:01:00").winRate());
        assertEquals(67, new PlayerStats("A", 3, 2, 2, "00:01:00").winRate());
        assertEquals(0, new PlayerStats("A", 0, 0, 0, PlayerStats.NO_WIN).winRate());
    }

    @Test
    void fourthPlaceIsNotTopThree() {
        assertEquals(0, of(PlayerStats.from(List.of(r(1, "00:10:00", "A", "B", "C", "D"))), "D").podiums());
    }
}
