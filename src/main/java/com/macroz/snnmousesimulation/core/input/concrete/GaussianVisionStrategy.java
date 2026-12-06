package com.macroz.snnmousesimulation.core.input.concrete;

import com.macroz.snnmousesimulation.config.annotation.ParamRange;
import com.macroz.snnmousesimulation.config.annotation.ParamRequired;
import com.macroz.snnmousesimulation.config.annotation.StrategyInfo;
import com.macroz.snnmousesimulation.config.annotation.StrategyParam;
import com.macroz.snnmousesimulation.core.input.InputFrame;
import com.macroz.snnmousesimulation.core.input.InputStrategy;
import com.macroz.snnmousesimulation.world.Geometry;
import com.macroz.snnmousesimulation.world.ObjectKind;
import com.macroz.snnmousesimulation.world.WorldObject;
import com.macroz.snnmousesimulation.world.view.AgentView;

@StrategyInfo(name = "Gaussian Vision", description = "Converts visible objects of one kind into angle-selective currents.")
public class GaussianVisionStrategy implements InputStrategy {

    @StrategyParam(key = "fov", name = "Field of View", description = "Field of view in degrees.")
    @ParamRange(min = 0, minInclusive = false)
    private double fovDegrees = 120.0;

    @StrategyParam(key = "range", name = "Range", description = "Maximum object detection distance.")
    @ParamRange(min = 0, minInclusive = false)
    private double maxRange = 200.0;

    @StrategyParam(key = "overlap_factor", name = "Overlap Factor", description = "Width of neighboring angular tuning curves.")
    @ParamRange(min = 0, minInclusive = false)
    private double OVERLAP_FACTOR = 1.5;

    @StrategyParam(key = "max_current", name = "Max Current", description = "Current produced by an object at zero distance.")
    private double MAX_CURRENT = 10.0;

    @StrategyParam(key = "object", name = "Object", description = "Kind of objects this vision sees.")
    @ParamRequired
    private ObjectKind objectKind;

    private double fovRadians;
    private double maxRangeSq;
    private double halfFov;

    private GaussianVisionStrategy() {
    }

    @Override
    public void init(int neuronCount) {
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

        for (WorldObject object : frame.world().objects(objectKind)) {
            double dx = geometry.dx(agent.x(), object.x());
            double dy = geometry.dy(agent.y(), object.y());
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
