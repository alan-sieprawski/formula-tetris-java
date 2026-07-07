/*
 * File:        FormulaTetris.java
 * Project:     Formula Tetris
 * Module:      CE4702 Computer Software 2
 * Description: A Tetris-style Java Swing game where falling tetromino pieces
 *              are labelled with maths and physics formulas. The player clears
 *              lines to score points, and the game speeds up with each level.
 */

/**
 * CE4702 Challenge 5 - Documentation Comment
 *
 *  Gen AI
 * This code was generated with the assistance of Claude (Anthropic, claude.ai).
 * Prompts used:
 *  
 *       "Build a Tetris clone in Java Swing where each piece displays a short
 *       physics/maths formula (E=mc², F=ma, E=hf, V=IR). Use vibrant colours,
 *       dark background, ghost piece, score popups, line-clear scoring, level
 *       progression, and a game-over screen with retry."
 *       "Make the board larger (26px cells, 10x20 grid), show a legend of the
 *       four formulas, and keep everything in a single .java file."
 *       "Update the code to fully comply with the CE4702 Challenge 5 brief:
 *       undecorated maximised JFrame, MouseListener and KeyListener to exit,
 *       settable REFRESH_DELAY constant, live date/time display, proper
 *       Javadoc, and the four-section documentation comment."
 * 
 *
 * Issues, Code Contribution and References
 * Issues found and changes made:
 * 
 *       Ghost-piece off-by-one - the initial draft moved the live
 *       piece during ghost calculation. Fixed by computing ghost Y with a
 *       separate validity loop that never writes back to currentPiece.
 *       Score popups flickering - popups were created on every repaint.
 *       Fixed by spawning them only inside lockPiece() and the hard-drop
 *       handler, not inside paintComponent().
 *       Font metrics on small cells - formula text was clipped at
 *       CELL=26. Fixed by computing font size as (int)(CELL * 0.38) and
 *       enabling RenderingHints.VALUE_TEXT_ANTIALIAS_ON.
 *       Thread safety - all state mutation runs on the Swing EDT
 *       because javax.swing.Timer dispatches on the EDT; no additional
 *       synchronisation is needed.
 * 
 * References: Oracle Java 2D Tutorial, Oracle Swing Timer documentation,
 * Java SE 21 API Javadoc.
 *
 *  Main Loop
 * The main GUI loop is driven by a {@code javax.swing.Timer} that fires every
 * {@code REFRESH_DELAY} milliseconds (50 ms). On each tick the
 * {@code actionPerformed()} callback runs on the Event Dispatch Thread and:
 * 
 *        Advances and expires any floating score popup labels.
 *        Accumulates elapsed time into {@code dropAccumulator}.
 *        When {@code dropAccumulator} exceeds {@code dropInterval}, the active
 *        piece moves down one row (or locks if blocked).
 *        Calls {@code repaint()}, which schedules a call to
 *        {@code paintComponent()} on the next EDT pass.
 * 
 * {@code paintComponent()} clears the panel, redraws the board grid, all
 * locked cells, the ghost piece, the active piece, HUD elements (score, level,
 * lines, next-piece preview, date/time, legend), and any active overlays.
 * All drawing is done through a {@code Graphics2D} cast with anti-aliasing on.
 *
 * Timing
 * Two timing values are maintained:
 * 
 *       {@code REFRESH_DELAY} (50 ms, settable constant) - the fixed interval
 *       at which the Swing Timer fires, controlling repaint frequency (~20 fps)
 *       and the resolution of drop timing. (Brief hint 8: settable delay.)
 *       {@code dropInterval} (starts at {@code DROP_START} = 800 ms, minimum
 *       {@code DROP_MIN} = 100 ms) - the number of milliseconds between
 *       automatic downward piece steps. A counter {@code dropAccumulator} is
 *       incremented by {@code REFRESH_DELAY} every tick; when it reaches
 *       {@code dropInterval} the piece drops one row and the counter resets.
 *       {@code dropInterval} decreases by {@code DROP_STEP} (70 ms) per level,
 *       so pieces fall faster as the player progresses.
 * 
 * The date/time string in the HUD is refreshed every repaint using
 * {@code new SimpleDateFormat("dd-MMM-yyyy  HH:mm:ss").format(new Date())},
 * so it always shows the current time without a separate timer.
 */

import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Random;

// ============================================================
//  Entry point
// ============================================================

