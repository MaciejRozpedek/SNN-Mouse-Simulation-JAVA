package com.macroz.snnmousesimulation.core.output.concrete;

import com.macroz.snnmousesimulation.config.ParamDefault;
import com.macroz.snnmousesimulation.config.ParamDescription;
import com.macroz.snnmousesimulation.config.ParamKey;
import com.macroz.snnmousesimulation.config.ParamName;
import com.macroz.snnmousesimulation.config.ParamRange;
import com.macroz.snnmousesimulation.config.StrategyName;
import com.macroz.snnmousesimulation.core.output.OutputStrategy;
import com.macroz.snnmousesimulation.world.AgentEffects;


/**
 * Maps every spike in the assigned population to forward movement.
 */
@StrategyName("Forward Drive")
public final class ForwardDriveStrategy implements OutputStrategy {

    @ParamKey("speedPerSecond")
    @ParamName("Speed Per Second")
    @ParamDescription("Maximum forward speed in units per second.")
    @ParamDefault("0.5")
    @ParamRange(min = 0)
    private double speedPerSecond;

    private ForwardDriveStrategy() {
    }

    @Override
    public void apply(AgentEffects effects, boolean[] firedLocalIndices, double deltaTimeMs) {
        int spikeCount = 0;
        for (boolean fired : firedLocalIndices) {
            if (fired) {
                spikeCount++;
            }
        }
        if (spikeCount > 0) {
            double forwardSpeed = speedPerSecond * spikeCount / firedLocalIndices.length;
            double deltaTimeSeconds = deltaTimeMs / 1000.0;
            effects.move(forwardSpeed * deltaTimeSeconds, 0.0);
        }
    }
}
