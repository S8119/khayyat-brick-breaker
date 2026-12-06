package khayyat.brickbreaker;

import org.neuroph.core.NeuralNetwork;

/**
 * Plays one headless game with a Neuroph network and returns its score.
 * The score is bricks broken times 100, plus paddle hits times 10.
 * Nothing else is added. A higher score is a better player.
 * The game stops after five paddle hits in a row that break no brick,
 * when all lives are gone, or after {@link #FRAME_LIMIT} frames.
 * One miss is not the end while lives remain: the next serve starts at once,
 * and the empty-hit count starts over.
 */
public final class PlayScorer {

    static final int EMPTY_PADDLE_LIMIT = 5;
    static final int BRICK_REWARD = 100;
    static final int PADDLE_REWARD = 10;
    /**
     * A game normally ends when all lives are gone, or after five paddle
     * hits in a row that break no brick. This limit is only a backstop, so
     * a player who never misses cannot keep the game running forever.
     * It is long enough for a rally to finish on its own.
     */
    private static final int FRAME_LIMIT = 16000;

    /**
     * How many numbers the network sees each frame: ball x, ball y, paddle x,
     * paddle y, vx, and vy.
     */
    static final int INPUTS = 6;

    /**
     * Those six numbers, reused every frame instead of allocating a new array.
     * Positions are fractions of the court. Speeds are fractions of the
     * ball's top speed.
     */
    private final double[] sight = new double[INPUTS];

    /**
     * Plays until the empty-paddle limit is reached, all lives are gone, or
     * the frame cap is hit. {@code seed} chooses the serves, so the same
     * seed always starts from the same places. One miss is not the end:
     * the game still has lives left, and each new serve starts the count
     * of empty paddle hits over.
     */
    public double play(NeuralNetwork<?> network, long seed) {
        GameWorld world = new GameWorld(seed);
        Rally rally = new Rally();
        for (int frame = 0; frame < FRAME_LIMIT; frame++) {
            if (world.phase() != GamePhase.PLAYING) {
                break;
            }
            world.act(decide(network, world));
            // Remember the totals, then see what this frame added.
            int bricks = world.bricksBroken();
            int paddles = world.paddleHits();
            int lives = world.lives();
            world.step();
            rally.record(world.bricksBroken() - bricks, world.paddleHits() - paddles);
            if (world.lives() < lives) {
                rally.reset();
            }
            if (rally.isOver()) {
                break;
            }
        }
        return score(world.bricksBroken(), world.paddleHits());
    }

    /** Bricks are worth 100 each. Paddle hits are worth 10 each. */
    static double score(int bricks, int paddleHits) {
        return bricks * (double) BRICK_REWARD + paddleHits * (double) PADDLE_REWARD;
    }

    /**
     * Looks at the court and returns the move for this frame.
     * Negative is left, positive is right, and zero stays.
     * The window uses this for the trained player. Training uses it too,
     * so both see the court the same way.
     */
    public int decide(NeuralNetwork<?> network, GameWorld world) {
        fillSight(world);
        network.setInput(sight);
        network.calculate();
        return direction(network.getOutput());
    }

    /**
     * Output 0 moves left, output 1 moves right, and output 2 stays.
     * The largest output wins. A tie keeps the earlier output.
     */
    static int direction(double[] output) {
        int best = 0;
        for (int index = 1; index < output.length; index++) {
            if (output[index] > output[best]) {
                best = index;
            }
        }
        if (best == 0) {
            return -1;
        }
        if (best == 1) {
            return 1;
        }
        return 0;
    }

    /** Writes the current ball and paddle into {@link #sight}, scaled near -1 to 1. */
    private void fillSight(GameWorld world) {
        Ball ball = world.ball();
        Paddle paddle = world.paddle();
        sight[0] = ball.centerHorizontal() / Board.WIDTH;
        sight[1] = ball.centerVertical() / Board.HEIGHT;
        sight[2] = paddle.centerHorizontal() / Board.WIDTH;
        sight[3] = (paddle.top() + paddle.height() / 2.0) / Board.HEIGHT;
        sight[4] = ball.horizontalSpeed() / GameWorld.MAX_BALL_SPEED;
        sight[5] = ball.verticalSpeed() / GameWorld.MAX_BALL_SPEED;
    }

    /**
     * Tracks paddle hits that come back with no brick broken since the last hit.
     * Five of those in a row ends the rally.
     */
    static final class Rally {

        /** Paddle hits in a row with no brick broken between them. */
        private int emptyStreak;
        /** True after a brick breaks, until the ball next hits the paddle. */
        private boolean brickSincePaddle;

        /**
         * {@code newBricks} and {@code newPaddles} are how many of each this
         * frame added. A brick clears the streak. A paddle hit counts only
         * when no brick has broken since the previous paddle hit.
         */
        void record(int newBricks, int newPaddles) {
            if (newBricks > 0) {
                brickSincePaddle = true;
                emptyStreak = 0;
            }
            if (newPaddles > 0) {
                if (newBricks == 0 && !brickSincePaddle) {
                    emptyStreak += newPaddles;
                } else {
                    emptyStreak = 0;
                }
                brickSincePaddle = false;
            }
        }

        boolean isOver() {
            return emptyStreak >= EMPTY_PADDLE_LIMIT;
        }

        /** A new serve starts the empty-hit count over. */
        void reset() {
            emptyStreak = 0;
            brickSincePaddle = false;
        }
    }
}
