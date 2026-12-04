package com.macroz.snnmousesimulation.config.binding;

import com.macroz.snnmousesimulation.config.ConfigParams;
import com.macroz.snnmousesimulation.config.annotation.ParamRange;
import com.macroz.snnmousesimulation.config.annotation.ParamRequired;
import com.macroz.snnmousesimulation.config.annotation.StrategyParam;
import com.macroz.snnmousesimulation.exception.SnnParseException;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AnnotatedStrategyFactoryTest {

    private enum Mode {
        FAST,
        ACCURATE
    }

    private static class BaseStrategy {
        @StrategyParam(key = "label", name = "Label", description = "Label.")
        protected String label = "default-label";
    }

    private static final class SampleStrategy extends BaseStrategy {
        @StrategyParam(key = "count", name = "Count", description = "Count.")
        @ParamRange(min = 1, max = 10)
        private int count = 3;

        @StrategyParam(key = "ratio", name = "Ratio", description = "Ratio.")
        @ParamRange(min = 0, max = 1, maxInclusive = false)
        private double ratio = 0.5;

        @StrategyParam(key = "enabled", name = "Enabled", description = "Enabled.")
        private boolean enabled = true;

        @StrategyParam(key = "mode", name = "Mode", description = "Mode.")
        private Mode mode = Mode.FAST;

        @StrategyParam(key = "optional_seed", name = "Optional Seed", description = "Optional Seed.")
        private Long optionalSeed;

        @StrategyParam(key = "required_name", name = "Required Name", description = "Required Name.")
        @ParamRequired
        private String requiredName;

        private SampleStrategy() {
        }
    }

    private static final class MissingNoArgConstructor {
        private MissingNoArgConstructor(int ignored) {
        }
    }

    private static final class InvalidDefaultStrategy {
        @StrategyParam(key = "positive", name = "Positive", description = "Positive.")
        @ParamRange(min = 0, minInclusive = false)
        private double positive = -1;
    }

    private static final class ConflictingAnnotationsStrategy {
        @StrategyParam(key = "value", name = "Value", description = "Value.")
        @ParamRequired
        private int value = 1;
    }

    private static final class MissingStrategyParam {
        @ParamRequired
        private int value;
    }

    private static final class StaticParamStrategy {
        @StrategyParam(key = "value", name = "Value", description = "Value.")
        private static double value;
    }

    private static final class FinalParamStrategy {
        @StrategyParam(key = "value", name = "Value", description = "Value.")
        private final double value = 1;
    }

    private static final class BlankKeyStrategy {
        @StrategyParam(key = " ", name = "Value", description = "Value.")
        private double value;
    }

    @Test
    void instantiatesUsingDefaultsAndRequiredFields() {
        var factory = AnnotatedStrategyFactory.forClass(SampleStrategy.class);

        SampleStrategy created = ConfigParams.of(Map.of("required_name", "mouse")).build(factory);

        assertEquals("default-label", created.label);
        assertEquals(3, created.count);
        assertEquals(0.5, created.ratio);
        assertTrue(created.enabled);
        assertEquals(Mode.FAST, created.mode);
        assertNull(created.optionalSeed);
        assertEquals("mouse", created.requiredName);
    }

    @Test
    void overridesDefaultsAndParsesCaseInsensitiveEnum() {
        var factory = AnnotatedStrategyFactory.forClass(SampleStrategy.class);

        SampleStrategy created = ConfigParams.of(Map.of(
                "label", "custom",
                "count", 7,
                "ratio", 0.25,
                "enabled", false,
                "mode", "accurate",
                "optional_seed", 42,
                "required_name", "rat"
        )).build(factory);

        assertEquals("custom", created.label);
        assertEquals(7, created.count);
        assertEquals(0.25, created.ratio);
        assertEquals(false, created.enabled);
        assertEquals(Mode.ACCURATE, created.mode);
        assertEquals(42L, created.optionalSeed);
    }

    @Test
    void rejectsMissingRequiredUnknownKeyAndOutOfRangeValues() {
        var factory = AnnotatedStrategyFactory.forClass(SampleStrategy.class);

        var error = assertThrows(SnnParseException.class, () -> ConfigParams.of(Map.of(
                "count", 0,
                "ratio", 1.0,
                "mode", "UNKNOWN",
                "extra", 1
        )).build(factory));

        assertEquals(5, error.getErrors().size(), error.getMessage());
        assertTrue(error.getMessage().contains("range [1, 10]"), error.getMessage());
        assertTrue(error.getMessage().contains("range [0, 1)"), error.getMessage());
        assertTrue(error.getMessage().contains("FAST, ACCURATE"), error.getMessage());
        assertTrue(error.getMessage().contains("'required_name'"), error.getMessage());
        assertTrue(error.getMessage().contains("extra"), error.getMessage());
    }

    @Test
    void rejectsInvalidStrategyDefinitionsAtRegistrationTime() {
        assertThrows(IllegalStateException.class,
                () -> AnnotatedStrategyFactory.forClass(MissingNoArgConstructor.class));
        assertThrows(IllegalStateException.class,
                () -> AnnotatedStrategyFactory.forClass(InvalidDefaultStrategy.class));
        assertThrows(IllegalStateException.class,
                () -> AnnotatedStrategyFactory.forClass(ConflictingAnnotationsStrategy.class));
        assertThrows(IllegalStateException.class,
                () -> AnnotatedStrategyFactory.forClass(MissingStrategyParam.class));
        assertThrows(IllegalStateException.class,
                () -> AnnotatedStrategyFactory.forClass(StaticParamStrategy.class));
        assertThrows(IllegalStateException.class,
                () -> AnnotatedStrategyFactory.forClass(FinalParamStrategy.class));
        assertThrows(IllegalStateException.class,
                () -> AnnotatedStrategyFactory.forClass(BlankKeyStrategy.class));
    }
}
