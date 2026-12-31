package Controller;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import Model.AdminAuth;
import Model.Difficulty;
import Model.Question;
import Model.QuestionBank;
import Model.QuestionDatabase;
import Model.QuestionLog;
import View.QuestionManagementView;

/** The Question Management screen (FR-6.03 to FR-6.05). */
class QuestionManagementControllerTest {
    static class TestClock extends Clock {
        Instant now = Instant.parse("2026-12-13T10:00:00Z");
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }

    @TempDir Path dir;
    TestClock clock = new TestClock();
    QuestionManagementView view;
    QuestionBank bank;
    AdminAuth auth;
    QuestionManagementController controller;
    int backToMenu, backToLogin;

    @BeforeEach
    void setUp() throws Exception {
        bank = new QuestionBank(new QuestionDatabase(dir.resolve("questions.db")));
        int id = 1;
        for (Difficulty d : Difficulty.values())
            for (int k = 0; k < 10; k++)
                bank.add(new Question(id++, d, "Testing", d + " question " + k, List.of("a", "b", "c", "d"), 1), "setup");
        bank.setLog(new QuestionLog(dir.resolve("question_log.csv")));
        auth = new AdminAuth(dir.resolve("admin.csv"), clock);
        auth.createAdmin("Bothyna", "spider2026".toCharArray());
        auth.login("Bothyna", "spider2026".toCharArray());
        view = new QuestionManagementView();
        controller = new QuestionManagementController(view, bank, auth, () -> backToMenu++, () -> backToLogin++);
        controller.open();
    }

    @AfterEach
    void tearDown() { controller.logout(); }

    @Test
    void showsEveryQuestion() {
        assertEquals(30, view.getRowCount());
        assertEquals("30 questions", view.getStatus());
    }

    @Test
    void filterShowsOneLevel() {
        view.setFilter(Difficulty.HARD);
        assertEquals(10, view.getRowCount());
        assertEquals("10 of 30 questions", view.getStatus());
    }

    @Test
    void addSavesAValidQuestion() throws Exception {
        controller.add();
        view.fill(Difficulty.MEDIUM, "Requirements", "What does FR stand for?",
                List.of("Functional requirement", "Final release", "Fixed rule", "Free resource"), 1);
        controller.save();
        assertFalse(view.isEditing());
        assertEquals("Question 31 added.", view.getStatus());
        assertEquals(31, bank.getAll().size());
        assertEquals("Bothyna", new QuestionLog(dir.resolve("question_log.csv")).read().get(0).get(1));
    }

    @Test
    void invalidQuestionStaysInTheFormWithEveryProblem() {
        controller.add();
        view.fill(Difficulty.EASY, "Testing", "", List.of("same", "same", "c", "d"), 1);
        controller.save();
        assertTrue(view.isEditing());
        assertEquals("Write the question.\nAnswers A and B are the same.", view.getError());
        assertEquals(30, bank.getAll().size());
    }

    @Test
    void editChangesTheChosenQuestion() {
        view.select(5);
        controller.edit();
        assertTrue(view.isEditing());
        assertEquals("EASY question 4", view.getText());
        view.fill(Difficulty.EASY, "Testing", "Edited text", List.of("a", "b", "c", "d"), 2);
        controller.save();
        assertEquals("Edited text", bank.getAll().get(4).getText());
        assertEquals(2, bank.getAll().get(4).getCorrectAnswer());
    }

    @Test
    void cancelLeavesTheQuestionUnchanged() {
        view.select(5);
        controller.edit();
        view.fill(Difficulty.EASY, "Testing", "Not saved", List.of("a", "b", "c", "d"), 2);
        controller.cancel();
        assertFalse(view.isEditing());
        assertEquals("EASY question 4", bank.getAll().get(4).getText());
        assertEquals("Nothing was changed.", view.getStatus());
    }

    @Test
    void deleteNeedsConfirmation() throws Exception {
        bank.add(new Question(31, Difficulty.EASY, "Testing", "Eleventh", List.of("a", "b", "c", "d"), 1), "setup");
        controller.open();
        view.setConfirmation(message -> false);
        view.select(31);
        controller.delete();
        assertEquals(31, bank.getAll().size(), "No keeps the question");
        view.setConfirmation(message -> message.startsWith("Delete question 31?"));
        controller.delete();
        assertEquals(30, bank.getAll().size());
    }

    @Test
    void deleteBelowTenPerLevelIsRefused() {
        view.setConfirmation(message -> true);
        view.select(1);
        controller.delete();
        assertEquals(30, bank.getAll().size());
        assertTrue(view.getStatus().contains("at least 10"));
    }

    @Test
    void sessionEndsAfterTenMinutesWithoutActivity() {
        clock.now = clock.now.plus(Duration.ofMinutes(10));
        controller.add();
        assertFalse(view.isEditing());
        assertEquals(1, backToLogin);
        assertFalse(auth.isLoggedIn());
    }

