package com.macroz.snnmousesimulation.core.input.concrete;

import com.macroz.snnmousesimulation.config.annotation.ParamRange;
import com.macroz.snnmousesimulation.config.annotation.ParamRequired;
import com.macroz.snnmousesimulation.config.annotation.StrategyInfo;
import com.macroz.snnmousesimulation.config.annotation.StrategyParam;
import com.macroz.snnmousesimulation.core.input.InputFrame;
import com.macroz.snnmousesimulation.core.input.InputStrategy;
import com.macroz.snnmousesimulation.world.Geometry;
import com.macroz.snnmousesimulation.world.view.AgentView;
import com.macroz.snnmousesimulation.world.WorldObject;
import com.macroz.snnmousesimulation.world.ObjectKind;

import java.util.Random;

@StrategyInfo(
    name = "Evans Vision",
    description = "Converts the closest food within a winner-take-all field of view into cyclic Poisson-sampled currents."
)
public class EvansVisionStrategy implements InputStrategy {

    @StrategyParam(key = "range_current_gain", name = "Range Current Gain", description = "Mean Poisson current multiplier at zero distance.")
    @ParamRange(min = 0)
    private double rangeCurrentGain = 30.0;

    @StrategyParam(key = "range", name = "Range", description = "Maximum food detection distance.")
    @ParamRange(min = 0, minInclusive = false)
    private double maxRange = 300.0;

    @StrategyParam(key = "fov", name = "Field of View", description = "Field of view in degrees.")
    @ParamRange(min = 0, minInclusive = false)
    private double fovDegrees = 90.0;

    @StrategyParam(key = "center_angle", name = "Center Angle", description = "Center angle of this receptor's FOV in degrees.")
    private double centerAngleDegrees = 0.0;

    @StrategyParam(key = "partner_center_angle", name = "Partner Center Angle", description = "Center angle of the competing partner receptor's FOV in degrees.")
    private double partnerCenterAngleDegrees = 0.0;

    @StrategyParam(key = "object_radius", name = "Object Radius", description = "Effective radius subtracted from food distance.")
    @ParamRange(min = 0)
    private double objectRadius = 0.0;

    @StrategyParam(key = "cycle_ms", name = "Cycle Duration (ms)", description = "Interval in milliseconds between active stimulus cycles.")
    @ParamRange(min = 0, minInclusive = false)
    private double cycleMs = 70.0;

    @StrategyParam(key = "seed", name = "Random Seed", description = "Optional seed for Poisson sampling.")
    private Long seed = null;

    @StrategyParam(key = "object", name = "Object", description = "Kind of objects this vision sees.")
    @ParamRequired
    private ObjectKind objectKind;

    private double halfFov;
    private double centerAngleRadians;
    private double partnerCenterAngleRadians;
    private Random random;
    private long lastCycleStart;

    private EvansVisionStrategy() {
    }

    @Override
    public void init(int neuronCount) {
        this.halfFov = Math.toRadians(fovDegrees) / 2.0;
        this.centerAngleRadians = Math.toRadians(centerAngleDegrees);
        this.partnerCenterAngleRadians = Math.toRadians(partnerCenterAngleDegrees);
        this.random = (seed == null) ? new Random() : new Random(seed);
        this.lastCycleStart = -1;
    }

    @Override
    public double[] calculateCurrents(InputFrame frame, int targetNeuronCount) {
        if (targetNeuronCount <= 0) return new double[0];

        double[] currents = new double[targetNeuronCount];

        long cycleStart = (long) (frame.simulationTimeMs() - (frame.simulationTimeMs() % cycleMs));
        if (cycleStart == lastCycleStart) {
            return currents;
        }
        lastCycleStart = cycleStart;

        double wtaSignal = calculateWtaValue(frame);
        if (wtaSignal <= 0.0) return currents;

        double meanCurrent = rangeCurrentGain * wtaSignal;
        for (int i = 0; i < targetNeuronCount; i++) {
            currents[i] = poissonDraw(random, meanCurrent);
        }

        return currents;
    }

    private double calculateWtaValue(InputFrame frame) {
        double own = calculateRawValue(frame, centerAngleRadians);
        double partner = calculateRawValue(frame, partnerCenterAngleRadians);

        if (own > 0.0 && partner > 0.0 && partner >= own) {
            return 0.0;
        }
        return own;
    }

    private double calculateRawValue(InputFrame frame, double centerAngle) {
        AgentView agent = frame.agent();
        Geometry geometry = frame.world().geometry();

        double best = 0.0;
        for (WorldObject object : frame.world().objects(objectKind)) {
            double dx = geometry.dx(agent.x(), object.x());
            double dy = geometry.dy(agent.y(), object.y());
            double distance = Math.sqrt(dx * dx + dy * dy) - objectRadius;

            if (distance < 0.0) distance = 0.0;
            if (distance >= maxRange) continue;

            double globalAngleToObject = Math.atan2(dy, dx);
            double relativeAngle = normalizeAngle(globalAngleToObject - agent.angle());

            if (Math.abs(relativeAngle - centerAngle) > halfFov) continue;

            double proximity = 1.0 - (distance / maxRange);
            if (proximity > best) best = proximity;
        }
        return best;
    }

    private double normalizeAngle(double angle) {
        while (angle > Math.PI) angle -= 2 * Math.PI;
        while (angle < -Math.PI) angle += 2 * Math.PI;
        return angle;
    }

    static long poissonDraw(Random rng, double mean) {
        if (mean <= 0.0) return 0;
        if (mean > 6_000.0) {
            return Math.max(0, Math.round(mean + Math.sqrt(mean) * rng.nextGaussian()));
        }
        double limit = Math.exp(-mean);
        long k = 0;
        double product = 1.0;
        do {
            k++;
            product *= rng.nextDouble();
        } while (product > limit);
        return k - 1;
    }
}
