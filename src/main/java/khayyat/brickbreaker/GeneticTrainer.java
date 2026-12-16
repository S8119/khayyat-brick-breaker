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
 * Each network plays several games. The score is bricks broken times 100,
 * plus paddle hits times 10, plus a bonus that grows when paddle hits in a
 * row each break the brick it was told to hit.
 * A higher total is a better player. Every network in a round plays the
 * same games. The first rounds repeat that set, so the players can learn
 * to keep the ball alive. Later rounds drop the oldest game and add one
 * new one, so a player still has to handle a new wall.
 * The best few are copied and play the next round too. The others are
 * built from several strong players, not from the single winner alone.
 * A small change to only that winner usually makes it miss the ball,
 * and then the round has nothing else to improve from. Two strong players
 * are picked, and a higher score is more likely to be picked. Their lists
 * of numbers are split between two neurons and joined. Then a few numbers
 * are moved a little.
 * Training and the window are separate runs, so the winner is written to a
 * file the window can read after training has finished.
 */
public final class GeneticTrainer {

    /** How many rounds of scoring and breeding to run. */
    static final int GENERATIONS = 40;
    /**
     * Rounds that repeat the first set of games. The paddle skill needs
     * those repeats. Later rounds replace one game at a time.
     */
    private static final int STEADY_ROUNDS = 15;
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
     * How many games every network plays in one round. The whole round
     * shares them. The next round drops the oldest and adds one new game.
     */
    private static final int GAMES_PER_ROUND = 4;
    /**
     * Fresh games used only to choose which of the last round's best
     * players is saved. They are not used while breeding.
     */
    private static final int FRESH_GAMES = 8;
    /**
     * First game of round 1. Later rounds continue from there, so this
     * training run can be repeated.
     */
    private static final long GAME_SEED = 1;

    private final PlayScorer scorer = new PlayScorer();
    /** Same fixed seed as the serve, so this training run can be repeated. */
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
     * Plays this round's games with every network. After the steady rounds,
     * each new round replaces the oldest game with one new game. Prints
     * the highest total and the average, then builds the next round.
     * Returns the last round's best player, unless another of that round's
     * leaders does better on a fresh set of games.
     * Tests call this with a small population.
     */
    NeuralNetwork<?> evolve(int generations, int population, long gameSeed) {
        List<Candidate> current = newPopulation(population);
        for (int generation = 1; generation <= generations; generation++) {
            long firstSeed = gameSeed;
            if (generation > STEADY_ROUNDS) {
                firstSeed = gameSeed + generation - STEADY_ROUNDS;
            }
            for (Candidate candidate : current) {
                candidate.fitness = playGames(candidate.network, firstSeed, GAMES_PER_ROUND);
            }
            current.sort(Comparator.comparingDouble(Candidate::getFitness).reversed());
            System.out.printf(
                    "Generation %d games %d-%d best %.0f average %.0f%n",
                    generation,
                    firstSeed,
                    firstSeed + GAMES_PER_ROUND - 1,
                    current.get(0).fitness,
                    average(current));
            if (generation < generations) {
                current = breedNext(current);
            }
        }
        long shifted = Math.max(0, generations - STEADY_ROUNDS);
        long freshSeed = gameSeed + shifted + GAMES_PER_ROUND;
        return bestOnFreshGames(current, freshSeed);
    }

    /** Total score of {@code games} games, starting at {@code firstSeed}. */
    private double playGames(NeuralNetwork<?> network, long firstSeed, int games) {
        double total = 0;
        for (int game = 0; game < games; game++) {
            total += scorer.play(network, firstSeed + game);
        }
        return total;
    }

    /**
     * Among the leaders of the last round, the one with the highest total
     * on games none of them were bred on.
     */
    private NeuralNetwork<?> bestOnFreshGames(List<Candidate> ranked, long freshSeed) {
        int leaders = Math.max(1, ranked.size() / ELITE_PART);
        Candidate chosen = ranked.get(0);
        double best = playGames(chosen.network, freshSeed, FRESH_GAMES);
        for (int index = 1; index < leaders; index++) {
            double total = playGames(ranked.get(index).network, freshSeed, FRESH_GAMES);
            if (total > best) {
                best = total;
                chosen = ranked.get(index);
            }
        }
        System.out.printf("Saved player fresh total %.0f%n", best);
        return chosen.network;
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
        // Keep this best group exactly, so they play the next round's games too.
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
