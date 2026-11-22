package com.macroz.snnmousesimulation.registry;

import com.macroz.snnmousesimulation.exception.AgentConfigurationException;
import com.macroz.snnmousesimulation.exception.AgentConfigurationException.StrategyType;
import com.macroz.snnmousesimulation.exception.SnnParseException;
import com.macroz.snnmousesimulation.utility.ConfigParams;
import com.macroz.snnmousesimulation.utility.ConfigValue;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

/**
 * Creates strategies of one kind (e.g. inputs) by their configured type name.
 */
public final class StrategyRegistry<T> {

    private final StrategyType kind;
    private final Map<String, Function<ConfigParams, T>> factories = new HashMap<>();

    public StrategyRegistry(StrategyType kind) {
        this.kind = kind;
    }

    public void register(String type, Function<ConfigParams, T> factory) {
        factories.put(type.toUpperCase(), factory);
    }

    public T create(String type, Map<String, ConfigValue> params, int line, int column) {
        var factory = factories.get(type.toUpperCase());
        if (factory == null) {
            throw new SnnParseException("Unknown " + kind + " type: " + type + ". Available: " + factories.keySet(), line, column);
        }
        try {
            return new ConfigParams(params, line, column).build(factory);
        } catch (SnnParseException e) {
            throw e;
        } catch (Exception e) {
            throw new AgentConfigurationException(kind, type, params, e);
        }
    }
}
