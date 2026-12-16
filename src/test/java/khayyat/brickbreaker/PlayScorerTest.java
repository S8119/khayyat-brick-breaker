package khayyat.brickbreaker;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.neuroph.core.NeuralNetwork;
import org.neuroph.nnet.MultiLayerPerceptron;
import org.neuroph.util.TransferFunctionType;

class PlayScorerTest {

    @Test
    void scorePaysForBricksAndPaddleHits() {
        assertEquals(230, PlayScorer.score(2, 3, 0), 0.001);
    }

    @Test
    void aimedBrickAddsFiveHundred() {
        // Two bricks are 200, three paddle hits are 30, and one aimed hit is 500.
        assertEquals(730, PlayScorer.score(2, 3, 500), 0.001);
    }

    @Test
    void bonusStartsAfterFourAimedHits() {
        PlayScorer.TargetStreak streak = new PlayScorer.TargetStreak();
        for (int hit = 0; hit < 3; hit++) {
            if (hit > 0) {
                streak.record(false, 1);
            }
            streak.record(true, 0);
        }
        assertEquals(0, streak.bonus());

        streak.record(false, 1);
        streak.record(true, 0);
        // The fourth aimed hit in a row is the first one that pays 500.
        assertEquals(500, streak.bonus());

        streak.record(false, 1);
        streak.record(true, 0);
        // The fifth pays 1000 more.
        assertEquals(1500, streak.bonus());
    }

    @Test
    void missedPaddleHitStartsTheTargetCountOver() {
        PlayScorer.TargetStreak streak = new PlayScorer.TargetStreak();
        for (int hit = 0; hit < 4; hit++) {
            if (hit > 0) {
                streak.record(false, 1);
            }
            streak.record(true, 0);
        }
        assertEquals(500, streak.bonus());

        // This paddle hit comes back without the aimed brick.
        streak.record(false, 1);
        streak.record(false, 1);
        streak.record(true, 0);

        assertEquals(500, streak.bonus());
    }

    @Test
    void targetIsTheClosestBrickAndStaysUntilItBreaks() {
        GameWorld world = new GameWorld(1);
        PlayScorer.Aim aim = new PlayScorer.Aim();
        Brick first = aim.update(world);
        assertNotNull(first);
        Ball ball = world.ball();
        double chosen = distanceTo(first, ball);
        for (Brick brick : world.bricks()) {
            if (!brick.isBroken()) {
                assertTrue(distanceTo(brick, ball) + 0.001 >= chosen);
            }
        }
        // Looking again, before that brick breaks, keeps the same target.
        assertEquals(first, aim.update(world));

        Brick other = unbrokenBesides(world, first);
        assertNotNull(other);
        other.destroy();
        // A different brick breaking leaves the target where it is.
        assertEquals(first, aim.update(world));

        first.destroy();
        Brick second = aim.update(world);
        assertNotEquals(first, second);
        assertFalse(second.isBroken());
    }

    @Test
    void largestOutputChoosesTheMove() {
        assertEquals(-1, PlayScorer.direction(new double[] {0.9, 0.1, 0.2}));
        assertEquals(1, PlayScorer.direction(new double[] {0.1, 0.8, 0.2}));
        assertEquals(0, PlayScorer.direction(new double[] {0.1, 0.2, 0.7}));
    }

    @Test
    void tiedOutputsKeepTheEarlierMove() {
        assertEquals(-1, PlayScorer.direction(new double[] {0.4, 0.4, 0.2}));
    }

    @Test
    void fiveEmptyPaddleHitsEndTheRally() {
        PlayScorer.Rally rally = new PlayScorer.Rally();
        for (int hit = 0; hit < 4; hit++) {
            rally.record(0, 1);
            assertFalse(rally.isOver());
        }
        rally.record(0, 1);

        assertTrue(rally.isOver());
    }

    @Test
    void brickHitSetsTheEmptyCountToZero() {
        PlayScorer.Rally rally = new PlayScorer.Rally();
        // This hit broke a brick, so the count is 0.
        rally.record(1, 1);
        // The next four hits break no brick: the count is 1, then 2, 3, and 4.
        for (int hit = 0; hit < 4; hit++) {
            rally.record(0, 1);
            assertFalse(rally.isOver());
        }
        // The fifth empty hit ends the rally.
        rally.record(0, 1);

        assertTrue(rally.isOver());
    }

    @Test
    void anotherBrickHitClearsTheCountAgain() {
        PlayScorer.Rally rally = new PlayScorer.Rally();
        rally.record(0, 1);
        rally.record(0, 1);
        // This hit broke a brick, so the count goes back to 0.
        rally.record(1, 1);
        for (int hit = 0; hit < 4; hit++) {
            rally.record(0, 1);
            assertFalse(rally.isOver());
        }
        rally.record(0, 1);

        assertTrue(rally.isOver());
    }

    @Test
    void decideReturnsLeftRightOrStay() {
        NeuralNetwork<?> network = new MultiLayerPerceptron(
                TransferFunctionType.TANH, PlayScorer.INPUTS, 8, 3);
        int move = new PlayScorer().decide(network, new GameWorld(1));

        assertTrue(move >= -1 && move <= 1);
    }

    @Test
    void oneGameFinishesWithSomeScore() {
        NeuralNetwork<?> network = new MultiLayerPerceptron(
                TransferFunctionType.TANH, PlayScorer.INPUTS, 8, 3);
        double fitness = new PlayScorer().play(network, 1);

        assertTrue(fitness >= 0);
    }

    /**
     * Squared distance from the ball to the brick's center.
     * The square root is the usual distance. Leaving it off keeps the same
     * closer-brick ordering the game uses.
     */
    private static double distanceTo(Brick brick, Ball ball) {
        double across = brick.centerHorizontal() - ball.centerHorizontal();
        double down = brick.centerVertical() - ball.centerVertical();
        return across * across + down * down;
    }

    private static Brick unbrokenBesides(GameWorld world, Brick skip) {
        for (Brick brick : world.bricks()) {
            if (brick != skip && !brick.isBroken()) {
                return brick;
            }
        }
        return null;
    }
}
