package com.macroz.snnmousesimulation.config;

import java.util.List;

/**
 * Metadata describing a strategy type and its configurable parameters.
 */
public record StrategyMetadata(
        String name,
        String description,
        List<StrategyParamInfo> params
) {
}
