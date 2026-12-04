package com.macroz.snnmousesimulation.api;

import com.macroz.snnmousesimulation.config.metadata.StrategyMetadata;

import java.util.Map;

/**
 * Available strategies and their YAML parameter metadata for all strategy categories.
 */
public record StrategiesMetadataResponse(
        Map<String, StrategyMetadata> inputs,
        Map<String, StrategyMetadata> outputs,
        Map<String, StrategyMetadata> reactions
) {
}
