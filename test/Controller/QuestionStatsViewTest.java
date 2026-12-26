package Controller;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import Model.AdminAuth;
import Model.Difficulty;
import Model.Question;
import Model.QuestionBank;
import Model.QuestionDatabase;
import Model.QuestionStats;
import View.QuestionManagementView;

/** Question statistics in Question Management: the Asked and Right columns and Most missed first (FR-6.14, CR-34). */
class QuestionStatsViewTest {
    @TempDir Path dir;
    QuestionManagementView view;
    QuestionBank bank;
    AdminAuth auth;
    QuestionManagementController controller;

    @BeforeEach
    void setUp() throws Exception {
        bank = new QuestionBank(new QuestionDatabase(dir.resolve("questions.db")));
        int id = 1;
        for (Difficulty d : Difficulty.values())
            for (int k = 0; k < 10; k++)
                bank.add(new Question(id++, d, "Testing", d + " question " + k, List.of("a", "b", "c", "d"), 1), "setup");
        // Question 4: 1 of 4 right. Question 9: 3 of 4. Question 2: 1 of 2. Question 12: 0 of 1. The rest never asked.
        answer(4, 1, 4);
        answer(9, 3, 4);
        answer(2, 1, 2);
        answer(12, 0, 1);
        auth = new AdminAuth(dir.resolve("admin.csv"));
        auth.createAdmin("David", "spider2026".toCharArray());
        auth.login("David", "spider2026".toCharArray());
        view = new QuestionManagementView();
        controller = new QuestionManagementController(view, bank, auth, () -> { }, () -> { });
        controller.open();
    }

    @AfterEach
    void tearDown() { controller.logout(); }

    private void answer(int id, int right, int asked) {
        for (int k = 0; k < asked; k++) bank.recordAnswer(id, k < right);
    }

    private int rowOf(int id) {
        for (int r = 0; r < view.getRowCount(); r++) if (view.getIdAt(r) == id) return r;
        throw new AssertionError("question " + id + " is not shown");
    }

    private List<Integer> shownIds() {
        List<Integer> ids = new ArrayList<>();
        for (int r = 0; r < view.getRowCount(); r++) ids.add(view.getIdAt(r));
        return ids;
    }

    @Test
    void theListShowsHowEachQuestionDid() {
        assertEquals("1 (25%)", view.getRightText(rowOf(4)));
        assertEquals("3 (75%)", view.getRightText(rowOf(9)));
        assertEquals("-", view.getRightText(rowOf(1)), "never asked");
    }

    @Test
    void byIdIsTheStartingOrder() {
        assertFalse(view.isMostMissedFirst());
        assertEquals(1, view.getIdAt(0));
        assertEquals(30, view.getIdAt(29));
    }

    @Test
    void mostMissedFirstPutsTheHardestQuestionsOnTop() {
        view.setMostMissedFirst(true);
        assertEquals(List.of(12, 4, 2, 9), shownIds().subList(0, 4), "0%, 25%, 50%, 75%");
        assertEquals(List.of(1, 3, 5), shownIds().subList(4, 7), "then the questions never asked, by ID");
        assertEquals(30, view.getRowCount());
    }

    @Test
    void theOrderWorksWithTheFilter() {
        view.setFilter(Difficulty.MEDIUM);   // ids 11 to 20
        view.setMostMissedFirst(true);
        assertEquals(12, view.getIdAt(0));
        assertEquals(10, view.getRowCount());
    }

    @Test
    void sameShareTheQuestionAskedMoreOftenComesFirst() {
        Map<Integer, QuestionStats> s = Map.of(1, new QuestionStats(2, 1), 2, new QuestionStats(10, 5));
        List<Question> qs = bank.getAll().subList(0, 2);
        List<Question> ordered = QuestionManagementController.mostMissedFirst(qs, id -> s.getOrDefault(id, QuestionStats.NONE));
        assertEquals(2, ordered.get(0).getId());
    }
}
