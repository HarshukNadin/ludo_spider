package View;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.ActionListener;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;
import java.util.function.Predicate;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;

import Model.Difficulty;
import Model.Question;
import Model.QuestionStats;

/**
 * Question Management for the logged-in administrator (FR-6.04, FR-6.05): every question with all
 * its fields and how it did in games (FR-6.14), a filter by level, and a form to add or edit a question.
 */
public class QuestionManagementView extends JPanel {
    private static final long serialVersionUID = 1L;
    private static final String[] LEVELS = {"All levels", "Easy", "Medium", "Hard"};
    private static final String[] LETTERS = {"A", "B", "C", "D"};
    private static final String[] ORDERS = {"By ID", "Most missed first"};

    private final DefaultTableModel table = new DefaultTableModel(
            new String[] {"ID", "Level", "Topic", "Question", "A", "B", "C", "D", "Correct", "Asked", "Right"}, 0) {
        private static final long serialVersionUID = 1L;

        @Override
        public boolean isCellEditable(int r, int c) { return false; }
    };
    private final JTable grid = new JTable(table);
    private final JLabel admin = Theme.label(" ", Theme.BODY, Theme.MUTED);
    private final JLabel status = Theme.label(" ", Theme.BODY, Theme.MUTED);
    private final JComboBox<String> filter = new JComboBox<>(LEVELS);
    /** By ID, or the questions answered wrongly most often first (FR-6.14). */
    private final JComboBox<String> order = new JComboBox<>(ORDERS);
    private final JTextField search = new JTextField(16);
    private final JButton add = Theme.primary("Add question");
    private final JButton edit = Theme.secondary("Edit");
    private final JButton delete = Theme.secondary("Delete");
    private final JButton logout = Theme.secondary("Log out");
    private final JButton changePassword = Theme.secondary("Change password");
    private final JButton importButton = Theme.secondary("Import");
    private final JButton exportButton = Theme.secondary("Export");
    private java.util.function.Function<Boolean, java.nio.file.Path> fileChooser = this::showFileChooser;
    private java.util.function.Consumer<String> report = text -> Dialogs.ask(this, "Import", text, "OK");

    private final JPanel editor = new JPanel(new BorderLayout(0, 10));
    private final JLabel editorTitle = Theme.label(" ", Theme.HEADING, Theme.TEXT);
    private final JComboBox<String> level = new JComboBox<>(new String[] {"Easy", "Medium", "Hard"});
    private final JTextField topic = new JTextField(16);
    private final JTextField text = new JTextField(48);
    private final JTextField[] answers = {new JTextField(22), new JTextField(22), new JTextField(22), new JTextField(22)};
    private final JComboBox<String> correct = new JComboBox<>(LETTERS);
    private final JLabel error = Theme.label(" ", Theme.BODY_BOLD, Theme.ERROR);
    private final JButton save = Theme.primary("Save question");
    private final JButton cancel = Theme.secondary("Cancel");
    private java.util.function.Function<String, char[][]> passwordPrompt = this::showPasswordDialog;
    private Predicate<String> confirm = message -> Dialogs.ask(this, "Question management", message, "Yes", "Cancel") == 0;

