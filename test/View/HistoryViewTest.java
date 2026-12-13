package View;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

import Model.Difficulty;
import Model.GameRecord;
import Model.HistoryOrder;

/** The Sort by list on the history screen (FR-5.10). */
class HistoryViewTest {
    @Test
    void sortByStartsWithNewestFirstAndShowsRowsInTheGivenOrder() {
        HistoryView v = new HistoryView();
        assertEquals(HistoryOrder.NEWEST, v.getOrder());
        List<GameRecord> list = List.of(new GameRecord(1, Difficulty.EASY, "01/01/2026;10:00:00", List.of("A"), "00:01:00"),
                new GameRecord(2, Difficulty.HARD, "02/01/2026;10:00:00", List.of("B"), "00:01:00"));
        v.setOrder(HistoryOrder.HARD_FIRST);
        v.showRecords(v.getOrder().sort(list));
        assertEquals(List.of(2, 1), v.shownIds());
    }
}
