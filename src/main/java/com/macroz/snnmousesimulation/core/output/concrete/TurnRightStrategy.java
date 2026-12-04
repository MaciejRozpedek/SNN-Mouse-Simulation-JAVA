package com.macroz.snnmousesimulation.core.output.concrete;

import com.macroz.snnmousesimulation.config.annotation.ParamRange;
import com.macroz.snnmousesimulation.config.annotation.StrategyInfo;
import com.macroz.snnmousesimulation.config.annotation.StrategyParam;
import com.macroz.snnmousesimulation.core.output.OutputStrategy;
import com.macroz.snnmousesimulation.world.AgentEffects;


/** Maps every spike in the assigned population to a negative rotation. */
@StrategyInfo(name = "Turn Right", description = "Turns the agent right in proportion to the fraction of spiking neurons.")
public final class TurnRightStrategy implements OutputStrategy {

    @StrategyParam(key = "turn_rate", name = "Turn Rate", description = "Maximum right turn rate in degrees per second.")
    @ParamRange(min = 0)
    private double rotationDegreesPerSecond = 0.03;

    private TurnRightStrategy() {
    }

    @Override
    public void apply(AgentEffects effects, boolean[] firedLocalIndices, double deltaTimeMs) {
        double spikeCount = 0;
        for (boolean fired : firedLocalIndices) {
            if (fired) {
                spikeCount++;
            }
        }
        if (spikeCount > 0) {
            double deltaTimeSeconds = deltaTimeMs / 1000.0;
            double rotationRateDegrees = -spikeCount * rotationDegreesPerSecond / firedLocalIndices.length;
            effects.move(0.0, Math.toRadians(rotationRateDegrees * deltaTimeSeconds));
        }
    }
}
