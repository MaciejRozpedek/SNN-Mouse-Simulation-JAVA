package com.macroz.snnmousesimulation.world;

import com.macroz.snnmousesimulation.core.SnnNetworkData;
import com.macroz.snnmousesimulation.core.input.InputFrame;
import com.macroz.snnmousesimulation.world.event.AgentEvent;
import com.macroz.snnmousesimulation.world.event.BoundaryHit;
import com.macroz.snnmousesimulation.world.event.ObjectEaten;
import com.macroz.snnmousesimulation.world.event.ObjectEntered;
import com.macroz.snnmousesimulation.world.view.AgentView;
import com.macroz.snnmousesimulation.world.view.WorldView;

import lombok.Getter;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;

public class World {
    private static final int MAX_SPAWN_ATTEMPTS = 1000;

    @Getter
    private final Geometry geometry;

    @Getter
    private double simulationTimeMs = 0;
    @Getter
    private final Agent agent;
    // Objects the agent can see; food in a container is added when the agent enters it
    private final Map<ObjectKind, List<WorldObject>> objects = new EnumMap<>(ObjectKind.class);
    private final WorldView worldView;
    private List<AgentEvent> pendingAgentEvents = List.of();
    private final List<AgentEvent> currentTickEvents = new ArrayList<>();

    private final Random random;
    private final Map<ObjectKind, ObjectSettings> settings = new EnumMap<>(ObjectKind.class);
    private final Map<ObjectKind, Integer> eatenCounts = new EnumMap<>(ObjectKind.class);
    private final List<Container> containers = new ArrayList<>();

    private static final class Container {
        private final WorldObject body;
        private WorldObject food;
        private boolean entered;

        private Container(WorldObject body, WorldObject food) {
            this.body = body;
            this.food = food;
        }
    }

    public World(Scenario scenario, SnnNetworkData snnNetworkData) {
        this.geometry = scenario.geometry();
        this.random = scenario.seed() != null ? new Random(scenario.seed()) : new Random();
        for (ObjectKind kind : ObjectKind.values()) {
            objects.put(kind, new ArrayList<>());
        }
        eatenCounts.put(ObjectKind.FOOD, 0);
        eatenCounts.put(ObjectKind.POISON, 0);
        this.worldView = WorldView.from(this);
        this.agent = new Agent(geometry.width() / 2, geometry.height() / 2, snnNetworkData);
        for (ObjectSettings objectSettings : scenario.objects()) {
            settings.put(objectSettings.kind(), objectSettings);
        }
        for (ObjectSettings objectSettings : scenario.objects()) {
            for (int i = 0; i < objectSettings.count(); i++) {
                spawn(objectSettings.kind());
            }
        }
    }

    public void update(double deltaTime) {
        InputFrame inputFrame = new InputFrame(
                AgentView.from(agent),
                worldView,
                pendingAgentEvents,
                simulationTimeMs,
                deltaTime
        );

        agent.update(inputFrame);
        pendingAgentEvents = List.of();
        currentTickEvents.clear();
        if (geometry.type() == Geometry.Type.TORUS) {
            agent.setX(geometry.wrapX(agent.getX()));
            agent.setY(geometry.wrapY(agent.getY()));
        } else {
            handleBoundaries(simulationTimeMs);
        }

        handleContainers(simulationTimeMs);
        handleEaten(ObjectKind.FOOD, simulationTimeMs);
        handleEaten(ObjectKind.POISON, simulationTimeMs);

        pendingAgentEvents = currentTickEvents.isEmpty() ? List.of() : List.copyOf(currentTickEvents);
        simulationTimeMs += deltaTime;
    }

    public List<WorldObject> getObjects(ObjectKind kind) {
        return Collections.unmodifiableList(objects.get(kind));
    }

    public Map<ObjectKind, Integer> getEatenCounts() {
        return Collections.unmodifiableMap(new EnumMap<>(eatenCounts));
    }

    public List<WorldObject> getHiddenFood() {
        return containers.stream()
                .filter(container -> !container.entered && container.food != null)
                .map(container -> container.food)
                .toList();
    }

    // Food and poison are eaten on contact and respawn elsewhere; food from a container does not.
    private void handleEaten(ObjectKind kind, double timestampMs) {
        int respawns = 0;
        for (Iterator<WorldObject> it = objects.get(kind).iterator(); it.hasNext(); ) {
            WorldObject object = it.next();
            if (!touches(object)) {
                continue;
            }
            it.remove();
            currentTickEvents.add(new ObjectEaten(timestampMs, kind));
            eatenCounts.merge(kind, 1, Integer::sum);
            Container container = containerWithFood(object);
            if (container != null) {
                container.food = null;
            } else {
                respawns++;
            }
        }
        for (int i = 0; i < respawns; i++) {
            spawn(kind);
        }
    }

