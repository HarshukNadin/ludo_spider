package View;

import java.util.List;

import javafx.scene.image.PixelWriter;
import javafx.scene.image.WritableImage;
import javafx.scene.paint.Color;
import javafx.scene.paint.PhongMaterial;

/**
 * Anime colors for the 3D board (CR-35): every color has a shadow, a middle and a light tone with hard edges
 * between them. {@link ObjModel#cel} says which part of a model gets which tone.
 */
final class Cel {
    /** Where the middle and the light tone start, for a corner that faces away (0) to one that faces the light (1). */
    private static final double MIDDLE = 0.63, LIGHT = 0.945;
    private static final double EDGE = 0.035;
    /** Small things are drawn from a smaller copy of the picture. With high lines the colors do not mix in it. */
    private static final int WIDTH = 32, LINE = 32;
    private static final Color NIGHT = Color.web("#2a1038"), MOON = Color.web("#fff6dc");

    private Cel() { }

    /** A color and whether it gets a shadow and a light, or is the same everywhere. */
    record Tone(Color color, boolean flat) { }

    /** @return one line of the picture for each color, in the same order */
    static PhongMaterial material(List<Tone> tones) {
        WritableImage im = new WritableImage(WIDTH, LINE * tones.size());
        PixelWriter w = im.getPixelWriter();
        for (int y = 0; y < LINE * tones.size(); y++) {
            Tone t = tones.get(y / LINE);
            for (int x = 0; x < WIDTH; x++) w.setColor(x, y, t.flat ? t.color : tone(t.color, (x + 0.5) / WIDTH));
        }
        PhongMaterial m = new PhongMaterial(Color.WHITE);
        m.setDiffuseMap(im);
        m.setSpecularColor(Color.BLACK);
        return m;
    }

    static Color tone(Color c, double facing) {
        Color dark = c.interpolate(NIGHT, 0.48), light = c.interpolate(MOON, 0.5);
        // The edge between two tones is a little soft, or it would show the pixels.
        return dark.interpolate(c, Motion.soft((facing - MIDDLE) / EDGE + 0.5)).interpolate(light, Motion.soft((facing - LIGHT) / EDGE + 0.5));
    }
}
