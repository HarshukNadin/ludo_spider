package View;

/**
 * Where the parts of the mother spider lie on the picture of the menu, as tools/blender/menu_picture.py printed it:
 * left edge, top edge and width, as parts of the whole picture; for a leg also the point it turns around.
 */
final class MenuPlaces {
    static final double[] BODY = {0.28854, 0.28333, 0.71146};
    static final double[] LEFT = {0.4875, 0.17, 0.18177, 0.6306, 0.5884};
    static final double[] RIGHT = {0.67604, 0.18167, 0.32396, 0.7178, 0.5826};
    /** The middle of the lantern's light and of her eyes. */
    static final double[] FLAME = {0.381, 0.193}, EYES = {0.673, 0.505};

    private MenuPlaces() { }
}