    // Food in a container is visible only from inside. The container moves to a new place, with
    // new food inside, after the agent leaves it.
    private void handleContainers(double timestampMs) {
        int respawns = 0;
        for (Iterator<Container> it = containers.iterator(); it.hasNext(); ) {
            Container container = it.next();
            if (touches(container.body)) {
                if (!container.entered) {
                    container.entered = true;
                    currentTickEvents.add(new ObjectEntered(timestampMs, ObjectKind.CONTAINER));
                    if (container.food != null) {
                        objects.get(ObjectKind.FOOD).add(container.food);
                    }
                }
            } else if (container.entered) {
                it.remove();
                objects.get(ObjectKind.CONTAINER).remove(container.body);
                if (container.food != null) {
                    objects.get(ObjectKind.FOOD).remove(container.food);
                }
                respawns++;
            }
        }
        for (int i = 0; i < respawns; i++) {
            spawn(ObjectKind.CONTAINER);
        }
    }

    private Container containerWithFood(WorldObject food) {
        for (Container container : containers) {
            if (container.food == food) {
                return container;
            }
        }
        return null;
    }

    private boolean touches(WorldObject object) {
        double radius = radius(object.kind());
        return geometry.distanceSquared(object.x(), object.y(), agent.getX(), agent.getY()) < radius * radius;
    }

    public double radius(ObjectKind kind) {
        return settings.get(kind).radius();
    }

    private void spawn(ObjectKind kind) {
        double x;
        double y;
        int attempts = 0;
        do {
            x = random.nextDouble(0, geometry.width());
            y = random.nextDouble(0, geometry.height());
        } while (++attempts < MAX_SPAWN_ATTEMPTS && overlaps(kind, x, y));
        WorldObject object = new WorldObject(kind, x, y);
        objects.get(kind).add(object);

        if (kind == ObjectKind.CONTAINER) {
            boolean hasFood = random.nextDouble() < settings.get(kind).foodChance();
            containers.add(new Container(object, hasFood ? foodInside(object) : null));
        }
    }

    // Two containers overlap when their areas touch; any other object overlaps when it is within
    // the larger of the two radii, so food and poison stay out of containers and apart
    private boolean overlaps(ObjectKind kind, double x, double y) {
        double radius = radius(kind);
        if (geometry.distanceSquared(x, y, agent.getX(), agent.getY()) < radius * radius) {
            return true;
        }
        for (List<WorldObject> kindObjects : objects.values()) {
            for (WorldObject object : kindObjects) {
                double distance = kind == ObjectKind.CONTAINER && object.kind() == ObjectKind.CONTAINER
                        ? radius + radius(object.kind())
                        : Math.max(radius, radius(object.kind()));
                if (geometry.distanceSquared(x, y, object.x(), object.y()) < distance * distance) {
                    return true;
                }
            }
        }
        return false;
    }

    // A random point in the container, far enough from its edge for the whole food to fit inside
    private WorldObject foodInside(WorldObject container) {
        double maxDistance = Math.max(0, radius(ObjectKind.CONTAINER) - radius(ObjectKind.FOOD));
        double distance = maxDistance * Math.sqrt(random.nextDouble());
        double angle = random.nextDouble(0, 2 * Math.PI);
        double x = geometry.wrapX(container.x() + distance * Math.cos(angle));
        double y = geometry.wrapY(container.y() + distance * Math.sin(angle));
        return new WorldObject(ObjectKind.FOOD, x, y);
    }

    List<AgentEvent> pendingEvents() {
        return pendingAgentEvents;
    }

    private double normalizeAngle(double angle) {
        while (angle > Math.PI) angle -= 2 * Math.PI;
        while (angle < -Math.PI) angle += 2 * Math.PI;
        return angle;
    }

    private void handleBoundaries(double timestampMs) {
        double x = agent.getX();
        double y = agent.getY();
        double angle = agent.getAngle();
        boolean bounced = false;

        // Check horizontal walls (Left/Right)
        if (x < 0) {
            x = -x;
            angle = Math.PI - angle;
            bounced = true;
            currentTickEvents.add(new BoundaryHit(timestampMs, BoundaryHit.Side.LEFT));
        } else if (x > geometry.width()) {
            x = 2 * geometry.width() - x;
            angle = Math.PI - angle;
            bounced = true;
            currentTickEvents.add(new BoundaryHit(timestampMs, BoundaryHit.Side.RIGHT));
        }

        // Check vertical walls (Top/Bottom)
        if (y < 0) {
            y = -y;
            angle = -angle;
            bounced = true;
            currentTickEvents.add(new BoundaryHit(timestampMs, BoundaryHit.Side.TOP));
        } else if (y > geometry.height()) {
            y = 2 * geometry.height() - y;
            angle = -angle;
            bounced = true;
            currentTickEvents.add(new BoundaryHit(timestampMs, BoundaryHit.Side.BOTTOM));
        }

        if (bounced) {
            agent.setX(x);
            agent.setY(y);
            agent.setAngle(normalizeAngle(angle));
        }
    }
}
