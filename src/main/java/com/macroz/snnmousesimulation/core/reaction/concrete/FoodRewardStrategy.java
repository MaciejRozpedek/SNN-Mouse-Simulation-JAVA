package com.macroz.snnmousesimulation.core.reaction.concrete;

import com.macroz.snnmousesimulation.config.annotation.ParamRequired;
import com.macroz.snnmousesimulation.config.annotation.StrategyInfo;
import com.macroz.snnmousesimulation.config.annotation.StrategyParam;
import com.macroz.snnmousesimulation.core.input.InputFrame;
import com.macroz.snnmousesimulation.core.reaction.ReactionStrategy;
import com.macroz.snnmousesimulation.world.AgentEffects;
import com.macroz.snnmousesimulation.world.event.AgentEvent;
import com.macroz.snnmousesimulation.world.event.FoodEaten;

@StrategyInfo(name = "Food Reward", description = "Releases a fixed amount of dopamine every time the agent eats food.")
public class FoodRewardStrategy implements ReactionStrategy {

    @StrategyParam(key = "amount", name = "Amount", description = "Amount of dopamine released when food is eaten.")
    @ParamRequired
    private double amount;

    private FoodRewardStrategy() {
    }

    @Override
    public void apply(InputFrame frame, AgentEffects effects) {
        for (AgentEvent event : frame.events()) {
            if (event instanceof FoodEaten) {
                effects.injectDopamine(amount);
            }
        }
    }
}
