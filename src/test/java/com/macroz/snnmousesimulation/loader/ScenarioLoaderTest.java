package com.macroz.snnmousesimulation.loader;

import com.macroz.snnmousesimulation.exception.ConfigError;
import com.macroz.snnmousesimulation.exception.SnnParseException;
import com.macroz.snnmousesimulation.world.Geometry;
import com.macroz.snnmousesimulation.world.ObjectKind;
import com.macroz.snnmousesimulation.world.ObjectSettings;
import com.macroz.snnmousesimulation.world.Scenario;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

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
    void readsWorldAndObjects() {
        Scenario scenario = load("""
                world: {width: 600, height: 400, type: rectangle, seed: 7}
                objects:
                  food: {count: 12, radius: 15}
                  Poison: {count: 3, radius: 20}
                  container: {count: 2, radius: 40, food_chance: 0.5}
                """);

        assertEquals(new Scenario(new Geometry(600, 400, Geometry.Type.RECTANGLE), 7L, List.of(
                new ObjectSettings(ObjectKind.FOOD, 12, 15.0, 0.0),
                new ObjectSettings(ObjectKind.POISON, 3, 20.0, 0.0),
                new ObjectSettings(ObjectKind.CONTAINER, 2, 40.0, 0.5))), scenario);
    }

    @Test
    void usesDefaultsForOptionalValues() {
        assertEquals(new Scenario(new Geometry(600, 400, Geometry.Type.TORUS), null, List.of()),
                load("world: {width: 600, height: 400}\n"));
    }

    @Test
    void reportsErrorsOfAllSectionsAtTheirPositions() {
        String yaml = """
                world: {width: -1, height: 400, colour: red}
                objects:
                  food: {count: x, radius: 30}
                  poison: {count: 1, radius: 30, food_chance: 5}
                  cheese: {count: 1}
                  food: {count: 1, radius: 30}
                extra: 1
                """;
        var e = assertThrows(SnnParseException.class, () -> load(yaml));

        assertEquals(7, e.getErrors().size(), e.getMessage());
        assertErrorAt(yaml, e.getErrors().get(0), "-1");
        assertErrorAt(yaml, e.getErrors().get(1), "red");
        assertErrorAt(yaml, e.getErrors().get(2), "x,");
        assertErrorAt(yaml, e.getErrors().get(3), "5}");
        assertErrorAt(yaml, e.getErrors().get(4), "cheese");
        assertErrorAt(yaml, e.getErrors().get(5), "food: {count: 1");
        assertErrorAt(yaml, e.getErrors().get(6), "extra");
    }

    @Test
    void requiresRadiusAndFoodSettingsForContainers() {
        String yaml = """
                world: {width: 600, height: 400}
                objects:
                  container: {count: 1}
                """;
        var e = assertThrows(SnnParseException.class, () -> load(yaml));

        assertEquals(2, e.getErrors().size(), e.getMessage());
        assertErrorAt(yaml, e.getErrors().get(0), "container");
        assertTrue(e.getErrors().get(0).message().contains("'food'"), e.getMessage());
        assertTrue(e.getErrors().get(1).message().contains("'radius'"), e.getMessage());
    }
}
