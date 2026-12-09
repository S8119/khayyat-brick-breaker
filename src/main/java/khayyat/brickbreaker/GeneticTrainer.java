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
 * paddle hits times 10, plus 500 each time it breaks the brick it was told
 * to hit. A higher score is a better player. Every network in a round plays
 * the same new game, and the next round is a different game, so a player
 * cannot win by memorizing one opening. The best few are copied and play
 * that next game too. The others are built from several strong players,
 * not from the single winner
 * alone. A small change to only that winner usually makes it miss the ball,
 * and then the round has nothing else to improve from. Two strong players
 * are picked, and a higher score is more likely to be picked. Their lists
 * of numbers are split between two neurons and joined. Then a few numbers
 * are moved a little.
 * Training and the window are separate runs, so the winner is written to a
 * file the window can read after training has finished.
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
     * the highest score among them is kept. This happens twice, and those
     * two become the players a new network is built from.
     */
    private static final int TOURNAMENT = 5;
    /**
     * How often the two lists are split and joined. Otherwise the stronger
     * of the two is copied whole, and only a few numbers are moved.
     */
    private static final double CROSSOVER_CHANCE = 0.7;
    /** About one number in ten is moved after the lists are joined. */
    private static final double MUTATION_CHANCE = 0.1;
    /** How far a moved number usually goes. */
    private static final double MUTATION_SIZE = 0.3;
    /** Highest absolute value a number may have, so the numbers cannot grow without limit. */
    private static final double WEIGHT_LIMIT = 12;
    /**
     * The game played in round 1. Round 2 plays the next game, and so on.
     * The serve and the wall both come from that game. The whole round
     * shares it, so a higher score is a better player on that game.
     */
    private static final long GAME_SEED = 1;
    /**
     * How many different games a player must have finished before its
     * average can be the one saved for the window. One lucky game is not
     * enough.
     */
    private static final int LASTING_GAMES = 3;

    private final PlayScorer scorer = new PlayScorer();
    /** Fixed seed for breeding, so this training run can be repeated. */
    private final Random random = new Random(GAME_SEED);

    public static void main(String[] args) {
        GeneticTrainer trainer = new GeneticTrainer();
        NeuralNetwork<?> best = trainer.evolve(GENERATIONS, POPULATION, GAME_SEED);
        saveForWindow(best);
    }

    /**
     * A variable lives only while training is running. The window starts
     * later, on its own, and reads this file.
     */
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
     * Plays one game with every network. The whole round shares that game,
     * and the next round plays the next one. Prints this round's highest
     * score and the average, then builds the next round. The saved network
     * is the player with the best average over the games it has played.
     * Tests call this with a small population.
     */
    NeuralNetwork<?> evolve(int generations, int population, long gameSeed) {
        List<Candidate> current = newPopulation(population);
        NeuralNetwork<?> lasting = current.get(0).network;
        double lastingMean = 0;
        for (int generation = 1; generation <= generations; generation++) {
            long roundSeed = gameSeed + generation - 1;
            for (Candidate candidate : current) {
                double score = scorer.play(candidate.network, roundSeed);
                candidate.fitness = score;
                candidate.scoreSum += score;
                candidate.gamesPlayed++;
            }
            current.sort(Comparator.comparingDouble(Candidate::getFitness).reversed());
            double remembered = remember(current);
            if (remembered > lastingMean) {
                lastingMean = remembered;
                lasting = copyOf(currentBestAverage(current));
            }
            System.out.printf(
                    "Generation %d game %d best %.0f average %.0f lasting %.0f%n",
                    generation,
                    roundSeed,
                    current.get(0).fitness,
                    average(current),
                    lastingMean);
            if (generation < generations) {
                current = breedNext(current);
            }
        }
        return lasting;
    }

    /**
     * Highest average among players who have finished at least
     * {@link #LASTING_GAMES} games. Returns 0 when nobody has yet.
     */
    private double remember(List<Candidate> ranked) {
        Candidate best = currentBestAverage(ranked);
        if (best == null) {
            return 0;
        }
        return best.mean();
    }

    /** The player with the best average and enough games, or null. */
    private Candidate currentBestAverage(List<Candidate> ranked) {
        Candidate best = null;
        for (Candidate candidate : ranked) {
            if (candidate.gamesPlayed < LASTING_GAMES) {
                continue;
            }
            if (best == null || candidate.mean() > best.mean()) {
                best = candidate;
            }
        }
        return best;
    }

    /** A separate network with the same numbers, so later breeding cannot change it. */
    private static NeuralNetwork<?> copyOf(Candidate candidate) {
        NeuralNetwork<?> copy = new MultiLayerPerceptron(
                TransferFunctionType.TANH, PlayScorer.INPUTS, HIDDEN, OUTPUTS);
        copy.setWeights(candidate.weights.clone());
        return copy;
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
     * Builds the next round. {@code ranked} is best first: the highest score
     * is at index 0. Number lists are copied before anyone is changed, so a
     * later slot cannot overwrite a list that has not been read yet.
     */
    private List<Candidate> breedNext(List<Candidate> ranked) {
        int eliteCount = Math.max(1, ranked.size() / ELITE_PART);
        List<double[]> genes = new ArrayList<>();
        for (Candidate candidate : ranked) {
            genes.add(candidate.weights.clone());
        }
        List<Candidate> next = new ArrayList<>();
        // Keep this best group exactly, so they play the next game too.
        for (int index = 0; index < eliteCount; index++) {
            next.add(ranked.get(index));
        }
        List<Candidate> reusable = new ArrayList<>(ranked.subList(eliteCount, ranked.size()));
        for (Candidate slot : reusable) {
            // Two picks. Each pick looks at five players and keeps the better one.
            int first = tournament(ranked.size());
            int second = tournament(ranked.size());
            double[] child;
            if (random.nextDouble() < CROSSOVER_CHANCE) {
                // Split between neurons: one player's numbers, then the other's.
                child = cross(genes.get(first), genes.get(second));
            } else if (first <= second) {
                child = genes.get(first).clone();
            } else {
                child = genes.get(second).clone();
            }
            mutate(child);
            slot.network.setWeights(child);
            slot.weights = child;
            // This slot is a new player. Its old games do not count.
            slot.scoreSum = 0;
            slot.gamesPlayed = 0;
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
        // Each output neuron has one number per hidden neuron, plus one extra.
        // which - HIDDEN is how many of those whole output neurons to keep.
        int perOutput = HIDDEN + 1;
        return hiddenWeights + (which - HIDDEN) * perOutput;
    }

    /** Moves about one number in ten by a small random amount. */
    private void mutate(double[] weights) {
        for (int index = 0; index < weights.length; index++) {
            if (random.nextDouble() >= MUTATION_CHANCE) {
                continue;
            }
            // nextGaussian() is a random amount, usually near zero.
            // Times MUTATION_SIZE, the number moves a little.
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

    /** One network, the numbers that define it, and the games it has played. */
    private static final class Candidate {

        private final NeuralNetwork<?> network;
        private double[] weights;
        /** Score of the game just played. Breeding uses this. */
        private double fitness;
        /** Total of every game this player has finished. */
        private double scoreSum;
        /** How many games are included in {@link #scoreSum}. */
        private int gamesPlayed;

        private Candidate(NeuralNetwork<?> network) {
            this.network = network;
        }

        private double getFitness() {
            return fitness;
        }

        /** Average score over the games this player has finished. */
        private double mean() {
            if (gamesPlayed == 0) {
                return 0;
            }
            return scoreSum / gamesPlayed;
        }
    }
}
