import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

/** The memory limits the game starts itself with (PERF-6). */
class MainTest {

    @Test
    void theLimitsGrowWithTheScreen() {
        assertEquals(List.of("-Xmx124m", "-Dprism.maxvram=144m"), Main.limits(0), "light version");
        assertEquals(List.of("-Xmx160m", "-Dprism.maxvram=192m"), Main.limits(4.7), "full HD, and a 13 inch MacBook");
        assertEquals(List.of("-Xmx188m", "-Dprism.maxvram=332m"), Main.limits(8.3), "4K");
        assertEquals(List.of("-Xmx320m", "-Dprism.maxvram=512m"), Main.limits(40), "never more than this");
    }
}
