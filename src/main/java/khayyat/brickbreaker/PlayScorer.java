package khayyat.brickbreaker;

import org.neuroph.core.NeuralNetwork;

/**
 * Plays one headless game with a Neuroph network and returns its score.
 * The score is bricks broken times 100, plus paddle hits times 10, plus
 * 500 each time the ball breaks the brick the network was told to hit.
 * A higher score is a better player.
 * The game stops after five paddle hits in a row that break no brick,
 * when all lives are gone, or after {@link #FRAME_LIMIT} frames.
 * One miss is not the end while lives remain: the next serve starts at once,
 * and the empty-hit count starts over.
 */
public final class PlayScorer {

    static final int EMPTY_PADDLE_LIMIT = 5;
    static final int BRICK_REWARD = 100;
    static final int PADDLE_REWARD = 10;
    /** Extra points when the ball breaks the brick the network was aiming at. */
    static final int TARGET_REWARD = 500;
    /**
     * A game normally ends when all lives are gone, or after five paddle
     * hits in a row that break no brick. This limit is only a backstop, so
     * a player who never misses cannot keep the game running forever.
     * It is long enough for a rally to finish on its own.
     */
    private static final int FRAME_LIMIT = 16000;

    /**
     * How many numbers the network sees each frame: ball x, ball y, paddle x,
     * paddle y, vx, vy, then the aimed brick's x and y.
     */
    static final int INPUTS = 8;

    /**
     * Those numbers, reused every frame instead of allocating a new array.
     * Positions are fractions of the court. Speeds are fractions of the
     * ball's top speed.
     */
    private final double[] sight = new double[INPUTS];
    /**
     * The brick the window's trained player is aiming at. Each training game
     * uses its own {@link Aim}, so one network's target cannot leak into the
     * next network's game.
     */
    private final Aim windowAim = new Aim();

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
        Aim aim = new Aim();
        int targetHits = 0;
        for (int frame = 0; frame < FRAME_LIMIT; frame++) {
            if (world.phase() != GamePhase.PLAYING) {
                break;
            }
            world.act(decide(network, world, aim));
            // Remember the totals, then see what this frame added.
            int bricks = world.bricksBroken();
            int paddles = world.paddleHits();
            final int lives = world.lives();
            final Brick target = aim.brick();
            world.step();
            // The aimed brick broke on this frame. The usual 100 is already
            // inside the brick count. This adds the extra 500.
            if (target != null && target.isBroken()) {
                targetHits++;
            }
            rally.record(world.bricksBroken() - bricks, world.paddleHits() - paddles);
            if (world.lives() < lives) {
                rally.reset();
            }
            if (rally.isOver()) {
                break;
            }
        }
        return score(world.bricksBroken(), world.paddleHits(), targetHits);
    }

    /**
     * Bricks are worth 100 each. Paddle hits are worth 10 each.
     * Each aimed brick that broke is worth another 500.
     */
    static double score(int bricks, int paddleHits, int targetHits) {
        return bricks * (double) BRICK_REWARD
                + paddleHits * (double) PADDLE_REWARD
                + targetHits * (double) TARGET_REWARD;
    }

    /**
     * Looks at the court and returns the move for this frame.
     * Negative is left, positive is right, and zero stays.
     * The window uses this for the trained player. Training uses it too,
     * so both see the court the same way.
     */
    public int decide(NeuralNetwork<?> network, GameWorld world) {
        return decide(network, world, windowAim);
    }

    private int decide(NeuralNetwork<?> network, GameWorld world, Aim aim) {
        fillSight(world, aim);
        network.setInput(sight);
        network.calculate();
        return direction(network.getOutput());
    }

    /** The brick the window's trained player is aiming at, if it has one yet. */
    public Brick aimBrick() {
        return windowAim.brick();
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

    /**
     * Writes the ball, the paddle, and the aimed brick into {@link #sight}.
     * Positions are fractions of the court. Speeds are fractions of top speed.
     */
    private void fillSight(GameWorld world, Aim aim) {
        Ball ball = world.ball();
        Paddle paddle = world.paddle();
        final Brick target = aim.update(world);
        sight[0] = ball.centerHorizontal() / Board.WIDTH;
        sight[1] = ball.centerVertical() / Board.HEIGHT;
        sight[2] = paddle.centerHorizontal() / Board.WIDTH;
        sight[3] = (paddle.top() + paddle.height() / 2.0) / Board.HEIGHT;
        sight[4] = ball.horizontalSpeed() / GameWorld.MAX_BALL_SPEED;
        sight[5] = ball.verticalSpeed() / GameWorld.MAX_BALL_SPEED;
        // No brick left means the wall just cleared. The next serve has one.
        if (target == null) {
            sight[6] = 0;
            sight[7] = 0;
        } else {
            sight[6] = target.centerHorizontal() / Board.WIDTH;
            sight[7] = target.centerVertical() / Board.HEIGHT;
        }
    }

    /**
     * Counts paddle hits in a row that break no brick.
     * Five of those in a row ends the rally.
     */
    static final class Rally {

        /** How many paddle hits in a row have broken no brick. */
        private int emptyStreak;

        /**
         * {@code newBricks} and {@code newPaddles} are how many of each this
         * frame added. A hit that breaks a brick sets the count to 0. A hit
         * that does not adds one. The hit after a brick starts again at one
         * when that hit breaks no brick.
         */
        void record(int newBricks, int newPaddles) {
            if (newBricks > 0) {
                emptyStreak = 0;
            } else if (newPaddles > 0) {
                emptyStreak += newPaddles;
            }
        }

        boolean isOver() {
            return emptyStreak >= EMPTY_PADDLE_LIMIT;
        }

        /** A new serve starts the empty-hit count over. */
        void reset() {
            emptyStreak = 0;
        }
    }

    /**
     * The one brick the network is trying to hit.
     * It stays until that brick breaks, or until a new game replaces the wall.
     * A fresh choice is the unbroken brick closest to the ball. At a serve the
     * ball sits on the paddle, so the first brick is a low one near the launch.
     * After a hit the ball is beside the brick it broke, so the next choice is
     * a neighbor. That same brick stays while the ball falls, which is when
     * the paddle can still send the ball there.
     */
    static final class Aim {

        /** The brick currently being aimed at. Null before the first look. */
        private Brick target;

        /**
         * Keeps the current brick when it is still standing in this wall.
         * Otherwise picks the unbroken brick closest to the ball.
         */
        Brick update(GameWorld world) {
            if (target != null && !target.isBroken() && world.bricks().contains(target)) {
                return target;
            }
            target = closestToBall(world);
            return target;
        }

        /** The brick from the last {@link #update}, or null before that. */
        Brick brick() {
            return target;
        }

        private static Brick closestToBall(GameWorld world) {
            Ball ball = world.ball();
            Brick best = null;
            double bestDistance = 0;
            for (Brick brick : world.bricks()) {
                if (brick.isBroken()) {
                    continue;
                }
                double across = brick.centerHorizontal() - ball.centerHorizontal();
                double down = brick.centerVertical() - ball.centerVertical();
                // Squared distance. A closer brick has the smaller square,
                // so the square root would not change the choice.
                double distance = across * across + down * down;
                if (best == null || distance < bestDistance) {
                    best = brick;
                    bestDistance = distance;
                }
            }
            return best;
        }
    }
}
