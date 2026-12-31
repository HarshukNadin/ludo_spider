package Controller;

import java.io.IOException;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.IntFunction;
import javax.swing.Timer;

import Model.AdminAuth;
import Model.Difficulty;
import Model.Question;
import Model.QuestionBank;
import Model.QuestionRules;
import Model.QuestionStats;
import View.QuestionManagementView;

/**
 * Runs Question Management (US-12) for the logged-in administrator: list and filter (FR-6.04),
 * add, edit, cancel and delete after confirmation (FR-6.05). Every action first checks that the
 * session is still open; after 10 minutes without activity the administrator is sent back to
 * the login (FR-6.03).
 */
public class QuestionManagementController {
    private final QuestionManagementView view;
    private final QuestionBank bank;
    private final AdminAuth auth;
    private final Runnable onLogout;
    private final Runnable onExpired;
    private final Timer sessionCheck;
    private Integer editingId; // null while adding a new question

    /**
     * @param view      the Question Management screen
     * @param bank      the question bank the games use
     * @param auth      the administrator login
     * @param onLogout  goes back to the menu after Log out
     * @param onExpired goes back to the login when the session ran out
     */
    public QuestionManagementController(QuestionManagementView view, QuestionBank bank, AdminAuth auth,
                                        Runnable onLogout, Runnable onExpired) {
        this.view = view;
        this.bank = bank;
        this.auth = auth;
        this.onLogout = onLogout;
        this.onExpired = onExpired;
        // While the screen is open, check the session every 15 seconds, so an idle screen closes by itself.
        sessionCheck = new Timer(15_000, e -> { if (!auth.isLoggedIn()) expire(); });
        view.onFilter(e -> { if (active()) refresh(); });
        view.onSearch(() -> { if (active()) refresh(); });
        view.onOrder(e -> { if (active()) refresh(); });
        view.onAdd(e -> add());
        view.onEdit(e -> edit());
        view.onDelete(e -> delete());
        view.onSave(e -> save());
        view.onCancel(e -> cancel());
        view.onLogout(e -> logout());
        view.onChangePassword(e -> changePassword());
        view.onImport(e -> importQuestions());
        view.onExport(e -> exportQuestions());
    }

    /** Shows every question; called right after a successful login. */
    public void open() {
        view.setAdmin(auth.getAdminName());
        view.setFilter(null);
        view.setSearch("");
        view.setMostMissedFirst(false);
        view.closeEditor();
        refresh();
        view.showStatus(bank.getAll().size() + " questions");
        sessionCheck.start();
    }

    /** The session is open: counts as activity. Closed: back to the login. */
    boolean active() {
        if (auth.isLoggedIn()) {
            auth.touch();
            return true;
        }
        expire();
        return false;
    }

    private void refresh() {
        Difficulty level = view.getFilter();
        String[] words = view.getSearch().toLowerCase(Locale.ROOT).split("\\s+");
        List<Question> shown = bank.getAll().stream()
                .filter(q -> level == null || q.getDifficulty() == level)
                .filter(q -> matches(q, words)).toList();
        if (view.isMostMissedFirst()) shown = mostMissedFirst(shown, bank::statsOf);
        view.showQuestions(shown, bank.getAll().size(), bank::statsOf);
    }

    /**
     * Most missed first (FR-6.14, CR-34): the questions answered correctly least often come first; with the
     * same share, the one asked more often (more certain) comes first. Questions never asked come last, by ID.
     *
     * @param questions the questions to order
     * @param stats     how each question did in games
     * @return a new list in that order
     */
    static List<Question> mostMissedFirst(List<Question> questions, IntFunction<QuestionStats> stats) {
        Comparator<Question> neverAskedLast = Comparator.comparing(q -> stats.apply(q.getId()).asked() == 0);
        return questions.stream().sorted(neverAskedLast
                .thenComparingInt(q -> stats.apply(q.getId()).percentCorrect())
                .thenComparing(Comparator.comparingInt((Question q) -> stats.apply(q.getId()).asked()).reversed())
                .thenComparingInt(Question::getId)).toList();
    }

    /**
     * Search (FR-6.11, CR-25): every word has to appear somewhere in the question, its answers or
     * its topic. Capitals do not count. No words matches every question.
     *
     * @param q     a question
     * @param words the search words, in lower case
     * @return true if the question has all of them
     */
    static boolean matches(Question q, String[] words) {
        String all = (q.getText() + " " + q.getTopic() + " " + String.join(" ", q.getAnswers())).toLowerCase(Locale.ROOT);
        for (String w : words)
            if (!w.isEmpty() && !all.contains(w)) return false;
        return true;
    }

    void add() {
        if (!active()) return;
        editingId = null;
        view.openEditor(null);
    }

    void edit() {
        if (!active()) return;
        Question q = selected();
        if (q == null) return;
        editingId = q.getId();
        view.openEditor(q);
    }

    void cancel() {
        if (!active()) return;
        view.closeEditor();
        view.showStatus("Nothing was changed.");
    }

