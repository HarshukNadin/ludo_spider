package View;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Polygon;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.function.IntConsumer;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

import Model.Board;
import Model.DiceResult;
import Model.Difficulty;
import Model.Game;
import Model.GamePhase;
import Model.Piece;
import Model.PieceState;
import Model.Player;
import Model.PlayerColor;
import Model.Route;
import Model.Square;
import Model.SquareType;

/**
 * Draws the game board from the Model (FR-1.08). It is the usual cross-shaped Ludo board on a
 * 15 x 15 grid: the 52 shared squares go around the cross, each color's home path runs along the
 * middle of its arm to the center, and the castles sit in the four corners.
 * On Medium a ring of 64 squares goes around it, and on Hard a second ring of 72 squares around
 * that (FR-2.03, FR-2.04). Cells are counted on the 15 x 15 grid, so ring cells can be -1, -2, 15 or 16.
 * In the 3D window (CR-35) {@link Board3D} draws the board, and this panel tells it what to draw.
 */
public class BoardPanel extends JPanel {
    private static final long serialVersionUID = 1L;
    /** Cells per side of the grid. */
    static final int N = 15;
    /** The shared track in walking order, starting one square before Red's start square. */
    private static final Point[] PATH = buildPath();

    private static final Color STAR = new Color(0xD9A400);
    /** Question squares by level, as in the project description: easy green, medium yellow, hard red. */
    private static final Color QUESTION_EASY = new Color(0x2E9E5B);
    private static final Color QUESTION_MEDIUM = new Color(0xF0A020);
    private static final Color QUESTION_HARD = new Color(0xD9443A);
    private static final Color SURPRISE = new Color(0x8E5BD0);

    private Game game;

    // ---------- Walking square by square (EI-UI-10, CR-33) ----------
    /** Where each piece is drawn; it walks one step per tick toward the Model's progress. */
    private final Walk<Piece> walking = new Walk<>(Piece::getProgress);
    /** Time of one step at the normal speed. */
    private int stepMs = Walk.STEP_MS;
    private final Timer walk = new Timer(Walk.STEP_MS, e -> step());
    private final List<Runnable> whenStill = new ArrayList<>();
    private Runnable onCapture = () -> { };
    private IntConsumer pieceClick;
    /** The 3D board, or null when this panel draws the flat one. */
    private transient Board3D board3d;
    /** Whose board the shared 3D scene shows now; only used on the Swing thread. */
    static Object shownBy;
    private transient Runnable onDie = () -> { };
    /** The last roll that was shown, so every roll throws the 3D die once. */
    private transient DiceResult shownRoll;
    /** Cell size and board origin from the last paint, used to find the square under the mouse. */
    private int cellSize, originX, originY;

    /** Creates an empty board; it draws nothing until {@link #setGame} is called. */
    public BoardPanel() { this(true); }

    /** @param in3D false for a board that is only asked what it would draw */
    BoardPanel(boolean in3D) {
        setOpaque(false);
        setPreferredSize(new Dimension(620, 620));
        setToolTipText("");
        MouseAdapter mouse = new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                int n = pieceUnder(e);
                if (n > 0 && pieceClick != null) pieceClick.accept(n);
            }

