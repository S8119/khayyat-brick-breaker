package khayyat.brickbreaker;

import static org.junit.jupiter.api.Assertions.assertNotNull;

import org.junit.jupiter.api.Test;
import org.neuroph.core.NeuralNetwork;

class GeneticTrainerTest {

    @Test
    void shortRunReturnsOneNetwork() {
        NeuralNetwork<?> best = new GeneticTrainer().evolve(2, 4, 1);

        assertNotNull(best);
    }
}
