package com.macroz.snnmousesimulation.config.metadata;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

/**
 * Metadata describing a single YAML parameter supported by a strategy.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record StrategyParamInfo(
        String key,
        String name,
        ParamType type,
        String description,
        boolean required,
        Object defaultValue,
        List<String> enumValues,
        ParamRangeInfo range
) {
}
