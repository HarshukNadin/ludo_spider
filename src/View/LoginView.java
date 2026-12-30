package View;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.ActionListener;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.text.JTextComponent;

/**
 * The administrator login in front of Question Management (FR-6.01, FR-6.02).
 * The first time there is no administrator yet, so the same screen asks to create one,
 * with the password typed twice.
 */
public class LoginView extends JPanel {
    private static final long serialVersionUID = 1L;

    private final JLabel title = Theme.title(" ");
    private final JLabel subtitle = Theme.label(" ", Theme.BODY, Theme.MUTED);
    private final JTextField name = new JTextField(24);
    private final JPasswordField password = new JPasswordField(24);
    private final JPasswordField repeat = new JPasswordField(24);
    private final JLabel repeatLabel = Theme.label("Repeat password", Theme.BODY_BOLD, Theme.MUTED);
    private final JLabel rule = Theme.label("At least 8 characters, with a letter and a digit.", Theme.SMALL, Theme.MUTED);
    private final JLabel error = Theme.label(" ", Theme.BODY_BOLD, Theme.ERROR);
    private final JButton submit = Theme.primary("Log in");
    private final JButton back = Theme.secondary("Back to menu");
    private boolean firstTime;

    /** Builds the screen; {@link #showLogin} or {@link #showCreate} picks what it asks for. */
    public LoginView() {
        super(new BorderLayout());
        Theme.bindKey(this, "ESCAPE", back);   // Esc goes back (CR-29)
        setBackground(Theme.INK);
        setBorder(BorderFactory.createEmptyBorder(40, 64, 32, 64));

        JPanel head = new JPanel(new BorderLayout());
        head.setOpaque(false);
        head.add(title, BorderLayout.NORTH);
        head.add(subtitle, BorderLayout.SOUTH);
        head.setBorder(BorderFactory.createEmptyBorder(0, 0, 26, 0));

        JPanel form = new JPanel(new GridBagLayout());
        form.setOpaque(false);
        GridBagConstraints c = new GridBagConstraints();
        c.anchor = GridBagConstraints.WEST;
        c.insets = new Insets(0, 0, 12, 16);
        row(form, c, 0, Theme.label("Name", Theme.BODY_BOLD, Theme.MUTED), name);
        row(form, c, 1, Theme.label("Password", Theme.BODY_BOLD, Theme.MUTED), password);
        row(form, c, 2, repeatLabel, repeat);
        c.gridx = 1;
        c.gridy = 3;
        form.add(rule, c);
        c.gridy = 4;
        c.insets = new Insets(4, 0, 12, 16);
        form.add(error, c);
        c.gridy = 5;
        c.insets = new Insets(0, 0, 0, 16);
        form.add(submit, c);
        JPanel right = new JPanel(new BorderLayout());
        right.setOpaque(false);
        right.add(head, BorderLayout.NORTH);
        right.add(form, BorderLayout.WEST);
        // The mother spider guards the questions.
        Frame.Emblem guard = new Frame.Emblem(250);
        guard.show(new java.awt.Color(0xA3201C));
        JPanel panel = new Frame.Plate(new BorderLayout(40, 0));
        panel.setBorder(BorderFactory.createEmptyBorder(40, 40, 36, 44));
        panel.add(guard, BorderLayout.WEST);
        panel.add(right, BorderLayout.CENTER);
        JPanel middle = new JPanel(new GridBagLayout());
        middle.setOpaque(false);
        middle.add(panel);
        add(middle, BorderLayout.CENTER);

        JPanel bottom = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        bottom.setOpaque(false);
        bottom.add(back);
        add(bottom, BorderLayout.SOUTH);

        // Enter in any field does the same as the button.
        name.addActionListener(e -> submit.doClick());
        password.addActionListener(e -> submit.doClick());
        repeat.addActionListener(e -> submit.doClick());
    }

    private static void row(JPanel form, GridBagConstraints c, int y, JLabel label, JTextComponent field) {
        Theme.typed(field, Theme.BODY);
        field.setBackground(Theme.PAPER);
        field.setForeground(Theme.INK);
        field.setCaretColor(Theme.INK);
        field.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(Theme.LINE), BorderFactory.createEmptyBorder(8, 10, 8, 10)));
        field.getAccessibleContext().setAccessibleName(label.getText());
        label.setLabelFor(field);
        c.gridy = y;
        c.gridx = 0;
        form.add(label, c);
        c.gridx = 1;
        form.add(field, c);
    }

    /** Shows the login form: name and password. */
    public void showLogin() {
        firstTime = false;
        title.setText("Administrator login");
        subtitle.setText("Question Management is for the administrator only.");
        submit.setText("Log in");
        setCreateFields(false);
        clear();
    }

    /** Shows the form that creates the first administrator (FR-6.01). */
    public void showCreate() {
        firstTime = true;
        title.setText("Create the administrator");
        subtitle.setText("There is no administrator yet. Choose a name and a password for Question Management.");
        submit.setText("Create administrator");
        setCreateFields(true);
        clear();
    }

    private void setCreateFields(boolean on) {
        repeatLabel.setVisible(on);
        repeat.setVisible(on);
        rule.setVisible(on);
    }

    /** Empties the fields and the message, and puts the cursor in the name field. */
    public void clear() {
        name.setText("");
        password.setText("");
        repeat.setText("");
        error.setText(" ");
        name.requestFocusInWindow();
    }

    /** @return true while the screen asks to create the first administrator */
    public boolean isCreating() { return firstTime; }

    /** @return the name typed in */
    public String getAdminName() { return name.getText(); }

    /** @return the password typed in; the caller clears the array after use */
    public char[] getPassword() { return password.getPassword(); }

    /** @return the repeated password, used only when creating the administrator */
    public char[] getRepeat() { return repeat.getPassword(); }

    /**
     * Shows a problem under the form and empties the password fields.
     *
     * @param message the problem
     */
    public void showError(String message) {
        error.setText(message);
        password.setText("");
        repeat.setText("");
        password.requestFocusInWindow();
    }

    /**
     * Types into the form, as a player would; used by the tests.
     *
     * @param adminName the name
     * @param pass      the password
     * @param again     the repeated password
     */
    public void fill(String adminName, String pass, String again) {
        name.setText(adminName);
        password.setText(pass);
        repeat.setText(again);
    }

    /** @return the message shown under the form, or a blank */
    public String getError() { return error.getText(); }

    /** @param l runs when Log in or Create administrator is clicked, or Enter is pressed */
    public void onSubmit(ActionListener l) { submit.addActionListener(l); }

    /** @param l runs when Back to menu is clicked */
    public void onBack(ActionListener l) { back.addActionListener(l); }
}
