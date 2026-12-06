package com.macroz.snnmousesimulation.world;

import com.macroz.snnmousesimulation.core.SnnNetworkData;
import com.macroz.snnmousesimulation.core.input.InputFrame;
import com.macroz.snnmousesimulation.world.event.AgentEvent;
import com.macroz.snnmousesimulation.world.event.BoundaryHit;
import com.macroz.snnmousesimulation.world.event.FoodEaten;
import com.macroz.snnmousesimulation.world.view.AgentView;
import com.macroz.snnmousesimulation.world.view.WorldView;

import lombok.Getter;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class World {
    @Getter
    private final Geometry geometry;

    @Getter
    private double simulationTimeMs = 0;
    @Getter
    private final Agent agent;
    @Getter
    private final List<Food> food;
    private final WorldView worldView;
    private List<AgentEvent> pendingAgentEvents = List.of();
    private final List<AgentEvent> currentTickEvents = new ArrayList<>();

    private final Random random;
    private final double eatRadius;

    public World(Scenario scenario, SnnNetworkData snnNetworkData) {
        this.geometry = scenario.geometry();
        this.random = scenario.seed() != null ? new Random(scenario.seed()) : new Random();
        this.eatRadius = scenario.eatRadius();
        this.food = new ArrayList<>();
        this.worldView = WorldView.from(this);
        this.agent = new Agent(geometry.width() / 2, geometry.height() / 2, snnNetworkData);
        initializeFood(scenario.foodCount());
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

        List<Food> collidedFoods = new ArrayList<>();
        for (Food f : food) {
            if (geometry.distanceSquared(f.x(), f.y(), agent.getX(), agent.getY()) < eatRadius * eatRadius) {
                collidedFoods.add(f);
            }
        }
        for (Food f : collidedFoods) {
            handleFoodCollision(f, simulationTimeMs);
        }

        pendingAgentEvents = currentTickEvents.isEmpty() ? List.of() : List.copyOf(currentTickEvents);
        simulationTimeMs += deltaTime;
    }

    private void handleFoodCollision(Food eatenFood, double timestampMs) {
        food.remove(eatenFood);
        currentTickEvents.add(new FoodEaten(timestampMs));
        spawnSingleFood();
    }

    private void initializeFood(int numberOfFood) {
        for (int i = 0; i < numberOfFood; i++) {
            spawnSingleFood();
        }
    }

    private void spawnSingleFood() {
        double x;
        double y;
        do {
            x = random.nextDouble(0, geometry.width());
            y = random.nextDouble(0, geometry.height());
        } while (geometry.distanceSquared(x, y, agent.getX(), agent.getY()) < eatRadius * eatRadius);
        food.add(new Food(x, y));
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
