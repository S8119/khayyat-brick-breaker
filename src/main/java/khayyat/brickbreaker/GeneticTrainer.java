package khayyat.brickbreaker;

import java.io.File;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import org.neuroph.core.NeuralNetwork;
import org.neuroph.nnet.MultiLayerPerceptron;
import org.neuroph.util.TransferFunctionType;

/**
 * Evolves Neuroph networks with a genetic algorithm.
 * Each network plays one game. The score is bricks broken times 100, plus
 * paddle hits times 10. Nothing else is added. A higher score is a better
 * player. Every network plays the same serve, so the scores can be compared.
 * The best few are copied unchanged into the next round, which keeps the
 * best score from falling. Everyone else is made in the usual three steps.
 * Two players are picked, and a higher score is more likely to be picked.
 * Their lists of numbers are cut once, between neurons, and the halves are
 * joined. Then a few of those numbers are changed a little.
 * The best network of the last round is written out for the window.
 */
public final class GeneticTrainer {

    /** How many rounds of scoring and breeding to run. */
    static final int GENERATIONS = 30;
    /** How many networks compete in each round. */
    static final int POPULATION = 1000;
    /** Neurons between the inputs and the three move outputs. */
    static final int HIDDEN = 8;
    /** Left, right, and stay. */
    static final int OUTPUTS = 3;
    /** The best 1/50 of a round are copied unchanged. */
    private static final int ELITE_PART = 50;
    /**
     * How many players are looked at each time one is picked. The one with
     * the highest score is kept. This is done twice, once for each half.
     */
    private static final int TOURNAMENT = 5;
    /** How often the two lists are cut and joined, rather than copied whole. */
    private static final double CROSSOVER_CHANCE = 0.7;
    /** About one number in ten is moved after the lists are joined. */
    private static final double MUTATION_CHANCE = 0.1;
    /** How far a moved number usually goes. */
    private static final double MUTATION_SIZE = 0.3;
    /** Highest absolute value a number may have, so the numbers cannot grow without limit. */
    private static final double WEIGHT_LIMIT = 12;
    /** Every network plays this serve, every round. */
    private static final long GAME_SEED = 1;

    private final PlayScorer scorer = new PlayScorer();
    private final Random random = new Random(1);

    public static void main(String[] args) {
        GeneticTrainer trainer = new GeneticTrainer();
        NeuralNetwork<?> best = trainer.evolve(GENERATIONS, POPULATION, GAME_SEED);
        saveForWindow(best);
    }

    /** Writes the leader where the window can load it. */
    private static void saveForWindow(NeuralNetwork<?> best) {
        File folder = new File("src/main/resources");
        if (!folder.isDirectory() && !folder.mkdirs()) {
            throw new IllegalStateException("Could not create " + folder.getPath());
        }
        File file = new File(folder, TrainedPlayer.FILE_NAME);
        TrainedPlayer.save(best, file);
        System.out.println("Saved the best player to " + file.getPath());
    }

    /**
     * Plays one game with every network, on the same serve every round.
     * Prints the highest score and the average, then builds the next round.
     * The first network after sorting is the best: the sort puts the highest
     * score first, and a tie keeps the network that was already ahead.
     * The best score does not fall, because that network is copied unchanged
     * and plays the same serve again. Returns the leader of the last round.
     * Tests call this with a small population.
     */
    NeuralNetwork<?> evolve(int generations, int population, long gameSeed) {
        List<Candidate> current = newPopulation(population);
        Candidate best = current.get(0);
        for (int generation = 1; generation <= generations; generation++) {
            for (Candidate candidate : current) {
                candidate.fitness = scorer.play(candidate.network, gameSeed);
            }
            current.sort(Comparator.comparingDouble(Candidate::getFitness).reversed());
            best = current.get(0);
            System.out.printf(
                    "Generation %d best %.0f average %.0f%n",
                    generation,
                    best.fitness,
                    average(current));
            if (generation < generations) {
                current = breedNext(current);
            }
        }
        return best.network;
    }

    /**
     * Builds the starting networks. Every number starts random, so the first
     * round's best score comes from luck, not from a player we built by hand.
     */
    private List<Candidate> newPopulation(int population) {
        List<Candidate> candidates = new ArrayList<>();
        for (int index = 0; index < population; index++) {
            Candidate candidate = new Candidate(newNetwork());
            candidate.weights = copyWeights(candidate.network);
            candidates.add(candidate);
        }
        return candidates;
    }

