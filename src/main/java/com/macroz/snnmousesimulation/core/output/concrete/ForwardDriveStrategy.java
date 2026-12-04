package com.macroz.snnmousesimulation.core.output.concrete;

import com.macroz.snnmousesimulation.config.annotation.ParamRange;
import com.macroz.snnmousesimulation.config.annotation.StrategyInfo;
import com.macroz.snnmousesimulation.config.annotation.StrategyParam;
import com.macroz.snnmousesimulation.core.output.OutputStrategy;
import com.macroz.snnmousesimulation.world.AgentEffects;


/**
 * Maps every spike in the assigned population to forward movement.
 */
@StrategyInfo(name = "Forward Drive", description = "Moves the agent forward in proportion to the fraction of spiking neurons.")
public final class ForwardDriveStrategy implements OutputStrategy {

    @StrategyParam(key = "speedPerSecond", name = "Speed Per Second", description = "Maximum forward speed in units per second.")
    @ParamRange(min = 0)
    private double speedPerSecond = 0.5;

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
