package com.macroz.snnmousesimulation.core.output;

import com.macroz.snnmousesimulation.config.ConfigValue;

import java.util.Map;

public record OutputConfig(
    String name,
    String outputType,
    int[] sourceNeuronIndices,
    Map<String, ConfigValue> params,
    int line,
    int column
) {}