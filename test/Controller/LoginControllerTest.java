package Controller;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import Model.AdminAuth;
import View.LoginView;

/** The login screen in front of Question Management (FR-6.01, FR-6.02). */
class LoginControllerTest {
    @TempDir Path dir;
    LoginView view;
    AdminAuth auth;
    LoginController controller;
    int openedQuestions;

    @BeforeEach
    void setUp() throws Exception {
        view = new LoginView();
        auth = new AdminAuth(dir.resolve("admin.csv"));
        controller = new LoginController(view, auth, () -> openedQuestions++, () -> { });
    }

    private void createAdmin() throws Exception {
        auth.createAdmin("admin", "spider2026".toCharArray());
        controller.open();
    }

    @Test
    void firstTimeAsksToCreateTheAdministrator() {
        assertTrue(controller.open());
        assertTrue(view.isCreating());
    }

    @Test
    void weakPasswordIsRefused() {
        controller.open();
        view.fill("admin", "short1", "short1");
        controller.submit();
        assertEquals("The password needs at least 8 characters.", view.getError());
        assertFalse(auth.hasAdmin());
    }

    @Test
    void bothPasswordsMustBeTheSame() {
        controller.open();
        view.fill("admin", "spider2026", "spider2027");
        controller.submit();
        assertEquals("The two passwords are not the same.", view.getError());
        assertFalse(auth.hasAdmin());
    }

    @Test
    void creatingTheAdministratorOpensQuestionManagement() {
        controller.open();
        view.fill("admin", "spider2026", "spider2026");
        controller.submit();
        assertTrue(auth.hasAdmin());
        assertTrue(auth.isLoggedIn());
        assertEquals(1, openedQuestions);
    }

    @Test
    void laterTheScreenAsksToLogIn() throws Exception {
        createAdmin();
        assertFalse(view.isCreating());
    }

    @Test
    void wrongLoginGetsTheGenericMessage() throws Exception {
        createAdmin();
        view.fill("admin", "wrongpass1", "");
        controller.submit();
        assertEquals(AdminAuth.WRONG_LOGIN, view.getError());
        assertEquals(0, openedQuestions);
    }

    @Test
    void rightLoginOpensQuestionManagement() throws Exception {
        createAdmin();
        view.fill("admin", "spider2026", "");
        controller.submit();
        assertEquals(1, openedQuestions);
    }

    @Test
    void fifthFailureShowsTheBlock() throws Exception {
        createAdmin();
        for (int i = 0; i < AdminAuth.MAX_FAILURES; i++) {
            view.fill("admin", "wrongpass1", "");
            controller.submit();
        }
        assertTrue(view.getError().startsWith("Too many failed logins. Try again in 4:"));
    }

    @Test
    void blockedMessageShowsMinutesAndSeconds() {
        assertEquals("Too many failed logins. Try again in 4:59.", LoginController.blockedMessage(Duration.ofSeconds(299)));
        assertEquals("Too many failed logins. Try again in 0:01.", LoginController.blockedMessage(Duration.ofMillis(300)));
    }

    @Test
    void unreadableAdministratorFileKeepsEveryoneOut() {
        LoginController noAuth = new LoginController(new LoginView(), null, () -> openedQuestions++, () -> { });
        assertFalse(noAuth.open());
    }
}