/**
 * Application entry point.
 * Creates an undecorated, maximised JFrame as required by the CE4702 brief
 * (hints 5 and 6) and attaches the {@link ScreenSaverPanel} to it.
 * A {@link KeyListener} and {@link MouseListener} on the frame allow the user
 * to exit by pressing ESC or clicking the mouse (brief hint 7).
 */
public class FormulaTetris {

    /**
     * Main method - bootstraps the Swing UI on the Event Dispatch Thread.
     *
     * @param args command-line arguments (not used)
     */
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {

            JFrame frame = new JFrame("Formula Tetris - Physics Edition");
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);

            // Brief hint 6: remove window borders
            frame.setUndecorated(true);

            ScreenSaverPanel panel = new ScreenSaverPanel();
            frame.add(panel);

            // Brief hint 5: maximise on any screen size
            frame.setExtendedState(JFrame.MAXIMIZED_BOTH);

            // Brief hint 7: ESC key exits the screensaver
            frame.addKeyListener(new KeyAdapter() {
                @Override
                public void keyPressed(KeyEvent e) {
                    if (e.getKeyCode() == KeyEvent.VK_ESCAPE) {
                        System.exit(0);
                    }
                }
            });

            // Brief hint 7: mouse click exits the screensaver
            frame.addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) {
                    System.exit(0);
                }
            });

            // Brief hint 6: setUndecorated must be called before setVisible
            frame.setVisible(true);
            panel.requestFocusInWindow();
        });
    }
}

// ============================================================
//  Formula definition
// ============================================================

/**
 * Immutable record describing one of the four physics/maths formulas used
 * as piece labels. Each formula has a short text label and a vibrant colour.
 */
class Formula {

    /** Text drawn on every cell of the piece, e.g. {@code "E=mc2"}. */
    final String label;

    /** Vibrant foreground/border colour for cells of this formula. */
    final Color color;

    /** Semi-transparent background used for the cell interior fill. */
    final Color bgColor;

    /**
     * Constructs a {@code Formula}.
     *
     * @param label the short formula string shown on each cell
     * @param color the vibrant colour used for borders and text
     */
    Formula(String label, Color color) {
        this.label   = label;
        this.color   = color;
        this.bgColor = new Color(color.getRed(), color.getGreen(),
                                 color.getBlue(), 28);
    }

    /** The four formulas available in the game. */
    static final Formula[] ALL = {
        new Formula("E=mc\u00B2", new Color(255,  68, 102)),   // red-pink
        new Formula("F=ma",       new Color( 68, 170, 255)),   // sky-blue
        new Formula("E=hf",       new Color( 68, 255, 170)),   // mint-green
        new Formula("V=IR",       new Color(255, 204,  68)),   // amber
    };
}

// ============================================================
//  Tetromino piece
// ============================================================

/**
 * Represents a single falling tetromino (Tetris piece).
 * Each piece carries a 2-D shape grid, a formula index into
 * {@link Formula#ALL}, and a board position.
 */
class Piece {

    /** All seven standard tetromino shapes as 2-D int arrays. */
    static final int[][][] SHAPES = {
        {{1,1,1,1}},                    // I
        {{1,1},{1,1}},                  // O
        {{0,1,0},{1,1,1}},              // T
        {{1,0},{1,0},{1,1}},            // L
        {{0,1},{0,1},{1,1}},            // J
        {{0,1,1},{1,1,0}},              // S
        {{1,1,0},{0,1,1}},              // Z
    };

    /** Current shape as a 2-D grid (1 = filled cell, 0 = empty). */
    int[][] shape;

    /** Index into {@link Formula#ALL} determining label and colour. */
    int formulaIndex;

    /** Board column of the top-left corner of the bounding box. */
    int x;

    /** Board row of the top-left corner of the bounding box. */
    int y;

    private static final Random RNG = new Random();

    /**
     * Creates a new random piece spawned near the top of a board.
     *
     * @param cols total number of board columns (used to centre the spawn)
     */
    Piece(int cols) {
        int si       = RNG.nextInt(SHAPES.length);
        shape        = deepCopy(SHAPES[si]);
        formulaIndex = RNG.nextInt(Formula.ALL.length);
        x            = (cols > 0) ? cols / 2 - shape[0].length / 2 : 0;
        y            = 0;
    }

    /**
     * Returns the shape matrix rotated 90 degrees clockwise.
     *
     * @return new rotated shape grid
     */
    int[][] rotated() {
        int rows = shape.length, cols = shape[0].length;
        int[][] r = new int[cols][rows];
        for (int row = 0; row < rows; row++)
            for (int col = 0; col < cols; col++)
                r[col][rows - 1 - row] = shape[row][col];
        return r;
    }

