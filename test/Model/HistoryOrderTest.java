package Model;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

/** Sorting the game history by date or difficulty (FR-5.10). */
class HistoryOrderTest {
    private static GameRecord r(int id, Difficulty d, String time) {
        return new GameRecord(id, d, time, List.of("A", "B"), "00:10:00");
    }

    // 1 and 3 on the same day, so only the time tells them apart; 2 is a year older; 4 crosses a month.
    private static final List<GameRecord> FILE = List.of(
            r(1, Difficulty.HARD, "05/12/2026;09:00:00"),
            r(2, Difficulty.EASY, "20/11/2025;18:30:00"),
            r(3, Difficulty.MEDIUM, "05/12/2026;21:15:00"),
            r(4, Difficulty.EASY, "30/11/2026;12:00:00"));

    private static List<Integer> ids(List<GameRecord> list) { return list.stream().map(GameRecord::gameId).toList(); }

    @Test
    void newestFirstComparesRealDatesNotText() {
        // As text, "30/11/2026" would come before "05/12/2026".
        assertEquals(List.of(3, 1, 4, 2), ids(HistoryOrder.NEWEST.sort(FILE)));
    }

    @Test
    void oldestFirstIsTheReverse() {
        assertEquals(List.of(2, 4, 1, 3), ids(HistoryOrder.OLDEST.sort(FILE)));
    }

    @Test
    void easyToHardKeepsNewestFirstInsideALevel() {
        assertEquals(List.of(4, 2, 3, 1), ids(HistoryOrder.EASY_FIRST.sort(FILE)));
    }

    @Test
    void hardToEasy() {
        assertEquals(List.of(1, 3, 4, 2), ids(HistoryOrder.HARD_FIRST.sort(FILE)));
    }

    @Test
    void sortingDoesNotChangeTheList() {
        HistoryOrder.NEWEST.sort(FILE);
        assertEquals(List.of(1, 2, 3, 4), ids(FILE));
    }

    @Test
    void emptyHistoryStaysEmpty() {
        for (HistoryOrder o : HistoryOrder.values()) assertTrue(o.sort(List.of()).isEmpty());
    }

    @Test
    void unreadableDateCountsAsOldest() {
        List<GameRecord> list = List.of(r(1, Difficulty.EASY, "not a date"), r(2, Difficulty.EASY, "01/01/2026;10:00:00"));
        assertEquals(List.of(2, 1), ids(HistoryOrder.NEWEST.sort(list)));
    }

    @Test
    void sameTimeKeepsGameIdOrder() {
        List<GameRecord> list = List.of(r(7, Difficulty.EASY, "01/01/2026;10:00:00"), r(5, Difficulty.EASY, "01/01/2026;10:00:00"));
        assertEquals(List.of(5, 7), ids(HistoryOrder.NEWEST.sort(list)));
    }

    @Test
    void timestampWithSpaceAfterTheSemicolonIsRead() {
        assertEquals(2026, HistoryOrder.endedAt(r(1, Difficulty.EASY, "01/01/2026; 10:00:00")).getYear());
    }

    @Test
    void listShowsTheLabels() {
        assertEquals("Newest first", HistoryOrder.NEWEST.toString());
        assertEquals("Hard to easy", HistoryOrder.HARD_FIRST.toString());
    }
}
