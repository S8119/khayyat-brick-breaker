package khayyat.brickbreaker;

import org.neuroph.core.NeuralNetwork;

/**
 * Plays one headless game with a Neuroph network and returns its fitness.
 * Fitness is bricks broken times 100, plus paddle hits times 10.
 * The rally stops after five paddle hits in a row that break no brick,
 * or when the ball is lost.
 */
public final class PlayScorer {

    static final int EMPTY_PADDLE_LIMIT = 5;
    static final int BRICK_REWARD = 100;
    static final int PADDLE_REWARD = 10;
    /**
     * Clearing the wall starts the next level immediately. A network that
     * keeps hitting bricks would play forever, so scoring stops after this
     * many frames.
     */
    private static final int FRAME_LIMIT = 4000;

    /**
     * The six numbers shown to the network on one frame: ball x, ball y,
     * paddle x, paddle y, vx, and vy. The same array is filled again each
     * frame instead of allocating a new one.
     */
    private final double[] sight = new double[6];

    /**
     * Plays until the ball drops, the empty-paddle limit is reached, or the
     * frame cap is hit. {@code seed} chooses the serve, so the same seed
     * always starts from the same places.
     */
    public double play(NeuralNetwork<?> network, long seed) {
        GameWorld world = new GameWorld(seed);
        Rally rally = new Rally();
        int lives = world.lives();
        for (int frame = 0; frame < FRAME_LIMIT; frame++) {
            if (world.phase() != GamePhase.PLAYING) {
                break;
            }
            fillSight(world);
            network.setInput(sight);
            network.calculate();
            world.act(direction(network.getOutput()));
            // Remember the totals, then see what this frame added.
            int bricks = world.bricksBroken();
            int paddles = world.paddleHits();
            world.step();
            rally.record(world.bricksBroken() - bricks, world.paddleHits() - paddles);
            // A lost life serves again inside the world. Stop before that serve.
            if (rally.isOver() || world.lives() < lives) {
                break;
            }
        }
        return score(world.bricksBroken(), world.paddleHits());
    }

    static double score(int bricks, int paddleHits) {
        return bricks * (double) BRICK_REWARD + paddleHits * (double) PADDLE_REWARD;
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
    }
}
