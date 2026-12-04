package com.macroz.snnmousesimulation.core.output.concrete;

import com.macroz.snnmousesimulation.config.annotation.StrategyInfo;
import com.macroz.snnmousesimulation.config.annotation.StrategyParam;
import com.macroz.snnmousesimulation.core.output.OutputStrategy;
import com.macroz.snnmousesimulation.world.AgentEffects;


@StrategyInfo(name = "Population Drive", description = "Moves the agent: all neurons drive the forward speed, the first half turns left and the second half turns right.")
public class PopulationDriveStrategy implements OutputStrategy {

    @StrategyParam(key = "speed", name = "Speed", description = "Maximum speed in meters per second.")
    private double speedPerSecond = 0.5;

    @StrategyParam(key = "turn_rate", name = "Turn Rate", description = "Maximum turn rate in degrees per second.")
    private double rotationDegreesPerSecond = 90.0;

    private PopulationDriveStrategy() {
    }

    @Override
    public void apply(AgentEffects effects, boolean[] firedLocalIndices, double deltaTimeMs) {
        int count = firedLocalIndices.length;
        if (count < 2) return;

        int midPoint = count / 2;
        int leftSpikes = 0;
        int rightSpikes = 0;

        for (int i = 0; i < midPoint; i++) {
            if (firedLocalIndices[i]) {
                leftSpikes++;
            }
        }

        for (int i = midPoint; i < count; i++) {
            if (firedLocalIndices[i]) {
                rightSpikes++;
            }
        }

        int totalSpikes = leftSpikes + rightSpikes;

        double forwardSpeed = totalSpikes * (speedPerSecond / count);

        double rotationRateDegrees = 2.0 * (leftSpikes - rightSpikes) * rotationDegreesPerSecond / count;

        if (forwardSpeed > 0 || Math.abs(rotationRateDegrees) > 0) {
            double deltaTimeSeconds = deltaTimeMs / 1000.0;
            double rotationRadians = Math.toRadians(rotationRateDegrees * deltaTimeSeconds);
            effects.move(forwardSpeed * deltaTimeSeconds, rotationRadians);
        }
    }
}
