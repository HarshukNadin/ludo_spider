package View;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SettingsTest {
    @TempDir Path dir;

    @AfterEach
    void asBefore() { Settings.load(null); }

    @Test
    void aChoiceIsKeptAfterARestart() throws Exception {
        Path file = dir.resolve("settings.txt");
        Settings.load(file);
        assertTrue(Settings.FILM.isOn());
        assertFalse(Settings.CALM.isOn());
        Settings.CALM.set(true);
        Settings.FILM.set(false);
        Settings.load(null);
        assertFalse(Settings.CALM.isOn());
        Settings.load(file);
        assertTrue(Settings.CALM.isOn());
        assertFalse(Settings.FILM.isOn());
    }

    @Test
    void withoutAFolderTheChoiceStillCounts() {
        Settings.load(dir.resolve("missing").resolve("settings.txt"));
        assertThrows(java.io.IOException.class, () -> Settings.MARKS.set(true));
        assertTrue(Settings.MARKS.isOn());
    }
}
