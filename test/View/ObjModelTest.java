package View;

import static org.junit.jupiter.api.Assertions.*;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.StringReader;
import java.util.List;

import org.junit.jupiter.api.Test;

import javafx.scene.transform.Rotate;
import javafx.scene.transform.Translate;

/** Reading the Blender models (CR-35). */
class ObjModelTest {
    private static ObjModel parse(String text) throws IOException {
        return ObjModel.parse(new BufferedReader(new StringReader(text)));
    }

    private static final String TRIANGLE = "# a comment\nv 1 2 3\nv 4 5 6\nv 7 8 9\nvn 0 1 0\nf 1//1 2//1 3//1\n";

    @Test
    void yAndZAreTurnedAroundForJavaFx() throws IOException {
        ObjModel m = parse(TRIANGLE);
        assertArrayEquals(new float[] {1, -2, -3, 4, -5, -6, 7, -8, -9}, m.points());
        assertArrayEquals(new int[] {0, 0, 0, 1, 0, 0, 2, 0, 0}, m.faces());
    }

    @Test
    void repeatedPutsACopyAtEveryPlace() throws IOException {
        ObjModel m = parse(TRIANGLE).repeated(List.of(new double[] {0, 0}, new double[] {10, 20}));
        assertEquals(18, m.points().length);
        assertEquals(11, m.points()[9]);
        assertEquals(17, m.points()[11]);
        assertEquals(3, m.faces()[9], "the copy uses its own corners");
        assertEquals(0, m.faces()[10], "but the same normals");
    }

    @Test
    void posedMovesAndTurnsEveryCopy() throws IOException {
        ObjModel m = parse("v 1 0 0\nv 0 0 0\nv 0 1 0\nvn 1 0 0\nf 1//1 2//1 3//1\n")
                .posed(List.of(new Translate(5, 0, 0), new Rotate(90, Rotate.Z_AXIS)));
        assertEquals(6, m.points()[0], 1e-5);
        assertArrayEquals(new float[] {0, 1, 0}, java.util.Arrays.copyOfRange(m.points(), 9, 12), 1e-5f);
        assertArrayEquals(new float[] {1, 0, 0, 0, 1, 0}, m.normals(), 1e-5f, "a move does not change a direction, a turn does");
        assertEquals(3, m.faces()[9]);
        assertEquals(1, m.faces()[10], "every copy has its own directions");
    }

    @Test
    void aSkinPictureIsReadFromTheTop() throws IOException {
        ObjModel m = parse("v 0 0 0\nv 1 0 0\nv 0 1 0\nvt 0.25 0.25\nvt 1 0\nvt 0 1\nvn 0 0 1\nf 1/1/1 2/2/1 3/3/1\n");
        assertArrayEquals(new float[] {0.25f, 0.75f, 1, 1, 0, 0}, m.skin());
        assertArrayEquals(new int[] {0, 0, 0, 1, 0, 1, 2, 0, 2}, m.faces());
        assertArrayEquals(new float[] {0, 0}, parse(TRIANGLE).skin(), "a plain model still needs one place");
    }

    @Test
    void aDamagedOrMissingModelIsReported() {
        assertThrows(IOException.class, () -> parse("v 1 2\n"));
        assertThrows(IOException.class, () -> parse("v 1 x 2\n"));
        assertThrows(IOException.class, () -> parse(TRIANGLE + "f 1//1 2//1 3//1 1//1\n"), "only triangles");
        assertThrows(IOException.class, () -> ObjModel.load("no_such_model"));
    }

    @Test
    void theSpidersFeetStandOnTheBoardInsideOneSquare() throws IOException {
        ObjModel upper = ObjModel.load("leg_upper"), lower = ObjModel.load("leg_lower");
        float reach = 0, down = 0;
        for (int i = 0; i < upper.points().length; i += 3) reach = Math.max(reach, upper.points()[i]);
        for (int i = 0; i < lower.points().length; i += 3) down = Math.max(down, lower.points()[i + 1]);
        assertEquals(0.17, reach, 0.04, "the round knee is where the lower leg starts");
        assertEquals(0.30, down, 0.02, "hip 0.17 up, knee 0.13 above it: the foot is at 0");
    }

    @Test
    void theInkLineIsBiggerAndTurnedInsideOut() {
        ObjModel box = ObjModel.box(2, 2, 2), ink = box.outline(0.1);
        assertEquals(box.points().length, ink.points().length);
        for (int i = 0; i < box.points().length; i++)
            assertTrue(Math.abs(ink.points()[i]) > Math.abs(box.points()[i]), "every corner moves outwards");
        assertEquals(box.faces()[3], ink.faces()[6], "the second and third corner change places");
        assertEquals(box.faces()[6], ink.faces()[3]);
    }

    @Test
    void joinedModelsKeepAllTheirFaces() {
        ObjModel a = ObjModel.box(1, 1, 1), b = ObjModel.box(3, 3, 3), both = ObjModel.join(java.util.List.of(a, b));
        assertEquals(a.faces().length + b.faces().length, both.faces().length);
        assertEquals(a.points().length / 3 + b.faces()[0], both.faces()[a.faces().length], "the second model uses its own corners");
    }

    @Test
    void animeColorsHaveThreeTonesWithHardEdges() {
        javafx.scene.paint.Color c = javafx.scene.paint.Color.web("#2a9d4e");
        assertEquals(c, Cel.tone(c, 0.8), "the middle tone is the player's own color");
        assertTrue(Cel.tone(c, 0.2).getBrightness() < c.getBrightness());
        assertTrue(Cel.tone(c, 0.99).getBrightness() > c.getBrightness());
        assertEquals(Cel.tone(c, 0.1), Cel.tone(c, 0.5), "a shadow is one flat tone");
    }

    @Test
    void theMeshHasNoNormalsBecauseTheyCostMemory() throws IOException {
        var mesh = parse(TRIANGLE).mesh();
        assertEquals(javafx.scene.shape.VertexFormat.POINT_TEXCOORD, mesh.getVertexFormat());
        assertArrayEquals(new int[] {0, 0, 1, 0, 2, 0}, mesh.getFaces().toArray(null));
    }

    @Test
    void withinKeepsOnlyFacesThatAreCompletelyInside() throws IOException {
        ObjModel two = parse(TRIANGLE).repeated(List.of(new double[] {0, 0}, new double[] {10, 20}));
        assertEquals(9, two.within(9.5).faces().length);
        assertEquals(18, two.within(30).faces().length);
        assertEquals(0, two.within(1).faces().length);
    }

    @Test
    void aDrawingIsOneMeshWithALineOfThePictureForEachColor() throws IOException {
        ObjModel m = parse(TRIANGLE);
        Drawing d = new Drawing().inked(m, javafx.scene.paint.Color.RED, 0.1).cel(m, javafx.scene.paint.Color.RED, new Translate(5, 0, 0));
        assertEquals(3, d.mesh().getFaces().size() / 6, "the model, its ink line and the second one");
        assertEquals(6, d.mesh().getPoints().get(18), 1e-6, "which was moved");
    }

    @Test
    void screentoneLeavesOutWhatHasNoSize() {
        ObjModel half = new Flat().tone(-2, -2, 2, 2, 0.5, (x, z) -> x < 0 ? 0 : 0.1).model();
        assertTrue(half.faces().length > 0);
        for (int i = 0; i < half.points().length; i += 3) assertTrue(half.points()[i] > -0.11, "nothing on the left");
    }
}
