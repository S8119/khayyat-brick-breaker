package khayyat.brickbreaker;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.neuroph.core.NeuralNetwork;

/**
 * Plays one headless game with a Neuroph network and returns its score.
 * The score is bricks broken times 100, plus paddle hits times 10, plus
 * a growing bonus when paddle hits in a row each break the aimed brick.
 * The first of those hits is 500, the next is 1000, then 1500, and so on.
 * A paddle hit that misses that brick starts the count over.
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
     * Points for the first paddle hit in a row that breaks the aimed brick.
     * The next such hit is worth twice this, the one after that three times,
     * and so on.
     */
    static final int TARGET_REWARD = 500;
    /**
     * A game normally ends when all lives are gone, or after five paddle
     * hits in a row that break no brick. This limit is only a backstop, so
     * a player who never misses cannot keep the game running forever.
     * It is long enough for a rally to finish on its own.
     */
    private static final int FRAME_LIMIT = 16000;

    /**
     * How many numbers the network sees each frame: paddle x, ball x, and
     * the angle from the paddle up to the aimed brick.
     */
    static final int INPUTS = 3;

    /**
     * Those numbers, reused every frame instead of allocating a new array.
     * Positions are fractions of the court. The angle is a fraction of a
     * right angle: 0 is straight up, and positive is to the right.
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
     * Writes the paddle, the ball, and the angle up to the aimed brick
     * into {@link #sight}.
     */
    private void fillSight(GameWorld world, Aim aim) {
        Ball ball = world.ball();
        Paddle paddle = world.paddle();
        final Brick target = aim.update(world);
        double paddleX = paddle.centerHorizontal();
        double paddleY = paddle.top() + paddle.height() / 2.0;
        sight[0] = paddleX / Board.WIDTH;
        sight[1] = ball.centerHorizontal() / Board.WIDTH;
        sight[2] = angleToTarget(paddleX, paddleY, target);
    }

    /**
     * Angle from the paddle up to the brick, divided by a right angle.
     * Zero means the brick is straight above the paddle. Positive means
     * the brick is to the right. No brick means zero.
     */
    static double angleToTarget(double paddleX, double paddleY, Brick target) {
        if (target == null) {
            return 0;
        }
        double across = target.centerHorizontal() - paddleX;
        double up = paddleY - target.centerVertical();
        return Math.atan2(across, up) / (Math.PI / 2);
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
     * The first is {@link #TARGET_REWARD}, and each one after it is worth 500 more.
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
                bonus += TARGET_REWARD * row;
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
     * A fresh choice is a random brick on the lowest row that still has one.
     * The same wall repeats the same choices, so a training game can be replayed.
     */
    static final class Aim {

        /** The brick currently being aimed at. Null before the first look. */
        private Brick target;
        /** Draws the next brick. Seeded from the wall so the same wall repeats. */
        private Random random;

        /**
         * Keeps the current brick when it is still standing in this wall.
         * Otherwise picks a random brick from the lowest row that still has one.
         */
        Brick update(GameWorld world) {
            if (target != null && !target.isBroken() && world.bricks().contains(target)) {
                return target;
            }
            if (random == null) {
                random = new Random(wallSeed(world));
            }
            target = fromBottomRow(world);
            return target;
        }

        /** The brick from the last {@link #update}, or null before that. */
        Brick brick() {
            return target;
        }

        /** One unbroken brick on the lowest row that still has a brick, or null. */
        private Brick fromBottomRow(GameWorld world) {
            int bottom = -1;
            for (Brick brick : world.bricks()) {
                if (!brick.isBroken() && brick.row() > bottom) {
                    bottom = brick.row();
                }
            }
            List<Brick> row = new ArrayList<>();
            for (Brick brick : world.bricks()) {
                if (!brick.isBroken() && brick.row() == bottom) {
                    row.add(brick);
                }
            }
            if (row.isEmpty()) {
                return null;
            }
            return row.get(random.nextInt(row.size()));
        }

        /** A number from the brick positions, so the same wall starts the same way. */
        private static long wallSeed(GameWorld world) {
            long seed = 0;
            for (Brick brick : world.bricks()) {
                seed = seed * 31 + brick.left();
                seed = seed * 31 + brick.top();
            }
            return seed;
        }
    }
}
