package khayyat.brickbreaker;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Checks the rules in {@link GameWorld} without opening a window.
 */
class GameWorldTest {

    @Test
    void launchSendsTheBallUpward() {
        GameWorld world = playingWorld();

        assertEquals(GamePhase.PLAYING, world.phase());
        assertTrue(world.ball().verticalSpeed() < 0);
    }

    @Test
    void ballStaysOnThePaddleUntilLaunch() {
        GameWorld world = new GameWorld();
        world.start();
        world.placePaddle(200);
        world.step();

        double expectedLeft = world.paddle().centerHorizontal() - world.ball().diameter() / 2.0;
        assertEquals(expectedLeft, world.ball().left(), 0.001);
        assertEquals(0, world.ball().verticalSpeed(), 0.001);
        assertEquals(GamePhase.SERVING, world.phase());
    }

    @Test
    void startingKeepsThePaddleWhereItIs() {
        GameWorld world = new GameWorld();
        world.placePaddle(180);
        world.start();

        assertEquals(180, world.paddle().centerHorizontal(), 0.001);
        assertEquals(GamePhase.SERVING, world.phase());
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
        assertEquals(GamePhase.SERVING, world.phase());
    }

    @Test
    void gameEndsWhenTheLastLifeIsLost() {
        GameWorld world = playingWorld();
        for (int life = 0; life < GameWorld.STARTING_LIVES; life++) {
            if (world.phase() == GamePhase.SERVING) {
                world.launch();
            }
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
        assertEquals(brick.points(), world.score());
    }

    @Test
    void clearingTheWallEndsTheLevel() {
        GameWorld world = playingWorld();
        for (Brick brick : world.bricks()) {
            brick.destroy();
        }

        world.step();

        assertEquals(GamePhase.LEVEL_CLEARED, world.phase());
    }

    @Test
    void nextLevelKeepsTheScoreAndAddsOneRow() {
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
        final int bricksThisLevel = world.bricks().size();
        world.advanceLevel();

        assertEquals(brick.points(), world.score());
        assertEquals(2, world.level());
        assertEquals(GamePhase.SERVING, world.phase());
        assertEquals(bricksThisLevel + 10, world.bricks().size());
        assertTrue(world.bricks().stream().noneMatch(Brick::isBroken));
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
        assertEquals(GamePhase.SERVING, world.phase());
    }

    /** A world that has left the title screen and launched the ball. */
    private static GameWorld playingWorld() {
        GameWorld world = new GameWorld();
        world.start();
        world.launch();
        return world;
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
