package khayyat.brickbreaker;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.neuroph.core.NeuralNetwork;
import org.neuroph.nnet.MultiLayerPerceptron;
import org.neuroph.util.TransferFunctionType;

class PlayScorerTest {

    @Test
    void scorePaysForBricksAndPaddleHits() {
        assertEquals(230, PlayScorer.score(2, 3), 0.001);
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
}