    @Test
    void activityKeepsTheSessionOpen() {
        clock.now = clock.now.plus(Duration.ofMinutes(9));
        controller.add();
        controller.cancel();
        clock.now = clock.now.plus(Duration.ofMinutes(9));
        controller.add();
        assertTrue(view.isEditing());
        assertEquals(0, backToLogin);
    }

    @Test
    void logoutEndsTheSessionAndGoesToTheMenu() {
        controller.logout();
        assertFalse(auth.isLoggedIn());
        assertEquals(1, backToMenu);
    }

    @Test
    void searchFindsWordsInTheQuestionText() {
        view.setSearch("question 3");
        assertEquals(3, view.getRowCount(), "EASY, MEDIUM and HARD question 3");
        assertEquals("3 of 30 questions", view.getStatus());
    }

    @Test
    void searchAndLevelFilterWorkTogether() {
        view.setFilter(Difficulty.HARD);
        view.setSearch("QUESTION 3");
        assertEquals(1, view.getRowCount(), "capitals do not count");
    }

    @Test
    void searchLooksInAnswersAndTopic() throws Exception {
        bank.add(new Question(31, Difficulty.EASY, "Maintenance", "Which kind of change is this?",
                List.of("Adaptive", "Corrective", "Perfective", "Preventive"), 2), "setup");
        view.setSearch("corrective maintenance");
        assertEquals(1, view.getRowCount());
    }

    @Test
    void emptySearchShowsEverything() {
        view.setSearch("nothing like this");
        assertEquals(0, view.getRowCount());
        view.setSearch("  ");
        assertEquals(30, view.getRowCount());
        assertEquals("30 questions", view.getStatus());
    }

    @Test
    void changePasswordAsksAgainUntilItWorks() throws Exception {
        java.util.List<String> problems = new java.util.ArrayList<>();
        char[][][] tries = {
                {"spider2026".toCharArray(), "newpass77".toCharArray(), "newpass78".toCharArray()},
                {"spider2026".toCharArray(), "newpass77".toCharArray(), "newpass77".toCharArray()}};
        int[] n = {0};
        view.setPasswordPrompt(problem -> { problems.add(problem); return tries[n[0]++]; });
        controller.changePassword();
        assertEquals(java.util.Arrays.asList(null, "The two new passwords are not the same."), problems);
        assertEquals("The password was changed.", view.getStatus());
        controller.logout();
        assertEquals(AdminAuth.LoginResult.OK, auth.login("Bothyna", "newpass77".toCharArray()));
    }

    @Test
    void cancelKeepsTheOldPassword() throws Exception {
        view.setPasswordPrompt(problem -> null);
        controller.changePassword();
        assertEquals("The password was not changed.", view.getStatus());
        controller.logout();
        assertEquals(AdminAuth.LoginResult.OK, auth.login("Bothyna", "spider2026".toCharArray()));
    }

    @Test
    void exportAndImportThroughTheScreen() throws Exception {
        java.nio.file.Path out = java.nio.file.Files.createTempFile("questions", ".csv");
        java.nio.file.Files.delete(out);
        view.setFileChooser(save -> out);
        controller.exportQuestions();
        assertEquals("Exported 30 questions to " + out.getFileName() + ".", view.getStatus());

        java.nio.file.Files.writeString(out, Model.QuestionBank.HEADER + "\n1,easy,Testing,Imported one?,a,b,c,d,1\n2,easy,Testing,,a,b,c,d,1\n");
        java.util.List<String> reports = new java.util.ArrayList<>();
        view.setReport(reports::add);
        controller.importQuestions();
        assertEquals("Imported 1 question, skipped 1 row.", view.getStatus());
        assertEquals("Imported 1 question. These rows were skipped:\nLine 3: Write the question.", reports.get(0));
        assertEquals(31, view.getRowCount(), "the list shows the new question");
        java.nio.file.Files.delete(out);
    }

    @Test
    void exportAsksBeforeReplacingAFile() throws Exception {
        java.nio.file.Path out = java.nio.file.Files.createTempFile("questions", ".csv");
        view.setFileChooser(save -> out);
        view.setConfirmation(message -> false);
        controller.exportQuestions();
        assertEquals("Nothing was exported.", view.getStatus());
        assertEquals(0, java.nio.file.Files.size(out));
        java.nio.file.Files.delete(out);
    }

    @Test
    void cancellingTheFileChooserChangesNothing() {
        view.setFileChooser(save -> null);
        controller.importQuestions();
        assertEquals("Nothing was imported.", view.getStatus());
        assertEquals(30, view.getRowCount());
    }

    @Test
    void aFileThatIsNotUtf8IsExplained() throws Exception {
        java.nio.file.Path file = java.nio.file.Files.createTempFile("questions", ".csv");
        java.nio.file.Files.write(file, (Model.QuestionBank.HEADER + "\n1,easy,QA,\u05e9\u05dc\u05d5\u05dd,a,b,c,d,1\n").getBytes("windows-1255"));
        view.setFileChooser(save -> file);
        controller.importQuestions();
        assertTrue(view.getError().contains("UTF-8"), view.getError());
        assertEquals(30, view.getRowCount());
        java.nio.file.Files.delete(file);
    }
}
