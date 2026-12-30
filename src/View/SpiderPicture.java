package View;

import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import javax.swing.JComponent;

/** The mother spider in the menu on a computer without 3D: the pictures of {@link MenuScene}, standing still. */
class SpiderPicture extends JComponent {
    private static final long serialVersionUID = 1L;
    private static final String[] NAMES = {"body", "right", "left"};
    private final JComponent menu;
    private final transient BufferedImage[] parts = new BufferedImage[NAMES.length];

    SpiderPicture(JComponent menu) {
        this.menu = menu;
        for (int i = 0; i < NAMES.length; i++) parts[i] = Scenery.load("scene_" + NAMES[i] + ".png");
    }

    @Override
    protected void paintComponent(Graphics g0) {
        Graphics2D g = (Graphics2D) g0.create();
        Rectangle2D.Double r = Scenery.place(menu.getWidth(), menu.getHeight(), true);
        java.awt.Point here = javax.swing.SwingUtilities.convertPoint(menu, 0, 0, this);
        double[][] places = {MenuPlaces.BODY, MenuPlaces.RIGHT, MenuPlaces.LEFT};
        for (int i = 0; i < parts.length; i++) {
            if (parts[i] == null) continue;
            double w = places[i][2] * r.width;
            Scenery.draw(g, parts[i], here.x + r.x + places[i][0] * r.width, here.y + r.y + places[i][1] * r.height, w, w * parts[i].getHeight() / parts[i].getWidth());
        }
        g.dispose();
    }
}
