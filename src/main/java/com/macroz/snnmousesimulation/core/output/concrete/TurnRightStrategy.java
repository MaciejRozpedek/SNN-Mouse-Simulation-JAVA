package com.macroz.snnmousesimulation.core.output.concrete;

import com.macroz.snnmousesimulation.config.ParamDefault;
import com.macroz.snnmousesimulation.config.ParamDescription;
import com.macroz.snnmousesimulation.config.ParamKey;
import com.macroz.snnmousesimulation.config.ParamName;
import com.macroz.snnmousesimulation.config.ParamRange;
import com.macroz.snnmousesimulation.config.StrategyName;
import com.macroz.snnmousesimulation.core.output.OutputStrategy;
import com.macroz.snnmousesimulation.world.AgentEffects;


/** Maps every spike in the assigned population to a negative rotation. */
@StrategyName("Turn Right")
public final class TurnRightStrategy implements OutputStrategy {

    @ParamKey("turn_rate")
    @ParamName("Turn Rate")
    @ParamDescription("Maximum right turn rate in degrees per second.")
    @ParamDefault("0.03")
    @ParamRange(min = 0)
    private double rotationDegreesPerSecond;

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
