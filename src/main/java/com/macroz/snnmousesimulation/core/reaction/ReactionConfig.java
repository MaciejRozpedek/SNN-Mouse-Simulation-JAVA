package com.macroz.snnmousesimulation.core.reaction;

import com.macroz.snnmousesimulation.config.ConfigValue;

import java.util.Map;

public record ReactionConfig(
        String name,
        String reactionType,
        Map<String, ConfigValue> params,
        int line,
        int column
) {}
