package khayyat.brickbreaker;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.junit.jupiter.api.Test;

/**
 * Checks the rules in {@link GameWorld} without opening a window.
 */
class GameWorldTest {

    @Test
    void gameLaunchesAsSoonAsItStarts() {
        GameWorld world = playingWorld();

        assertEquals(GamePhase.PLAYING, world.phase());
        assertTrue(world.ball().verticalSpeed() < 0);
        assertTrue(world.ball().left() >= world.paddle().left() - 0.001);
        assertTrue(world.ball().right() <= world.paddle().right() + 0.001);
    }

    @Test
    void sameSeedRepeatsTheServe() {
        GameWorld first = new GameWorld(5);
        GameWorld second = new GameWorld(5);

        assertEquals(first.paddle().left(), second.paddle().left());
        assertEquals(first.ball().left(), second.ball().left(), 0.001);
        assertEquals(first.ball().horizontalSpeed(), second.ball().horizontalSpeed(), 0.001);
        assertEquals(wallShape(first), wallShape(second));
    }

    @Test
    void eachWallFillsSixtyPercent() {
        GameWorld world = new GameWorld(1);
        // Level 1 has 4 rows of 10 cells. Sixty percent of 40 is 24.
        assertEquals(24, world.bricks().size());

        world.start();

        assertEquals(24, world.bricks().size());
    }

    @Test
    void anotherSeedChangesTheWall() {
        GameWorld first = new GameWorld(1);
        GameWorld second = new GameWorld(2);

        assertNotEquals(wallShape(first), wallShape(second));
    }

    @Test
    void playingAgainChangesTheWall() {
        GameWorld world = new GameWorld(1);
        String firstWall = wallShape(world);

        world.start();

        assertNotEquals(firstWall, wallShape(world));
    }

    @Test
    void ballSpotOnThePaddleChoosesTheLaunchAngle() {
        GameWorld left = new GameWorld(new ChosenRandom(0, 0));
        GameWorld right = new GameWorld(new ChosenRandom(100000, 1));

        assertTrue(left.ball().horizontalSpeed() < 0);
        assertTrue(right.ball().horizontalSpeed() > 0);
        assertTrue(left.paddle().left() < right.paddle().left());
        assertTrue(left.ball().verticalSpeed() < 0);
        assertTrue(right.ball().verticalSpeed() < 0);
    }

    @Test
    void headlessPlayNeedsNoWindow() {
        GameWorld world = playingWorld();
        double start = world.ball().top();
        for (int frame = 0; frame < 30; frame++) {
            world.act(frame % 3 - 1);
            world.step();
        }

        assertEquals(GamePhase.PLAYING, world.phase());
        assertTrue(world.ball().top() < start);
    }

    @Test
    void ballBouncesOffTheLeftWall() {
        GameWorld world = playingWorld();
        world.ball().placeAt(1, 200);
        world.ball().setSpeed(-5, -3);

        world.step();

        assertTrue(world.ball().horizontalSpeed() > 0);
        assertTrue(world.ball().left() >= 0);
    }

    @Test
    void ballBouncesOffTheRightWall() {
        GameWorld world = playingWorld();
        double left = Board.WIDTH - world.ball().diameter() - 1;
        world.ball().placeAt(left, 180);
        world.ball().setSpeed(6, -2);

        world.step();

        assertTrue(world.ball().horizontalSpeed() < 0);
        assertTrue(world.ball().right() <= Board.WIDTH + 0.001);
    }

    @Test
    void ballBouncesOffTheCeiling() {
        GameWorld world = playingWorld();
        world.ball().placeAt(200, 1);
        world.ball().setSpeed(2, -5);

        world.step();

        assertTrue(world.ball().verticalSpeed() > 0);
        assertTrue(world.ball().top() >= 0);
    }

    @Test
    void missingThePaddleCostsOneLife() {
        GameWorld world = playingWorld();
        int lives = world.lives();
        dropTheBall(world);

        world.step();

        assertEquals(lives - 1, world.lives());
        assertEquals(GamePhase.PLAYING, world.phase());
        assertEquals(1, world.level());
        assertTrue(world.ball().verticalSpeed() < 0);
    }

    @Test
    void gameEndsWhenTheLastLifeIsLost() {
        GameWorld world = playingWorld();
        for (int life = 0; life < GameWorld.STARTING_LIVES; life++) {
            dropTheBall(world);
            world.step();
        }

        assertEquals(0, world.lives());
        assertEquals(GamePhase.GAME_OVER, world.phase());
    }

