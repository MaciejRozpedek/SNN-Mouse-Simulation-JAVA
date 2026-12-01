package com.macroz.snnmousesimulation.config;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StrategyParamExtractorTest {

    private enum SampleMode {
        FAST,
        ACCURATE
    }

    private static class BaseStrategy {
        @ParamKey("base_label")
        @ParamName("Base Label")
        @ParamDescription("Label from base class")
        @ParamDefault("base")
        private String label;
    }

    @StrategyName("Sample Strategy")
    private static class SampleStrategy extends BaseStrategy {
        @ParamKey("item_count")
        @ParamName("Item Count")
        @ParamDescription("Integer count")
        @ParamRange(min = 1, max = 10)
        private int count;

        @ParamName("Weight")
        @ParamDescription("Decimal weight")
        @ParamDefault("1.5")
        @ParamRange(min = 0, minInclusive = false)
        private double weight;

        @ParamKey("enabled")
        @ParamName("Enabled")
        @ParamDescription("Toggle flag")
        @ParamDefault("false")
        private boolean enabled;

        @ParamName("Mode")
        @ParamDescription("Execution mode")
        @ParamDefault("FAST")
        private SampleMode mode;

        @ParamDescription("Uses Java field name for key and name")
        private String fallbackName;

        @ParamKey("no_desc")
        @ParamRequired
        private Long noDescription;

        @SuppressWarnings("unused")
        private double ignoredRuntimeField;
    }

    private static class DuplicateKeyStrategy {
        @ParamKey("dup")
        private double first;

        @ParamKey("dup")
        private double second;
    }

    private static class UnsupportedFieldStrategy {
        @ParamName("Bad")
        private List<String> unsupported;
    }

    @Test
    void extractsAllSupportedTypesConstraintsAndDefaults() {
        List<StrategyParamInfo> params = StrategyParamExtractor.extract(SampleStrategy.class);

        assertEquals(List.of(
                new StrategyParamInfo("base_label", "Base Label", ParamType.STRING, "Label from base class", false, "base", null, null),
                new StrategyParamInfo("item_count", "Item Count", ParamType.NUMBER, "Integer count", true, null, null,
                        new ParamRangeInfo(1.0, true, 10.0, true)),
                new StrategyParamInfo("weight", "Weight", ParamType.NUMBER, "Decimal weight", false, 1.5, null,
                        new ParamRangeInfo(0.0, false, null, null)),
                new StrategyParamInfo("enabled", "Enabled", ParamType.BOOLEAN, "Toggle flag", false, false, null, null),
                new StrategyParamInfo("mode", "Mode", ParamType.ENUM, "Execution mode", false, "FAST",
                        List.of("FAST", "ACCURATE"), null),
                new StrategyParamInfo("fallbackName", "fallbackName", ParamType.STRING, "Uses Java field name for key and name", false, null, null, null),
                new StrategyParamInfo("no_desc", "no_desc", ParamType.NUMBER, "", true, null, null, null)
        ), params);
        assertNull(params.getFirst().enumValues());
        assertEquals("Sample Strategy", StrategyParamExtractor.extractStrategyName("SAMPLE_TYPE", SampleStrategy.class));
        assertEquals("Sample Type", StrategyParamExtractor.extractStrategyName("SAMPLE_TYPE", BaseStrategy.class));
    }

    @Test
    void rejectsDuplicateParameterKeys() {
        var error = assertThrows(IllegalStateException.class,
                () -> StrategyParamExtractor.extract(DuplicateKeyStrategy.class));
        assertTrue(error.getMessage().contains("dup"), error.getMessage());
    }

    @Test
    void rejectsUnsupportedFieldTypes() {
        var error = assertThrows(IllegalStateException.class,
                () -> StrategyParamExtractor.extract(UnsupportedFieldStrategy.class));
        assertTrue(error.getMessage().contains("unsupported"), error.getMessage());
    }
}
