package Controller;

import java.io.IOException;
import java.util.List;

import Model.GameHistory;
import Model.GameRecord;
import Model.PlayerStats;
import View.StatsView;

/** Reads the history file and shows each player's statistics (FR-5.13, CR-24). */
public class StatsController {
    private final StatsView view;
    private final GameHistory history;

    /**
     * @param view    the statistics screen
     * @param history the history file
     * @param back    goes back to the menu
     */
    public StatsController(StatsView view, GameHistory history, Runnable back) {
        this.view = view;
        this.history = history;
        view.onBack(e -> back.run());
    }

    /** Reads the history file and shows the statistics, or an error if it cannot be read (FR-5.09). */
    public void open() {
        try {
            List<GameRecord> records = history.load();
            view.showStats(PlayerStats.from(records), records.size());
        } catch (IOException | RuntimeException e) {
            view.showError("The history file could not be read: " + e.getMessage());
        }
    }
}