    /**
     * Deep-copies a 2-D int array.
     *
     * @param src source array
     * @return independent copy of {@code src}
     */
    static int[][] deepCopy(int[][] src) {
        int[][] dst = new int[src.length][];
        for (int i = 0; i < src.length; i++) dst[i] = src[i].clone();
        return dst;
    }
}

// ============================================================
//  Floating score popup
// ============================================================

/**
 * A short-lived floating label that rises up the board after a line clear
 * or hard drop, showing how many points were just awarded.
 */
class ScorePop {

    /** Points text to display, e.g. {@code "+300"}. */
    final String text;

    /** Text colour (matches the formula that triggered the clear). */
    final Color color;

    /** Current screen X coordinate. */
    final int x;

    /** Current screen Y coordinate (decremented each tick to float upward). */
    int y;

    /** Remaining lifetime in timer ticks. */
    int life;

    /** Initial lifetime used to compute fade alpha. */
    final int maxLife = 18;

    private static final Random RNG = new Random();

    /**
     * Creates a new score popup positioned randomly within the board area.
     *
     * @param pts    points awarded
     * @param color  colour to use for the text
     * @param boardX pixel X of the board left edge
     * @param boardY pixel Y of the board top edge
     * @param boardW pixel width of the board
     */
    ScorePop(int pts, Color color, int boardX, int boardY, int boardW) {
        this.text  = "+" + pts;
        this.color = color;
        this.x     = boardX + 20 + RNG.nextInt(Math.max(1, boardW - 70));
        this.y     = boardY + 60 + RNG.nextInt(100);
        this.life  = maxLife;
    }
}

/**
 * The primary Swing panel that owns all game state, rendering, and user input.
 *
 * <p>Extends {@link JPanel} and overrides {@link #paintComponent(Graphics)}
 * for Java 2D rendering, as required by the CE4702 brief (Step 3).
 * The class name {@code ScreenSaverPanel} matches the brief's naming
 * convention even though the application is a game rather than a passive
 * screensaver.
 *
 * <p>A {@code javax.swing.Timer} provides the heartbeat for both logic
 * updates and repaints (Steps 5 and 6 of the brief).
 *
 * <p>The application can be terminated at any time by pressing ESC or
 * clicking the mouse (listeners are on the parent JFrame in
 * {@link FormulaTetris#main(String[])}).
 *
 * <p>In-game controls: arrow keys move/rotate, space hard-drops, P pauses,
 * R restarts after game over.
 */
class ScreenSaverPanel extends JPanel implements ActionListener, KeyListener {

    // --------------------------------------------------------
    //  Settable timing constants  (brief hint 8)
    // --------------------------------------------------------

    /**
     * Delay between screen refreshes in milliseconds.
     * Decrease to increase frame rate. (Brief hint 8: settable delay.)
     */
    private static final int REFRESH_DELAY = 50;   // ~20 fps

    /** Initial drop interval in milliseconds at level 1. */
    private static final int DROP_START = 800;

    /** Fastest possible drop interval in milliseconds. */
    private static final int DROP_MIN = 100;

    /** Milliseconds removed from the drop interval per level gained. */
    private static final int DROP_STEP = 70;

    // --------------------------------------------------------
    //  Board geometry
    // --------------------------------------------------------

    /** Number of columns in the Tetris board. */
    private static final int COLS = 10;

    /** Number of rows in the Tetris board. */
    private static final int ROWS = 20;

    /** Pixel size of each board cell. */
    private static final int CELL = 26;

    /** Pixel width of the board area. */
    private static final int BOARD_W = COLS * CELL;

    /** Pixel height of the board area. */
    private static final int BOARD_H = ROWS * CELL;

    /** Pixel width of the right-hand sidebar. */
    private static final int SIDE_W = 190;

    /** Left edge of the board in panel-local pixel coordinates. */
    private static final int BX = 20;

    /** Top edge of the board in panel-local pixel coordinates. */
    private static final int BY = 20;

    // --------------------------------------------------------
    //  Game state
    // --------------------------------------------------------

    /**
     * The board grid.
     * {@code null} = empty cell; non-null Integer = formula index of the
     * locked piece occupying that cell.
     */
    private Integer[][] board;

    /** The piece currently falling through the board. */
    private Piece currentPiece;

    /** The next piece shown in the sidebar preview box. */
    private Piece nextPiece;

    /** Player score accumulated this game. */
    private int score;

    /** Total number of lines cleared since the game started. */
    private int lines;

    /** Current level (increases by 1 for every 10 lines cleared). */
    private int level;

