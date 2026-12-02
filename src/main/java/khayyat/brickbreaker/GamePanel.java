package khayyat.brickbreaker;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import javax.swing.AbstractAction;
import javax.swing.JPanel;
import javax.swing.KeyStroke;
import javax.swing.Timer;

/**
 * The court: draws the world and turns the keyboard and mouse into paddle movement.
 */
public final class GamePanel extends JPanel {

    /** About 60 frames per second. */
    private static final int FRAME_DELAY_MILLIS = 16;
    /** Pixels the paddle moves on each frame while a direction key is held. */
    private static final int PADDLE_SPEED = 9;

    private static final Color BACKGROUND = new Color(15, 23, 42);
    private static final Color INK = new Color(226, 232, 240);
    private static final Color ACCENT = new Color(125, 211, 252);
    private static final Color PADDLE = new Color(14, 165, 233);
    private static final Color PADDLE_EDGE = new Color(186, 230, 253);
    private static final Color BALL = new Color(248, 250, 252);
    private static final Color BALL_GLOW = new Color(125, 211, 252, 90);
    private static final Color LIFE = new Color(251, 113, 133);
    private static final Color LINE = new Color(51, 65, 85);
    private static final Color SHADE = new Color(2, 6, 23, 170);
    private static final Color HIGHLIGHT = new Color(255, 255, 255, 80);
    /** Top row first. Later rows reuse these colors. */
    private static final Color[] ROW_COLORS = {
        new Color(244, 63, 94),
        new Color(249, 115, 22),
        new Color(250, 204, 21),
        new Color(34, 197, 94),
        new Color(45, 212, 191),
        new Color(56, 189, 248),
        new Color(129, 140, 248),
        new Color(232, 121, 249),
    };

    private final GameWorld world = new GameWorld();
    private final Timer timer;
    private final Font statusFont = new Font(Font.SANS_SERIF, Font.BOLD, 16);
    private final Font titleFont = new Font(Font.SANS_SERIF, Font.BOLD, 48);
    private final Font hintFont = new Font(Font.SANS_SERIF, Font.PLAIN, 20);

    // Swing repeats a key while it is held. Movement reads these flags once
    // per frame instead of once per repeated key event.
    private boolean leftArrow;
    private boolean rightArrow;
    private boolean leftLetter;
    private boolean rightLetter;
    /** True from press until release, so a held key cannot fire the action twice. */
    private boolean spaceHeld;
    private boolean pauseHeld;
    private boolean restartHeld;

