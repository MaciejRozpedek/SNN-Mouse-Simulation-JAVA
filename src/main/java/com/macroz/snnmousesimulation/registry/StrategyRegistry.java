package com.macroz.snnmousesimulation.registry;

import com.macroz.snnmousesimulation.config.AnnotatedStrategyFactory;
import com.macroz.snnmousesimulation.config.ConfigParams;
import com.macroz.snnmousesimulation.config.ConfigValue;
import com.macroz.snnmousesimulation.config.StrategyMetadata;
import com.macroz.snnmousesimulation.config.StrategyParamExtractor;
import com.macroz.snnmousesimulation.config.StrategyParamInfo;
import com.macroz.snnmousesimulation.exception.AgentConfigurationException;
import com.macroz.snnmousesimulation.exception.AgentConfigurationException.StrategyType;
import com.macroz.snnmousesimulation.exception.SnnParseException;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Creates strategies of one kind (e.g. inputs) by their configured type name
 * and exposes their metadata.
 */
public final class StrategyRegistry<T> {

    private record Entry<T>(Function<ConfigParams, ? extends T> factory, StrategyMetadata metadata) {
    }

    private final StrategyType kind;
    private final Map<String, Entry<T>> entries = new LinkedHashMap<>();

    public StrategyRegistry(StrategyType kind) {
        this.kind = kind;
    }

    public void register(String type, Function<ConfigParams, ? extends T> factory) {
        String normalizedType = type.toUpperCase();
        StrategyMetadata metadata = new StrategyMetadata(
                StrategyParamExtractor.extractStrategyName(normalizedType, null),
                List.of());
        entries.put(normalizedType, new Entry<>(factory, metadata));
    }

    public <S extends T> void register(String type, Class<S> strategyClass) {
        register(type, strategyClass, AnnotatedStrategyFactory.forClass(strategyClass));
    }

    public <S extends T> void register(String type, Class<S> strategyClass, Function<ConfigParams, S> factory) {
        String normalizedType = type.toUpperCase();
        String strategyName = StrategyParamExtractor.extractStrategyName(normalizedType, strategyClass);
        List<StrategyParamInfo> params = StrategyParamExtractor.extract(strategyClass);
        entries.put(normalizedType, new Entry<>(factory, new StrategyMetadata(strategyName, params)));
    }

    public Map<String, StrategyMetadata> describeAll() {
        Map<String, StrategyMetadata> result = new LinkedHashMap<>();
        entries.forEach((type, entry) -> result.put(type, entry.metadata()));
        return Collections.unmodifiableMap(result);
    }

    public T create(String type, Map<String, ConfigValue> params, int line, int column) {
        var entry = entries.get(type.toUpperCase());
        if (entry == null) {
            throw new SnnParseException("Unknown " + kind + " type: " + type + ". Available: " + entries.keySet(), line, column);
        }
        try {
            return new ConfigParams(params, line, column).build(entry.factory());
        } catch (SnnParseException e) {
            throw e;
        } catch (Exception e) {
            throw new AgentConfigurationException(kind, type, params, e);
        }
    }
}