    /** Builds the screen with an empty list and the form hidden. */
    public QuestionManagementView() {
        super(new BorderLayout(0, 14));
        Theme.bindKey(this, "ESCAPE", cancel);   // Esc closes the form without saving (CR-29)
        setBackground(Theme.INK);
        setBorder(BorderFactory.createEmptyBorder(24, 40, 24, 40));

        JPanel head = new JPanel(new BorderLayout());
        head.setOpaque(false);
        JPanel titles = new JPanel(new BorderLayout(0, 4));
        titles.setOpaque(false);
        titles.add(Theme.title("Question management"), BorderLayout.NORTH);
        for (JComboBox<?> list : java.util.List.of(filter, order, level, correct)) Theme.paperList(list);
        JPanel under = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        under.setOpaque(false);
        status.setBorder(BorderFactory.createEmptyBorder(0, 18, 0, 0));
        under.add(admin);
        under.add(status);
        titles.add(under, BorderLayout.SOUTH);
        head.add(titles, BorderLayout.WEST);
        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        right.setOpaque(false);
        importButton.setToolTipText("Add questions from a CSV file");
        exportButton.setToolTipText("Save all questions to a CSV file");
        right.add(importButton);
        right.add(exportButton);
        right.add(changePassword);
        right.add(logout);
        head.add(right, BorderLayout.EAST);

        JPanel tools = new JPanel(new BorderLayout());
        tools.setOpaque(false);
        JPanel left = row();
        JLabel levelLabel = Theme.label("Show", Theme.BODY_BOLD, Theme.MUTED);
        levelLabel.setLabelFor(filter);
        filter.setFont(Theme.BODY);
        filter.getAccessibleContext().setAccessibleName("Show level");
        left.add(levelLabel);
        left.add(filter);
        JLabel searchLabel = Theme.label("Search", Theme.BODY_BOLD, Theme.MUTED);
        searchLabel.setLabelFor(search);
        Theme.typed(search, Theme.BODY);
        search.setBackground(Theme.PAPER);
        search.setForeground(Theme.INK);
        search.setCaretColor(Theme.INK);
        search.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(Theme.LINE),
                BorderFactory.createEmptyBorder(5, 8, 5, 8)));
        search.getAccessibleContext().setAccessibleName("Search questions");
        search.setToolTipText("Words in the question, the answers or the topic");
        left.add(searchLabel);
        left.add(search);
        JLabel orderLabel = Theme.label("Order", Theme.BODY_BOLD, Theme.MUTED);
        orderLabel.setLabelFor(order);
        order.setFont(Theme.BODY);
        order.getAccessibleContext().setAccessibleName("Order of the questions");
        order.setToolTipText("Most missed first: the questions answered correctly least often in games");
        left.add(orderLabel);
        left.add(order);
        JPanel buttons = row();
        buttons.add(add);
        buttons.add(edit);
        buttons.add(delete);
        tools.add(left, BorderLayout.WEST);
        tools.add(buttons, BorderLayout.EAST);

        JPanel north = new JPanel(new BorderLayout(0, 16));
        north.setOpaque(false);
        north.add(head, BorderLayout.NORTH);
        north.add(tools, BorderLayout.SOUTH);
        add(north, BorderLayout.NORTH);

        grid.setRowHeight(28);
        grid.setFont(Theme.SMALL);
        grid.setForeground(Theme.TEXT);
        grid.setBackground(Theme.PANEL);
        grid.setGridColor(Theme.LINE);
        grid.setShowVerticalLines(false);
        grid.setSelectionBackground(Theme.LINE);
        grid.setSelectionForeground(Theme.TEXT);
        grid.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        grid.setFillsViewportHeight(true);
        grid.getTableHeader().setReorderingAllowed(false);
        DefaultTableCellRenderer headRow = new DefaultTableCellRenderer() {
            private static final long serialVersionUID = 1L;

            @Override
            public Component getTableCellRendererComponent(JTable t, Object v, boolean sel, boolean focus, int r, int c) {
                super.getTableCellRendererComponent(t, v, sel, focus, r, c);
                setHorizontalAlignment(LEFT);
                setBackground(Theme.INK);
                setForeground(Theme.MUTED);
                setFont(Theme.styled(getText(), Theme.BODY_BOLD));
                setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, Theme.LINE),
                        BorderFactory.createEmptyBorder(6, 8, 6, 8)));
                return this;
            }
        };
        headRow.setOpaque(true);
        grid.getTableHeader().setDefaultRenderer(headRow);
        DefaultTableCellRenderer padded = new DefaultTableCellRenderer() {
            private static final long serialVersionUID = 1L;

            @Override
            public Component getTableCellRendererComponent(JTable t, Object v, boolean sel, boolean focus, int r, int c) {
                super.getTableCellRendererComponent(t, v, sel, focus, r, c);
                setFont(Theme.styled(getText(), t.getFont()));
                setHorizontalAlignment(LEFT);
                setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 8));
                setToolTipText(v == null ? null : v.toString());
                return this;
            }
        };
        grid.setDefaultRenderer(Object.class, padded);
        int[] widths = {40, 92, 118, 300, 110, 110, 110, 110, 80, 70, 80};
        for (int i = 0; i < widths.length; i++) grid.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
        grid.getSelectionModel().addListSelectionListener(e -> updateButtons());
        JScrollPane scroll = new JScrollPane(grid);
        scroll.setBorder(BorderFactory.createLineBorder(Theme.LINE));
        scroll.getViewport().setBackground(Theme.PANEL);
        Theme.darkScrollBars(scroll);
        add(scroll, BorderLayout.CENTER);

        buildEditor();
        add(editor, BorderLayout.SOUTH);
        editor.setVisible(false);
        updateButtons();
    }

    private static JPanel row() {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        p.setOpaque(false);
        return p;
    }

    private void buildEditor() {
        editor.setBackground(Theme.PANEL);
        editor.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(Theme.LINE),
                BorderFactory.createEmptyBorder(14, 18, 14, 18)));
        editor.add(editorTitle, BorderLayout.NORTH);

        JPanel form = new JPanel(new GridBagLayout());
        form.setOpaque(false);
        GridBagConstraints c = new GridBagConstraints();
        c.anchor = GridBagConstraints.WEST;
        c.insets = new Insets(0, 0, 8, 12);
        field(form, c, 0, 0, "Level", level, 1);
        field(form, c, 2, 0, "Topic", topic, 1);
        field(form, c, 4, 0, "Correct answer", correct, 1);
        field(form, c, 0, 1, "Question", text, 5);
        for (int i = 0; i < 4; i++) field(form, c, (i % 2) * 3, 2 + i / 2, "Answer " + LETTERS[i], answers[i], 2);
        JPanel formWrap = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        formWrap.setOpaque(false);
        formWrap.add(form);
        editor.add(formWrap, BorderLayout.CENTER);

        JPanel bottom = new JPanel(new BorderLayout());
        bottom.setOpaque(false);
        bottom.add(error, BorderLayout.CENTER);
        JPanel b = row();
        b.add(save);
        b.add(cancel);
        bottom.add(b, BorderLayout.EAST);
        editor.add(bottom, BorderLayout.SOUTH);
    }

    private static void field(JPanel form, GridBagConstraints c, int x, int y, String name, Component input, int width) {
        JLabel l = Theme.label(name, Theme.BODY_BOLD, Theme.MUTED);
        if (input instanceof javax.swing.text.JTextComponent typed) Theme.typed(typed, Theme.BODY);
        else input.setFont(Theme.BODY);
        if (input instanceof JTextField f) {
            f.setBackground(Theme.PAPER);
            f.setForeground(Theme.INK);
            f.setCaretColor(Theme.INK);
            f.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(Theme.LINE),
                    BorderFactory.createEmptyBorder(6, 8, 6, 8)));
            f.getAccessibleContext().setAccessibleName(name);
            l.setLabelFor(f);
        }
        c.gridx = x;
        c.gridy = y;
        c.gridwidth = 1;
        c.fill = GridBagConstraints.NONE;
        form.add(l, c);
        c.gridx = x + 1;
        c.gridwidth = width;
        c.fill = GridBagConstraints.HORIZONTAL;
        form.add(input, c);
    }

    private void updateButtons() {
        boolean chosen = grid.getSelectedRow() >= 0;
        edit.setEnabled(chosen && !editor.isVisible());
        delete.setEnabled(chosen && !editor.isVisible());
        add.setEnabled(!editor.isVisible());
        changePassword.setEnabled(!editor.isVisible());
        importButton.setEnabled(!editor.isVisible());
        exportButton.setEnabled(!editor.isVisible());
        filter.setEnabled(!editor.isVisible());
        search.setEnabled(!editor.isVisible());
    }

    /** @param name the logged-in administrator, shown at the top */
    public void setAdmin(String name) {
        admin.setText("Logged in as " + name + ". You are logged out after 10 minutes without activity.");
    }

    /**
     * Shows the questions in the list, in the order given.
     *
     * @param questions the questions of the chosen level
     * @param total     how many questions the whole bank has
     * @param stats     how each question did in games (FR-6.14)
     */
    public void showQuestions(List<Question> questions, int total, IntFunction<QuestionStats> stats) {
        table.setRowCount(0);
        for (Question q : questions) {
            List<String> a = q.getAnswers();
            QuestionStats s = stats.apply(q.getId());
            table.addRow(new Object[] {q.getId(), q.getDifficulty().csvName(), q.getTopic(), q.getText(),
                    a.get(0), a.get(1), a.get(2), a.get(3), LETTERS[q.getCorrectAnswer() - 1], s.asked(), rightText(s)});
        }
        status.setForeground(Theme.MUTED);
        status.setText(getFilter() == null && getSearch().isEmpty() ? total + " questions" : questions.size() + " of " + total + " questions");
        updateButtons();
    }

    /**
     * @param s how a question did
     * @return for example "7 (70%)", or "-" for a question never asked
     */
    static String rightText(QuestionStats s) {
        return s.asked() == 0 ? "-" : s.correct() + " (" + s.percentCorrect() + "%)";
    }

    /** @return true when Order is Most missed first */
    public boolean isMostMissedFirst() { return order.getSelectedIndex() == 1; }

    /** @param mostMissed true for Most missed first, false for By ID; used by the tests */
    public void setMostMissedFirst(boolean mostMissed) { order.setSelectedIndex(mostMissed ? 1 : 0); }

    /** @param l runs when the Order changes */
    public void onOrder(ActionListener l) { order.addActionListener(l); }

    /**
     * @param row a row of the list
     * @return the text in its Right column; used by the tests
     */
    public String getRightText(int row) { return (String) table.getValueAt(row, 10); }

    /**
     * @param row a row of the list
     * @return the question id in that row; used by the tests
     */
    public int getIdAt(int row) { return (Integer) table.getValueAt(row, 0); }

    /** @return the level chosen in the filter, or null for all levels */
    public Difficulty getFilter() {
        int i = filter.getSelectedIndex();
        return i <= 0 ? null : Difficulty.values()[i - 1];
    }

    /** @param level the level to show, or null for all; used by the tests */
    public void setFilter(Difficulty level) { filter.setSelectedIndex(level == null ? 0 : level.ordinal() + 1); }

    /** @return the words typed in Search, without spaces at the ends */
    public String getSearch() { return search.getText().strip(); }

    /** @param text the words to search for; used by the tests */
    public void setSearch(String text) { search.setText(text); }

    /** @param r runs every time the text in Search changes */
    public void onSearch(Runnable r) {
        search.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            @Override public void insertUpdate(javax.swing.event.DocumentEvent e) { r.run(); }
            @Override public void removeUpdate(javax.swing.event.DocumentEvent e) { r.run(); }
            @Override public void changedUpdate(javax.swing.event.DocumentEvent e) { r.run(); }
        });
    }

    /** @return the id of the question chosen in the list, or null */
    public Integer getSelectedId() {
        int r = grid.getSelectedRow();
        return r < 0 ? null : (Integer) table.getValueAt(grid.convertRowIndexToModel(r), 0);
    }

    /** @param id the question to choose in the list; used by the tests */
    public void select(int id) {
        for (int r = 0; r < table.getRowCount(); r++)
            if (table.getValueAt(r, 0).equals(id)) grid.setRowSelectionInterval(r, r);
    }

    /** @return how many questions the list shows */
    public int getRowCount() { return table.getRowCount(); }

    /**
     * Opens the form.
     *
     * @param q the question to edit, or null to add a new one
     */
    public void openEditor(Question q) {
        editorTitle.setText(q == null ? "New question" : "Edit question " + q.getId());
        level.setSelectedIndex(q == null ? 0 : q.getDifficulty().ordinal());
        topic.setText(q == null ? "" : q.getTopic());
        text.setText(q == null ? "" : q.getText());
        for (int i = 0; i < 4; i++) answers[i].setText(q == null ? "" : q.getAnswers().get(i));
        correct.setSelectedIndex(q == null ? 0 : q.getCorrectAnswer() - 1);
        error.setText(" ");
        editor.setVisible(true);
        updateButtons();
        revalidate();
        text.requestFocusInWindow();
    }

    /** Hides the form. */
    public void closeEditor() {
        editor.setVisible(false);
        error.setText(" ");
        updateButtons();
        revalidate();
    }

    /** @return true while the add or edit form is open */
    public boolean isEditing() { return editor.isVisible(); }

    /** @return the level chosen in the form */
    public Difficulty getLevel() { return Difficulty.values()[level.getSelectedIndex()]; }
    /** @return the topic typed in the form */
    public String getTopic() { return topic.getText().strip(); }
    /** @return the question typed in the form */
    public String getText() { return text.getText().strip(); }
    /** @return the four answers typed in the form, A to D */
    public List<String> getAnswers() {
        List<String> out = new ArrayList<>();
        for (JTextField a : answers) out.add(a.getText().strip());
        return out;
    }
    /** @return the number of the correct answer, 1 to 4 */
    public int getCorrect() { return correct.getSelectedIndex() + 1; }

    /**
     * Types into the form, as the administrator would; used by the tests.
     *
     * @param lvl      the level
     * @param tpc      the topic
     * @param question the question
     * @param ans      the four answers
     * @param right    the correct answer, 1 to 4
     */
    public void fill(Difficulty lvl, String tpc, String question, List<String> ans, int right) {
        level.setSelectedIndex(lvl.ordinal());
        topic.setText(tpc);
        text.setText(question);
        for (int i = 0; i < 4; i++) answers[i].setText(ans.get(i));
        correct.setSelectedIndex(right - 1);
    }

    /** @param message why the question was not saved; each problem on its own line */
    public void showError(String message) {
        String html = message.replace("&", "&amp;").replace("<", "&lt;").replace("\n", "<br>");
        error.setText("<html>" + html + "</html>");
        if (!editor.isVisible()) {
            status.setForeground(Theme.ERROR);
            status.setText(message);
        }
    }

    /** @return the problem shown under the form, without the HTML */
    public String getError() { return error.getText().replaceAll("<br>", "\n").replaceAll("<[^>]+>", "").replace("&lt;", "<").replace("&amp;", "&"); }

    /** @param message what was just done, shown next to the filter */
    public void showStatus(String message) {
        status.setForeground(Theme.MUTED);
        status.setText(message);
    }

    /** @return the text next to the filter */
    public String getStatus() { return status.getText(); }

    /**
     * @param message the question to ask before deleting
     * @return true if the administrator confirmed
     */
    public boolean confirmDelete(String message) { return confirm.test(message); }

    /** @param c replaces the confirmation dialog; used by the tests */
    public void setConfirmation(Predicate<String> c) { confirm = c; }

    /** @param l runs when another level is chosen in the filter */
    public void onFilter(ActionListener l) { filter.addActionListener(l); }
    /** @param l runs when Add question is clicked */
    public void onAdd(ActionListener l) { add.addActionListener(l); }
    /** @param l runs when Edit is clicked */
    public void onEdit(ActionListener l) { edit.addActionListener(l); }
    /** @param l runs when Delete is clicked */
    public void onDelete(ActionListener l) { delete.addActionListener(l); }
    /** @param l runs when Save question is clicked */
    public void onSave(ActionListener l) { save.addActionListener(l); }
    /** @param l runs when Cancel is clicked */
    public void onCancel(ActionListener l) { cancel.addActionListener(l); }
    /**
     * Asks for the current password and the new one twice.
     *
     * @param problem why the last try was refused, or null the first time
     * @return the current password, the new one and the repeat, or null if Cancel was clicked
     */
    public char[][] askNewPassword(String problem) { return passwordPrompt.apply(problem); }

    /** @param p replaces the password dialog; used by the tests */
    public void setPasswordPrompt(java.util.function.Function<String, char[][]> p) { passwordPrompt = p; }

    private char[][] showPasswordDialog(String problem) {
        javax.swing.JPasswordField current = new javax.swing.JPasswordField(18);
        javax.swing.JPasswordField fresh = new javax.swing.JPasswordField(18);
        javax.swing.JPasswordField again = new javax.swing.JPasswordField(18);
        JPanel form = new JPanel(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.anchor = GridBagConstraints.WEST;
        c.insets = new Insets(0, 0, 8, 10);
        int y = 0;
        if (problem != null) {
            c.gridx = 0; c.gridy = y++; c.gridwidth = 2;
            JLabel p = new JLabel(problem);
            p.setForeground(new java.awt.Color(0xB3261E));
            form.add(p, c);
            c.gridwidth = 1;
        }
        String[] names = {"Current password", "New password", "Repeat new password"};
        javax.swing.JPasswordField[] fields = {current, fresh, again};
        for (int i = 0; i < 3; i++) {
            JLabel l = new JLabel(names[i]);
            l.setLabelFor(fields[i]);
            fields[i].getAccessibleContext().setAccessibleName(names[i]);
            c.gridx = 0; c.gridy = y; form.add(l, c);
            c.gridx = 1; form.add(fields[i], c);
            y++;
        }
        c.gridx = 1; c.gridy = y;
        form.add(new JLabel("At least 8 characters, with a letter and a digit."), c);
        int answer = JOptionPane.showConfirmDialog(this, form, "Change password", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (answer != JOptionPane.OK_OPTION) return null;
        return new char[][] {current.getPassword(), fresh.getPassword(), again.getPassword()};
    }

    /**
     * Asks for the file to import from or export to (FR-6.13).
     *
     * @param save true to choose where to save, false to choose a file to open
     * @return the file, or null if Cancel was clicked
     */
    public java.nio.file.Path chooseFile(boolean save) { return fileChooser.apply(save); }

    /** @param c replaces the file chooser; used by the tests */
    public void setFileChooser(java.util.function.Function<Boolean, java.nio.file.Path> c) { fileChooser = c; }

    /** @param text the list of rows that were not imported, shown in a dialog */
    public void showReport(String text) { report.accept(text); }

    /** @param r replaces the report dialog; used by the tests */
    public void setReport(java.util.function.Consumer<String> r) { report = r; }

    private java.nio.file.Path showFileChooser(boolean save) {
        javax.swing.JFileChooser chooser = new javax.swing.JFileChooser();
        chooser.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("CSV files", "csv"));
        if (save) chooser.setSelectedFile(new java.io.File("questions_export.csv"));
        int answer = save ? chooser.showSaveDialog(this) : chooser.showOpenDialog(this);
        if (answer != javax.swing.JFileChooser.APPROVE_OPTION) return null;
        java.nio.file.Path p = chooser.getSelectedFile().toPath();
        if (save && !p.getFileName().toString().toLowerCase(java.util.Locale.ROOT).endsWith(".csv")) p = p.resolveSibling(p.getFileName() + ".csv");
        return p;
    }

    /**
     * @param message the question to ask, for example whether to replace a file
     * @return true if Yes was clicked
     */
    public boolean confirm(String message) { return confirm.test(message); }

    /** @param l runs when Import is clicked */
    public void onImport(ActionListener l) { importButton.addActionListener(l); }

    /** @param l runs when Export is clicked */
    public void onExport(ActionListener l) { exportButton.addActionListener(l); }

    /** @param l runs when Change password is clicked */
    public void onChangePassword(ActionListener l) { changePassword.addActionListener(l); }

    /** @param l runs when Log out is clicked */
    public void onLogout(ActionListener l) { logout.addActionListener(l); }
}