    public GamePanel() {
        setPreferredSize(new Dimension(Board.WIDTH, Board.HEIGHT));
        setBackground(BACKGROUND);
        setFocusable(true);
        // Arrow keys would otherwise move keyboard focus out of the panel.
        setFocusTraversalKeysEnabled(false);
        bindKeys();
        listenToPointer();
        // The timer runs on the Swing thread, same as painting and input.
        timer = new Timer(FRAME_DELAY_MILLIS, event -> tick());
        timer.start();
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        // Draw on a copy so smoothing the edges does not change the settings
        // Swing uses for the rest of the window.
        Graphics2D canvas = (Graphics2D) graphics.create();
        // Blend the edge pixels so circles and diagonals look smooth, not stair-stepped.
        canvas.setRenderingHint(
                RenderingHints.KEY_ANTIALIASING,
                RenderingHints.VALUE_ANTIALIAS_ON);
        canvas.setRenderingHint(
                RenderingHints.KEY_TEXT_ANTIALIASING,
                RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        drawCourt(canvas);
        drawBricks(canvas);
        drawPaddle(canvas);
        drawBall(canvas);
        if (world.phase() != GamePhase.READY) {
            drawStatus(canvas);
        }
        // Drawn last so menus and pause cover the court underneath.
        drawOverlay(canvas);
        canvas.dispose();
    }

    private void tick() {
        // Opposite keys cancel, so holding both leaves the paddle where it is.
        int direction = 0;
        if (leftArrow || leftLetter) {
            direction--;
        }
        if (rightArrow || rightLetter) {
            direction++;
        }
        if (direction != 0) {
            world.movePaddleBy(direction * PADDLE_SPEED);
        }
        world.step();
        repaint();
    }

    /** Arrows and A or D are holds. Space, P, and R fire once per press. */
    private void bindKeys() {
        bindHold(KeyEvent.VK_LEFT, true, true);
        bindHold(KeyEvent.VK_A, true, false);
        bindHold(KeyEvent.VK_RIGHT, false, true);
        bindHold(KeyEvent.VK_D, false, false);
        bindTap(KeyEvent.VK_SPACE, this::pressSpace, this::releaseSpace);
        bindTap(KeyEvent.VK_P, this::pressPause, this::releasePause);
        bindTap(KeyEvent.VK_R, this::pressRestart, this::releaseRestart);
    }

    private void bindHold(int keyCode, boolean left, boolean arrow) {
        String side = left ? "left" : "right";
        String kind = arrow ? "arrow" : "letter";
        bind(side + kind + "press", KeyStroke.getKeyStroke(keyCode, 0, false),
                () -> setHeld(left, arrow, true));
        bind(side + kind + "release", KeyStroke.getKeyStroke(keyCode, 0, true),
                () -> setHeld(left, arrow, false));
    }

    private void bindTap(int keyCode, Runnable onPress, Runnable onRelease) {
        String name = "key" + keyCode;
        bind(name + "press", KeyStroke.getKeyStroke(keyCode, 0, false), onPress);
        bind(name + "release", KeyStroke.getKeyStroke(keyCode, 0, true), onRelease);
    }

    private void bind(String name, KeyStroke stroke, Runnable task) {
        // Active whenever this window is focused, even if another child has focus.
        getInputMap(WHEN_IN_FOCUSED_WINDOW).put(stroke, name);
        getActionMap().put(name, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                task.run();
            }
        });
    }

    private void setHeld(boolean left, boolean arrow, boolean held) {
        if (left && arrow) {
            leftArrow = held;
        } else if (left) {
            leftLetter = held;
        } else if (arrow) {
            rightArrow = held;
        } else {
            rightLetter = held;
        }
    }

    private void pressSpace() {
        if (spaceHeld) {
            return;
        }
        spaceHeld = true;
        handlePrimaryAction();
    }

    private void releaseSpace() {
        spaceHeld = false;
    }

    private void pressPause() {
        if (pauseHeld) {
            return;
        }
        pauseHeld = true;
        world.togglePause();
    }

    private void releasePause() {
        pauseHeld = false;
    }

    private void pressRestart() {
        if (restartHeld) {
            return;
        }
        restartHeld = true;
        world.start();
    }

    private void releaseRestart() {
        restartHeld = false;
    }

    private void handlePrimaryAction() {
        GamePhase phase = world.phase();
        if (phase == GamePhase.READY || phase == GamePhase.GAME_OVER) {
            world.start();
        } else if (phase == GamePhase.SERVING) {
            world.launch();
        } else if (phase == GamePhase.LEVEL_CLEARED) {
            world.advanceLevel();
        }
    }

    private void listenToPointer() {
        MouseAdapter pointer = new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent event) {
                requestFocusInWindow();
                // A click does the same thing as space: start, launch, or continue.
                handlePrimaryAction();
            }

            @Override
            public void mouseMoved(MouseEvent event) {
                followPointer(event);
            }

            @Override
            public void mouseDragged(MouseEvent event) {
                followPointer(event);
            }
        };
        addMouseListener(pointer);
        addMouseMotionListener(pointer);
    }

    private void followPointer(MouseEvent event) {
        // A held key wins over the mouse so the two controls do not fight.
        if (leftArrow || rightArrow || leftLetter || rightLetter) {
            return;
        }
        world.placePaddle(event.getX());
    }

    private void drawCourt(Graphics2D graphics) {
        graphics.setColor(LINE);
        graphics.drawLine(20, 52, Board.WIDTH - 20, 52);
    }

    private void drawBricks(Graphics2D graphics) {
        for (Brick brick : world.bricks()) {
            if (brick.isBroken()) {
                continue;
            }
            Color color = ROW_COLORS[brick.row() % ROW_COLORS.length];
            graphics.setColor(color);
            graphics.fillRoundRect(
                    brick.left(), brick.top(), brick.width(), brick.height(), 8, 8);
            graphics.setColor(color.darker());
            graphics.drawRoundRect(
                    brick.left(),
                    brick.top(),
                    brick.width() - 1,
                    brick.height() - 1,
                    8,
                    8);
            // A lighter strip along the top edge makes the brick look raised.
            graphics.setColor(HIGHLIGHT);
            graphics.fillRoundRect(
                    brick.left() + 3,
                    brick.top() + 2,
                    Math.max(0, brick.width() - 6),
                    4,
                    4,
                    4);
        }
    }

    private void drawPaddle(Graphics2D graphics) {
        Paddle paddle = world.paddle();
        graphics.setColor(PADDLE);
        graphics.fillRoundRect(
                paddle.left(), paddle.top(), paddle.width(), paddle.height(), 14, 14);
        graphics.setColor(PADDLE_EDGE);
        graphics.fillRoundRect(paddle.left() + 10, paddle.top() + 3, paddle.width() - 20, 4, 4, 4);
    }

    private void drawBall(Graphics2D graphics) {
        int left = (int) Math.round(world.ball().left());
        int top = (int) Math.round(world.ball().top());
        int diameter = world.ball().diameter();
        graphics.setColor(BALL_GLOW);
        graphics.fillOval(left - 4, top - 4, diameter + 8, diameter + 8);
        graphics.setColor(BALL);
        graphics.fillOval(left, top, diameter, diameter);
    }

    private void drawStatus(Graphics2D graphics) {
        graphics.setFont(statusFont);
        graphics.setColor(INK);
        graphics.drawString("Score  " + world.score(), 20, 34);
        drawCentered(graphics, "Level  " + world.level(), 34);
        drawLives(graphics);
    }

    /** One dot per remaining life, packed against the right edge. */
    private void drawLives(Graphics2D graphics) {
        int lives = world.lives();
        for (int index = 0; index < lives; index++) {
            int left = Board.WIDTH - 22 - (index + 1) * 22;
            graphics.setColor(LIFE);
            graphics.fillOval(left, 20, 14, 14);
        }
    }

    private void drawOverlay(Graphics2D graphics) {
        GamePhase phase = world.phase();
        // Play needs no message. Every other phase says what to do next.
        if (phase == GamePhase.PLAYING) {
            return;
        }
        if (phase == GamePhase.SERVING) {
            graphics.setFont(hintFont);
            graphics.setColor(INK);
            drawCentered(graphics, "Press space to launch", 390);
            return;
        }
        if (phase == GamePhase.READY) {
            drawBanner(
                    graphics,
                    "Brick Breaker",
                    "Clear the wall. Don't drop the ball.",
                    "Mouse, arrows, or A and D move the paddle",
                    "Space launches     P pauses     R restarts",
                    "Press space to start");
            return;
        }
        if (phase == GamePhase.PAUSED) {
            drawBanner(
                    graphics,
                    "Paused",
                    "Score " + world.score() + "     Level " + world.level(),
                    "Press P to resume");
            return;
        }
        if (phase == GamePhase.LEVEL_CLEARED) {
            drawBanner(
                    graphics,
                    "Level clear",
                    "Score " + world.score(),
                    "Press space for level " + (world.level() + 1));
            return;
        }
        if (phase == GamePhase.GAME_OVER) {
            drawBanner(
                    graphics,
                    "Game over",
                    "Score " + world.score(),
                    "Press space to play again");
        }
    }

    private void drawBanner(Graphics2D graphics, String title, String... lines) {
        graphics.setColor(SHADE);
        graphics.fillRect(0, 0, Board.WIDTH, Board.HEIGHT);
        graphics.setFont(titleFont);
        graphics.setColor(ACCENT);
        drawCentered(graphics, title, 230);
        graphics.setFont(hintFont);
        graphics.setColor(INK);
        int baseline = 230;
        for (String line : lines) {
            baseline += 42;
            drawCentered(graphics, line, baseline);
        }
    }

    private void drawCentered(Graphics2D graphics, String text, int baseline) {
        int width = graphics.getFontMetrics().stringWidth(text);
        graphics.drawString(text, (Board.WIDTH - width) / 2, baseline);
    }
}
