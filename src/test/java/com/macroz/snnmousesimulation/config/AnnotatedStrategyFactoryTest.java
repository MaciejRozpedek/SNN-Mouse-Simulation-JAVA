package com.macroz.snnmousesimulation.config;

import com.macroz.snnmousesimulation.exception.SnnParseException;
import jakarta.annotation.PostConstruct;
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
        @ParamKey("label")
        @ParamName("Label")
        @ParamDefault("default-label")
        protected String label;
    }

    private static final class SampleStrategy extends BaseStrategy {
        @ParamKey("count")
        @ParamName("Count")
        @ParamDefault("3")
        @ParamRange(min = 1, max = 10)
        private int count;

        @ParamKey("ratio")
        @ParamName("Ratio")
        @ParamDefault("0.5")
        @ParamRange(min = 0, max = 1, maxInclusive = false)
        private double ratio;

        @ParamKey("enabled")
        @ParamName("Enabled")
        @ParamDefault("true")
        private boolean enabled;

        @ParamKey("mode")
        @ParamName("Mode")
        @ParamDefault("FAST")
        private Mode mode;

        @ParamKey("optional_seed")
        @ParamName("Optional Seed")
        private Long optionalSeed;

        @ParamKey("required_name")
        @ParamName("Required Name")
        @ParamRequired
        private String requiredName;

        private String derived;

        private SampleStrategy() {
        }

        @PostConstruct
        private void init() {
            this.derived = label + ":" + requiredName + ":" + count;
        }
    }

    private static final class MissingNoArgConstructor {
        private MissingNoArgConstructor(int ignored) {
        }
    }

    private static final class InvalidDefaultStrategy {
        @ParamDefault("-1")
        @ParamRange(min = 0, minInclusive = false)
        private double positive;
    }

    private static final class ConflictingAnnotationsStrategy {
        @ParamDefault("1")
        @ParamRequired
        private int value;
    }

    @Test
    void instantiatesUsingDefaultsRequiredFieldsAndPostConstruct() {
        var factory = AnnotatedStrategyFactory.forClass(SampleStrategy.class);

        SampleStrategy created = ConfigParams.of(Map.of("required_name", "mouse")).build(factory);

        assertEquals("default-label", created.label);
        assertEquals(3, created.count);
        assertEquals(0.5, created.ratio);
        assertTrue(created.enabled);
        assertEquals(Mode.FAST, created.mode);
        assertNull(created.optionalSeed);
        assertEquals("mouse", created.requiredName);
        assertEquals("default-label:mouse:3", created.derived);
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
        assertEquals("custom:rat:7", created.derived);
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
    }
}