    @Test
    void brickHitScoresAndRemovesTheBrick() {
        GameWorld world = playingWorld();
        Brick brick = world.bricks().get(world.bricks().size() - 1);
        // Sit inside this brick only, so a neighbor is not scored as well.
        world.ball().placeAt(brick.left() + 4, brick.top() + 2);
        world.ball().setSpeed(0, 0);

        world.step();

        assertTrue(brick.isBroken());
        assertEquals(1, world.bricksBroken());
        assertEquals(brick.points(), world.score());
    }

    @Test
    void clearingTheWallStartsTheNextLevelImmediately() {
        GameWorld world = playingWorld();
        Brick brick = world.bricks().get(0);
        // Sit inside this brick only, so a neighbor is not scored as well.
        world.ball().placeAt(brick.left() + 2, brick.top() + 2);
        world.ball().setSpeed(0, 0);
        world.step();
        assertEquals(brick.points(), world.score());
        for (Brick remaining : world.bricks()) {
            remaining.destroy();
        }

        world.step();

        assertEquals(brick.points(), world.score());
        assertEquals(2, world.level());
        assertEquals(GamePhase.PLAYING, world.phase());
        assertTrue(world.bricks().size() > 0);
        assertTrue(world.bricks().stream().noneMatch(Brick::isBroken));
        assertTrue(world.ball().verticalSpeed() < 0);
    }

    @Test
    void paddleStaysOnTheBoard() {
        GameWorld world = new GameWorld();
        world.placePaddle(-100);
        assertEquals(0, world.paddle().left());

        world.placePaddle(Board.WIDTH + 500);
        assertEquals(Board.WIDTH, world.paddle().right());
    }

    @Test
    void hittingTheRightSideOfThePaddleAimsRight() {
        GameWorld world = playingWorld();
        world.placePaddle(300);
        double left = world.paddle().right() - world.ball().diameter() - 2;
        double top = world.paddle().top() - world.ball().diameter() + 4;
        world.ball().placeAt(left, top);
        world.ball().setSpeed(0, 6);

        world.step();

        assertTrue(world.ball().horizontalSpeed() > 0);
        assertTrue(world.ball().verticalSpeed() < 0);
        assertEquals(1, world.paddleHits());
    }

    @Test
    void pauseFreezesTheBall() {
        GameWorld world = playingWorld();
        world.ball().placeAt(200, 200);
        world.ball().setSpeed(4, -4);
        world.togglePause();
        world.step();

        assertEquals(200, world.ball().left(), 0.001);
        assertEquals(GamePhase.PAUSED, world.phase());

        world.togglePause();
        world.step();

        assertTrue(world.ball().left() > 200);
        assertEquals(GamePhase.PLAYING, world.phase());
    }

    @Test
    void restartClearsTheScore() {
        GameWorld world = playingWorld();
        Brick brick = world.bricks().get(world.bricks().size() - 1);
        // Sit inside this brick only, so a neighbor is not scored as well.
        world.ball().placeAt(brick.left() + 4, brick.top() + 2);
        world.ball().setSpeed(0, 0);
        world.step();
        assertTrue(world.score() > 0);

        world.start();

        assertEquals(0, world.score());
        assertEquals(GameWorld.STARTING_LIVES, world.lives());
        assertEquals(1, world.level());
        assertEquals(GamePhase.PLAYING, world.phase());
        assertTrue(world.ball().verticalSpeed() < 0);
    }

    /** Count plus each brick's place, so two walls can be compared. */
    private static String wallShape(GameWorld world) {
        StringBuilder shape = new StringBuilder();
        shape.append(world.bricks().size());
        for (Brick brick : world.bricks()) {
            shape.append(' ').append(brick.left()).append(',').append(brick.top());
        }
        return shape.toString();
    }

    /** A world whose opening serve is fixed by a seed. The ball is already moving. */
    private static GameWorld playingWorld() {
        return new GameWorld(1);
    }

    /**
     * Supplies the paddle index and the ball's fraction along the paddle.
     * {@code 0} is the left edge and {@code 1} is the right edge.
     */
    private static final class ChosenRandom extends Random {

        private final int paddleIndex;
        private final double ballFraction;

        private ChosenRandom(int paddleIndex, double ballFraction) {
            this.paddleIndex = paddleIndex;
            this.ballFraction = ballFraction;
        }

        @Override
        public int nextInt(int bound) {
            if (paddleIndex >= bound) {
                return bound - 1;
            }
            return paddleIndex;
        }

        @Override
        public double nextDouble() {
            return ballFraction;
        }
    }

    /**
     * Puts the ball just above the floor, under the paddle, moving down.
     * The next step counts as a miss.
     */
    private static void dropTheBall(GameWorld world) {
        double top = Board.HEIGHT - world.ball().diameter() - 2;
        world.ball().placeAt(30, top);
        world.ball().setSpeed(0, 6);
    }
}
