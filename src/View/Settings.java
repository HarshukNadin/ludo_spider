package View;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.Properties;
import java.util.Set;

/** What the players chose for this computer (CR-55). It is read once at the start and written at every change. */
public enum Settings {
    /** The film when the game starts. */
    FILM("Opening film", "The mother spider comes up to the screen when the game starts", true),
    /** Fewer moving pictures, for people who get dizzy. */
    CALM("Calm pictures", "The camera stands still: no shaking, no flash, no dark bars", false),
    /** Letters beside the numbers of the spiders. */
    MARKS("Color letters", "R, G, Y and B beside the number of every spider, for people who do not see all colors", false),
    /** The right answer and the reason after every question. */
    WHY("Explain answers", "After a question the game shows the right answer and why it is right", true);

    private static final Set<Settings> ON = EnumSet.noneOf(Settings.class);
    private static Path file;

    private final String title, about;
    private final boolean first;

    Settings(String title, String about, boolean first) {
        this.title = title;
        this.about = about;
        this.first = first;
    }

    static { for (Settings s : values()) if (s.first) ON.add(s); }

    /** @return the name on the settings screen */
    public String getTitle() { return title; }
    /** @return one sentence about it */
    public String getAbout() { return about; }
    /** @return true if it is on */
    public boolean isOn() { synchronized (ON) { return ON.contains(this); } }

    /**
     * Reads the choices; without a readable file everything is as in a new game.
     *
     * @param from normally data/settings.txt, or null to keep the choices only until the game closes
     */
    public static void load(Path from) {
        file = from;
        Properties p = new Properties();
        if (from != null && Files.isRegularFile(from))
            try (Reader r = Files.newBufferedReader(from, StandardCharsets.UTF_8)) {
                p.load(r);
            } catch (IOException | IllegalArgumentException e) {
                p.clear();
            }
        synchronized (ON) {
            ON.clear();
            for (Settings s : values()) if (Boolean.parseBoolean(p.getProperty(s.name(), String.valueOf(s.first)))) ON.add(s);
        }
    }

    /**
     * Changes a choice and writes the file.
     *
     * @param on the new choice
     * @throws IOException if the file cannot be written; the choice still counts until the game closes
     */
    public void set(boolean on) throws IOException {
        Properties p = new Properties();
        synchronized (ON) {
            if (on) ON.add(this);
            else ON.remove(this);
            for (Settings s : values()) p.setProperty(s.name(), String.valueOf(ON.contains(s)));
        }
        if (file == null) return;
        try (Writer w = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
            p.store(w, "Spider Ludo: settings");
        }
    }
}
