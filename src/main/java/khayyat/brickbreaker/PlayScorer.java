package khayyat.brickbreaker;

import org.neuroph.core.NeuralNetwork;

/**
 * Plays one headless game with a Neuroph network and returns its score.
 * The score is bricks broken times 100, plus paddle hits times 10, plus
 * a growing bonus once four paddle hits in a row have each broken the
 * aimed brick. That fourth hit is 500, the next is 1000, then 1500, and
 * so on. The first three pay nothing extra. A miss starts the count over.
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
    /**
     * Points for the fourth paddle hit in a row that breaks the aimed brick.
     * The next such hit is worth twice this, the one after that three times,
     * and so on. The first three hits in the row pay nothing extra.
     */
    static final int TARGET_REWARD = 500;
    /** How many aimed hits in a row are required before {@link #TARGET_REWARD} is paid. */
    static final int TARGET_BONUS_AFTER = 4;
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
        TargetStreak targets = new TargetStreak();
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
            int newBricks = world.bricksBroken() - bricks;
            int newPaddles = world.paddleHits() - paddles;
            // The usual 100 for this brick is already inside the brick count.
            targets.record(target != null && target.isBroken(), newPaddles);
            rally.record(newBricks, newPaddles);
            if (world.lives() < lives) {
                rally.reset();
                targets.reset();
            }
            if (rally.isOver()) {
                break;
            }
        }
        return score(world.bricksBroken(), world.paddleHits(), targets.bonus());
    }

    /**
     * Bricks are worth 100 each. Paddle hits are worth 10 each.
     * {@code targetBonus} is the extra for aimed bricks, already counted
     * so that a longer run of them is worth more.
     */
    static double score(int bricks, int paddleHits, int targetBonus) {
        return bricks * (double) BRICK_REWARD
                + paddleHits * (double) PADDLE_REWARD
                + targetBonus;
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
     * Extra points for a run of paddle hits that each break the aimed brick.
     * Nothing extra is paid until {@link #TARGET_BONUS_AFTER} in a row. That
     * hit is {@link #TARGET_REWARD}, and each one after it is worth 500 more.
     * One hit counts once, even if that flight breaks the target and then
     * another brick. A hit that comes back without the aimed brick starts
     * the count over. A lost life does too.
     */
    static final class TargetStreak {

        /** How many paddle hits in a row have broken the aimed brick. */
        private int row;
        /** Total extra points earned, including rows that already finished. */
        private int bonus;
        /** The shot now in the air has already been paid for. */
        private boolean flightScored;

        /**
         * {@code hitTarget} means the aimed brick broke on this frame.
         * {@code newPaddles} is how many times the paddle was hit.
         */
        void record(boolean hitTarget, int newPaddles) {
            for (int hit = 0; hit < newPaddles; hit++) {
                // This bounce ends the previous shot. No aimed brick means a miss.
                if (!flightScored) {
                    row = 0;
                }
                flightScored = false;
            }
            if (hitTarget && !flightScored) {
                row++;
                if (row >= TARGET_BONUS_AFTER) {
                    bonus += TARGET_REWARD * (row - TARGET_BONUS_AFTER + 1);
                }
                flightScored = true;
            }
        }

        /** Points earned so far. */
        int bonus() {
            return bonus;
        }

        /** A new serve starts the row over. Points already earned stay. */
        void reset() {
            row = 0;
            flightScored = false;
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