    void save() {
        if (!active()) return;
        int id = editingId == null ? bank.nextId() : editingId;
        List<String> problems = QuestionRules.check(id, view.getLevel(), view.getTopic(), view.getText(),
                view.getAnswers(), view.getCorrect(), bank.getAll());
        if (!problems.isEmpty()) {
            view.showError(String.join("\n", problems));
            return;
        }
        Question q = new Question(id, view.getLevel(), view.getTopic(), view.getText(), view.getAnswers(), view.getCorrect());
        try {
            if (editingId == null) bank.add(q, auth.getAdminName());
            else bank.update(q, auth.getAdminName());
        } catch (IllegalArgumentException | IllegalStateException e) {
            view.showError(e.getMessage());
            return;
        } catch (IOException e) {
            view.showError("The question was not saved: " + e.getMessage());
            return;
        }
        view.closeEditor();
        refresh();
        view.select(id);
        view.showStatus("Question " + id + (editingId == null ? " added." : " saved."));
    }

    void delete() {
        if (!active()) return;
        Question q = selected();
        if (q == null) return;
        if (!view.confirmDelete("Delete question " + q.getId() + "?\n\"" + q.getText() + "\"\nThis cannot be undone.")) return;
        try {
            bank.delete(q.getId(), auth.getAdminName());
        } catch (IllegalStateException e) {
            view.showError(e.getMessage());
            return;
        } catch (IOException e) {
            view.showError("The question was not deleted: " + e.getMessage());
            return;
        }
        refresh();
        view.showStatus("Question " + q.getId() + " deleted.");
    }

    /**
     * Changes the administrator password (FR-6.12, CR-26). The dialog comes back with the reason
     * until the change works or the administrator clicks Cancel.
     */
    void changePassword() {
        if (!active()) return;
        String problem = null;
        while (true) {
            char[][] typed = view.askNewPassword(problem);
            if (typed == null) {
                view.showStatus("The password was not changed.");
                return;
            }
            try {
                if (!auth.isLoggedIn()) {
                    expire();
                    return;
                }
                if (!Arrays.equals(typed[1], typed[2])) {
                    problem = "The two new passwords are not the same.";
                    continue;
                }
                auth.changePassword(typed[0], typed[1]);
                view.showStatus("The password was changed.");
                return;
            } catch (IllegalArgumentException e) {
                problem = e.getMessage();
            } catch (IOException e) {
                problem = "The password could not be saved: " + e.getMessage();
            } finally {
                for (char[] t : typed) Arrays.fill(t, '\0');
            }
        }
    }

    /** Saves every question to a CSV file the administrator chooses (FR-6.13, CR-28). */
    void exportQuestions() {
        if (!active()) return;
        java.nio.file.Path file = view.chooseFile(true);
        if (file == null) {
            view.showStatus("Nothing was exported.");
            return;
        }
        if (java.nio.file.Files.exists(file) && !view.confirm(file.getFileName() + " already exists. Replace it?")) {
            view.showStatus("Nothing was exported.");
            return;
        }
        try {
            int n = Model.QuestionTransfer.export(file, bank.getAll());
            view.showStatus("Exported " + n + " questions to " + file.getFileName() + ".");
        } catch (IOException e) {
            view.showError("The file could not be written: " + e.getMessage());
        }
    }

    /**
     * Adds the questions of a CSV file the administrator chooses (FR-6.13, CR-28). The rows that
     * were skipped are listed in a dialog with the reason for each.
     */
    void importQuestions() {
        if (!active()) return;
        java.nio.file.Path file = view.chooseFile(false);
        if (file == null) {
            view.showStatus("Nothing was imported.");
            return;
        }
        Model.QuestionTransfer.ImportResult result;
        try {
            result = Model.QuestionTransfer.importInto(file, bank, auth.getAdminName());
        } catch (IllegalArgumentException e) {
            view.showError(e.getMessage());
            return;
        } catch (java.nio.charset.CharacterCodingException e) {
            view.showError("This file is not saved as UTF-8. In Excel, save it as \"CSV UTF-8\" and import it again.");
            return;
        } catch (IOException e) {
            view.showError("The file could not be read: " + e.getMessage());
            return;
        }
        refresh();
        String done = "Imported " + result.added() + (result.added() == 1 ? " question" : " questions");
        if (result.skipped().isEmpty()) {
            view.showStatus(done + ".");
            return;
        }
        int n = result.skipped().size();
        view.showStatus(done + ", skipped " + n + (n == 1 ? " row." : " rows."));
        // A long list is cut, so the dialog still fits on the screen.
        List<String> shown = result.skipped().subList(0, Math.min(n, 15));
        String more = n > shown.size() ? "\n... and " + (n - shown.size()) + " more." : "";
        view.showReport(done + ". These rows were skipped:\n" + String.join("\n", shown) + more);
    }

    void logout() {
        sessionCheck.stop();
        auth.logout();
        view.closeEditor();
        onLogout.run();
    }

    private void expire() {
        sessionCheck.stop();
        auth.logout();
        view.closeEditor();
        onExpired.run();
    }

    private Question selected() {
        Integer id = view.getSelectedId();
        if (id == null) return null;
        return bank.getAll().stream().filter(q -> q.getId() == id).findFirst().orElse(null);
    }
}
