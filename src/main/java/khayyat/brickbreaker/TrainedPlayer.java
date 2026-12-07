package khayyat.brickbreaker;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import org.neuroph.core.NeuralNetwork;
import org.neuroph.nnet.MultiLayerPerceptron;
import org.neuroph.util.TransferFunctionType;

/**
 * The network written by {@link GeneticTrainer} and read by the window.
 * Training saves a file under src/main/resources. The window loads that
 * same file from the classpath. The file is just the network's numbers,
 * in order, so loading does not depend on Neuroph's own save format.
 * If the file is missing, the window simply waits for a person to play.
 */
public final class TrainedPlayer {

    /** File name on the classpath, and inside src/main/resources. */
    static final String FILE_NAME = "best-player.nnet";

    private TrainedPlayer() {
    }

    /** Writes the network's numbers to {@code file}, count first, then each number. */
    static void save(NeuralNetwork<?> network, File file) {
        Double[] boxed = network.getWeights();
        try (DataOutputStream out = new DataOutputStream(
                new BufferedOutputStream(new FileOutputStream(file)))) {
            out.writeInt(boxed.length);
            for (Double weight : boxed) {
                out.writeDouble(weight);
            }
        } catch (IOException exception) {
            throw new IllegalStateException("Could not save the player to " + file.getPath(), exception);
        }
    }

    /**
     * The saved player, or null when training has not written one yet
     * or the file does not match this network's size.
     */
    static NeuralNetwork<?> loadOrNull() {
        // The classpath copy is there after a build. A file from an older
        // network, with a different number of inputs, does not fit, so the
        // source file is tried next. That is the copy training just wrote.
        NeuralNetwork<?> saved = readQuietly(
                TrainedPlayer.class.getResourceAsStream("/" + FILE_NAME));
        if (saved != null) {
            return saved;
        }
        File file = new File("src/main/resources", FILE_NAME);
        if (!file.isFile()) {
            return null;
        }
        try (FileInputStream fileIn = new FileInputStream(file)) {
            return load(fileIn);
        } catch (IOException exception) {
            return null;
        }
    }

    /** Reads a stream written by {@link #save}, or null when it cannot be read. */
    private static NeuralNetwork<?> readQuietly(InputStream in) {
        if (in == null) {
            return null;
        }
        try {
            return load(in);
        } catch (IOException exception) {
            return null;
        }
    }

    /** Reads a file written by {@link #save}. */
    static NeuralNetwork<?> load(InputStream in) throws IOException {
        try (DataInputStream data = new DataInputStream(new BufferedInputStream(in))) {
            int count = data.readInt();
            double[] weights = new double[count];
            for (int index = 0; index < count; index++) {
                weights[index] = data.readDouble();
            }
            NeuralNetwork<?> network = new MultiLayerPerceptron(
                    TransferFunctionType.TANH,
                    PlayScorer.INPUTS,
                    GeneticTrainer.HIDDEN,
                    GeneticTrainer.OUTPUTS);
            if (network.getWeights().length != weights.length) {
                return null;
            }
            network.setWeights(weights);
            return network;
        }
    }
}
