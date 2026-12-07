package com.macroz.snnmousesimulation.core.output.concrete;

import com.macroz.snnmousesimulation.config.annotation.ParamRange;
import com.macroz.snnmousesimulation.config.annotation.StrategyInfo;
import com.macroz.snnmousesimulation.config.annotation.StrategyParam;
import com.macroz.snnmousesimulation.core.output.OutputStrategy;
import com.macroz.snnmousesimulation.world.AgentEffects;

@StrategyInfo(
    name = "Evans Motor Drive",
    description = "Accumulates left and right motor spikes over a cycle and applies differential-drive movement."
)
public class EvansDriveStrategy implements OutputStrategy {

    @StrategyParam(key = "v_max_per_s", name = "Max Speed (px/s)", description = "Wheel speed for the winning side in pixels per second.")
    @ParamRange(min = 0)
    private double vMaxPerSecond = 312.0;

    @StrategyParam(key = "v_min_per_s", name = "Min Speed (px/s)", description = "Wheel speed for the non-winning side in pixels per second.")
    @ParamRange(min = 0)
    private double vMinPerSecond = 250.0;

    @StrategyParam(key = "wheel_base_px", name = "Wheel Base (px)", description = "Distance between the left and right wheels in pixels.")
    @ParamRange(min = 0, minInclusive = false)
    private double wheelBasePx = 10.0;

    @StrategyParam(key = "cycle_ms", name = "Cycle Duration (ms)", description = "Spike accumulation window duration in milliseconds.")
    @ParamRange(min = 0)
    private long cycleMs = 70L;

    private int leftSpikes = 0;
    private int rightSpikes = 0;
    private double cycleElapsedMs = 0.0;

    private EvansDriveStrategy() {
    }

    @Override
    public void apply(AgentEffects effects, boolean[] firedLocalIndices, double deltaTimeMs) {
        int neuronCount = firedLocalIndices.length;
        if (neuronCount < 2) return;

        int midPoint = neuronCount / 2;
        for (int i = 0; i < midPoint; i++) {
            if (firedLocalIndices[i]) leftSpikes++;
        }
        for (int i = midPoint; i < neuronCount; i++) {
            if (firedLocalIndices[i]) rightSpikes++;
        }
        cycleElapsedMs += deltaTimeMs;

        if (cycleElapsedMs + 1e-9 < cycleMs) return;

        double dtSeconds = cycleElapsedMs / 1000.0;
        int spikeComparison = Integer.compare(leftSpikes, rightSpikes);
        double vLeft = spikeComparison > 0 ? vMaxPerSecond : vMinPerSecond;
        double vRight = spikeComparison > 0 ? vMinPerSecond
                : spikeComparison < 0 ? vMaxPerSecond : 0.5 * (vMaxPerSecond + vMinPerSecond);

        double velocity = 0.5 * (vLeft + vRight);
        double angularVelocity = (vLeft - vRight) / wheelBasePx;

        double deltaAngle = angularVelocity * dtSeconds;
        double dx;
        double dy;
        if (Math.abs(deltaAngle) < 1e-9) {
            double distance = velocity * dtSeconds;
            dx = distance * Math.cos(effects.getAngle());
            dy = distance * Math.sin(effects.getAngle());
        } else {
            double theta0 = effects.getAngle();
            double theta1 = theta0 + deltaAngle;
            double radius = velocity / angularVelocity;
            dx = radius * (Math.sin(theta1) - Math.sin(theta0));
            dy = -radius * (Math.cos(theta1) - Math.cos(theta0));
        }
        effects.move(Math.hypot(dx, dy), deltaAngle);

        leftSpikes = 0;
        rightSpikes = 0;
        cycleElapsedMs = 0.0;
    }
}
