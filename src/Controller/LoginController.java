package Controller;

import java.util.Locale;
import java.io.IOException;
import java.time.Duration;
import java.util.Arrays;

import Model.AdminAuth;
import View.LoginView;

/**
 * Runs the administrator login in front of Question Management (US-11).
 * The first time it creates the administrator; after that it checks the name and password.
 */
public class LoginController {
    private final LoginView view;
    private final AdminAuth auth;
    private final Runnable onLoggedIn;

    /**
     * @param view       the login screen
     * @param auth       the administrator login, or null when the administrator file could not be read
     * @param onLoggedIn opens Question Management after a successful login
     * @param onBack     goes back to the menu
     */
    public LoginController(LoginView view, AdminAuth auth, Runnable onLoggedIn, Runnable onBack) {
        this.view = view;
        this.auth = auth;
        this.onLoggedIn = onLoggedIn;
        view.onSubmit(e -> submit());
        view.onBack(e -> onBack.run());
    }

    /**
     * Shows the right form: create the administrator the first time, otherwise log in.
     *
     * @return false when the administrator file could not be read, so nobody can log in
     */
    public boolean open() {
        if (auth == null) return false;
        if (auth.hasAdmin()) view.showLogin();
        else view.showCreate();
        return true;
    }

    /** Handles the button: creates the administrator or tries the login. */
    void submit() {
        char[] password = view.getPassword();
        try {
            if (view.isCreating()) create(password);
            else login(password);
        } finally {
            Arrays.fill(password, '\0');
        }
    }

    private void create(char[] password) {
        char[] repeat = view.getRepeat();
        try {
            if (view.getAdminName().isBlank()) {
                view.showError("Enter a name.");
                return;
            }
            String problem = AdminAuth.checkNewPassword(password);
            if (problem != null) {
                view.showError(problem);
                return;
            }
            if (!Arrays.equals(password, repeat)) {
                view.showError("The two passwords are not the same.");
                return;
            }
            auth.createAdmin(view.getAdminName(), password);
            // Creating the administrator also logs them in, so they go straight to the questions.
            auth.login(view.getAdminName(), password);
            onLoggedIn.run();
        } catch (IOException e) {
            view.showError("Could not save the administrator: " + e.getMessage());
        } finally {
            Arrays.fill(repeat, '\0');
        }
    }

    private void login(char[] password) {
        switch (auth.login(view.getAdminName(), password)) {
            case OK -> onLoggedIn.run();
            case WRONG -> view.showError(AdminAuth.WRONG_LOGIN);
            case BLOCKED -> view.showError(blockedMessage(auth.blockedFor()));
        }
    }

    /**
     * @param left how long the login stays blocked
     * @return the message for a blocked login, for example "Too many failed logins. Try again in 4:59."
     */
    static String blockedMessage(Duration left) {
        long s = Math.max(1, left.toSeconds());
        return String.format(Locale.ROOT, "Too many failed logins. Try again in %d:%02d.", s / 60, s % 60);
    }
}