    private NeuralNetwork<?> newNetwork() {
        NeuralNetwork<?> network = new MultiLayerPerceptron(
                TransferFunctionType.TANH, PlayScorer.INPUTS, HIDDEN, OUTPUTS);
        network.randomizeWeights(random);
        return network;
    }

    /**
     * Copies the leaders unchanged. Every later slot is filled by picking
     * two players, joining their numbers at one cut, and moving a few
     * numbers. The lists are copied first, so a later slot cannot overwrite
     * one that has not been read yet.
     */
    private List<Candidate> breedNext(List<Candidate> ranked) {
        int eliteCount = Math.max(1, ranked.size() / ELITE_PART);
        List<double[]> genes = new ArrayList<>();
        for (Candidate candidate : ranked) {
            genes.add(candidate.weights.clone());
        }
        List<Candidate> next = new ArrayList<>();
        for (int index = 0; index < eliteCount; index++) {
            next.add(ranked.get(index));
        }
        List<Candidate> reusable = new ArrayList<>(ranked.subList(eliteCount, ranked.size()));
        for (Candidate slot : reusable) {
            int first = tournament(ranked.size());
            int second = tournament(ranked.size());
            double[] child;
            if (random.nextDouble() < CROSSOVER_CHANCE) {
                child = cross(genes.get(first), genes.get(second));
            } else if (first <= second) {
                child = genes.get(first).clone();
            } else {
                child = genes.get(second).clone();
            }
            mutate(child);
            slot.network.setWeights(child);
            slot.weights = child;
            next.add(slot);
        }
        return next;
    }

    /**
     * Looks at {@link #TOURNAMENT} players and returns the one with the
     * higher score. The list is best-first, so a smaller index is better.
     */
    private int tournament(int population) {
        int chosen = random.nextInt(population);
        for (int draw = 1; draw < TOURNAMENT; draw++) {
            int other = random.nextInt(population);
            if (other < chosen) {
                chosen = other;
            }
        }
        return chosen;
    }

    /**
     * Joins two players at one cut. The cut falls between neurons, so the
     * numbers that feed one neuron stay together. The child keeps the first
     * player's numbers up to the cut, and the second player's numbers after it.
     */
    private double[] cross(double[] first, double[] second) {
        double[] child = first.clone();
        int cut = cutAfterNeuron();
        System.arraycopy(second, cut, child, cut, child.length - cut);
        return child;
    }

    /**
     * An index just after a whole neuron. Hidden neurons come first, then
     * the three move outputs. The cut is never at the very start or the end,
     * so both players contribute some numbers.
     */
    private int cutAfterNeuron() {
        int neurons = HIDDEN + OUTPUTS;
        int which = 1 + random.nextInt(neurons - 1);
        int perHidden = PlayScorer.INPUTS + 1;
        if (which <= HIDDEN) {
            return which * perHidden;
        }
        int hiddenWeights = HIDDEN * perHidden;
        int perOutput = HIDDEN + 1;
        return hiddenWeights + (which - HIDDEN) * perOutput;
    }

    /** Moves about one number in ten by a small random amount. */
    private void mutate(double[] weights) {
        for (int index = 0; index < weights.length; index++) {
            if (random.nextDouble() >= MUTATION_CHANCE) {
                continue;
            }
            weights[index] = clamp(weights[index] + random.nextGaussian() * MUTATION_SIZE);
        }
    }

    private static double clamp(double weight) {
        if (weight > WEIGHT_LIMIT) {
            return WEIGHT_LIMIT;
        }
        if (weight < -WEIGHT_LIMIT) {
            return -WEIGHT_LIMIT;
        }
        return weight;
    }

    private static double average(List<Candidate> candidates) {
        double total = 0;
        for (Candidate candidate : candidates) {
            total += candidate.fitness;
        }
        return total / candidates.size();
    }

    /** Neuroph returns weights as objects. The breeder needs plain numbers. */
    private static double[] copyWeights(NeuralNetwork<?> network) {
        Double[] boxed = network.getWeights();
        double[] weights = new double[boxed.length];
        for (int index = 0; index < boxed.length; index++) {
            weights[index] = boxed[index];
        }
        return weights;
    }

    /** One network, the numbers that define it, and its latest game score. */
    private static final class Candidate {

        private final NeuralNetwork<?> network;
        private double[] weights;
        private double fitness;

        private Candidate(NeuralNetwork<?> network) {
            this.network = network;
        }

        private double getFitness() {
            return fitness;
        }
    }
}
