package com.macroz.snnmousesimulation.core.output.concrete;

import com.macroz.snnmousesimulation.config.ParamDefault;
import com.macroz.snnmousesimulation.config.ParamDescription;
import com.macroz.snnmousesimulation.config.ParamKey;
import com.macroz.snnmousesimulation.config.ParamName;
import com.macroz.snnmousesimulation.config.StrategyName;
import com.macroz.snnmousesimulation.core.output.OutputStrategy;
import com.macroz.snnmousesimulation.world.AgentEffects;


@StrategyName("Population Drive")
public class PopulationDriveStrategy implements OutputStrategy {

    @ParamKey("speed")
    @ParamName("Speed")
    @ParamDescription("Maximum speed in meters per second.")
    @ParamDefault("0.5")
    private double speedPerSecond;

    @ParamKey("turn_rate")
    @ParamName("Turn Rate")
    @ParamDescription("Maximum turn rate in degrees per second.")
    @ParamDefault("90.0")
    private double rotationDegreesPerSecond;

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
