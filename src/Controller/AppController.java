package Controller;

import java.io.IOException;
import java.nio.file.Path;
import javax.swing.JOptionPane;

import Model.Game;
import Model.GameHistory;
import Model.AdminAuth;
import Model.GameRecord;
import Model.QuestionBank;
import View.EndView;
import View.GameView;
import View.HistoryView;
import View.LoginView;
import View.MainFrame;
import View.MainMenuView;
import View.QuestionManagementView;
import View.RulesView;
import View.SetupView;
import View.StatsView;

/** Creates the screens and moves between them. Owns the shared data (question bank and history). */
public class AppController {
    public static final String MENU = "menu", SETUP = "setup", GAME = "game", HISTORY = "history", RULES = "rules", END = "end",
            LOGIN = "login", QUESTIONS = "questions", STATS = "stats";

    private final MainFrame frame = new MainFrame();
    private final MainMenuView menu;
    private final QuestionBank questionBank;
    private final GameHistory history;
    private final SetupController setupController;
    private final GameController gameController;
    private final HistoryController historyController;
    private final StatsController statsController;
    private final EndView endView;
    private final AdminAuth auth;
    private final LoginController loginController;
    private final LoginView loginView;
    private QuestionManagementController questionController;
    private String current = MENU;

    /**
     * Loads the question bank, builds every screen with its controller and wires the menu.
     * If the question bank cannot be read, a message is shown and the game still opens.
     *
     * @param dataDir folder with questions.db and game_history.csv
     */
    public AppController(Path dataDir) {
        history = new GameHistory(dataDir.resolve("game_history.csv"));
        QuestionBank bank;
        try {
            bank = QuestionBank.openDatabase(dataDir);
        } catch (IOException | RuntimeException e) {
            JOptionPane.showMessageDialog(null, "Could not load the question bank: " + e.getMessage());
            bank = new QuestionBank(dataDir.resolve("questions.csv"));
        }
        questionBank = bank;
        AdminAuth a = null;
        try {
            a = new AdminAuth(dataDir.resolve("admin.csv"));
        } catch (IOException e) {
            JOptionPane.showMessageDialog(null, "Could not read the administrator file: " + e.getMessage());
        }
        auth = a;

        menu = new MainMenuView();
        SetupView setupView = new SetupView();
        GameView gameView = new GameView();
        HistoryView historyView = new HistoryView();
        RulesView rulesView = new RulesView();
        StatsView statsView = new StatsView();
        endView = new EndView();
        loginView = new LoginView();
        QuestionManagementView questionView = new QuestionManagementView();
        frame.addScreen(LOGIN, loginView);
        frame.addScreen(QUESTIONS, questionView);
        frame.addScreen(MENU, menu);
        frame.addScreen(SETUP, setupView);
        frame.addScreen(GAME, gameView);
        frame.addScreen(HISTORY, historyView);
        frame.addScreen(RULES, rulesView);
        frame.addScreen(STATS, statsView);
        frame.addScreen(END, endView);

        setupController = new SetupController(this, setupView);
        gameController = new GameController(this, gameView, history);
        historyController = new HistoryController(this, historyView, history);
        statsController = new StatsController(statsView, history, this::showMenu);
        loginController = new LoginController(loginView, auth, this::showQuestionManagement, this::showMenu);
        if (auth != null)
            questionController = new QuestionManagementController(questionView, questionBank, auth, this::showMenu, () -> {
                loginController.open();
                loginView.showError("You were logged out after 10 minutes without activity. Log in again.");
                show(LOGIN);
            });

        menu.onNewGame(e -> showSetup());
        menu.onHistory(e -> showHistory());
        menu.onStats(e -> { statsController.open(); show(STATS); });
        menu.onRules(e -> show(RULES));
        rulesView.onBack(e -> showMenu());
        endView.onPlayAgain(e -> showSetup());
        endView.onHistory(e -> showHistory());
        endView.onMenu(e -> showMenu());
        // Question Management is behind the administrator login (FR-6.01, SEC-1).
        menu.onQuestions(e -> {
            if (loginController.open()) show(LOGIN);
            else JOptionPane.showMessageDialog(frame, "The administrator file could not be read, so nobody can log in.",
                    "Question management", JOptionPane.ERROR_MESSAGE);
        });
        menu.onExit(e -> System.exit(0));
        // Closing the window during a game asks first, like Quit to menu (CR-11, FR-5.12).
        frame.onClose(() -> {
            if (!GAME.equals(current) || gameController.confirmLeave()) System.exit(0);
        });
    }

    /** Shows the window with the main menu. */
    public void start() {
        frame.setVisible(true);
        showMenu();
    }

    /** @return the question bank that new games take their questions from */
    public QuestionBank getQuestionBank() { return questionBank; }

    /** Shows the main menu and puts the focus on its first option. */
    public void showMenu() { show(MENU); menu.focusFirst(); }
    /** Opens the New game screen with an empty form. */
    public void showSetup() { setupController.open(); show(SETUP); }
    /** Opens the Game history screen with the records read again from the file. */
    public void showHistory() { historyController.open(); show(HISTORY); }
    /**
     * Shows the game screen for a game that has just been set up.
     *
     * @param game the new game
     */
    public void startGame(Game game) { gameController.open(game); show(GAME); }

    /**
     * Shows the end screen of a finished game (FR-5.03).
     *
     * @param game   the finished game
     * @param record its history record, or null if it was not saved
     * @param error  why it was not saved, or null
     */
    public void showEnd(Game game, GameRecord record, String error) { endView.show(game, record, error); show(END); }

    /** Opens Question Management after a successful login (FR-6.04). */
    void showQuestionManagement() {
        questionController.open();
        show(QUESTIONS);
    }

    private void show(String screen) {
        current = screen;
        frame.showScreen(screen);
    }
}
