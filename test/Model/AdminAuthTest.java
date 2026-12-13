package Model;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Tests for the administrator login (FR-6.01 to FR-6.03). */
class AdminAuthTest {
    /** A clock the test moves forward by hand. */
    static class TestClock extends Clock {
        Instant now = Instant.parse("2026-12-09T10:00:00Z");
        void advance(Duration d) { now = now.plus(d); }
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }

    @TempDir Path dir;
    Path file;
    TestClock clock;
    AdminAuth auth;

    @BeforeEach
    void setUp() throws Exception {
        file = dir.resolve("admin.csv");
        clock = new TestClock();
        auth = new AdminAuth(file, clock);
    }

    private void createAdmin() throws Exception {
        auth.createAdmin("admin", "spider2026".toCharArray());
    }

    @Test
    void noAdministratorAtFirst() {
        assertFalse(auth.hasAdmin());
        assertEquals(AdminAuth.LoginResult.WRONG, auth.login("admin", "spider2026".toCharArray()));
    }

    @Test
    void passwordRulesOfFr601() {
        assertNotNull(AdminAuth.checkNewPassword("abc1234".toCharArray()), "7 characters is too short");
        assertNotNull(AdminAuth.checkNewPassword("abcdefgh".toCharArray()), "no digit");
        assertNotNull(AdminAuth.checkNewPassword("12345678".toCharArray()), "no letter");
        assertNull(AdminAuth.checkNewPassword("abcdefg1".toCharArray()), "8 characters with a letter and a digit");
    }

    @Test
    void weakPasswordIsNotSaved() {
        assertThrows(IllegalArgumentException.class, () -> auth.createAdmin("admin", "short1".toCharArray()));
        assertFalse(auth.hasAdmin());
        assertFalse(Files.exists(file));
    }

    @Test
    void onlyOneAdministratorCanBeCreated() throws Exception {
        createAdmin();
        assertThrows(IllegalStateException.class, () -> auth.createAdmin("other", "another99".toCharArray()));
    }

    @Test
    void passwordIsNotStoredInReadableForm() throws Exception {
        createAdmin();
        String text = Files.readString(file, StandardCharsets.UTF_8);
        assertFalse(text.contains("spider2026"));
        assertTrue(text.startsWith("name,salt,hash,iterations"));
    }

    @Test
    void rightPasswordLogsIn() throws Exception {
        createAdmin();
        assertEquals(AdminAuth.LoginResult.OK, auth.login("admin", "spider2026".toCharArray()));
        assertTrue(auth.isLoggedIn());
    }

    @Test
    void administratorIsKeptAfterRestart() throws Exception {
        createAdmin();
        AdminAuth again = new AdminAuth(file, clock);
        assertTrue(again.hasAdmin());
        assertEquals("admin", again.getAdminName());
        assertEquals(AdminAuth.LoginResult.OK, again.login("admin", "spider2026".toCharArray()));
    }

    @Test
    void wrongNameAndWrongPasswordGetTheSameResult() throws Exception {
        createAdmin();
        assertEquals(AdminAuth.LoginResult.WRONG, auth.login("admin", "wrongpass1".toCharArray()));
        assertEquals(AdminAuth.LoginResult.WRONG, auth.login("nobody", "spider2026".toCharArray()));
        assertFalse(auth.isLoggedIn());
    }

    @Test
    void fiveFailuresBlockForFiveMinutes() throws Exception {
        createAdmin();
        for (int i = 0; i < 4; i++) {
            assertEquals(AdminAuth.LoginResult.WRONG, auth.login("admin", "wrongpass1".toCharArray()));
        }
        assertEquals(AdminAuth.LoginResult.BLOCKED, auth.login("admin", "wrongpass1".toCharArray()));
        assertEquals(AdminAuth.LoginResult.BLOCKED, auth.login("admin", "spider2026".toCharArray()),
                "even the right password is refused while blocked");
        clock.advance(Duration.ofMinutes(4).plusSeconds(59));
        assertTrue(auth.isBlocked());
        clock.advance(Duration.ofSeconds(1));
        assertFalse(auth.isBlocked());
        assertEquals(AdminAuth.LoginResult.OK, auth.login("admin", "spider2026".toCharArray()));
    }

    @Test
    void successResetsTheFailureCount() throws Exception {
        createAdmin();
        for (int i = 0; i < 4; i++) auth.login("admin", "wrongpass1".toCharArray());
        assertEquals(AdminAuth.LoginResult.OK, auth.login("admin", "spider2026".toCharArray()));
        assertEquals(AdminAuth.LoginResult.WRONG, auth.login("admin", "wrongpass1".toCharArray()),
                "the count started again, so this is failure 1, not 5");
    }

    @Test
    void sessionEndsAfterTenMinutesWithoutActivity() throws Exception {
        createAdmin();
        auth.login("admin", "spider2026".toCharArray());
        clock.advance(Duration.ofMinutes(9));
        auth.touch();
        clock.advance(Duration.ofMinutes(9));
        assertTrue(auth.isLoggedIn(), "activity at minute 9 started the 10 minutes again");
        clock.advance(Duration.ofMinutes(1));
        assertFalse(auth.isLoggedIn());
    }

    @Test
    void logoutEndsTheSession() throws Exception {
        createAdmin();
        auth.login("admin", "spider2026".toCharArray());
        auth.logout();
        assertFalse(auth.isLoggedIn());
    }

    @Test
    void changePasswordNeedsALogin() throws Exception {
        createAdmin();
        assertThrows(IllegalStateException.class, () -> auth.changePassword("spider2026".toCharArray(), "newpass77".toCharArray()));
    }

    @Test
    void changePasswordChecksTheCurrentOneAndTheRule() throws Exception {
        createAdmin();
        auth.login("admin", "spider2026".toCharArray());
        assertEquals("The current password is not right.", assertThrows(IllegalArgumentException.class,
                () -> auth.changePassword("wrongpass1".toCharArray(), "newpass77".toCharArray())).getMessage());
        assertThrows(IllegalArgumentException.class, () -> auth.changePassword("spider2026".toCharArray(), "short1".toCharArray()));
        assertThrows(IllegalArgumentException.class, () -> auth.changePassword("spider2026".toCharArray(), "spider2026".toCharArray()),
                "the same password again");
    }

    @Test
    void newPasswordWorksAfterARestartAndTheOldOneDoesNot() throws Exception {
        createAdmin();
        auth.login("admin", "spider2026".toCharArray());
        auth.changePassword("spider2026".toCharArray(), "newpass77".toCharArray());
        assertFalse(Files.readString(file).contains("newpass77"), "stored only as a hash");
        AdminAuth again = new AdminAuth(file, clock);
        assertEquals(AdminAuth.LoginResult.WRONG, again.login("admin", "spider2026".toCharArray()));
        assertEquals(AdminAuth.LoginResult.OK, again.login("admin", "newpass77".toCharArray()));
    }
}
