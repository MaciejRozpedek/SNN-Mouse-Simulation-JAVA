package com.macroz.snnmousesimulation.utility;

import com.macroz.snnmousesimulation.config.ConfigParams;
import com.macroz.snnmousesimulation.config.ConfigValue;
import com.macroz.snnmousesimulation.exception.SnnParseException;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConfigParamsTest {

    private static final int LINE = 3;
    private static final int COLUMN = 7;

    private static ConfigParams withX(String raw) {
        return new ConfigParams(Map.of("x", new ConfigValue(raw, false, LINE, COLUMN)));
    }

    private static ConfigParams withQuotedX(String raw) {
        return new ConfigParams(Map.of("x", new ConfigValue(raw, true, LINE, COLUMN)));
    }

    @Test
    void readsValueWithRequestedType() {
        assertEquals(7.0, withX("7").getDouble("x", 0.0).get());
        assertEquals(0.001, withX("1e-3").getDouble("x", 0.0).get());
        assertEquals(42L, withX("42").getOptionalLong("x").get());
        assertEquals(42, withX("42").getOptionalInt("x").get());
        assertTrue(withX("true").getBoolean("x", false).get());
    }

    @Test
    void usesDefaultForMissingOrEmptyValue() {
        assertEquals(1.5, new ConfigParams(Map.of()).getDouble("x", 1.5).get());
        assertEquals(1.5, withX("~").getDouble("x", 1.5).get());
        assertNull(withX("").getOptionalLong("x").get());
    }

    // Values that a lenient parser would silently accept or convert
    @Test
    void rejectsInvalidValues() {
        assertThrows(SnnParseException.class, () -> withX("7.9").getOptionalLong("x"));
        assertThrows(SnnParseException.class, () -> withX("99999999999999999999").getOptionalLong("x"));
        assertThrows(SnnParseException.class, () -> withX("3000000000").getOptionalInt("x"));
        assertThrows(SnnParseException.class, () -> withQuotedX("7").getDouble("x", 0.0));
        assertThrows(SnnParseException.class, () -> withX("7f").getDouble("x", 0.0));
        assertThrows(SnnParseException.class, () -> withX("yes").getBoolean("x", false));
    }

    @Test
    void reportsPositionOfInvalidValue() {
        String position = "line: " + LINE + ", column: " + COLUMN;

        SnnParseException wrongType = assertThrows(SnnParseException.class, () -> withX("7.9").getOptionalLong("x"));
        assertTrue(wrongType.getMessage().contains(position), wrongType.getMessage());

        SnnParseException failedCheck = assertThrows(SnnParseException.class,
                () -> withX("-1").build(params -> params.getDouble("x", 1.0).positive().get()));
        assertTrue(failedCheck.getMessage().contains(position), failedCheck.getMessage());
    }

    @Test
    void reportsErrorsOfAllParamsOfOneBuild() {
        ConfigParams params = ConfigParams.of(Map.of("rate", "abc", "speed", -1, "limit", 5, "typo", 1));
        SnnParseException e = assertThrows(SnnParseException.class, () -> params.build(p -> List.of(
                p.getRequiredDouble("rate").positive().get(),
                p.getRequiredDouble("size").positive().get(),
                p.getDouble("speed", 1.0).positive().atMost(10.0).get(),
                p.getInt("limit", 1).between(0, 3).get())));

        assertEquals(5, e.getErrors().size(), e.getMessage());
        assertTrue(e.getErrors().get(0).message().contains("'rate' must be a number"), e.getMessage());
        assertTrue(e.getErrors().get(1).message().contains("'size'"), e.getMessage());
        assertTrue(e.getErrors().get(2).message().contains("'speed' must be positive"), e.getMessage());
        assertTrue(e.getErrors().get(3).message().contains("'limit' must be between 0 and 3"), e.getMessage());
        assertTrue(e.getErrors().get(4).message().contains("typo"), e.getMessage());
    }

    @Test
    void reportsOnlyParamsThatWereNeverRead() {
        ConfigParams params = ConfigParams.of(Map.of("used", 1, "typo", 2));
        params.getDouble("used", 0.0).get();

        SnnParseException e = assertThrows(SnnParseException.class, params::requireNoUnknownKeys);
        assertTrue(e.getMessage().contains("typo"), e.getMessage());

        params.getDouble("typo", 0.0).get();
        assertDoesNotThrow(params::requireNoUnknownKeys);
    }
}
