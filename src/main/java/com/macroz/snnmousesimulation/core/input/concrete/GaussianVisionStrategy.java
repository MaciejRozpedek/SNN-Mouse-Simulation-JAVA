package com.macroz.snnmousesimulation.core.input.concrete;

import com.macroz.snnmousesimulation.config.ParamDefault;
import com.macroz.snnmousesimulation.config.ParamDescription;
import com.macroz.snnmousesimulation.config.ParamKey;
import com.macroz.snnmousesimulation.config.ParamName;
import com.macroz.snnmousesimulation.config.ParamRange;
import com.macroz.snnmousesimulation.config.StrategyName;
import com.macroz.snnmousesimulation.core.input.InputFrame;
import com.macroz.snnmousesimulation.core.input.InputStrategy;
import com.macroz.snnmousesimulation.world.AgentView;
import com.macroz.snnmousesimulation.world.Food;
import com.macroz.snnmousesimulation.world.Geometry;
import jakarta.annotation.PostConstruct;

@StrategyName("Gaussian Vision")
public class GaussianVisionStrategy implements InputStrategy {

    @ParamKey("fov")
    @ParamName("Field of View")
    @ParamDescription("Field of view in degrees.")
    @ParamDefault("120.0")
    @ParamRange(min = 0, minInclusive = false)
    private double fovDegrees;

    @ParamKey("range")
    @ParamName("Range")
    @ParamDescription("Maximum food detection distance.")
    @ParamDefault("200.0")
    @ParamRange(min = 0, minInclusive = false)
    private double maxRange;

    @ParamKey("overlap_factor")
    @ParamName("Overlap Factor")
    @ParamDescription("Width of neighboring angular tuning curves.")
    @ParamDefault("1.5")
    @ParamRange(min = 0, minInclusive = false)
    private double OVERLAP_FACTOR;

    @ParamKey("max_current")
    @ParamName("Max Current")
    @ParamDescription("Current produced by food at zero distance.")
    @ParamDefault("10.0")
    private double MAX_CURRENT;

    private double fovRadians;
    private double maxRangeSq;
    private double halfFov;

    private GaussianVisionStrategy() {
    }

    @PostConstruct
    private void initDerived() {
        this.fovRadians = Math.toRadians(fovDegrees);
        this.halfFov = this.fovRadians / 2.0;
        this.maxRangeSq = maxRange * maxRange;
    }

    @Override
    public double[] calculateCurrents(InputFrame frame, int targetNeuronCount) {
        if (targetNeuronCount <= 0) return new double[0];

        double[] currents = new double[targetNeuronCount];
        AgentView agent = frame.agent();
        Geometry geometry = frame.world().geometry();

        double sigma = (fovRadians / targetNeuronCount) * OVERLAP_FACTOR;
        double sigmaSq2 = 2 * sigma * sigma;

        for (Food food : frame.world().food()) {
            double dx = geometry.dx(agent.x(), food.x());
            double dy = geometry.dy(agent.y(), food.y());
            double distSq = dx * dx + dy * dy;

            if (distSq > maxRangeSq) continue;

            double globalAngleToFood = Math.atan2(dy, dx);
            double relativeAngle = normalizeAngle(globalAngleToFood - agent.angle());

            if (Math.abs(relativeAngle) > halfFov) continue;

            double distance = Math.sqrt(distSq);

            double proximity = 1.0 - (distance / maxRange);
            double signalStrength = MAX_CURRENT * (proximity * proximity);

            for (int i = 0; i < targetNeuronCount; i++) {
                double preferredAngle = calculatePreferredAngle(i, targetNeuronCount);
                double angleDifference = relativeAngle - preferredAngle;

                double activation = Math.exp(-(angleDifference * angleDifference) / sigmaSq2);

                currents[i] += signalStrength * activation;
            }
        }

        return currents;
    }

    private double calculatePreferredAngle(int neuronIndex, int totalNeurons) {
        if (totalNeurons == 1) return 0.0;
        double t = (double) neuronIndex / (totalNeurons - 1);
        return -halfFov + (t * fovRadians);
    }

    private double normalizeAngle(double angle) {
        while (angle > Math.PI) angle -= 2 * Math.PI;
        while (angle < -Math.PI) angle += 2 * Math.PI;
        return angle;
    }
}
