package com.macroz.snnmousesimulation.config.binding;

import com.macroz.snnmousesimulation.config.annotation.ParamRange;
import com.macroz.snnmousesimulation.config.annotation.ParamRequired;
import com.macroz.snnmousesimulation.config.annotation.StrategyInfo;
import com.macroz.snnmousesimulation.config.annotation.StrategyParam;
import com.macroz.snnmousesimulation.config.metadata.ParamRangeInfo;
import com.macroz.snnmousesimulation.config.metadata.ParamType;
import com.macroz.snnmousesimulation.config.metadata.StrategyParamInfo;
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
        @StrategyParam(key = "base_label", name = "Base Label", description = "Label from base class")
        private String label = "base";
    }

    @StrategyInfo(name = "Sample Strategy", description = "Sample description.")
    private static class SampleStrategy extends BaseStrategy {
        @StrategyParam(key = "item_count", name = "Item Count", description = "Integer count")
        @ParamRequired
        @ParamRange(min = 1, max = 10)
        private int count;

        @StrategyParam(key = "weight", name = "Weight", description = "Decimal weight")
        @ParamRange(min = 0, minInclusive = false)
        private double weight = 1.5;

        @StrategyParam(key = "enabled", name = "Enabled", description = "Toggle flag")
        private boolean enabled = false;

        @StrategyParam(key = "mode", name = "Mode", description = "Execution mode")
        private SampleMode mode = SampleMode.FAST;

        @StrategyParam(key = "required_id", name = "Required Id", description = "Required boxed number")
        @ParamRequired
        private Long requiredId;

        @SuppressWarnings("unused")
        private double ignoredRuntimeField;
    }

    private static class DuplicateKeyStrategy {
        @StrategyParam(key = "dup", name = "Duplicate", description = "Duplicate key")
        private double first;

        @StrategyParam(key = "dup", name = "Duplicate", description = "Duplicate key")
        private double second;
    }

    private static class UnsupportedFieldStrategy {
        @StrategyParam(key = "bad", name = "Bad", description = "Unsupported type")
        private List<String> unsupported;
    }

    @Test
    void extractsAllSupportedTypesConstraintsAndDefaults() {
        List<StrategyParamInfo> params = StrategyParamExtractor.extract(SampleStrategy.class);

        assertEquals(List.of(
                new StrategyParamInfo("base_label", "Base Label", ParamType.STRING, "Label from base class", false, "base", null, null),
                new StrategyParamInfo("item_count", "Item Count", ParamType.INTEGER, "Integer count", true, null, null,
                        new ParamRangeInfo(1.0, true, 10.0, true)),
                new StrategyParamInfo("weight", "Weight", ParamType.NUMBER, "Decimal weight", false, 1.5, null,
                        new ParamRangeInfo(0.0, false, null, null)),
                new StrategyParamInfo("enabled", "Enabled", ParamType.BOOLEAN, "Toggle flag", false, false, null, null),
                new StrategyParamInfo("mode", "Mode", ParamType.ENUM, "Execution mode", false, "FAST",
                        List.of("FAST", "ACCURATE"), null),
                new StrategyParamInfo("required_id", "Required Id", ParamType.INTEGER, "Required boxed number", true, null, null, null)
        ), params);
        assertNull(params.getFirst().enumValues());
        assertEquals("Sample Strategy", StrategyParamExtractor.extractStrategy(SampleStrategy.class).name());
        assertEquals("Sample description.", StrategyParamExtractor.extractStrategy(SampleStrategy.class).description());
        assertThrows(IllegalStateException.class, () -> StrategyParamExtractor.extractStrategy(BaseStrategy.class));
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
