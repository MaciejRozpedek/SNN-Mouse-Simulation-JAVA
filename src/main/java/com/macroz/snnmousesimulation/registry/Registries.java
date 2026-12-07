package com.macroz.snnmousesimulation.registry;

import com.macroz.snnmousesimulation.core.input.InputStrategy;
import com.macroz.snnmousesimulation.core.input.concrete.GaussianVisionStrategy;
import com.macroz.snnmousesimulation.core.input.concrete.OrnsteinUhlenbeckNoiseStrategy;
import com.macroz.snnmousesimulation.core.input.concrete.TonicNoiseStrategy;
import com.macroz.snnmousesimulation.core.input.concrete.EvansExploratoryStrategy;
import com.macroz.snnmousesimulation.core.input.concrete.EvansVisionStrategy;
import com.macroz.snnmousesimulation.core.output.OutputStrategy;
import com.macroz.snnmousesimulation.core.output.concrete.ForwardDriveStrategy;
import com.macroz.snnmousesimulation.core.output.concrete.PopulationDriveStrategy;
import com.macroz.snnmousesimulation.core.output.concrete.TurnLeftStrategy;
import com.macroz.snnmousesimulation.core.output.concrete.TurnRightStrategy;
import com.macroz.snnmousesimulation.core.output.concrete.EvansDriveStrategy;
import com.macroz.snnmousesimulation.core.reaction.ReactionStrategy;
import com.macroz.snnmousesimulation.core.reaction.concrete.DopamineOnEatStrategy;
import com.macroz.snnmousesimulation.core.reaction.concrete.DopamineOnEnterStrategy;
import com.macroz.snnmousesimulation.exception.AgentConfigurationException.StrategyType;

/**
 * All extension points of the simulation. Built-in types are registered here; custom types
 * can be registered the same way before the simulation is created.
 */
public final class Registries {

    public static final StrategyRegistry<InputStrategy> INPUTS = new StrategyRegistry<>(StrategyType.INPUT);
    public static final StrategyRegistry<OutputStrategy> OUTPUTS = new StrategyRegistry<>(StrategyType.OUTPUT);
    public static final StrategyRegistry<ReactionStrategy> REACTIONS = new StrategyRegistry<>(StrategyType.REACTION);

    static {
        INPUTS.register("GAUSSIAN_VISION", GaussianVisionStrategy.class);
        INPUTS.register("TONIC_NOISE", TonicNoiseStrategy.class);
        INPUTS.register("OU_NOISE", OrnsteinUhlenbeckNoiseStrategy.class);
        INPUTS.register("EVANS_VISION", EvansVisionStrategy.class);
        INPUTS.register("EVANS_EXPLORE", EvansExploratoryStrategy.class);

        OUTPUTS.register("POPULATION_DRIVE", PopulationDriveStrategy.class);
        OUTPUTS.register("FORWARD_DRIVE", ForwardDriveStrategy.class);
        OUTPUTS.register("TURN_LEFT", TurnLeftStrategy.class);
        OUTPUTS.register("TURN_RIGHT", TurnRightStrategy.class);
        OUTPUTS.register("EVANS_DRIVE", EvansDriveStrategy.class);

        REACTIONS.register("DOPAMINE_ON_EAT", DopamineOnEatStrategy.class);
        REACTIONS.register("DOPAMINE_ON_ENTER", DopamineOnEnterStrategy.class);
    }

    private Registries() {
    }
}
