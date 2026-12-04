package com.macroz.snnmousesimulation.core.input.concrete;

import com.macroz.snnmousesimulation.config.annotation.ParamRange;
import com.macroz.snnmousesimulation.config.annotation.StrategyInfo;
import com.macroz.snnmousesimulation.config.annotation.StrategyParam;
import com.macroz.snnmousesimulation.core.input.InputFrame;
import com.macroz.snnmousesimulation.core.input.InputStrategy;

import java.util.Random;

/**
 * Injects a constant background current with independent Gaussian noise.
 */
@StrategyInfo(name = "Tonic Noise", description = "Provides a constant background current with independent Gaussian noise for each neuron.")
public final class TonicNoiseStrategy implements InputStrategy {

    @StrategyParam(key = "base_current", name = "Base Current", description = "Mean background current.")
    private double baseCurrent = 0.0;

    @StrategyParam(key = "noise_std", name = "Noise Standard Deviation", description = "Gaussian standard deviation.")
    @ParamRange(min = 0)
    private double noiseStd = 0.0;

    @StrategyParam(key = "allow_negative", name = "Allow Negative", description = "Whether negative currents are passed to neurons instead of being clamped to 0.")
    private boolean allowNegative = false;

    @StrategyParam(key = "seed", name = "Seed", description = "Numeric random seed for reproducible noise.")
    private Long seed;

    private Random random;

    private TonicNoiseStrategy() {
    }

    @Override
    public void init(int neuronCount) {
        this.random = seed == null ? new Random() : new Random(seed);
    }

    @Override
    public double[] calculateCurrents(InputFrame frame, int targetNeuronCount) {
        if (targetNeuronCount <= 0) {
            return new double[0];
        }

        double[] currents = new double[targetNeuronCount];
        for (int i = 0; i < targetNeuronCount; i++) {
            double current = baseCurrent + noiseStd * random.nextGaussian();
            currents[i] = allowNegative ? current : Math.max(0.0, current);
        }
        return currents;
    }
}