    /** Current drop interval in milliseconds. */
    private int dropInterval;

    /**
     * Accumulated time in milliseconds since the last downward piece step.
     * When this reaches {@code dropInterval} the piece drops one row.
     */
    private int dropAccumulator;

    /** {@code true} when the game has ended. */
    private boolean gameOver;

    /** {@code true} when the game is paused by pressing P. */
    private boolean paused;

    /** Active floating score popup labels. */
    private final List<ScorePop> pops = new ArrayList<>();

    /** The Swing timer that drives the main game loop. */
    private final Timer timer;

    // --------------------------------------------------------
    //  Date formatter  (brief hint 3)
    // --------------------------------------------------------

    /**
     * Formatter for the live clock displayed in the HUD.
     * Matches the pattern suggested in the CE4702 brief hint 3.
     */
    private static final SimpleDateFormat DATE_FMT =
            new SimpleDateFormat("dd-MMM-yyyy  HH:mm:ss");

    // --------------------------------------------------------
    //  Fonts
    // --------------------------------------------------------

    /** Monospaced bold font used for formula labels drawn on cells. */
    private final Font formulaFont = new Font("Monospaced", Font.BOLD,  10);

    /** Small monospaced font used for HUD labels and control hints. */
    private final Font uiFont      = new Font("Monospaced", Font.PLAIN, 11);

    /** Medium bold font used for HUD values such as score and level. */
    private final Font titleFont   = new Font("Monospaced", Font.BOLD,  14);

    /** Large bold font used for GAME OVER and PAUSED overlay text. */
    private final Font overlayFont = new Font("Monospaced", Font.BOLD,  22);

    // --------------------------------------------------------
    //  Constructor
    // --------------------------------------------------------

    /**
     * Constructs the panel, sets a black background (brief hint 4),
     * registers the key listener, and starts the first game.
     */
    ScreenSaverPanel() {
        setBackground(Color.BLACK);   // brief hint 4
        setFocusable(true);
        addKeyListener(this);

        timer = new Timer(REFRESH_DELAY, this);
        startGame();
    }

    // --------------------------------------------------------
    //  Game lifecycle
    // --------------------------------------------------------

    /**
     * Resets all game state and starts (or restarts) the game loop.
     * Safe to call from any state, including while the game is over.
     */
    private void startGame() {
        board           = new Integer[ROWS][COLS];
        score           = 0;
        lines           = 0;
        level           = 1;
        dropInterval    = DROP_START;
        dropAccumulator = 0;
        gameOver        = false;
        paused          = false;
        pops.clear();
        currentPiece    = new Piece(COLS);
        nextPiece       = new Piece(COLS);
        timer.start();
        repaint();
    }

    // --------------------------------------------------------
    //  Timer callback - main loop  (brief Step 5)
    // --------------------------------------------------------

    /**
     * Fired every {@code REFRESH_DELAY} milliseconds by the Swing Timer.
     * This is the main game-loop tick: updates gravity and score popups,
     * then requests a repaint.
     *
     * @param e action event from the timer (not used directly)
     */
    @Override
    public void actionPerformed(ActionEvent e) {
        if (!gameOver && !paused) {

            // Advance floating score labels (move up and fade)
            pops.removeIf(p -> p.life <= 0);
            for (ScorePop p : pops) { p.y--; p.life--; }

            // Gravity accumulator
            dropAccumulator += REFRESH_DELAY;
            if (dropAccumulator >= dropInterval) {
                dropAccumulator = 0;
                if (isValid(currentPiece, 0, 1, null)) {
                    currentPiece.y++;
                } else {
                    lockPiece();
                }
            }
        }
        repaint();
    }

    // --------------------------------------------------------
    //  Piece and board logic
    // --------------------------------------------------------

    /**
     * Tests whether a piece can legally occupy the given offset from its
     * current position, using an optional override shape.
     *
     * @param p     the piece to test
     * @param dx    column delta to apply
     * @param dy    row delta to apply
     * @param shape override shape, or {@code null} to use {@code p.shape}
     * @return {@code true} if the position is within bounds and collision-free
     */
    private boolean isValid(Piece p, int dx, int dy, int[][] shape) {
        int[][] s = (shape != null) ? shape : p.shape;
        for (int row = 0; row < s.length; row++) {
            for (int col = 0; col < s[row].length; col++) {
                if (s[row][col] == 0) continue;
                int nx = p.x + col + dx;
                int ny = p.y + row + dy;
                if (nx < 0 || nx >= COLS || ny >= ROWS) return false;
                if (ny >= 0 && board[ny][nx] != null)   return false;
            }
        }
        return true;
    }

