package Model;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/**
 * The administrator login for Question Management (SRS Feature 6).
 * <ul>
 *   <li>The first time, an administrator is created with a password of at least 8 characters
 *       that has a letter and a digit (FR-6.01).</li>
 *   <li>A wrong name or password always gets the same message, and 5 failures in a row block
 *       the login for 5 minutes (FR-6.02).</li>
 *   <li>The password is kept only as a salted PBKDF2 hash, and a session ends on logout or
 *       after 10 minutes without activity (FR-6.03).</li>
 * </ul>
 * The administrator is stored in a small UTF-8 file, data/admin.csv (DC-4).
 */
public class AdminAuth {
    /** Failed logins in a row that block the login (FR-6.02). */
    public static final int MAX_FAILURES = 5;
    /** How long the login stays blocked (FR-6.02). */
    public static final Duration BLOCK_TIME = Duration.ofMinutes(5);
    /** A session ends after this long without activity (FR-6.03). */
    public static final Duration SESSION_TIMEOUT = Duration.ofMinutes(10);
    /** Shortest allowed password (FR-6.01). */
    public static final int MIN_PASSWORD = 8;
    /** The one message for any wrong name or password, so it does not tell which was wrong. */
    public static final String WRONG_LOGIN = "Wrong name or password.";

    private static final String HEADER = "name,salt,hash,iterations";
    private static final int ITERATIONS = 120_000;
    private static final int KEY_BITS = 256;

    /** What a login attempt led to. */
    public enum LoginResult {
        /** The name and password are right; a session started. */
        OK,
        /** The name or the password is wrong. */
        WRONG,
        /** Too many failures; the login is blocked for now. */
        BLOCKED
    }

    private final Path file;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    private String name;
    private byte[] salt;
    private byte[] hash;
    private int iterations;

    private int failures;
    private Instant blockedUntil;
    private Instant lastActivity;

    /**
     * @param file the administrator file (data/admin.csv)
     * @throws IOException if the file exists but cannot be read
     */
    public AdminAuth(Path file) throws IOException {
        this(file, Clock.systemDefaultZone());
    }

    /**
     * @param file the administrator file
     * @param clock the clock for the block and the session time; tests pass their own
     * @throws IOException if the file exists but cannot be read or is damaged
     */
    public AdminAuth(Path file, Clock clock) throws IOException {
        this.file = file;
        this.clock = clock;
        load();
    }

    /** @return true when an administrator was already created */
    public boolean hasAdmin() { return name != null; }

    /** @return the administrator's name, or null when there is none yet */
    public String getAdminName() { return name; }

    /**
     * Checks a new password against FR-6.01.
     *
     * @param password the password
     * @return null when it is fine, otherwise the reason it is not
     */
    public static String checkNewPassword(char[] password) {
        if (password == null || password.length < MIN_PASSWORD) {
            return "The password needs at least " + MIN_PASSWORD + " characters.";
        }
        boolean letter = false, digit = false;
        for (char c : password) {
            if (Character.isLetter(c)) letter = true;
            if (Character.isDigit(c)) digit = true;
        }
        if (!letter || !digit) return "The password needs at least one letter and one digit.";
        return null;
    }

    /**
     * Creates the administrator the first time Question Management is opened (FR-6.01).
     *
     * @param adminName the administrator's name
     * @param password the password; checked with {@link #checkNewPassword}
     * @throws IllegalStateException if an administrator already exists
     * @throws IllegalArgumentException if the name is empty or the password is too weak
     * @throws IOException if the file cannot be written
     */
    public void createAdmin(String adminName, char[] password) throws IOException {
        if (hasAdmin()) throw new IllegalStateException("An administrator already exists.");
        if (adminName == null || adminName.isBlank()) throw new IllegalArgumentException("Enter a name.");
        String problem = checkNewPassword(password);
        if (problem != null) throw new IllegalArgumentException(problem);
        byte[] newSalt = new byte[16];
        random.nextBytes(newSalt);
        byte[] newHash = pbkdf2(password, newSalt, ITERATIONS);
        String text = HEADER + "\n" + CsvUtil.escape(adminName.strip()) + "," + b64(newSalt) + "," + b64(newHash)
                + "," + ITERATIONS + "\n";
        writeSafely(text);
        name = adminName.strip();
        salt = newSalt;
        hash = newHash;
        iterations = ITERATIONS;
    }

