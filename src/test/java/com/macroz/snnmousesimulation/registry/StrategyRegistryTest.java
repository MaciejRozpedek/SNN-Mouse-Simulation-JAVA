package com.macroz.snnmousesimulation.registry;

import com.macroz.snnmousesimulation.config.ConfigValue;
import com.macroz.snnmousesimulation.config.ParamDescription;
import com.macroz.snnmousesimulation.config.ParamKey;
import com.macroz.snnmousesimulation.config.ParamName;
import com.macroz.snnmousesimulation.config.ParamType;
import com.macroz.snnmousesimulation.config.StrategyMetadata;
import com.macroz.snnmousesimulation.config.StrategyName;
import com.macroz.snnmousesimulation.config.StrategyParamInfo;
import com.macroz.snnmousesimulation.exception.AgentConfigurationException.StrategyType;
import com.macroz.snnmousesimulation.exception.SnnParseException;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StrategyRegistryTest {

    @StrategyName("Sample Strategy")
    private static final class SampleStrategy {
        @ParamKey("sampling_rate")
        @ParamName("Sampling Rate")
        @ParamDescription("Sampling rate")
        private double rate;
    }

    @Test
    void reportsUnknownTypeAndMissingParamAtTheEntryPosition() {
        StrategyRegistry<Double> registry = new StrategyRegistry<>(StrategyType.INPUT);
        registry.register("NEEDS_VALUE", params -> params.getRequiredDouble("value").get());

        var unknown = assertThrows(SnnParseException.class, () -> registry.create("OTHER", Map.of(), 7, 3));
        assertTrue(unknown.getMessage().contains("OTHER"), unknown.getMessage());
        assertTrue(unknown.getMessage().contains("line: 7, column: 3"), unknown.getMessage());

        var missing = assertThrows(SnnParseException.class, () -> registry.create("NEEDS_VALUE", Map.of(), 7, 3));
        assertTrue(missing.getMessage().contains("'value'"), missing.getMessage());
        assertTrue(missing.getMessage().contains("line: 7, column: 3"), missing.getMessage());
    }

    @Test
    void describesRegisteredStrategiesInRegistrationOrder() {
        StrategyRegistry<Object> registry = new StrategyRegistry<>(StrategyType.INPUT);
        registry.register("WITH_PARAMS", SampleStrategy.class, params -> new SampleStrategy());
        registry.register("NO_CLASS", params -> new Object());

        Map<String, StrategyMetadata> described = registry.describeAll();
        assertEquals(List.of("WITH_PARAMS", "NO_CLASS"), List.copyOf(described.keySet()));
        assertEquals(new StrategyMetadata(
                "Sample Strategy",
                List.of(new StrategyParamInfo("sampling_rate", "Sampling Rate", ParamType.NUMBER, "Sampling rate", true, null, null, null))
        ), described.get("WITH_PARAMS"));
        assertEquals(new StrategyMetadata("No Class", List.of()), described.get("NO_CLASS"));
    }

    @Test
    void builtInRegistriesExposeMetadataForAllStrategiesWithUiDisplayNames() {
        assertEquals(List.of("GAUSSIAN_VISION", "TONIC_NOISE", "OU_NOISE"),
                List.copyOf(Registries.INPUTS.describeAll().keySet()));
        assertEquals(List.of("POPULATION_DRIVE", "FORWARD_DRIVE", "TURN_LEFT", "TURN_RIGHT"),
                List.copyOf(Registries.OUTPUTS.describeAll().keySet()));
        assertEquals(List.of("FOOD_REWARD"),
                List.copyOf(Registries.REACTIONS.describeAll().keySet()));

        Stream.of(Registries.INPUTS, Registries.OUTPUTS, Registries.REACTIONS)
                .forEach(registry -> registry.describeAll().forEach((type, metadata) -> {
                    assertFalse(metadata.name().contains("_"), metadata.name());
                    assertFalse(metadata.params().isEmpty(), type);
                    Map<String, ConfigValue> sampleValues = new LinkedHashMap<>();
                    for (StrategyParamInfo param : metadata.params()) {
                        assertFalse(param.name().contains("_"), param.name());
                        String sample = switch (param.type()) {
                            case BOOLEAN -> "false";
                            case NUMBER -> "seed".equals(param.key()) ? "1" : "0.5";
                            case STRING -> "sample";
                            case ENUM -> param.enumValues().getFirst();
                        };
                        sampleValues.put(param.key(), new ConfigValue(sample, false, 1, 1));
                    }
                    assertDoesNotThrow(() -> registry.create(type, sampleValues, 1, 1));
                }));

        // Optional strategies instantiate cleanly with defaults, while required params are still enforced.
        Registries.INPUTS.describeAll().keySet()
                .forEach(type -> assertDoesNotThrow(() -> Registries.INPUTS.create(type, Map.of(), 1, 1)));
        Registries.OUTPUTS.describeAll().keySet()
                .forEach(type -> assertDoesNotThrow(() -> Registries.OUTPUTS.create(type, Map.of(), 1, 1)));
        assertThrows(SnnParseException.class, () -> Registries.REACTIONS.create("FOOD_REWARD", Map.of(), 1, 1));
        assertThrows(SnnParseException.class, () -> Registries.INPUTS.create(
                "GAUSSIAN_VISION", Map.of("fov", new ConfigValue("-1", false, 1, 1)), 1, 1));
        assertThrows(SnnParseException.class, () -> Registries.INPUTS.create(
                "OU_NOISE", Map.of("neighbor_correlation", new ConfigValue("1.0", false, 1, 1)), 1, 1));
    }
}
