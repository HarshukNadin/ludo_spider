package View;

import java.awt.CardLayout;
import java.awt.Dimension;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import javax.swing.JFrame;
import javax.swing.JPanel;

/**
 * The single application window. Screens are swapped with a CardLayout.
 * When 3D works, the screens are shown in the JavaFX {@link GameWindow} instead of this Swing window (CR-35).
 */
public class MainFrame extends JFrame {
    private Runnable close = () -> { };
    private final CardLayout cards = new CardLayout();
    private final JPanel root = new JPanel(cards) {
        private static final long serialVersionUID = 1L;

        @Override
        public void paint(java.awt.Graphics g) {
            Theme.sharpText(g);
            super.paint(g);
        }

        @Override
        protected void paintComponent(java.awt.Graphics g) {
            java.awt.Rectangle side = shown() instanceof GameView v ? v.sidePlace() : null, clip = g.getClipBounds();
            if (side != null && clip != null && side.contains(clip)) gameSide.paint((java.awt.Graphics2D) g, side, getSize());
            else if (menuShown()) Scenery.paint((java.awt.Graphics2D) g, getWidth(), getHeight(), true);
            else hall.paint((java.awt.Graphics2D) g, new java.awt.Rectangle(getSize()), getSize());
        }
    };
    private final transient Scenery.Part gameSide = new Scenery.Part(), hall = new Scenery.Part();

    private java.awt.Component shown() {
        for (java.awt.Component c : root.getComponents()) if (c.isVisible()) return c;
        return null;
    }

    private boolean menuShown() { return shown() instanceof MainMenuView; }

    /** Creates the empty window; screens are added with {@link #addScreen}. */
    public MainFrame() {
        super("Spider Ludo");
        // The controller decides what closing the window does, so it can ask first (CR-11).
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        root.setBackground(Theme.INK);
        setContentPane(root);
        setMinimumSize(new Dimension(1180, 720));
        setLocationRelativeTo(null);
    }

    /**
     * @param l runs when the window's close button is clicked; the window stays open until it exits
     */
    public void onClose(Runnable l) {
        close = l;
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) { l.run(); }
        });
    }

    /**
     * Gets the 3D window ready. Called once, before the screens are made; without it, or on a computer
     * without 3D, the game uses this Swing window and the flat board.
     */
    public static void prepare3D() { GameWindow.start(); }

    /** Shows the window. */
    public void open() {
        if (GameWindow.isReady()) GameWindow.show(root, getTitle(), close);
        else {
            setExtendedState(MAXIMIZED_BOTH);
            setVisible(true);
        }
    }

    /** @return what pop-ups are centered on */
    public java.awt.Component popupParent() { return GameWindow.isReady() ? root : this; }

    /**
     * @param name   name used to show the screen later
     * @param screen the screen panel
     */
    public void addScreen(String name, JPanel screen) {
        // The screens are see-through, so the window's lit background shows behind all of them.
        screen.setOpaque(false);
        root.add(screen, name);
    }

    /**
     * Swaps the window to another screen.
     *
     * @param name a name given to {@link #addScreen}
     */
    public void showScreen(String name) {
        cards.show(root, name);
        if (GameWindow.isReady()) GameWindow.freshen();
        root.revalidate();
        root.repaint();
    }
}