    /**
     * Changes the administrator's password (FR-6.12, CR-26). Only a logged-in administrator can do
     * it, and only with the current password. The new one follows the rule of FR-6.01, is saved
     * only as a new salted hash, and counts as activity in the session.
     *
     * @param current     the current password
     * @param newPassword the new password
     * @throws IllegalStateException if nobody is logged in
     * @throws IllegalArgumentException if the current password is wrong, or the new one is too weak or the same
     * @throws IOException if the file cannot be written; then the old password stays
     */
    public void changePassword(char[] current, char[] newPassword) throws IOException {
        if (!isLoggedIn()) throw new IllegalStateException("Log in first.");
        if (!MessageDigest.isEqual(hash, pbkdf2(current, salt, iterations)))
            throw new IllegalArgumentException("The current password is not right.");
        String problem = checkNewPassword(newPassword);
        if (problem != null) throw new IllegalArgumentException(problem);
        if (java.util.Arrays.equals(current, newPassword))
            throw new IllegalArgumentException("The new password has to be different from the current one.");
        byte[] newSalt = new byte[16];
        random.nextBytes(newSalt);
        byte[] newHash = pbkdf2(newPassword, newSalt, ITERATIONS);
        writeSafely(HEADER + "\n" + CsvUtil.escape(name) + "," + b64(newSalt) + "," + b64(newHash) + "," + ITERATIONS + "\n");
        salt = newSalt;
        hash = newHash;
        iterations = ITERATIONS;
        touch();
    }

    /**
     * Tries to log in (FR-6.02). After {@link #MAX_FAILURES} failures in a row the login is
     * blocked for {@link #BLOCK_TIME}; while blocked, the password is not even checked.
     *
     * @param adminName the name typed in
     * @param password the password typed in
     * @return {@link LoginResult#OK}, {@link LoginResult#WRONG} or {@link LoginResult#BLOCKED}
     */
    public LoginResult login(String adminName, char[] password) {
        Instant now = clock.instant();
        if (isBlocked()) return LoginResult.BLOCKED;
        boolean ok = hasAdmin() && adminName != null && name.equals(adminName.strip())
                && MessageDigest.isEqual(hash, pbkdf2(password, salt, iterations));
        if (ok) {
            failures = 0;
            lastActivity = now;
            return LoginResult.OK;
        }
        failures++;
        if (failures >= MAX_FAILURES) {
            failures = 0;
            blockedUntil = now.plus(BLOCK_TIME);
            return LoginResult.BLOCKED;
        }
        return LoginResult.WRONG;
    }

    /** @return true while the login is blocked after too many failures */
    public boolean isBlocked() {
        return blockedUntil != null && clock.instant().isBefore(blockedUntil);
    }

    /** @return how long the login stays blocked, or zero when it is not blocked */
    public Duration blockedFor() {
        return isBlocked() ? Duration.between(clock.instant(), blockedUntil) : Duration.ZERO;
    }

    /**
     * @return true while a session is open; a session left alone for {@link #SESSION_TIMEOUT}
     *     is ended here (FR-6.03)
     */
    public boolean isLoggedIn() {
        if (lastActivity == null) return false;
        if (Duration.between(lastActivity, clock.instant()).compareTo(SESSION_TIMEOUT) >= 0) {
            lastActivity = null;
            return false;
        }
        return true;
    }

    /** Records activity in Question Management, so the session time starts again. */
    public void touch() {
        if (isLoggedIn()) lastActivity = clock.instant();
    }

    /** Ends the session (FR-6.03). */
    public void logout() { lastActivity = null; }

    private void load() throws IOException {
        if (!Files.exists(file)) return;
        List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        if (lines.size() < 2 || lines.get(1).isBlank()) return;
        List<String> f = CsvUtil.parseLine(lines.get(1));
        if (f.size() != 4) throw new IOException("The administrator file is damaged.");
        try {
            name = f.get(0);
            salt = Base64.getDecoder().decode(f.get(1));
            hash = Base64.getDecoder().decode(f.get(2));
            iterations = Integer.parseInt(f.get(3));
        } catch (IllegalArgumentException e) {
            name = null;
            throw new IOException("The administrator file is damaged.", e);
        }
    }

    private static byte[] pbkdf2(char[] password, byte[] salt, int iterations) {
        PBEKeySpec spec = new PBEKeySpec(password == null ? new char[0] : password, salt, iterations, KEY_BITS);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("PBKDF2 is not available in this Java.", e);
        } finally {
            spec.clearPassword();
        }
    }

    private static String b64(byte[] b) { return Base64.getEncoder().encodeToString(b); }

    /** Writes to a temporary file first, so a failed save never leaves half a file (R-08). */
    private void writeSafely(String text) throws IOException {
        Path dir = file.toAbsolutePath().getParent();
        Files.createDirectories(dir);
        Path tmp = Files.createTempFile(dir, "admin", ".tmp");
        try {
            Files.writeString(tmp, text, StandardCharsets.UTF_8);
            try {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(tmp);
        }
    }
}