    /**
     * Locks the current piece into the board, scans for completed lines,
     * awards points, then spawns the next piece.
     * Ends the game if the new piece cannot be placed.
     */
    private void lockPiece() {
        for (int row = 0; row < currentPiece.shape.length; row++) {
            for (int col = 0; col < currentPiece.shape[row].length; col++) {
                if (currentPiece.shape[row][col] == 0) continue;
                int ny = currentPiece.y + row;
                int nx = currentPiece.x + col;
                if (ny < 0) { endGame(); return; }
                board[ny][nx] = currentPiece.formulaIndex;
            }
        }
        clearLines();
        currentPiece = nextPiece;
        nextPiece    = new Piece(COLS);
        if (!isValid(currentPiece, 0, 0, null)) endGame();
    }

    /**
     * Scans the board from bottom to top, removes any completed rows,
     * shifts remaining rows down, and awards points based on lines cleared.
     */
    private void clearLines() {
        int cleared = 0;
        for (int row = ROWS - 1; row >= 0; row--) {
            boolean full = true;
            for (int col = 0; col < COLS; col++) {
                if (board[row][col] == null) { full = false; break; }
            }
            if (full) {
                for (int r = row; r > 0; r--)
                    board[r] = board[r - 1].clone();
                board[0] = new Integer[COLS];
                cleared++;
                row++;   // re-check same index after shift
            }
        }
        if (cleared > 0) {
            int[] pts   = {0, 100, 300, 500, 800};
            int awarded = pts[Math.min(cleared, 4)] * level;
            score      += awarded;
            lines      += cleared;
            level       = lines / 10 + 1;
            dropInterval = Math.max(DROP_MIN, DROP_START - (level - 1)
* DROP_STEP);
            pops.add(new ScorePop(awarded,
                    Formula.ALL[currentPiece.formulaIndex].color,
                    BX, BY, BOARD_W));
        }
    }

    /**
     * Computes the board row at which the current piece would land if
     * dropped straight down (used to render the ghost piece).
     *
     * @return ghost Y row index
     */
    private int ghostY() {
        int gy = currentPiece.y;
        while (isValid(currentPiece, 0, gy - currentPiece.y + 1, null)) gy++;
        return gy;
    }

    /**
     * Flags the game as over. The timer continues running so the
     * game-over overlay keeps blinking until the player presses R.
     */
    private void endGame() {
        gameOver = true;
    }

    // --------------------------------------------------------
    //  paintComponent - rendering  (brief Step 3)
    // --------------------------------------------------------

    /**
     * Renders the entire game scene using Java 2D.
     * Called by Swing whenever the panel is invalidated via {@code repaint()}.
     *
     * @param g the {@link Graphics} context supplied by Swing
     */
    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g;

        // Enable smooth text and shape rendering
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                            RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                            RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        drawBoardBackground(g2);
        drawGrid(g2);
        drawLockedCells(g2);

        if (!gameOver) {
            drawGhostPiece(g2);
            drawActivePiece(g2);
        }

        drawScorePopups(g2);
        drawSidebar(g2);

