package Controller;

import java.io.IOException;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.concurrent.ExecutionException;
import javax.imageio.ImageIO;
import javax.swing.SwingWorker;

import Model.Chronicle;
import View.ReportView;

/** Connects the report of a finished game with its screen (CR-53). */
public class ReportController {
    /** Enough for an estimate to about 7 percent, in about a second. */
    static final int GAMES = 200;

    private final ReportView view;
    private Chronicle chronicle;

    /**
     * @param view the report screen
     * @param back goes back to the end screen
     */
    public ReportController(ReportView view, Runnable back) {
        this.view = view;
        view.onBack(e -> {
            view.stop();
            back.run();
        });
        view.onChances(m -> estimate(m));
        view.onPicture(e -> savePicture());
    }

    /** @param chronicle the game that has just ended */
    public void setChronicle(Chronicle chronicle) { this.chronicle = chronicle; }

    /** Fills the screen with the last game. */
    public void open() { view.show(chronicle); }

    /** The games are played beside the screen, so it never stands still. */
    private void estimate(int moment) {
        view.showChances(moment, null);
        Chronicle of = chronicle;
        new SwingWorker<double[], Void>() {
            @Override protected double[] doInBackground() { return of.chancesFrom(moment, GAMES, new SecureRandom()); }

            @Override
            protected void done() {
                try {
                    view.showChances(of == chronicle ? moment : -1, get());
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e) {
                    view.showChances(-1, new double[0]);
                    view.showStatus("The chances could not be estimated.");
                }
            }
        }.execute();
    }

    private void savePicture() {
        view.stop();
        Path file = view.choosePictureFile();
        if (file == null) return;
        try {
            if (!ImageIO.write(view.toPicture(), "png", file.toFile())) throw new IOException("no PNG writer");
            view.showStatus("Saved as " + file.getFileName() + ".");
        } catch (IOException e) {
            view.showStatus("The picture could not be saved: " + e.getMessage());
        }
    }
}
