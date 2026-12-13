package Controller;

import java.io.IOException;
import java.util.List;
import javax.swing.Timer;

import Model.AdminAuth;
import Model.Difficulty;
import Model.Question;
import Model.QuestionBank;
import Model.QuestionRules;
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
        view.onAdd(e -> add());
        view.onEdit(e -> edit());
        view.onDelete(e -> delete());
        view.onSave(e -> save());
        view.onCancel(e -> cancel());
        view.onLogout(e -> logout());
    }

    /** Shows every question; called right after a successful login. */
    public void open() {
        view.setAdmin(auth.getAdminName());
        view.setFilter(null);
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
        List<Question> shown = bank.getAll().stream().filter(q -> level == null || q.getDifficulty() == level).toList();
        view.showQuestions(shown, bank.getAll().size());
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