            @Override
            public void mouseMoved(MouseEvent e) {
                setCursor(Cursor.getPredefinedCursor(pieceUnder(e) > 0 ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR));
            }
        };
        addMouseListener(mouse);
        addMouseMotionListener(mouse);
        if (in3D && GameWindow.isReady()) start3D();
    }

    private void start3D() {
        try {
            Board3D b = GameWindow.board();
            b.onPick(n -> SwingUtilities.invokeLater(() -> pick3D(n)));
            b.onDie(() -> SwingUtilities.invokeLater(() -> { if (!GameWindow.isBlocked() && equals(shownBy)) onDie.run(); }));
            GameWindow.cover(this, b.scene());
            board3d = b;
        } catch (IOException | RuntimeException e) {
            Logger.getLogger(BoardPanel.class.getName()).log(Level.WARNING, "no 3D board, drawing the flat one", e);
        }
    }

    /** A click on a glowing spider; the game may have moved on since, so it is checked again. */
    private void pick3D(int number) {
        if (GameWindow.isBlocked() || pieceClick == null || game.getCurrentPlayer().isComputer() || game.getPhase() != GamePhase.CHOOSING_PIECE) return;
        for (Piece p : game.legalMoves()) {
            if (p.getNumber() == number) {
                pieceClick.accept(number);
                return;
            }
        }
    }

    /**
     * @param l gets the piece number (1-4) when the active player clicks one of their glowing pieces
     */
    public void onPieceClick(IntConsumer l) { pieceClick = l; }

    private int pieceUnder(MouseEvent e) {
        if (game == null || cellSize == 0) return 0;
        return movablePieceAt(game, (e.getX() - originX) / (double) cellSize, (e.getY() - originY) / (double) cellSize);
    }

    /**
     * Finds the glowing piece at a point of the board, so it can be picked with the mouse (FR-3.05).
     *
     * @param game  the game on the board
     * @param cellX x in cell units (0 is the left edge of the board)
     * @param cellY y in cell units
     * @return the number of the active player's movable piece there, or 0 if there is none
     */
    static int movablePieceAt(Game game, double cellX, double cellY) {
        if (game.getPhase() != GamePhase.CHOOSING_PIECE || game.getCurrentPlayer().isComputer()) return 0;
        Player p = game.getCurrentPlayer();
        for (Piece piece : game.legalMoves()) {
            Point2D.Double at = place(p, piece);
            if (at.distance(cellX, cellY) <= 0.55) return piece.getNumber();
        }
        return 0;
    }

    /**
     * Shows a game. A new game is drawn as it is; for the same game, every piece that moved walks to its
     * new square one step at a time (EI-UI-10). The Model has already moved; only the drawing follows.
     *
     * @param game the game to draw
     */
    public void setGame(Game game) {
        boolean same = game == this.game;
        this.game = game;
        if (!same) {
            walk.stop();
            List<Piece> all = new ArrayList<>();
            for (Player pl : game.getPlayers()) all.addAll(pl.getPieces());
            walking.reset(all);
            shownRoll = game.getLastRoll();
        }
        // A roll moves nothing, so a walk still going from the last move ends at once:
        // the glowing pieces that can be clicked are then drawn where they really are.
        // Instant computers do not walk at all.
        if (game.getPhase() == GamePhase.CHOOSING_PIECE || Speed.current() == Speed.INSTANT) walking.finish();
        stepMs = Walk.delayFor(walking.longestWalk());
        walk.setDelay(Speed.scaled(stepMs));
        walk.setInitialDelay(walk.getDelay());
        if (board3d != null) show3D(!same || Speed.current() == Speed.INSTANT);
        // Pause stops a walk at the square it reached (EI-UI-10, FR-5.11).
        if (game.isPaused()) walk.stop();
        else if (!walking.isStill()) walk.start();
        else runWhenStill();
        if (board3d == null) repaint();   // the 3D board lies over this place
    }

    /** One tick of the walk. */
    private void step() {
        if (walking.step()) onCapture.run();
        if (board3d != null) show3D(false);
        if (board3d == null) repaint();   // the 3D board lies over this place
        if (walking.isStill()) {
            walk.stop();
            if (board3d == null) runWhenStill();
            else arrival(2 * stepMs);
        }
    }

    /** The spiders keep squares in reserve, so on the 3D board they arrive a little later (Board3D). */
    private void arrival(int ms) {
        Timer t = new Timer(Speed.scaled(ms), e -> { if (walking.isStill()) runWhenStill(); });
        t.setRepeats(false);
        t.start();
    }

    /** @return true when every piece is drawn where the Model has it */
    public boolean isStill() { return walking.isStill(); }

    /** @return true while the walk timer runs; used by the tests */
    boolean isWalking() { return walk.isRunning(); }

    /**
     * Runs something once the pieces stand still, for example a question that should open after the
     * piece reached the Question square. If nothing walks, it runs right after the current event.
     *
     * @param r what to run
     */
    public void whenStill(Runnable r) {
        whenStill.add(r);
        if (walking.isStill()) runWhenStill();
    }

    private void runWhenStill() {
        // A paused game takes no answers, so a question waits until it goes on.
        if (whenStill.isEmpty() || game != null && game.isPaused()) return;
        List<Runnable> now = new ArrayList<>(whenStill);
        whenStill.clear();
        for (Runnable r : now) SwingUtilities.invokeLater(r);
    }

    private transient Map<Square, Integer> web = Map.of();

    /** @param r runs when a captured piece goes back to its castle on the screen */
    public void onCapture(Runnable r) { onCapture = r; }

    /** Puts every piece where the Model has it at once; used by the tests. */
    void finishWalk() {
        walking.finish();
        walk.stop();
        if (board3d != null) show3D(false);
        if (board3d == null) repaint();   // the 3D board lies over this place
        runWhenStill();
    }

    /**
     * @param piece a piece of the game on the board
     * @return the progress the piece is drawn at right now
     */
    int shownProgress(Piece piece) { return walking.shown(piece); }

    // ---------- What the 3D board draws (CR-35) ----------

    /** @param p the queen looks at this piece */
    void pointAt(Piece p) { if (board3d != null) board3d.pointAt(p.getOwner().getColor(), p.getNumber()); }

    /** @param m how the queen feels now */
    void setMood(Model.QueenMood m) { if (board3d != null) board3d.setMood(m.ordinal()); }

    /** @return true if the board is the 3D one, where the camera can come closer */
    public boolean canZoom() { return board3d != null; }

    /** @param step 1 closer, -1 farther, 0 back to the whole board */
    public void zoom(int step) {
        Board3D b = board3d;
        if (b != null) Board3D.later(() -> b.zoom(step));
    }

    /** @param r runs when the die on the 3D board is clicked while it waits for a roll */
    public void onDieClick(Runnable r) { onDie = r; }

    static List<Board3D.Castle> castles3D() {
        List<Board3D.Castle> castles = new ArrayList<>();
        for (PlayerColor pc : PlayerColor.values()) {
            Point o = castleCorner(pc);
            castles.add(new Board3D.Castle(o.x + 3, o.y + 3, Colors.of(pc)));
        }
        return castles;
    }

    private void show3D(boolean changed) {
        Board3D b = board3d;
        boolean newGame = changed || !equals(shownBy);
        // A piece that still walks after the players left belongs to a board nobody sees.
        if (!changed && !equals(shownBy) && !isShowing()) return;
        shownBy = this;
        if (newGame) {
            List<Board3D.Cell> cells = cells3D();
            List<Board3D.Castle> castles = castles3D();
            int rings = game.getBoard().getRoutes().size() - 1;
            Map<Long, String> tips = tips3D();
            Board3D.later(() -> {
                b.build(cells, castles, rings);
                b.setTips(tips);
            });
        }
        List<Board3D.Spot> spots = spots3D();
        Color active = game.getPhase() == GamePhase.GAME_OVER ? null : Colors.of(game.getCurrentPlayer().getColor());
        int ms = stepMs;   // the 3D board follows the speed itself
        boolean awake = game.getPhase() != GamePhase.PAUSED, rolls = game.getPhase() == GamePhase.WAITING_FOR_ROLL && !game.getCurrentPlayer().isComputer();
        Board3D.later(() -> {
            b.show(spots, active, ms, newGame);
            if (newGame) b.showOnly(null);
            b.setWaiting(rolls);
            b.setAlive(awake);
        });
        DiceResult roll = game.getLastRoll();
        if (roll != null && roll != shownRoll) {
            shownRoll = roll;
            Board3D.later(() -> b.roll(roll.normal(), roll.multiplier()));
        }
    }

    /** Lights the castle of one player during the draw of the first one. */
    void light(Player p) {
        Color c = Colors.of(p.getColor());
        Board3D b = board3d;
        if (b != null) Board3D.later(() -> b.lightCastle(c));
    }

    void sayStarter(Player p) {
        Color c = Colors.of(p.getColor());
        Board3D b = board3d;
        if (b != null) Board3D.later(() -> b.sayStarter(p.getName(), c));
    }

    /** Every square of the board with its color and mark. */
    List<Board3D.Cell> cells3D() {
        List<Board3D.Cell> cells = new ArrayList<>();
        for (Route r : game.getBoard().getRoutes()) {
            for (Square sq : r.getSquares()) {
                Point p = cellOf(sq);
                PlayerColor start = startOwner(sq), arrow = arrowOwner(sq);
                Color tile = start == null ? null : Theme.mix(Colors.of(start), Color.WHITE, 0.25f);
                double turn = 0;
                if (arrow != null) {
                    Point to = afterArrow(sq, arrow);
                    turn = Math.toDegrees(Math.atan2(to.y - p.y, to.x - p.x));
                }
                cells.add(switch (sq.getType()) {
                    case PROTECTION -> new Board3D.Cell(p.x, p.y, tile, Board3D.Mark.WEB, null, 0);
                    case QUESTION -> new Board3D.Cell(p.x, p.y, tile, Board3D.Mark.EGG, questionColor(sq.getQuestionLevel()), 0);
                    case SURPRISE -> new Board3D.Cell(p.x, p.y, tile, Board3D.Mark.DEW, SURPRISE, 0);
                    case ARROW -> arrow == null ? new Board3D.Cell(p.x, p.y, tile, Board3D.Mark.NONE, null, 0)
                            : new Board3D.Cell(p.x, p.y, tile, Board3D.Mark.ARROW, Colors.of(arrow), turn);
                    default -> new Board3D.Cell(p.x, p.y, tile, Board3D.Mark.NONE, null, 0);
                });
            }
        }
        for (PlayerColor pc : PlayerColor.values()) {
            for (int k = 0; k < Board.HOME_PATH_LENGTH - 1; k++) {
                Point p = homeCell(pc, k);
                cells.add(new Board3D.Cell(p.x, p.y, Theme.mix(Colors.of(pc), Color.WHITE, 0.25f), Board3D.Mark.NONE, null, 0));
            }
        }
        // The Final Home is the 3 x 3 squares in the middle, under the golden web.
        for (int x = 6; x <= 8; x++)
            for (int y = 6; y <= 8; y++) cells.add(new Board3D.Cell(x, y, homeColor(x, y), Board3D.Mark.NONE, null, 0));
        return cells;
    }

    private static Color homeColor(int x, int y) {
        for (PlayerColor pc : PlayerColor.values()) {
            Point last = homeCell(pc, Board.HOME_PATH_LENGTH - 1);
            if (last.x == x && last.y == y) return Theme.mix(Colors.of(pc), Color.WHITE, 0.1f);
        }
        return null;
    }

    /** Where every spider is drawn now. */
    List<Board3D.Spot> spots3D() {
        List<Board3D.Spot> spots = new ArrayList<>();
        List<Piece> movable = game.getPhase() == GamePhase.CHOOSING_PIECE ? game.legalMoves() : List.of();
        for (Player pl : game.getPlayers()) {
            for (Piece pc : pl.getPieces()) {
                Point2D.Double at = placeAt(pl, pc.getNumber(), shownProgress(pc));
                spots.add(new Board3D.Spot(spots.size(), pc.getNumber(), Colors.of(pl.getColor()), at.x, at.y, movable.contains(pc),
                        shownProgress(pc) == Piece.IN_CASTLE, shownProgress(pc) == pl.getFinalIndex(), shownProgress(pc) != pc.getProgress()));
            }
        }
        return spots;
    }

    private static Point[] buildPath() {
        List<Point> p = new ArrayList<>();
        for (int x = 0; x <= 5; x++) p.add(new Point(x, 6));
        for (int y = 5; y >= 0; y--) p.add(new Point(6, y));
        p.add(new Point(7, 0));
        for (int y = 0; y <= 5; y++) p.add(new Point(8, y));
        for (int x = 9; x <= 14; x++) p.add(new Point(x, 6));
        p.add(new Point(14, 7));
        for (int x = 14; x >= 9; x--) p.add(new Point(x, 8));
        for (int y = 9; y <= 14; y++) p.add(new Point(8, y));
        p.add(new Point(7, 14));
        for (int y = 14; y >= 9; y--) p.add(new Point(6, y));
        for (int x = 5; x >= 0; x--) p.add(new Point(x, 8));
        p.add(new Point(0, 7));
        return p.toArray(new Point[0]);
    }

    /**
     * @param trackIndex 0 to 51, as in {@link Board}
     * @return the grid cell of that shared square
     */
    static Point trackCell(int trackIndex) {
        return PATH[Math.floorMod(trackIndex - PlayerColor.RED.getStartSquare() + 1, Board.TRACK_LENGTH)];
    }

    /**
     * @param route {@link Route#RING_64} or {@link Route#RING_72}
     * @param index 0 to 63 or 0 to 71; 0 is the top-left corner, then clockwise
     * @return the grid cell of that ring square
     */
    static Point ringCell(int route, int index) {
        int side = Route.sideOf(route), i = Math.floorMod(index, 4 * side), lo = -route, hi = lo + side;
        if (i <= side) return new Point(lo + i, lo);
        if (i <= 2 * side) return new Point(hi, lo + i - side);
        if (i <= 3 * side) return new Point(hi - (i - 2 * side), hi);
        return new Point(lo, hi - (i - 3 * side));
    }

    /**
     * @param sq a square of any route
     * @return its grid cell
     */
    static Point cellOf(Square sq) {
        return sq.getRoute() == Route.STANDARD ? trackCell(sq.getIndex()) : ringCell(sq.getRoute(), sq.getIndex());
    }

    /**
     * @param color the owner of the home path
     * @param step  0 to 5; step 5 is the Final Home in the center
     * @return the grid cell of that home path step
     */
    static Point homeCell(PlayerColor color, int step) {
        Point arrow = trackCell(Board.arrowSquare(color));
        int dx = Integer.signum(N / 2 - arrow.x), dy = Integer.signum(N / 2 - arrow.y);
        return new Point(arrow.x + dx * (step + 1), arrow.y + dy * (step + 1));
    }

    /** @return the top-left cell of a color's 6 x 6 castle corner */
    static Point castleCorner(PlayerColor color) {
        return switch (color) {
            case RED -> new Point(0, 0);
            case GREEN -> new Point(9, 0);
            case YELLOW -> new Point(9, 9);
            case BLUE -> new Point(0, 9);
        };
    }

    @Override
    protected void paintComponent(Graphics g0) {
        super.paintComponent(g0);
        if (game == null || board3d != null) return;
        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        int rings = game.getBoard().getRoutes().size() - 1, cells = N + 2 * rings;
        int c = (Math.min(getWidth(), getHeight()) - 24) / cells, s = c * cells;
        int x0 = (getWidth() - s) / 2, y0 = (getHeight() - s) / 2;
        cellSize = c;
        originX = x0 + rings * c;
        originY = y0 + rings * c;
        g.translate(x0, y0);

        // The board is a thick slab (3D look, CR-30).
        Depth.slab(g, -8, -8, s + 16, 24, Math.max(6, c / 3));
        g.translate(rings * c, rings * c);

        for (Route r : game.getBoard().getRoutes())
            for (Square sq : r.getSquares()) square(g, sq, cellOf(sq), c);
        for (PlayerColor pc : PlayerColor.values()) {
            for (int k = 0; k < Board.HOME_PATH_LENGTH - 1; k++)
                cell(g, homeCell(pc, k), c, Theme.mix(Colors.of(pc), Color.WHITE, 0.55f));
            castle(g, pc, c);
        }
        center(g, c);
        if (web.isEmpty()) drawPieces(g, c);
        else webMap(g, c);
        g.dispose();
    }

    /** @param visits how often each square was visited, to show it in place of the pieces; empty for the pieces */
    void setWeb(Map<Square, Integer> visits) {
        web = visits;
        repaint();
    }

    /** The more visits, the bigger and redder the web (CR-61). */
    private void webMap(Graphics2D g, int c) {
        int most = java.util.Collections.max(web.values());
        web.forEach((sq, n) -> {
            Point p = cellOf(sq);
            double share = (double) n / most, x = (p.x + 0.5) * c, y = (p.y + 0.5) * c, r = c * (0.22 + 0.26 * share);
            g.setColor(Theme.mix(new Color(0xD8324A), new Color(0x3A2A20), (float) share));
            g.fill(new java.awt.geom.Ellipse2D.Double(x - r, y - r, 2 * r, 2 * r));
            if (c < 14) return;
            String s = String.valueOf(n);
            g.setFont(Theme.BODY_BOLD.deriveFont((float) (c * 0.42)));
            g.setColor(Theme.PAPER);
            g.drawString(s, (float) (x - g.getFontMetrics().stringWidth(s) / 2.0), (float) (y + c * 0.15));
        });
    }

    private void square(Graphics2D g, Square sq, Point p, int c) {
        Color fill = Color.WHITE;
        PlayerColor owner = startOwner(sq);
        if (owner != null) fill = Theme.mix(Colors.of(owner), Color.WHITE, 0.35f);
        cell(g, p, c, fill);
        int x = p.x * c, y = p.y * c;
        switch (sq.getType()) {
            case PROTECTION -> star(g, x + c / 2, y + c / 2, c * 0.36);
            case QUESTION -> badge(g, x, y, c, questionColor(sq.getQuestionLevel()), "?");
            case SURPRISE -> gift(g, x, y, c);
            case ARROW -> arrow(g, x, y, c, sq);
            default -> { }
        }
    }

    /**
     * @param level the level of a Question square
     * @return its badge color
     */
    static Color questionColor(Difficulty level) {
        if (level == null) return QUESTION_MEDIUM;
        return switch (level) {
            case EASY -> QUESTION_EASY;
            case MEDIUM -> QUESTION_MEDIUM;
            case HARD -> QUESTION_HARD;
        };
    }

    /** @return the color whose Start square this is, or null */
    private PlayerColor startOwner(Square sq) {
        if (sq.getType() != SquareType.START) return null;
        for (PlayerColor pc : PlayerColor.values()) if (game.getBoard().getPath(pc).get(0) == sq) return pc;
        return null;
    }

    /** @return the color that turns at this Arrow square, or null */
    private PlayerColor arrowOwner(Square sq) {
        if (sq.getType() != SquareType.ARROW) return null;
        for (PlayerColor pc : PlayerColor.values()) {
            List<Square> path = game.getBoard().getPath(pc);
            int i = path.indexOf(sq);
            if (i >= 0 && (i == path.size() - 1 || path.get(i + 1).getRoute() != sq.getRoute())) return pc;
        }
        return null;
    }

    /** @return the cell a piece of the arrow's color goes to after the Arrow square */
    private Point afterArrow(Square sq, PlayerColor owner) {
        List<Square> path = game.getBoard().getPath(owner);
        int i = path.indexOf(sq);
        return i == path.size() - 1 ? homeCell(owner, 0) : cellOf(path.get(i + 1));
    }

    private static void star(Graphics2D g, int cx, int cy, double r) {
        Path2D.Double p = new Path2D.Double();
        for (int i = 0; i < 10; i++) {
            double a = Math.PI / 2 + i * Math.PI / 5, rr = i % 2 == 0 ? r : r * 0.45;
            double px = cx + rr * Math.cos(a), py = cy - rr * Math.sin(a);
            if (i == 0) p.moveTo(px, py); else p.lineTo(px, py);
        }
        p.closePath();
        g.setColor(new Color(0, 0, 0, 60));
        g.fill(p.createTransformedShape(java.awt.geom.AffineTransform.getTranslateInstance(1, 2)));
        g.setPaint(new java.awt.GradientPaint(cx, (float) (cy - r), Depth.light(STAR, 0.35f), cx, (float) (cy + r), Depth.dark(STAR, 0.1f)));
        g.fill(p);
    }

    private static void badge(Graphics2D g, int x, int y, int c, Color col, String text) {
        int m = c / 5, w = c - 2 * m;
        Depth.badge(g, x + m, y + m - 1, w, c / 4, col, text);
    }

    private static void gift(Graphics2D g, int x, int y, int c) {
        int m = c / 4, w = c - 2 * m, lid = w / 3;
        g.setColor(Depth.dark(SURPRISE, 0.35f));
        g.fillRect(x + m + 1, y + m + lid / 2 + 2, w, w - lid / 2);
        g.setColor(SURPRISE);
        g.fillRect(x + m, y + m + lid / 2, w, w - lid / 2);
        g.setColor(Theme.mix(SURPRISE, Color.WHITE, 0.25f));
        g.fillRect(x + m - 2, y + m, w + 4, lid);
        g.setColor(Color.WHITE);
        g.fillRect(x + c / 2 - 1, y + m, 3, w);
    }

    private void arrow(Graphics2D g, int x, int y, int c, Square sq) {
        PlayerColor owner = arrowOwner(sq);
        if (owner == null) return;
        Point from = cellOf(sq), to = afterArrow(sq, owner);
        double angle = Math.atan2(to.y - from.y, to.x - from.x);
        Graphics2D a = (Graphics2D) g.create();
        a.translate(x + c / 2.0, y + c / 2.0);
        a.rotate(angle);
        a.setColor(Colors.of(owner));
        a.setStroke(new BasicStroke(Math.max(2f, c / 10f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        int r = c * 3 / 10;
        a.drawLine(-r, 0, r, 0);
        a.drawLine(r, 0, r - r * 2 / 3, -r * 2 / 3);
        a.drawLine(r, 0, r - r * 2 / 3, r * 2 / 3);
        a.dispose();
    }

    /** Says what the square under the mouse does, so players can learn the marks while playing. */
    @Override
    public String getToolTipText(MouseEvent e) {
        if (game == null || cellSize == 0) return null;
        return tip(new Point(Math.floorDiv(e.getX() - originX, cellSize), Math.floorDiv(e.getY() - originY, cellSize)));
    }

    /** The same texts for the 3D board, by the place of the square. */
    Map<Long, String> tips3D() {
        Map<Long, String> tips = new HashMap<>();
        for (Route r : game.getBoard().getRoutes()) {
            for (Square sq : r.getSquares()) {
                Point p = cellOf(sq);
                String text = tip(p);
                if (text != null) tips.put(Board3D.key(p.x, p.y), text);
            }
        }
        return tips;
    }

    private String tip(Point p) {
        for (Route r : game.getBoard().getRoutes()) {
            for (Square sq : r.getSquares()) {
                if (!cellOf(sq).equals(p)) continue;
                return switch (sq.getType()) {
                    case START -> name(startOwner(sq)) + " start square. Pieces here are safe.";
                    case PROTECTION -> "Protection square. Pieces here cannot be captured.";
                    case QUESTION -> questionTip(sq.getQuestionLevel());
                    case SURPRISE -> "Surprise square. Something random happens.";
                    case ARROW -> arrowTip(sq);
                    default -> null;
                };
            }
        }
        return null;
    }

    private static String questionTip(Difficulty level) {
        int steps = level.getQuestionSteps();
        String name = level.csvName().substring(0, 1).toUpperCase(Locale.ROOT) + level.csvName().substring(1);
        return name + " question square. A right answer moves you " + steps + " forward, a wrong one " + steps + " back.";
    }

    private String arrowTip(Square sq) {
        PlayerColor owner = arrowOwner(sq);
        List<Square> path = game.getBoard().getPath(owner);
        return path.get(path.size() - 1) == sq ? name(owner) + " turns into its home path after this square."
                : name(owner) + " moves to the inner route after this square.";
    }

    private static String name(PlayerColor pc) {
        return pc.name().charAt(0) + pc.name().substring(1).toLowerCase(Locale.ROOT);
    }

    private static void cell(Graphics2D g, Point p, int c, Color fill) {
        Depth.tile(g, p.x * c, p.y * c, c, fill);
    }

    private void castle(Graphics2D g, PlayerColor pc, int c) {
        Point o = castleCorner(pc);
        int x = o.x * c, y = o.y * c;
        if (game.getPhase() != GamePhase.GAME_OVER && game.getCurrentPlayer().getColor() == pc) {
            // The active player's castle gets a frame, so it is clear whose turn it is (EI-UI-2).
            g.setColor(Theme.mix(Colors.of(pc), Theme.INK, 0.25f));
            g.setStroke(new BasicStroke(Math.max(3f, c / 9f)));
            g.drawRoundRect(x + c / 10, y + c / 10, 6 * c - c / 5, 6 * c - c / 5, c + c / 4, c + c / 4);
            g.setStroke(new BasicStroke(1f));
        }
        // A raised castle with a sunken yard and a hollow for each waiting piece (3D look, CR-30).
        Depth.block(g, x + c / 4, y + c / 4, 6 * c - c / 2, 6 * c - c / 2, c, Colors.of(pc), Math.max(3, c / 6));
        Depth.well(g, x + c, y + c, 4 * c, 4 * c, c, Color.WHITE);
        for (int n = 1; n <= 4; n++) {
            Point2D.Double spot = castleSpot(pc, n);
            Depth.hole(g, spot.x * c, spot.y * c, c * 5 / 4.0, Theme.mix(Colors.of(pc), Color.WHITE, 0.55f));
        }
    }

    /** Center of the waiting spot of piece n (1-4) inside its castle, in cell units. */
    private static Point2D.Double castleSpot(PlayerColor pc, int n) {
        Point o = castleCorner(pc);
        double near = 2.25, far = 3.75;
        return new Point2D.Double(o.x + ((n - 1) % 2 == 0 ? near : far), o.y + ((n - 1) / 2 == 0 ? near : far));
    }

    /** Every piece in the Final Home has its own place: four in a row on their color's side, around the open middle. */
    static Point2D.Double finalSpot(PlayerColor pc, int n) {
        Point h = homeCell(pc, 0);
        double middle = N / 2.0, along = (n - 2.5) * 0.62, out = 1.32;
        if (h.x < 6 || h.x > 8) return new Point2D.Double(middle + Integer.signum(h.x - N / 2) * out, middle + along);
        return new Point2D.Double(middle + along, middle + Integer.signum(h.y - N / 2) * out);
    }

    private static void center(Graphics2D g, int c) {
        int x = 6 * c, y = 6 * c, m = 3 * c, mx = x + m / 2, my = y + m / 2;
        for (PlayerColor pc : PlayerColor.values()) {
            Point h = homeCell(pc, 0);
            int[] xs, ys;
            int facing;
            if (h.x < 6) { xs = new int[] {x, x, mx}; ys = new int[] {y, y + m, my}; facing = 1; }
            else if (h.x > 8) { xs = new int[] {x + m, x + m, mx}; ys = new int[] {y, y + m, my}; facing = 2; }
            else if (h.y < 6) { xs = new int[] {x, x + m, mx}; ys = new int[] {y, y, my}; facing = 0; }
            else { xs = new int[] {x, x + m, mx}; ys = new int[] {y + m, y + m, my}; facing = 3; }
            // The Final Home is a low pyramid, each side shaded by the way it faces the light.
            Depth.face(g, new Polygon(xs, ys, 3), Colors.of(pc), facing);
        }
    }

    /** Where a piece is drawn, in cell units (the middle of its cell or castle spot). */
    private static Point2D.Double place(Player owner, Piece piece) {
        PlayerColor pc = owner.getColor();
        if (piece.getState() == PieceState.IN_CASTLE) return castleSpot(pc, piece.getNumber());
        if (piece.getState() == PieceState.FINISHED) return finalSpot(pc, piece.getNumber());
        Point p = piece.getState() == PieceState.ON_TRACK ? cellOf(piece.getSquare()) : homeCell(pc, piece.getHomeStep());
        return new Point2D.Double(p.x + 0.5, p.y + 0.5);
    }

    /**
     * Where a piece is drawn when it is at the given progress, also halfway through a walk (EI-UI-10).
     * Uses the same squares as {@link Piece#getSquare()} and {@link Piece#getHomeStep()}.
     */
    static Point2D.Double placeAt(Player owner, int number, int progress) {
        PlayerColor pc = owner.getColor();
        if (progress == Piece.IN_CASTLE) return castleSpot(pc, number);
        Point p;
        if (progress == owner.getFinalIndex()) return finalSpot(pc, number);
        if (progress >= owner.getHomeStart()) {
            p = homeCell(pc, progress - owner.getHomeStart());
        } else {
            Square sq = owner.getBoard() == null
                    ? new Square(Board.toTrackIndex(pc, progress), SquareType.NORMAL)
                    : owner.getBoard().squareAt(pc, progress);
            p = cellOf(sq);
        }
        return new Point2D.Double(p.x + 0.5, p.y + 0.5);
    }

    private void drawPieces(Graphics2D g, int c) {
        Map<Point2D.Double, List<Color>> cells = new HashMap<>();
        List<Piece> movable = game.getPhase() == GamePhase.CHOOSING_PIECE ? game.legalMoves() : List.of();
        for (Player pl : game.getPlayers()) {
            for (Piece pc : pl.getPieces()) {
                // Drawn where the walk has got to, which is the Model's square once the walk is over.
                Point2D.Double at = placeAt(pl, pc.getNumber(), shownProgress(pc));
                List<Color> here = cells.computeIfAbsent(at, k -> new ArrayList<>());
                here.add(Colors.of(pl.getColor()));
                int shift = (here.size() - 1) * c / 6;
                boolean home = shownProgress(pc) == pl.getFinalIndex();
                piece(g, (int) (at.x * c) + shift, (int) (at.y * c) - shift, home ? (int) (c * Board3D.HOME_SIZE) : c, Colors.of(pl.getColor()),
                        home ? 0 : pc.getNumber(), movable.contains(pc));
            }
        }
    }

    private static void piece(Graphics2D g, int cx, int cy, int c, Color col, int number, boolean movable) {
        // A spider standing on its square (CR-35); its number is on its back for the keys 1 to 4.
        Depth.spider(g, cx, cy, c * 1.04, col, number, movable);
    }
}
