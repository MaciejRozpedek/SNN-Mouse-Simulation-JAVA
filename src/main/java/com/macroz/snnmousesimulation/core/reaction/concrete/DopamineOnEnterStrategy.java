package com.macroz.snnmousesimulation.core.reaction.concrete;

import com.macroz.snnmousesimulation.config.annotation.ParamRequired;
import com.macroz.snnmousesimulation.config.annotation.StrategyInfo;
import com.macroz.snnmousesimulation.config.annotation.StrategyParam;
import com.macroz.snnmousesimulation.core.input.InputFrame;
import com.macroz.snnmousesimulation.core.reaction.ReactionStrategy;
import com.macroz.snnmousesimulation.world.AgentEffects;
import com.macroz.snnmousesimulation.world.ObjectKind;
import com.macroz.snnmousesimulation.world.event.AgentEvent;
import com.macroz.snnmousesimulation.world.event.ObjectEntered;

@StrategyInfo(name = "Dopamine On Enter", description = "Releases a fixed amount of dopamine every time the agent enters an object of one kind.")
public class DopamineOnEnterStrategy implements ReactionStrategy {

    @StrategyParam(key = "object", name = "Object", description = "Kind of object whose entering releases dopamine.")
    @ParamRequired
    private ObjectKind object;

    @StrategyParam(key = "amount", name = "Amount", description = "Amount of dopamine released for each entering.")
    @ParamRequired
    private double amount;

    private DopamineOnEnterStrategy() {
    }

    @Override
    public void apply(InputFrame frame, AgentEffects effects) {
        for (AgentEvent event : frame.events()) {
            if (event instanceof ObjectEntered entered && entered.kind() == object) {
                effects.injectDopamine(amount);
            }
        }
    }
}
