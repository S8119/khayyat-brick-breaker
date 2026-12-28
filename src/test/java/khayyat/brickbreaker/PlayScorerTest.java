package khayyat.brickbreaker;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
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
    void successiveTargetHitsPayMore() {
        PlayScorer.TargetStreak streak = new PlayScorer.TargetStreak();
        streak.record(true, 0);
        // The ball returns, and the next paddle hit also breaks the aimed brick.
        streak.record(false, 1);
        streak.record(true, 0);

        // 500 for the first, then 1000 for the next.
        assertEquals(1500, streak.bonus());
    }

    @Test
    void missedPaddleHitStartsTheTargetCountOver() {
        PlayScorer.TargetStreak streak = new PlayScorer.TargetStreak();
        streak.record(true, 0);
        assertEquals(500, streak.bonus());

        // This paddle hit comes back without the aimed brick.
        streak.record(false, 1);
        streak.record(false, 1);
        streak.record(true, 0);

        // The new aimed hit starts a row again, so it adds 500, not 1000.
        assertEquals(1000, streak.bonus());
    }

    @Test
    void targetIsOnTheLowestRowAndStaysUntilItBreaks() {
        GameWorld world = new GameWorld(1);
        PlayScorer.Aim aim = new PlayScorer.Aim();
        Brick first = aim.update(world);
        assertNotNull(first);
        assertEquals(lowestRow(world), first.row());
        // The same wall picks the same brick again.
        assertEquals(first, new PlayScorer.Aim().update(world));
        // Looking again, before that brick breaks, keeps the same target.
        assertEquals(first, aim.update(world));

        Brick other = unbrokenBesides(world, first);
        assertNotNull(other);
        other.destroy();
        // A different brick breaking leaves the target where it is.
        assertEquals(first, aim.update(world));

        int cleared = first.row();
        for (Brick brick : new ArrayList<>(world.bricks())) {
            if (!brick.isBroken() && brick.row() == cleared) {
                brick.destroy();
            }
        }
        Brick second = aim.update(world);
        assertNotNull(second);
        assertFalse(second.isBroken());
        assertTrue(second.row() < cleared);
        assertEquals(lowestRow(world), second.row());
    }

    @Test
    void angleIsZeroAboveThePaddleAndPositiveToTheRight() {
        Brick above = new Brick(90, 100, 20, 10, 10, 0);
        assertEquals(0, PlayScorer.angleToTarget(100, 400, above), 0.001);
        assertEquals(0, PlayScorer.angleToTarget(100, 400, null), 0.001);

        Brick right = new Brick(180, 100, 20, 10, 10, 0);
        assertTrue(PlayScorer.angleToTarget(100, 400, right) > 0);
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

    /** The lowest row that still has a brick. Row 0 is the top. */
    private static int lowestRow(GameWorld world) {
        int bottom = -1;
        for (Brick brick : world.bricks()) {
            if (!brick.isBroken() && brick.row() > bottom) {
                bottom = brick.row();
            }
        }
        return bottom;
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
