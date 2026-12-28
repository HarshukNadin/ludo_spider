package View;

import static org.junit.jupiter.api.Assertions.*;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.StringReader;
import java.util.List;

import org.junit.jupiter.api.Test;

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
        assertEquals(0.17, reach, 0.03, "the knee is where the lower leg starts");
        assertEquals(0.30, down, 0.02, "hip 0.17 up, knee 0.13 above it: the foot is at 0");
    }
}
