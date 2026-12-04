package com.macroz.snnmousesimulation.core.input.concrete;

import com.macroz.snnmousesimulation.config.annotation.ParamRange;
import com.macroz.snnmousesimulation.config.annotation.StrategyInfo;
import com.macroz.snnmousesimulation.config.annotation.StrategyParam;
import com.macroz.snnmousesimulation.core.input.InputFrame;
import com.macroz.snnmousesimulation.core.input.InputStrategy;

import java.util.Random;

/**
 * Injects a base current with temporally correlated Ornstein-Uhlenbeck noise,
 * optionally correlated between neighboring neurons.
 */
@StrategyInfo(name = "Ornstein-Uhlenbeck Noise", description = "Provides a base current with temporally correlated Ornstein-Uhlenbeck noise.")
public final class OrnsteinUhlenbeckNoiseStrategy implements InputStrategy {

    @StrategyParam(key = "base_current", name = "Base Current", description = "Mean background current.")
    private double baseCurrent = 0.0;

    @StrategyParam(key = "noise_std", name = "Noise Standard Deviation", description = "Stationary standard deviation of the noise.")
    @ParamRange(min = 0)
    private double noiseStd = 0.0;

    @StrategyParam(key = "tau_ms", name = "Time Constant (ms)", description = "Noise time constant in milliseconds.")
    @ParamRange(min = 0, minInclusive = false)
    private double tauMs = 20.0;

    @StrategyParam(key = "neighbor_correlation", name = "Neighbor Correlation", description = "Noise correlation between neighboring neurons.")
    @ParamRange(min = 0, max = 1, maxInclusive = false)
    private double neighborCorrelation = 0.0;

    @StrategyParam(key = "allow_negative", name = "Allow Negative", description = "Whether negative currents passed to neurons are allowed instead of clamped to 0.")
    private boolean allowNegative = false;

    @StrategyParam(key = "seed", name = "Seed", description = "Numeric random seed for reproducible noise.")
    private Long seed;

    private double independentFactor;
    private Random random;

    private double[] deviations;
    private double[] noise;
    private double decay;
    private double noiseScale;

    private OrnsteinUhlenbeckNoiseStrategy() {
    }

    @Override
    public void init(int neuronCount) {
        this.independentFactor = Math.sqrt(1.0 - neighborCorrelation * neighborCorrelation);
        this.random = seed == null ? new Random() : new Random(seed);
    }

    @Override
    public double[] calculateCurrents(InputFrame frame, int targetNeuronCount) {
        if (targetNeuronCount <= 0) {
            return new double[0];
        }
        if (deviations == null) {
            init(frame.deltaTimeMs(), targetNeuronCount);
        } else if (targetNeuronCount != deviations.length) {
            throw new IllegalArgumentException("Target neuron count must not change.");
        }

        fillCorrelatedNoise();

        double[] currents = new double[targetNeuronCount];
        for (int i = 0; i < targetNeuronCount; i++) {
            deviations[i] = deviations[i] * decay + noiseScale * noise[i];
            double current = baseCurrent + deviations[i];
            currents[i] = allowNegative ? current : Math.max(0.0, current);
        }
        return currents;
    }

    private void init(double dt, int targetNeuronCount) {
        decay = Math.exp(-dt / tauMs);
        noiseScale = noiseStd * Math.sqrt(1.0 - decay * decay);
        noise = new double[targetNeuronCount];
        deviations = new double[targetNeuronCount];

        // Start from the stationary distribution to skip the warm-up phase.
        fillCorrelatedNoise();
        for (int i = 0; i < targetNeuronCount; i++) {
            deviations[i] = noiseStd * noise[i];
        }
    }

    private void fillCorrelatedNoise() {
        double value = random.nextGaussian();
        noise[0] = value;
        for (int i = 1; i < noise.length; i++) {
            value = neighborCorrelation * value + independentFactor * random.nextGaussian();
            noise[i] = value;
        }
    }
}
