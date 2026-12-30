package View;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import javafx.scene.image.WritableImage;
import org.junit.jupiter.api.Test;

/** The soft pictures that give the 3D board its depth (EI-UI-9). */
class Depth3DTest {
    private static double dark(WritableImage im, double x, double y) {
        return im.getPixelReader().getColor((int) (x * (im.getWidth() - 1)), (int) (y * (im.getHeight() - 1))).getOpacity();
    }

    @Test
    void picturesHaveNoHardEdge() {
        for (WritableImage im : List.of(Depth3D.spider(), Depth3D.block(), Depth3D.mist()))
            for (double k = 0; k <= 1; k += 0.05)
                assertEquals(0, Math.max(Math.max(dark(im, k, 0), dark(im, k, 1)), Math.max(dark(im, 0, k), dark(im, 1, k))), 0.02);
    }

    @Test
    void theShadowIsUnderTheSpiderAndTheSameOnBothSides() {
        WritableImage im = Depth3D.spider();
        assertTrue(dark(im, 0.5, 0.45) > 0.4);
        for (double y = 0; y <= 1; y += 0.1) assertEquals(dark(im, 0.2, y), dark(im, 0.8, y), 0.08);
    }

    @Test
    void aNestThrowsItsShadowToTheFront() {
        WritableImage im = Depth3D.table(8, 1.2, List.of(new double[] {0, 0}));
        double tall = 16 + 1.2;
        assertTrue(dark(im, 0.5, (8 + 2.7) / tall) > 2 * dark(im, 0.5, (8 - 2.7) / tall), "in front of it and not behind it");
        assertTrue(dark(im, 0.1, 0.1) < 0.1, "a square far away stays bright");
    }

    @Test
    void theTableStandsInItsShadow() {
        WritableImage im = Depth3D.water(2.6, 14.6, 8, 1.2);
        assertTrue(dark(im, 0.5, 0.5) > 0.6, "under the table");
        var light = im.getPixelReader().getColor((int) (256 * (0.5 + 2.6 / 68)), (int) (256 * (0.5 - 14.6 / 68)));
        assertTrue(light.getBrightness() > 0.5 && light.getOpacity() > 0.4, "light around the moon");
    }
}
