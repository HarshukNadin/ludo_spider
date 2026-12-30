import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

import Controller.AppController;
import View.MainFrame;

/** Starts Spider Ludo. */
public class Main {
    /** The garbage collector and compiler that need the least memory, and no second copy of the Swing screens in the graphics memory. */
    private static final List<String> LIGHT = List.of("-Xmn18m", "-XX:+UseSerialGC", "-XX:MinHeapFreeRatio=10",
            "-XX:MaxHeapFreeRatio=20", "-XX:TieredStopAtLevel=1", "-Dswing.volatileImageBufferEnabled=false");
    private static final Logger LOG = Logger.getLogger(Main.class.getName());

    /**
     * Opens the game window.
     *
     * @param args optional path of the data folder; without it the folder is looked up
     */
    public static void main(String[] args) {
        if (restartedLight(args)) return;
        Path dataDir = args.length > 0 ? Path.of(args[0]) : findDataDir();
        MainFrame.prepare3D();
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception e) {
                LOG.log(Level.INFO, "system look and feel not available, using default", e);
            }
            new AppController(dataDir).start();
        });
    }

    /**
     * Java would take a quarter of the computer's memory if it could. A double-clicked jar cannot say how much
     * it needs, so it starts the game once more with a small limit and ends (PERF-6: under 1 GB, or under 500 MB with -Dspider.light=true).
     *
     * @return true if the game was started again and this one should end
     */
    private static boolean restartedLight(String[] args) {
        for (String a : ManagementFactory.getRuntimeMXBean().getInputArguments()) if (a.startsWith("-Xmx")) return false;
        try {
            Path self = Path.of(Main.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            if (!Files.isRegularFile(self)) return false;   // started from Eclipse, not from the jar
            List<String> command = new ArrayList<>(List.of(Path.of(System.getProperty("java.home"), "bin", "java").toString()));
            command.addAll(LIGHT);
            // On a Retina display JavaFX keeps 16 copies of the window; in full resolution they alone take 250 MB.
            boolean light = Boolean.getBoolean("spider.light");
            if (light) command.add("-Dprism.allowhidpi=false");
            command.addAll(limits(light ? 0 : megapixels()));
            for (String key : System.getProperties().stringPropertyNames())
                if (key.startsWith("spider.")) command.add("-D" + key + "=" + System.getProperty(key));
            command.addAll(List.of("-cp", self.toString(), "Main"));
            command.addAll(List.of(args));
            Process game = new ProcessBuilder(command).inheritIO().start();
            // If it ends at once with an error, the game starts here instead, without the limit.
            return !game.waitFor(2, TimeUnit.SECONDS) || game.exitValue() == 0;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            LOG.log(Level.INFO, "starting without the memory limit", e);
        }
        return false;
    }

    /**
     * The pictures of the window grow with the screen. With too little graphics memory they are loaded again for every
     * picture (measured: 9 instead of 190 pictures a second). With a little more, the panel of the game screen could stay
     * white until something in it changed (measured with 112 MB). With too small a heap Java only collects garbage.
     *
     * @param megapixels how many million points the game draws in a window that fills the screen, or 0 for the light version
     * @return the limits for the Java heap and the graphics memory
     */
    static List<String> limits(double megapixels) {
        long heap = megapixels == 0 ? 124 : Math.round(Math.min(320, 122 + 8 * megapixels));
        long graphics = megapixels == 0 ? 144 : Math.round(Math.max(192, Math.min(512, 40 * megapixels)));
        return List.of("-Xmx" + heap + "m", "-Dprism.maxvram=" + graphics + "m");
    }

    /** @return the size of the biggest screen, counted as the game draws it: at least one and a half times as fine as normal */
    private static double megapixels() {
        double most = 0;
        try {
            for (java.awt.GraphicsDevice d : java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices()) {
                java.awt.GraphicsConfiguration c = d.getDefaultConfiguration();
                double fine = Math.max(1.5, c.getDefaultTransform().getScaleX());
                most = Math.max(most, c.getBounds().getWidth() * c.getBounds().getHeight() * fine * fine / 1e6);
            }
        } catch (java.awt.HeadlessException e) {
            LOG.log(Level.FINE, "no screen", e);
        }
        return most;
    }

    /**
     * Finds the data folder. Uses ./data when it exists, otherwise the data folder next to the jar,
     * so double clicking the jar works no matter what the working directory is.
     */
    static Path findDataDir() {
        Path local = Path.of("data");
        if (Files.isDirectory(local)) return local;
        try {
            Path jar = Path.of(Main.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            Path nextToJar = jar.getParent().resolve("data");
            if (Files.isDirectory(nextToJar)) return nextToJar;
        } catch (Exception e) {
            LOG.log(Level.WARNING, "could not locate the jar folder", e);
        }
        return local;
    }
}
