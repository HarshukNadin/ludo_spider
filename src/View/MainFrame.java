package View;

import java.awt.CardLayout;
import java.awt.Dimension;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import javax.swing.JFrame;
import javax.swing.JPanel;

/** The single application window. Screens are swapped with a CardLayout. */
public class MainFrame extends JFrame {
    private final CardLayout cards = new CardLayout();
    private final JPanel root = new JPanel(cards);

    /** Creates the empty window; screens are added with {@link #addScreen}. */
    public MainFrame() {
        super("Spider Ludo");
        // The controller decides what closing the window does, so it can ask first (CR-11).
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        root.setBackground(Theme.INK);
        setContentPane(root);
        setMinimumSize(new Dimension(1000, 720));
        setLocationRelativeTo(null);
    }

    /**
     * @param l runs when the window's close button is clicked; the window stays open until it exits
     */
    public void onClose(Runnable l) {
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) { l.run(); }
        });
    }

    /**
     * @param name   name used to show the screen later
     * @param screen the screen panel
     */
    public void addScreen(String name, JPanel screen) { root.add(screen, name); }

    /**
     * Swaps the window to another screen.
     *
     * @param name a name given to {@link #addScreen}
     */
    public void showScreen(String name) {
        cards.show(root, name);
        root.revalidate();
        root.repaint();
    }
}