        if (gameOver)          drawGameOverOverlay(g2);
        if (paused && !gameOver) drawPausedOverlay(g2);
    }

    // --------------------------------------------------------
    //  Drawing helpers
    // --------------------------------------------------------

    /**
     * Fills the board area with a near-black background colour.
     *
     * @param g2 graphics context
     */
    private void drawBoardBackground(Graphics2D g2) {
        g2.setColor(new Color(5, 5, 8));
        g2.fillRect(BX, BY, BOARD_W, BOARD_H);
    }

    /**
     * Draws subtle internal grid lines and the board border.
     *
     * @param g2 graphics context
     */
    private void drawGrid(Graphics2D g2) {
        g2.setStroke(new BasicStroke(0.5f));
        g2.setColor(new Color(14, 14, 24));
        for (int c = 0; c <= COLS; c++)
            g2.drawLine(BX + c * CELL, BY, BX + c * CELL, BY + BOARD_H);
        for (int r = 0; r <= ROWS; r++)
            g2.drawLine(BX, BY + r * CELL, BX + BOARD_W, BY + r * CELL);
        // Visible board border
        g2.setStroke(new BasicStroke(2f));
        g2.setColor(new Color(50, 50, 75));
        g2.drawRect(BX, BY, BOARD_W, BOARD_H);
    }

    /**
     * Draws all cells that have been locked into the board grid.
     *
     * @param g2 graphics context
     */
    private void drawLockedCells(Graphics2D g2) {
        for (int row = 0; row < ROWS; row++)
            for (int col = 0; col < COLS; col++)
                if (board[row][col] != null)
                    drawCell(g2, board[row][col],
                             BX + col * CELL, BY + row * CELL, CELL);
    }

    /**
     * Draws a faint outline at the position where the active piece would
     * land if dropped straight down (drop preview / ghost piece).
     *
     * @param g2 graphics context
     */
    private void drawGhostPiece(Graphics2D g2) {
        int gy = ghostY();
        if (gy == currentPiece.y) return;
        Formula f = Formula.ALL[currentPiece.formulaIndex];
        g2.setStroke(new BasicStroke(1f));
        for (int row = 0; row < currentPiece.shape.length; row++)
            for (int col = 0; col < currentPiece.shape[row].length; col++)
                if (currentPiece.shape[row][col] != 0) {
                    g2.setColor(new Color(
                            f.color.getRed(), f.color.getGreen(),
                            f.color.getBlue(), 45));
                    g2.drawRect(
                            BX + (currentPiece.x + col) * CELL + 2,
                            BY + (gy + row) * CELL + 2,
                            CELL - 4, CELL - 4);
                }
    }

    /**
     * Draws the currently active (falling) piece at its board position.
     *
     * @param g2 graphics context
     */
    private void drawActivePiece(Graphics2D g2) {
        for (int row = 0; row < currentPiece.shape.length; row++)
            for (int col = 0; col < currentPiece.shape[row].length; col++)
                if (currentPiece.shape[row][col] != 0)
                    drawCell(g2, currentPiece.formulaIndex,
                             BX + (currentPiece.x + col) * CELL,
                             BY + (currentPiece.y + row) * CELL, CELL);
    }

    /**
     * Draws a single board cell at the given pixel coordinates with a
     * tinted background, coloured border, and centred formula label.
     *
     * @param g2 graphics context
     * @param fi formula index into {@link Formula#ALL}
     * @param px pixel X of the cell top-left corner
     * @param py pixel Y of the cell top-left corner
     * @param sz cell size in pixels
     */
    private void drawCell(Graphics2D g2, int fi, int px, int py, int sz) {
        Formula f = Formula.ALL[fi];

        // Tinted background
        g2.setColor(f.bgColor);
        g2.fillRect(px + 1, py + 1, sz - 2, sz - 2);

        // Coloured border
        g2.setStroke(new BasicStroke(1.5f));
        g2.setColor(new Color(f.color.getRed(), f.color.getGreen(),
                              f.color.getBlue(), 210));
        g2.drawRect(px + 2, py + 2, sz - 4, sz - 4);

        // Formula label centred in the cell
        int fontSize = Math.max(8, (int)(sz * 0.38));
        g2.setFont(formulaFont.deriveFont(Font.BOLD, (float) fontSize));
        g2.setColor(f.color);
        FontMetrics fm = g2.getFontMetrics();
        int tx = px + (sz - fm.stringWidth(f.label)) / 2;
        int ty = py + (sz + fm.getAscent() - fm.getDescent()) / 2;
        g2.drawString(f.label, tx, ty);
    }

    /**
     * Draws all active floating score popups with a fade-out effect.
     *
     * @param g2 graphics context
     */
    private void drawScorePopups(Graphics2D g2) {
        g2.setFont(titleFont);
        for (ScorePop p : pops) {
            int alpha = Math.max(0, (int)(255f * p.life / p.maxLife));
            g2.setColor(new Color(p.color.getRed(), p.color.getGreen(),
                                  p.color.getBlue(), alpha));
            g2.drawString(p.text, p.x, p.y);
        }
    }

    // --------------------------------------------------------
    //  Sidebar
    // --------------------------------------------------------

    /**
     * Draws the entire right-hand sidebar: score, level, lines panels,
     * next-piece preview, formula legend, controls hint, and live clock.
     *
     * @param g2 graphics context
     */
    private void drawSidebar(Graphics2D g2) {
        int sx = BX + BOARD_W + 18;
        int sy = BY;
        int pw = SIDE_W - 10;

        sy = drawValuePanel(g2, sx, sy, pw, "SCORE",
                String.valueOf(score), Color.WHITE);
        sy += 8;
        sy = drawValuePanel(g2, sx, sy, pw, "LEVEL",
                String.valueOf(level), new Color(255, 204, 68));
        sy += 8;
        sy = drawValuePanel(g2, sx, sy, pw, "LINES",
                String.valueOf(lines), new Color(68, 170, 255));
        sy += 12;

        // Next-piece preview box
        sideLabel(g2, sx, sy, "NEXT");
        sy += 15;
        int previewSz = pw;
        g2.setColor(new Color(5, 5, 8));
        g2.fillRect(sx, sy, previewSz, previewSz);
        g2.setStroke(new BasicStroke(1f));
        g2.setColor(new Color(40, 40, 60));
        g2.drawRect(sx, sy, previewSz, previewSz);
        drawNextPreview(g2, sx, sy, previewSz);
        sy += previewSz + 14;

        // Formula colour legend
        sideLabel(g2, sx, sy, "FORMULAS");
        sy += 15;
        for (Formula f : Formula.ALL) {
            g2.setColor(f.color);
            g2.fillRoundRect(sx, sy, 10, 10, 3, 3);
            g2.setFont(uiFont);
            g2.setColor(new Color(170, 170, 195));
            g2.drawString(f.label, sx + 14, sy + 10);
            sy += 16;
        }
        sy += 8;

        // Controls hint
        sideLabel(g2, sx, sy, "CONTROLS");
        sy += 15;
        String[] ctrl = {
            "\u2190\u2192  move",
            "\u2191   rotate",
            "\u2193   soft drop",
            "SPC  hard drop",
            "P    pause",
            "ESC  exit"
        };
        g2.setFont(uiFont);
        for (String c : ctrl) {
            g2.setColor(new Color(75, 75, 100));
            g2.drawString(c, sx, sy);
            sy += 14;
        }

        // Live date / time  (brief hint 3)
        sy += 14;
        sideLabel(g2, sx, sy, "DATE / TIME");
        sy += 15;
        g2.setFont(uiFont);
        g2.setColor(new Color(100, 100, 130));
        g2.drawString(DATE_FMT.format(new Date()), sx, sy);
    }

    /**
     * Draws a labelled dark panel showing a single HUD value in the sidebar.
     *
     * @param g2    graphics context
     * @param x     left edge in pixels
     * @param y     top edge in pixels
     * @param w     panel width in pixels
     * @param label small muted label text
     * @param value value string to display prominently
     * @param color colour of the value text
     * @return the Y coordinate immediately below this panel
     */
    private int drawValuePanel(Graphics2D g2, int x, int y, int w,
                               String label, String value, Color color) {
        int h = 46;
        g2.setColor(new Color(13, 13, 24));
        g2.fillRoundRect(x, y, w, h, 7, 7);
        g2.setStroke(new BasicStroke(1f));
        g2.setColor(new Color(38, 38, 58));
        g2.drawRoundRect(x, y, w, h, 7, 7);
        g2.setFont(uiFont);
        g2.setColor(new Color(75, 75, 100));
        g2.drawString(label, x + 8, y + 15);
        g2.setFont(titleFont.deriveFont(Font.BOLD, 19f));
        g2.setColor(color);
        g2.drawString(value, x + 8, y + 38);
        return y + h;
    }

    /**
     * Draws a small muted section label in the sidebar.
     *
     * @param g2   graphics context
     * @param x    left edge in pixels
     * @param y    baseline Y in pixels
     * @param text label text to draw
     */
    private void sideLabel(Graphics2D g2, int x, int y, String text) {
        g2.setFont(uiFont);
        g2.setColor(new Color(75, 75, 100));
        g2.drawString(text, x, y);
    }

    /**
     * Draws the next tetromino piece centred inside the preview box.
     *
     * @param g2      graphics context
     * @param bx      pixel X of the preview box left edge
     * @param by      pixel Y of the preview box top edge
     * @param boxSize size (width and height) of the square preview box
     */
    private void drawNextPreview(Graphics2D g2, int bx, int by, int boxSize) {
        if (nextPiece == null) return;
        int cellSz = 23;
        int cols   = nextPiece.shape[0].length;
        int rows   = nextPiece.shape.length;
        int ox     = bx + (boxSize - cols * cellSz) / 2;
        int oy     = by + (boxSize - rows * cellSz) / 2;
        for (int row = 0; row < rows; row++)
            for (int col = 0; col < cols; col++)
                if (nextPiece.shape[row][col] != 0)
                    drawCell(g2, nextPiece.formulaIndex,
                             ox + col * cellSz, oy + row * cellSz, cellSz);
    }

    // --------------------------------------------------------
    //  Overlays
    // --------------------------------------------------------

    /**
     * Draws a semi-transparent game-over overlay showing the final score
     * and a blinking "press R to retry" prompt.
     *
     * @param g2 graphics context
     */
    private void drawGameOverOverlay(Graphics2D g2) {
        // Darken the board
        g2.setColor(new Color(3, 3, 7, 215));
        g2.fillRect(BX, BY, BOARD_W, BOARD_H);

        int cx = BX + BOARD_W / 2;
        int cy = BY + BOARD_H / 2;

        // "GAME OVER" heading
        g2.setFont(overlayFont);
        g2.setColor(new Color(255, 68, 102));
        String go = "GAME OVER";
        g2.drawString(go, cx - g2.getFontMetrics().stringWidth(go) /
2, cy - 55);

        // Final score value
        g2.setFont(overlayFont.deriveFont(Font.BOLD, 30f));
        g2.setColor(Color.WHITE);
        String sc = String.valueOf(score);
        g2.drawString(sc, cx - g2.getFontMetrics().stringWidth(sc) /
2, cy - 14);

        // Subtitle
        g2.setFont(uiFont);
        g2.setColor(new Color(130, 130, 155));
        String sub = "The universe ran out of space.";
        g2.drawString(sub, cx - g2.getFontMetrics().stringWidth(sub) /
2, cy + 14);

        // Blinking retry prompt (~600 ms blink period)
        if ((System.currentTimeMillis() / 600) % 2 == 0) {
            g2.setFont(titleFont);
            g2.setColor(new Color(255, 204, 68));
            String retry = "PRESS  R  TO  TRY  AGAIN";
            g2.drawString(retry,
                    cx - g2.getFontMetrics().stringWidth(retry) / 2, cy + 46);
        }
    }

    /**
     * Draws a semi-transparent PAUSED overlay while the game is paused.
     *
     * @param g2 graphics context
     */
    private void drawPausedOverlay(Graphics2D g2) {
        g2.setColor(new Color(3, 3, 7, 180));
        g2.fillRect(BX, BY, BOARD_W, BOARD_H);
        int cx = BX + BOARD_W / 2;
        int cy = BY + BOARD_H / 2;
        g2.setFont(overlayFont);
        g2.setColor(new Color(68, 170, 255));
        String txt = "PAUSED";
        g2.drawString(txt, cx - g2.getFontMetrics().stringWidth(txt) / 2, cy);
        g2.setFont(uiFont);
        g2.setColor(new Color(130, 130, 155));
        String sub = "press P to resume";
        g2.drawString(sub, cx - g2.getFontMetrics().stringWidth(sub) /
2, cy + 22);
    }

    // --------------------------------------------------------
    //  KeyListener  (brief hint 7)
    // --------------------------------------------------------

    /**
     * Handles in-game keyboard input: movement, rotation, hard drop,
     * pause toggle, and restart after game over.
     *
     * @param e the key event
     */
    @Override
    public void keyPressed(KeyEvent e) {
        int key = e.getKeyCode();

        // Restart after game over
        if (key == KeyEvent.VK_R && gameOver) { startGame(); return; }

        // Pause toggle
        if (key == KeyEvent.VK_P) { paused = !paused; repaint(); return; }

        if (gameOver || paused) return;

        switch (key) {
            case KeyEvent.VK_LEFT:
                if (isValid(currentPiece, -1, 0, null)) currentPiece.x--;
                break;
            case KeyEvent.VK_RIGHT:
                if (isValid(currentPiece,  1, 0, null)) currentPiece.x++;
                break;
            case KeyEvent.VK_DOWN:
                if (isValid(currentPiece, 0, 1, null)) {
                    currentPiece.y++;
                    score++;
                    dropAccumulator = 0;
                }
                break;
            case KeyEvent.VK_UP:
                int[][] rot = currentPiece.rotated();
                if (isValid(currentPiece, 0, 0, rot)) currentPiece.shape = rot;
                break;
            case KeyEvent.VK_SPACE:
                int dropped = 0;
                while (isValid(currentPiece, 0, 1, null)) {
                    currentPiece.y++;
                    dropped++;
                }
                int bonus = dropped * 2;
                score += bonus;
                if (bonus > 0)
                    pops.add(new ScorePop(bonus,
                            Formula.ALL[currentPiece.formulaIndex].color,
                            BX, BY, BOARD_W));
                lockPiece();
                dropAccumulator = 0;
                break;
        }
        repaint();
    }

    /** Not used - required by the {@link KeyListener} interface. */
    @Override public void keyReleased(KeyEvent e) {}

    /** Not used - required by the {@link KeyListener} interface. */
    @Override public void keyTyped(KeyEvent e) {}
}