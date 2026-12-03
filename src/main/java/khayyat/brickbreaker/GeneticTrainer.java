package khayyat.brickbreaker;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import org.neuroph.core.NeuralNetwork;
import org.neuroph.nnet.MultiLayerPerceptron;
import org.neuroph.util.TransferFunctionType;

/**
 * Evolves Neuroph networks with a genetic algorithm.
 * A generation is one round of scoring every network, keeping the best, and
 * building the next round from them. The best network stays in memory.
 * Saving it for the window comes later.
 */
public final class GeneticTrainer {

    /** How many rounds of scoring and breeding to run. */
    static final int GENERATIONS = 30;
    /** How many networks compete in each round. */
    static final int POPULATION = 1000;
    /** Ball x, ball y, paddle x, paddle y, vx, vy. */
    private static final int INPUTS = 6;
    /** Neurons between the inputs and the three move outputs. */
    private static final int HIDDEN = 8;
    /** Left, right, and stay. */
    private static final int OUTPUTS = 3;
    /**
     * Each new network is copied from networks that already played. To choose
     * one to copy, draw this many at random and keep the highest score among
     * them. Five means a strong network is chosen more often than a weak one,
     * and the single best network is not copied every time.
     */
    private static final int TOURNAMENT = 5;
    /**
     * Each number in a new network is copied from one of the two networks
     * chosen above. This is the chance that number is then changed a little,
     * so the copy can contain a value neither of those two already had.
     * 0.15 means about 15 of every 100 numbers are changed.
     */
    private static final double MUTATION_CHANCE = 0.15;
    /** How far a nudged weight moves. */
    private static final double MUTATION_SCALE = 0.4;
    /** Weights are kept inside this range so they do not grow without limit. */
    private static final double WEIGHT_LIMIT = 5;
    /**
     * Every network in a generation plays this same opening. A higher score
     * then means a better player, not a luckier serve.
     */
    private static final long GAME_SEED = 1;

    private final PlayScorer scorer = new PlayScorer();
    private final Random random = new Random(1);

    public static void main(String[] args) {
        GeneticTrainer trainer = new GeneticTrainer();
        trainer.evolve(GENERATIONS, POPULATION, GAME_SEED);
    }

    /**
     * Scores the population, prints the best and the average, then breeds the
     * next generation. Returns the network with the highest score in the last
     * generation. Tests call this with a small population.
     */
    NeuralNetwork<?> evolve(int generations, int population, long gameSeed) {
        List<Candidate> current = newPopulation(population);
        Candidate best = current.get(0);
        for (int generation = 1; generation <= generations; generation++) {
            // Play one game with each network and store that score.
            for (Candidate candidate : current) {
                candidate.fitness = scorer.play(candidate.network, gameSeed);
            }
            // Highest score first, so the parent picker prefers stronger players.
            current.sort(Comparator.comparingDouble(Candidate::getFitness).reversed());
            best = current.get(0);
            System.out.println(
                    "Generation " + generation
                            + " best " + best.fitness
                            + " average " + average(current));
            // The last generation has nothing to breed.
            if (generation < generations) {
                current = breedNext(current);
            }
        }
        return best.network;
    }

    /** Builds the starting networks. Neuroph fills their weights at random. */
    private List<Candidate> newPopulation(int population) {
        List<Candidate> candidates = new ArrayList<>();
        for (int index = 0; index < population; index++) {
            Candidate candidate = new Candidate(newNetwork());
            candidate.weights = copyWeights(candidate.network);
            candidates.add(candidate);
        }
        return candidates;
    }

    private static NeuralNetwork<?> newNetwork() {
        return new MultiLayerPerceptron(TransferFunctionType.TANH, INPUTS, HIDDEN, OUTPUTS);
    }

    /**
     * Keeps the top networks unchanged and replaces the rest. Each replacement
     * is copied from two networks that already played, then some of its
     * numbers are changed. Those number lists are copied first, so a later
     * replacement does not overwrite a list that has not been read yet.
     */
    private List<Candidate> breedNext(List<Candidate> ranked) {
        // About the best 2 percent go through untouched.
        int eliteCount = Math.max(1, ranked.size() / 50);
        List<double[]> parents = new ArrayList<>();
        for (Candidate candidate : ranked) {
            parents.add(candidate.weights.clone());
        }
        List<Candidate> next = new ArrayList<>();
        for (int index = 0; index < eliteCount; index++) {
            next.add(ranked.get(index));
        }
        List<Candidate> reusable = new ArrayList<>(ranked.subList(eliteCount, ranked.size()));
        for (Candidate slot : reusable) {
            double[] first = parents.get(tournamentIndex(ranked));
            double[] second = parents.get(tournamentIndex(ranked));
            double[] child = breed(first, second);
            slot.network.setWeights(child);
            slot.weights = child;
            next.add(slot);
        }
        return next;
    }

    /**
     * Draws {@link #TOURNAMENT} networks at random and returns the index of
     * the one with the highest score. That network is the one we copy from.
     */
    private int tournamentIndex(List<Candidate> ranked) {
        int best = random.nextInt(ranked.size());
        for (int pick = 1; pick < TOURNAMENT; pick++) {
            int other = random.nextInt(ranked.size());
            if (ranked.get(other).getFitness() > ranked.get(best).getFitness()) {
                best = other;
            }
        }
        return best;
    }

    /**
     * Builds the number list for one new network. Each number is taken from
     * one of the two chosen networks, then sometimes changed by a small
     * random amount. See {@link #MUTATION_CHANCE}.
     */
    private double[] breed(double[] first, double[] second) {
        double[] child = new double[first.length];
        for (int index = 0; index < child.length; index++) {
            double weight = random.nextBoolean() ? first[index] : second[index];
            if (random.nextDouble() < MUTATION_CHANCE) {
                weight += random.nextGaussian() * MUTATION_SCALE;
            }
            if (weight > WEIGHT_LIMIT) {
                weight = WEIGHT_LIMIT;
            } else if (weight < -WEIGHT_LIMIT) {
                weight = -WEIGHT_LIMIT;
            }
            child[index] = weight;
        }
        return child;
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
