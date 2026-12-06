package com.macroz.snnmousesimulation.registry;

import com.macroz.snnmousesimulation.config.ConfigValue;
import com.macroz.snnmousesimulation.config.annotation.ParamRequired;
import com.macroz.snnmousesimulation.config.annotation.StrategyInfo;
import com.macroz.snnmousesimulation.config.annotation.StrategyParam;
import com.macroz.snnmousesimulation.config.metadata.ParamType;
import com.macroz.snnmousesimulation.config.metadata.StrategyMetadata;
import com.macroz.snnmousesimulation.config.metadata.StrategyParamInfo;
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

    @StrategyInfo(name = "Sample Strategy", description = "Sample description.")
    private static final class SampleStrategy {
        @StrategyParam(key = "sampling_rate", name = "Sampling Rate", description = "Sampling rate")
        @ParamRequired
        private double rate;
    }

    @StrategyInfo(name = "Needs Value", description = "Needs a value.")
    private static final class NeedsValueStrategy {
        @StrategyParam(key = "value", name = "Value", description = "Value.")
        @ParamRequired
        private double value;
    }

    @StrategyInfo(name = "No Params", description = "Has no params.")
    private static final class NoParamsStrategy {
    }

    private static final class UnannotatedStrategy {
    }

    @Test
    void reportsUnknownTypeAndMissingParamAtTheEntryPosition() {
        StrategyRegistry<Object> registry = new StrategyRegistry<>(StrategyType.INPUT);
        registry.register("NEEDS_VALUE", NeedsValueStrategy.class);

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
        registry.register("WITH_PARAMS", SampleStrategy.class);
        registry.register("NO_PARAMS", NoParamsStrategy.class);

        Map<String, StrategyMetadata> described = registry.describeAll();
        assertEquals(List.of("WITH_PARAMS", "NO_PARAMS"), List.copyOf(described.keySet()));
        assertEquals(new StrategyMetadata(
                "Sample Strategy",
                "Sample description.",
                List.of(new StrategyParamInfo("sampling_rate", "Sampling Rate", ParamType.NUMBER, "Sampling rate", true, null, null, null))
        ), described.get("WITH_PARAMS"));
        assertEquals(new StrategyMetadata("No Params", "Has no params.", List.of()), described.get("NO_PARAMS"));
        assertThrows(IllegalStateException.class, () -> registry.register("UNANNOTATED", UnannotatedStrategy.class));

        var duplicate = assertThrows(IllegalStateException.class, () -> registry.register("with_params", NoParamsStrategy.class));
        assertTrue(duplicate.getMessage().contains("WITH_PARAMS"), duplicate.getMessage());
        assertEquals("Sample Strategy", registry.describeAll().get("WITH_PARAMS").name());
    }

    @Test
    void builtInRegistriesExposeMetadataForAllStrategiesWithUiDisplayNames() {
        assertEquals(List.of("GAUSSIAN_VISION", "TONIC_NOISE", "OU_NOISE"),
                List.copyOf(Registries.INPUTS.describeAll().keySet()));
        assertEquals(List.of("POPULATION_DRIVE", "FORWARD_DRIVE", "TURN_LEFT", "TURN_RIGHT"),
                List.copyOf(Registries.OUTPUTS.describeAll().keySet()));
        assertEquals(List.of("DOPAMINE_ON_EAT", "DOPAMINE_ON_ENTER"),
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
                            case NUMBER -> "0.5";
                            case INTEGER -> "1";
                            case STRING -> "sample";
                            case ENUM -> param.enumValues().getFirst();
                        };
                        sampleValues.put(param.key(), new ConfigValue(sample, false, 1, 1));
                    }
                    assertDoesNotThrow(() -> registry.create(type, sampleValues, 1, 1));
                }));

        // Optional strategies instantiate cleanly with defaults, while required params are still enforced.
        Stream.of(Registries.INPUTS, Registries.OUTPUTS)
                .forEach(registry -> registry.describeAll().forEach((type, metadata) -> {
                    if (metadata.params().stream().noneMatch(StrategyParamInfo::required)) {
                        assertDoesNotThrow(() -> registry.create(type, Map.of(), 1, 1));
                    }
                }));
        assertThrows(SnnParseException.class, () -> Registries.INPUTS.create("GAUSSIAN_VISION", Map.of(), 1, 1));
        assertThrows(SnnParseException.class, () -> Registries.REACTIONS.create("DOPAMINE_ON_EAT", Map.of(), 1, 1));
        assertThrows(SnnParseException.class, () -> Registries.INPUTS.create(
                "GAUSSIAN_VISION", Map.of("fov", new ConfigValue("-1", false, 1, 1)), 1, 1));
        assertThrows(SnnParseException.class, () -> Registries.INPUTS.create(
                "OU_NOISE", Map.of("neighbor_correlation", new ConfigValue("1.0", false, 1, 1)), 1, 1));
    }
}
