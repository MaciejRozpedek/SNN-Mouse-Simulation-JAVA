package com.macroz.snnmousesimulation.core.reaction.concrete;

import com.macroz.snnmousesimulation.config.ParamDescription;
import com.macroz.snnmousesimulation.config.ParamKey;
import com.macroz.snnmousesimulation.config.ParamName;
import com.macroz.snnmousesimulation.config.ParamRequired;
import com.macroz.snnmousesimulation.config.StrategyName;
import com.macroz.snnmousesimulation.core.input.InputFrame;
import com.macroz.snnmousesimulation.core.reaction.ReactionStrategy;
import com.macroz.snnmousesimulation.world.AgentEffects;
import com.macroz.snnmousesimulation.world.AgentEvent;
import com.macroz.snnmousesimulation.world.FoodEaten;

@StrategyName("Food Reward")
public class FoodRewardStrategy implements ReactionStrategy {

    @ParamKey("amount")
    @ParamName("Amount")
    @ParamDescription("Amount of dopamine released when food is eaten.")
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
