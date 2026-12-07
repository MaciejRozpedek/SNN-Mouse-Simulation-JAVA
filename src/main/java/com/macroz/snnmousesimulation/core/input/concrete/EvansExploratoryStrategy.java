package com.macroz.snnmousesimulation.core.input.concrete;

import com.macroz.snnmousesimulation.config.annotation.ParamRange;
import com.macroz.snnmousesimulation.config.annotation.StrategyInfo;
import com.macroz.snnmousesimulation.config.annotation.StrategyParam;
import com.macroz.snnmousesimulation.core.input.InputFrame;
import com.macroz.snnmousesimulation.core.input.InputStrategy;

import java.util.Random;

@StrategyInfo(
    name = "Evans Explore Drive",
    description = "Applies cyclic Poisson-sampled exploratory drive to either the left or right half of the target neurons."
)
public class EvansExploratoryStrategy implements InputStrategy {

    @StrategyParam(key = "explore_current_mean", name = "Explore Current Mean", description = "Mean Poisson current applied to active exploratory neurons.")
    @ParamRange(min = 0)
    private double exploreCurrentMean = 2.35;

    @StrategyParam(key = "cycle_ms", name = "Cycle Duration (ms)", description = "Duration of each exploration direction cycle in milliseconds (0 switches every step).")
    @ParamRange(min = 0)
    private long cycleMs = 70L;

    @StrategyParam(key = "seed", name = "Random Seed", description = "Optional seed for direction selection and Poisson sampling.")
    private Long seed = null;

    private Random random;
    private boolean driveLeft;
    private double lastCycleStart;

    private EvansExploratoryStrategy() {
    }

    @Override
    public void init(int neuronCount) {
        this.random = (seed == null) ? new Random() : new Random(seed);
        this.driveLeft = false;
        this.lastCycleStart = -1.0;
    }

    @Override
    public double[] calculateCurrents(InputFrame frame, int targetNeuronCount) {
        if (targetNeuronCount <= 0) return new double[0];

        int midPoint = targetNeuronCount / 2;

        if (cycleMs > 0) {
            double cycleStart = frame.simulationTimeMs() - (frame.simulationTimeMs() % cycleMs);
            if (cycleStart != lastCycleStart) {
                lastCycleStart = cycleStart;
                driveLeft = random.nextBoolean();
            }
        } else {
            driveLeft = random.nextBoolean();
        }

        double[] currents = new double[targetNeuronCount];
        int startIndex = driveLeft ? 0 : midPoint;
        int endIndex = driveLeft ? midPoint : targetNeuronCount;

        for (int i = startIndex; i < endIndex; i++) {
            currents[i] = poissonDraw(random, exploreCurrentMean);
        }

        return currents;
    }

    static long poissonDraw(Random rng, double mean) {
        if (mean <= 0.0) return 0;
        if (mean > 6_000.0) {
            return Math.max(0, Math.round(mean + Math.sqrt(mean) * rng.nextGaussian()));
        }
        double limit = Math.exp(-mean);
        long k = 0;
        double product = 1.0;
        do {
            k++;
            product *= rng.nextDouble();
        } while (product > limit);
        return k - 1;
    }
}
