package khayyat.brickbreaker;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Rules of one game. Nothing in this class draws or opens a window, so a
 * training loop can call {@link #act(int)} and {@link #step()} as fast as it
 * can run. {@link GamePanel} is only the human view of the same rules.
 */
public final class GameWorld {

    public static final int STARTING_LIVES = 3;
    /** Pixels the paddle moves when {@link #act(int)} is told to go left or right. */
    public static final int PADDLE_STEP = 9;

    // The first level has FIRST_ROWS rows. Each later level adds one, until
    // the wall is MAX_ROWS tall. BRICK_TOP leaves room for the score line.
    private static final int COLUMNS = 10;
    /** Share of the grid that holds a brick. The rest of the cells stay empty. */
    private static final int FILLED_PERCENT = 60;
    private static final int FIRST_ROWS = 4;
    private static final int MAX_ROWS = 8;
    private static final int MARGIN = 20;
    private static final int GAP = 4;
    private static final int BRICK_HEIGHT = 18;
    private static final int BRICK_TOP = 68;
    private static final int BASE_PADDLE_WIDTH = 124;
    private static final int PADDLE_HEIGHT = 14;
    private static final int BALL_DIAMETER = 14;
    private static final double BASE_SPEED = 4.0;
    /**
     * Fastest the ball can move, in pixels per frame. The paddle is 14 pixels
     * tall and a brick is 18, so one frame cannot jump over them. The network
     * is shown vx and vy divided by this, so full speed comes out as 1 or -1.
     */
    public static final double MAX_BALL_SPEED = 8.0;

    private final Ball ball = new Ball(BALL_DIAMETER);
    private final Paddle paddle = new Paddle(BASE_PADDLE_WIDTH, PADDLE_HEIGHT);
    private final List<Brick> bricks = new ArrayList<>();
    private final Random random;
    /** Picks which cells hold a brick. The count is always {@link #FILLED_PERCENT}. */
    private final Random wallRandom;

    private GamePhase phase = GamePhase.PLAYING;
    private int score;
    private int lives = STARTING_LIVES;
    private int level = 1;
    private int bricksBroken;
    private int paddleHits;

    /** A new game with an unpredictable serve. The ball is already moving. */
    public GameWorld() {
        this(new Random());
    }

    /**
     * A new game whose serves and walls come from {@code seed}. The same seed
     * repeats the same opening, which makes a training run reproducible.
     */
    public GameWorld(long seed) {
        this(new Random(seed));
    }

    /**
     * A new game that draws each serve from {@code random}. The ball is
     * launched before this returns, so there is no title screen and no wait.
     */
    public GameWorld(Random random) {
        this.random = random;
        // One draw starts the wall's own sequence. The serve still takes
        // the next draws for the paddle and the ball.
        this.wallRandom = new Random(random.nextLong());
        start();
    }

    /** Starts a new game at level 1 and launches the ball immediately. */
    public void start() {
        score = 0;
        lives = STARTING_LIVES;
        level = 1;
        bricksBroken = 0;
        paddleHits = 0;
        beginLevel();
    }

    /**
     * Moves the paddle for one frame. Negative goes left, positive goes right,
     * and zero stays put. Call {@link #step()} after this to advance the ball.
     */
    public void act(int direction) {
        if (direction < 0) {
            movePaddleBy(-PADDLE_STEP);
        } else if (direction > 0) {
            movePaddleBy(PADDLE_STEP);
        }
    }

    public void togglePause() {
        if (phase == GamePhase.PLAYING) {
            phase = GamePhase.PAUSED;
        } else if (phase == GamePhase.PAUSED) {
            phase = GamePhase.PLAYING;
        }
    }

    public void movePaddleBy(int amount) {
        if (!acceptsInput()) {
            return;
        }
        paddle.moveBy(amount);
    }

    public void placePaddle(int center) {
        if (!acceptsInput()) {
            return;
        }
        paddle.centerOn(center);
    }

    /**
     * Moves the ball one frame. Losing a life or clearing the wall starts the
     * next round before this returns, with the ball already launched.
     */
    public void step() {
        if (phase != GamePhase.PLAYING) {
            return;
        }
        ball.move();
        bounceOffWalls();
        // A ball that has already fallen should not bounce off the paddle.
        if (ball.bottom() >= Board.HEIGHT) {
            loseLife();
            return;
        }
        bounceOffPaddle();
        breakBricks();
        if (wallCleared()) {
            level++;
            beginLevel();
        }
    }

    public Ball ball() {
        return ball;
    }

    public Paddle paddle() {
        return paddle;
    }

    public List<Brick> bricks() {
        return bricks;
    }

    public int score() {
        return score;
    }

    /** Bricks destroyed since {@link #start()}, including later levels. */
    public int bricksBroken() {
        return bricksBroken;
    }

    /** Paddle bounces since {@link #start()}. */
    public int paddleHits() {
        return paddleHits;
    }

    public int lives() {
        return lives;
    }

    public int level() {
        return level;
    }

    public GamePhase phase() {
        return phase;
    }

    /** Builds this level's wall and serves at once. */
    private void beginLevel() {
        paddle.resize(paddleWidthForLevel());
        buildBricks();
        serve();
    }

    /**
     * Parks the paddle at a random spot and the ball at a random spot on top
     * of it, then launches. Where the ball sits chooses the angle: left of
     * center travels up and left, and right of center travels up and right.
     */
    private void serve() {
        int travel = Board.WIDTH - paddle.width();
        paddle.centerOn(random.nextInt(travel + 1) + paddle.width() / 2);
        double along = paddle.width() - ball.diameter();
        double ballLeft = paddle.left() + random.nextDouble() * along;
        ball.placeAt(ballLeft, paddle.top() - ball.diameter());
        double half = paddle.width() / 2.0;
        double offset = (ball.centerHorizontal() - paddle.centerHorizontal()) / half;
        if (offset < -1) {
            offset = -1;
        } else if (offset > 1) {
            offset = 1;
        }
        double speed = speedForLevel();
        double angle = offset * Math.toRadians(55);
        ball.setSpeed(speed * Math.sin(angle), -speed * Math.cos(angle));
        phase = GamePhase.PLAYING;
    }

    /**
     * Builds a new wall. The grid has the usual columns, and later levels
     * add a row. Sixty percent of those cells are filled, and the chosen
     * cells change every time, so each game puts the same share of bricks
     * in different places.
     */
    private void buildBricks() {
        bricks.clear();
        int rows = Math.min(MAX_ROWS, FIRST_ROWS + level - 1);
        int brickWidth = (Board.WIDTH - MARGIN * 2 - GAP * (COLUMNS - 1)) / COLUMNS;
        int slots = rows * COLUMNS;
        int count = slots * FILLED_PERCENT / 100;
        List<Integer> cells = new ArrayList<>();
        for (int cell = 0; cell < slots; cell++) {
            cells.add(cell);
        }
        Collections.shuffle(cells, wallRandom);
        for (int index = 0; index < count; index++) {
            int cell = cells.get(index);
            int row = cell / COLUMNS;
            int column = cell % COLUMNS;
            // The top row is worth the most. Each row below is worth 10 less.
            int points = (rows - row) * 10;
            int left = MARGIN + column * (brickWidth + GAP);
            int top = BRICK_TOP + row * (BRICK_HEIGHT + GAP);
            bricks.add(new Brick(left, top, brickWidth, BRICK_HEIGHT, points, row));
        }
    }

    private void loseLife() {
        lives--;
        // Another life means another serve right away, on the same wall.
        if (lives > 0) {
            serve();
            return;
        }
        phase = GamePhase.GAME_OVER;
    }

    private void bounceOffWalls() {
        // Only reverse while the ball is still heading into the wall. Sitting
        // on the edge and moving away must not flip the speed again.
        if (ball.left() <= 0 && ball.horizontalSpeed() < 0) {
            ball.placeAt(0, ball.top());
            ball.reverseHorizontal();
        } else if (ball.right() >= Board.WIDTH && ball.horizontalSpeed() > 0) {
            ball.placeAt(Board.WIDTH - ball.diameter(), ball.top());
            ball.reverseHorizontal();
        }
        if (ball.top() <= 0 && ball.verticalSpeed() < 0) {
            ball.placeAt(ball.left(), 0);
            ball.reverseVertical();
        }
    }

    private void bounceOffPaddle() {
        // A ball already traveling up would stick and bounce on every frame.
        if (ball.verticalSpeed() <= 0) {
            return;
        }
        if (!ball.bounds().intersects(paddle.bounds())) {
            return;
        }
        double half = paddle.width() / 2.0;
        double offset = (ball.centerHorizontal() - paddle.centerHorizontal()) / half;
        if (offset < -1) {
            offset = -1;
        } else if (offset > 1) {
            offset = 1;
        }
        // A center hit goes straight up. An edge hit aims outward, up to 55 degrees.
        double speed = Math.hypot(ball.horizontalSpeed(), ball.verticalSpeed());
        double angle = offset * Math.toRadians(55);
        ball.setSpeed(speed * Math.sin(angle), -speed * Math.cos(angle));
        paddleHits++;
        // Lift the ball clear of the paddle so the next frame does not hit again.
        ball.placeAt(ball.left(), paddle.top() - ball.diameter());
    }

    private void breakBricks() {
        // Several bricks can overlap the ball in one frame. Reverse each axis
        // at most once, or two hits on the same axis would cancel out.
        boolean reverseHorizontal = false;
        boolean reverseVertical = false;
        for (Brick brick : bricks) {
            if (brick.isBroken() || !ball.bounds().intersects(brick.bounds())) {
                continue;
            }
            brick.destroy();
            bricksBroken++;
            score += brick.points();
            if (struckOnTheSide(brick)) {
                reverseHorizontal = true;
            } else {
                reverseVertical = true;
            }
        }
        if (reverseHorizontal) {
            ball.reverseHorizontal();
        }
        if (reverseVertical) {
            ball.reverseVertical();
        }
    }

    /**
     * The shallower overlap is the face the ball crossed. A side hit bounces
     * horizontally, and a top or bottom hit bounces vertically.
     */
    private boolean struckOnTheSide(Brick brick) {
        double horizontalOverlap = (ball.diameter() + brick.width()) / 2.0
                - Math.abs(ball.centerHorizontal() - brick.centerHorizontal());
        double verticalOverlap = (ball.diameter() + brick.height()) / 2.0
                - Math.abs(ball.centerVertical() - brick.centerVertical());
        return horizontalOverlap < verticalOverlap;
    }

    private boolean wallCleared() {
        for (Brick brick : bricks) {
            if (!brick.isBroken()) {
                return false;
            }
        }
        return true;
    }

    /** Pause and game over ignore the paddle, so a frozen ball cannot be dodged. */
    private boolean acceptsInput() {
        return phase == GamePhase.PLAYING;
    }

    /** Eight pixels narrower each level, but never thinner than 76. */
    private int paddleWidthForLevel() {
        return Math.max(76, BASE_PADDLE_WIDTH - (level - 1) * 8);
    }

    /** Half a pixel faster each level, capped so the ball cannot tunnel. */
    private double speedForLevel() {
        return Math.min(MAX_BALL_SPEED, BASE_SPEED + (level - 1) * 0.5);
    }
}
