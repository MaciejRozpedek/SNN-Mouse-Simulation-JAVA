package com.macroz.snnmousesimulation.loader;

import com.macroz.snnmousesimulation.exception.ConfigError;
import com.macroz.snnmousesimulation.exception.SnnParseException;
import com.macroz.snnmousesimulation.world.Geometry;
import com.macroz.snnmousesimulation.world.Scenario;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ScenarioLoaderTest {

    private static Scenario load(String yaml) {
        return new ScenarioLoader().load(new ByteArrayInputStream(yaml.getBytes(StandardCharsets.UTF_8)));
    }

    private static void assertErrorAt(String yaml, ConfigError error, String text) {
        String textAtPosition = yaml.lines().toList().get(error.line() - 1).substring(error.column() - 1);
        assertTrue(textAtPosition.startsWith(text), error + " -> " + textAtPosition);
    }

    @Test
    void readsWorldAndFood() {
        Scenario scenario = load("""
                world: {width: 600, height: 400, type: rectangle, seed: 7}
                food: {count: 12, eat_radius: 15}
                """);

        assertEquals(new Scenario(new Geometry(600, 400, Geometry.Type.RECTANGLE), 7L, 12, 15.0), scenario);
    }

    @Test
    void usesDefaultsForOptionalValues() {
        assertEquals(new Scenario(new Geometry(600, 400, Geometry.Type.TORUS), null, 0, 30.0),
                load("world: {width: 600, height: 400}\n"));
    }

    @Test
    void reportsErrorsOfAllSectionsAtTheirPositions() {
        String yaml = """
                world: {width: -1, height: 400, colour: red}
                food: {count: x}
                extra: 1
                """;
        var e = assertThrows(SnnParseException.class, () -> load(yaml));

        assertEquals(4, e.getErrors().size(), e.getMessage());
        assertErrorAt(yaml, e.getErrors().get(0), "-1");
        assertErrorAt(yaml, e.getErrors().get(1), "red");
        assertErrorAt(yaml, e.getErrors().get(2), "x}");
        assertErrorAt(yaml, e.getErrors().get(3), "extra");
    }
}
