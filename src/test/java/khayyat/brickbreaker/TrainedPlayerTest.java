package khayyat.brickbreaker;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

import java.io.File;
import java.io.FileInputStream;
import org.junit.jupiter.api.Test;
import org.neuroph.core.NeuralNetwork;
import org.neuroph.nnet.MultiLayerPerceptron;
import org.neuroph.util.TransferFunctionType;

class TrainedPlayerTest {

    @Test
    void savedNumbersLoadBack() throws Exception {
        NeuralNetwork<?> network = new MultiLayerPerceptron(
                TransferFunctionType.TANH,
                PlayScorer.INPUTS,
                GeneticTrainer.HIDDEN,
                GeneticTrainer.OUTPUTS);
        double[] weights = new double[network.getWeights().length];
        weights[0] = 8;
        weights[2] = -8;
        network.setWeights(weights);
        File file = File.createTempFile("player", ".nnet");
        file.deleteOnExit();
        TrainedPlayer.save(network, file);

        NeuralNetwork<?> loaded;
        try (FileInputStream in = new FileInputStream(file)) {
            loaded = TrainedPlayer.load(in);
        }

        assertArrayEquals(weights, plain(loaded));
    }

    private static double[] plain(NeuralNetwork<?> network) {
        Double[] boxed = network.getWeights();
        double[] weights = new double[boxed.length];
        for (int index = 0; index < boxed.length; index++) {
            weights[index] = boxed[index];
        }
        return weights;
    }
}
