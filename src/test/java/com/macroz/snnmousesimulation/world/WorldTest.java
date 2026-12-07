package com.macroz.snnmousesimulation.world;

import com.macroz.snnmousesimulation.core.SnnNetworkData;
import com.macroz.snnmousesimulation.loader.NetworkTopologyLoader;
import com.macroz.snnmousesimulation.world.event.AgentEvent;
import com.macroz.snnmousesimulation.world.event.ObjectEaten;
import com.macroz.snnmousesimulation.world.event.ObjectEntered;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorldTest {

    private static final String NETWORK = """
            plasticity:
              stdp: {tau_plus_ms: 20, tau_minus_ms: 20, a_plus: 0.1, a_minus: 0.1, tau_eligibility_ms: 400, max_weight: 30}
              dopamine: {tau_ms: 50, tau_baseline_ms: 7000, initial_baseline: 0}
            neuron_types:
              RS: {a: 0.02, b: 0.2, c: -65.0, d: 8.0, v0: -70.0, u0: -14.0}
            groups:
              - {name: G, neurons: [{type: RS, count: 1}]}
            """;

    private static World world(ObjectSettings... objects) {
        SnnNetworkData network = new NetworkTopologyLoader().load(new ByteArrayInputStream(NETWORK.getBytes(StandardCharsets.UTF_8)));
        return new World(new Scenario(new Geometry(1000, 800, Geometry.Type.TORUS), 1L, List.of(objects)), network);
    }

    private static WorldObject only(World world, ObjectKind kind) {
        List<WorldObject> objects = world.getObjects(kind);
        assertEquals(1, objects.size());
        return objects.getFirst();
    }

    private static List<AgentEvent> stepAt(World world, double x, double y) {
        world.getAgent().setX(x);
        world.getAgent().setY(y);
        world.update(1.0);
        return world.pendingEvents();
    }

    @Test
    void eatenFoodRespawnsElsewhere() {
        World world = world(new ObjectSettings(ObjectKind.FOOD, 1, 30, 0));
        WorldObject food = only(world, ObjectKind.FOOD);

        List<AgentEvent> events = stepAt(world, food.x(), food.y());

        assertEquals(List.of(new ObjectEaten(0.0, ObjectKind.FOOD)), events);
        assertNotEquals(food, only(world, ObjectKind.FOOD));
    }

    private static void assertInside(World world, WorldObject container, WorldObject food) {
        double distance = Math.sqrt(world.getGeometry().distanceSquared(container.x(), container.y(), food.x(), food.y()));
        assertTrue(distance <= 40 - 30, "food " + distance + " from the container center");
    }

    private static void enterAwayFromFood(World world, WorldObject container, WorldObject food) {
        double dx = world.getGeometry().dx(food.x(), container.x());
        double dy = world.getGeometry().dy(food.y(), container.y());
        double length = Math.hypot(dx, dy);
        double awayX = length == 0 ? 1 : dx / length;
        double awayY = length == 0 ? 0 : dy / length;
        stepAt(world, container.x() + 38 * awayX, container.y() + 38 * awayY);
    }

    @Test
    void containerFoodIsVisibleOnlyFromInsideAndTheContainerMovesAfterTheAgentLeaves() {
        World world = world(new ObjectSettings(ObjectKind.FOOD, 0, 30, 0), new ObjectSettings(ObjectKind.CONTAINER, 1, 40, 1.0));
        WorldObject container = only(world, ObjectKind.CONTAINER);
        WorldObject food = world.getHiddenFood().getFirst();
        assertInside(world, container, food);
        assertTrue(world.getObjects(ObjectKind.FOOD).isEmpty());

        double dx = world.getGeometry().dx(food.x(), container.x());
        double dy = world.getGeometry().dy(food.y(), container.y());
        double length = Math.hypot(dx, dy);
        double awayX = length == 0 ? 1 : dx / length;
        double awayY = length == 0 ? 0 : dy / length;
        assertEquals(List.of(new ObjectEntered(0.0, ObjectKind.CONTAINER)),
                stepAt(world, container.x() + 38 * awayX, container.y() + 38 * awayY));
        assertEquals(List.of(food), world.getObjects(ObjectKind.FOOD));
        assertTrue(world.getHiddenFood().isEmpty());

        assertEquals(List.of(new ObjectEaten(1.0, ObjectKind.FOOD)), stepAt(world, food.x(), food.y()));
        assertTrue(world.getObjects(ObjectKind.FOOD).isEmpty());

        assertEquals(List.of(), stepAt(world, container.x() + 100, container.y()));
        WorldObject moved = only(world, ObjectKind.CONTAINER);
        assertNotEquals(container, moved);
        assertInside(world, moved, world.getHiddenFood().getFirst());
        assertTrue(world.getObjects(ObjectKind.FOOD).isEmpty());
    }

    @Test
    void objectsDoNotOverlap() {
        World world = world(
                new ObjectSettings(ObjectKind.CONTAINER, 10, 60, 0.5),
                new ObjectSettings(ObjectKind.FOOD, 100, 30, 0),
                new ObjectSettings(ObjectKind.POISON, 30, 30, 0));
        List<WorldObject> objects = Arrays.stream(ObjectKind.values()).flatMap(kind -> world.getObjects(kind).stream()).toList();

        for (int i = 0; i < objects.size(); i++) {
            for (int j = i + 1; j < objects.size(); j++) {
                WorldObject a = objects.get(i);
                WorldObject b = objects.get(j);
                double distance = a.kind() == ObjectKind.CONTAINER && b.kind() == ObjectKind.CONTAINER
                        ? world.radius(a.kind()) + world.radius(b.kind())
                        : Math.max(world.radius(a.kind()), world.radius(b.kind()));
                assertTrue(world.getGeometry().distanceSquared(a.x(), a.y(), b.x(), b.y()) >= distance * distance, a + " overlaps " + b);
            }
        }
    }

    @Test
    void containerHasFoodWithTheGivenChance() {
        ObjectSettings food = new ObjectSettings(ObjectKind.FOOD, 0, 30, 0);
        assertTrue(world(food, new ObjectSettings(ObjectKind.CONTAINER, 5, 40, 0.0)).getHiddenFood().isEmpty());
        assertEquals(5, world(food, new ObjectSettings(ObjectKind.CONTAINER, 5, 40, 1.0)).getHiddenFood().size());
    }

    @Test
    void tracksEatenCountsByObjectKindAcrossFreePoisonAndContainerFood() {
        World world = world(
                new ObjectSettings(ObjectKind.FOOD, 1, 30, 0),
                new ObjectSettings(ObjectKind.POISON, 1, 30, 0),
                new ObjectSettings(ObjectKind.CONTAINER, 1, 40, 1.0));

        Map<ObjectKind, Integer> initialSnapshot = world.getEatenCounts();
        assertEquals(Map.of(ObjectKind.FOOD, 0, ObjectKind.POISON, 0), initialSnapshot);

        WorldObject freeFood = only(world, ObjectKind.FOOD);
        stepAt(world, freeFood.x(), freeFood.y());

        WorldObject poison = only(world, ObjectKind.POISON);
        stepAt(world, poison.x(), poison.y());

        assertEquals(Map.of(ObjectKind.FOOD, 0, ObjectKind.POISON, 0), initialSnapshot);
        assertEquals(Map.of(ObjectKind.FOOD, 1, ObjectKind.POISON, 1), world.getEatenCounts());

        WorldObject container = only(world, ObjectKind.CONTAINER);
        WorldObject containerFood = world.getHiddenFood().getFirst();
        enterAwayFromFood(world, container, containerFood);
        assertEquals(Map.of(ObjectKind.FOOD, 1, ObjectKind.POISON, 1), world.getEatenCounts());

        stepAt(world, containerFood.x(), containerFood.y());
        assertEquals(Map.of(ObjectKind.FOOD, 2, ObjectKind.POISON, 1), world.getEatenCounts());

        // Leaving the container and entering + leaving a new container without eating its food must not count as eaten
        stepAt(world, container.x() + 100, container.y());
        WorldObject respawnedContainer = only(world, ObjectKind.CONTAINER);
        WorldObject respawnedFood = world.getHiddenFood().getFirst();
        enterAwayFromFood(world, respawnedContainer, respawnedFood);
        stepAt(world, respawnedContainer.x() + 100, respawnedContainer.y());

        assertEquals(Map.of(ObjectKind.FOOD, 2, ObjectKind.POISON, 1), world.getEatenCounts());
    }
}
