package com.macroz.snnmousesimulation.core.input.concrete;

import com.macroz.snnmousesimulation.config.ParamDefault;
import com.macroz.snnmousesimulation.config.ParamDescription;
import com.macroz.snnmousesimulation.config.ParamKey;
import com.macroz.snnmousesimulation.config.ParamName;
import com.macroz.snnmousesimulation.config.ParamRange;
import com.macroz.snnmousesimulation.config.StrategyName;
import com.macroz.snnmousesimulation.core.input.InputFrame;
import com.macroz.snnmousesimulation.core.input.InputStrategy;
import jakarta.annotation.PostConstruct;

import java.util.Random;

/**
 * Injects a constant background current with independent Gaussian noise.
 */
@StrategyName("Tonic Noise")
public final class TonicNoiseStrategy implements InputStrategy {

    @ParamKey("base_current")
    @ParamName("Base Current")
    @ParamDescription("Mean background current.")
    @ParamDefault("0.0")
    private double baseCurrent;

    @ParamKey("noise_std")
    @ParamName("Noise Standard Deviation")
    @ParamDescription("Gaussian standard deviation.")
    @ParamDefault("0.0")
    @ParamRange(min = 0)
    private double noiseStd;

    @ParamKey("allow_negative")
    @ParamName("Allow Negative")
    @ParamDescription("Whether negative currents are passed to neurons instead of being clamped to 0.")
    @ParamDefault("false")
    private boolean allowNegative;

    @ParamKey("seed")
    @ParamName("Seed")
    @ParamDescription("Numeric random seed for reproducible noise.")
    private Long seed;

    private Random random;

    private TonicNoiseStrategy() {
    }

    public TonicNoiseStrategy(double baseCurrent, double noiseStd, boolean allowNegative, Long seed) {
        this.baseCurrent = baseCurrent;
        this.noiseStd = noiseStd;
        this.allowNegative = allowNegative;
        this.seed = seed;
        initDerived();
    }

    @PostConstruct
    private void initDerived() {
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
