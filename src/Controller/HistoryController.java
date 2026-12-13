package Controller;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import Model.GameHistory;
import Model.GameRecord;
import View.HistoryView;

/** Loads the history CSV and shows it in the order chosen in Sort by (FR-5.10). */
public class HistoryController {
    private final HistoryView view;
    private final GameHistory history;
    private List<GameRecord> records = new ArrayList<>();

    /**
     * @param app     used to go back to the menu
     * @param view    the history screen
     * @param history the history file
     */
    public HistoryController(AppController app, HistoryView view, GameHistory history) {
        this.view = view;
        this.history = history;
        view.onBack(e -> app.showMenu());
        view.onOrder(e -> view.showRecords(view.getOrder().sort(records)));
    }

    /** Reads the history file and shows its records, or an error if the file cannot be read (FR-5.09). */
    public void open() {
        try {
            records = history.load();
            view.showRecords(view.getOrder().sort(records));
        } catch (IOException | RuntimeException e) {
            records = new ArrayList<>();
            view.showError("The history file could not be read: " + e.getMessage());
        }
    }
}
