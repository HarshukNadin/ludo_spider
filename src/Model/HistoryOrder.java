package Model;

import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** The orders the game history can be shown in (FR-5.10): by date or by difficulty. */
public enum HistoryOrder {
    NEWEST("Newest first"),
    OLDEST("Oldest first"),
    EASY_FIRST("Easy to hard"),
    HARD_FIRST("Hard to easy");

    private final String label;

    HistoryOrder(String label) { this.label = label; }

    /** @return the text shown in the Sort by list */
    @Override
    public String toString() { return label; }

    /**
     * Sorts a copy of the records. By difficulty, games of the same level are newest first.
     * A record whose date cannot be read counts as the oldest.
     *
     * @param records the records as read from the file
     * @return a new list in this order
     */
    public List<GameRecord> sort(List<GameRecord> records) {
        Comparator<GameRecord> byDate = Comparator.comparing(HistoryOrder::endedAt);
        Comparator<GameRecord> order = switch (this) {
            case NEWEST -> byDate.reversed();
            case OLDEST -> byDate;
            case EASY_FIRST -> Comparator.comparing(GameRecord::difficulty).thenComparing(byDate.reversed());
            case HARD_FIRST -> Comparator.comparing(GameRecord::difficulty).reversed().thenComparing(byDate.reversed());
        };
        List<GameRecord> out = new ArrayList<>(records);
        out.sort(order.thenComparing(GameRecord::gameId));
        return out;
    }

    /**
     * @param r a record
     * @return when the game ended, or the earliest possible time if the date cannot be read
     */
    static LocalDateTime endedAt(GameRecord r) {
        try {
            return LocalDateTime.parse(r.timestamp().replace(" ", ""), GameHistory.TIMESTAMP);
        } catch (DateTimeParseException e) {
            return LocalDateTime.MIN;
        }
    }
}
