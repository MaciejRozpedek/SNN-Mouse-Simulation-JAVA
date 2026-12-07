package com.macroz.snnmousesimulation.service;

import com.macroz.snnmousesimulation.api.SimulationState;
import com.macroz.snnmousesimulation.loader.ScenarioProvider;
import com.macroz.snnmousesimulation.loader.SnnConfigProvider;
import com.macroz.snnmousesimulation.world.ObjectKind;
import com.macroz.snnmousesimulation.world.World;
import jakarta.annotation.PreDestroy;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Stream;

@Service
public class SimulationEngine {
    private final SnnConfigProvider snnConfigProvider;
    private final ScenarioProvider scenarioProvider;
    private static final double TICK_RATE_MS = 1;
    private static final int SSE_BROADCAST_FPS = 60;
    private static final long SSE_BROADCAST_INTERVAL_NS = 1_000_000_000L / SSE_BROADCAST_FPS;

    private volatile double speedMultiplier = 1.0;
    private volatile boolean running = false;
    private Thread simulationThread;
    private Thread sseBroadcastThread;

    private final Object worldLock = new Object();
    private World world;
    private final List<SseEmitter> emitters = new CopyOnWriteArrayList<>();

    public SimulationEngine(SnnConfigProvider snnConfigProvider, ScenarioProvider scenarioProvider) {
        this.snnConfigProvider = snnConfigProvider;
        this.scenarioProvider = scenarioProvider;
        this.world = new World(scenarioProvider.load(), snnConfigProvider.loadConfig());
    }

    public void setSpeedMultiplier(double multiplier) {
        if (!Double.isNaN(multiplier)) {
            this.speedMultiplier = Math.max(0.1, Math.min(1.0, multiplier));
        }
    }

    public synchronized void startSimulation() {
        if (running) return;
        if ((simulationThread != null && simulationThread.isAlive())
                || (sseBroadcastThread != null && sseBroadcastThread.isAlive())) {
            throw new IllegalStateException("Previous simulation threads are still running.");
        }

        running = true;
        simulationThread = new Thread(this::runLoop, "Simulation-Loop");
        simulationThread.setDaemon(true);
        simulationThread.start();

        sseBroadcastThread = new Thread(this::sseBroadcastLoop, "SSE-Broadcast-Loop");
        sseBroadcastThread.setDaemon(true);
        sseBroadcastThread.start();
    }

    public synchronized void reloadSimulation() {
        stopSimulationLocked();
        synchronized (worldLock) {
            this.world = new World(scenarioProvider.load(), snnConfigProvider.loadConfig());
        }
    }

    public List<String> listConfigs() throws IOException {
        return snnConfigProvider.list();
    }

    public String readConfig(String name) throws IOException {
        return snnConfigProvider.read(name);
    }

    public synchronized void saveConfig(String name, String yaml, boolean overwrite) throws IOException {
        World newWorld = new World(scenarioProvider.load(), snnConfigProvider.parse(yaml));
        snnConfigProvider.save(name, yaml, overwrite);
        stopSimulationLocked();
        synchronized (worldLock) {
            this.world = newWorld;
        }
    }

    private void runLoop() {
        long expectedTime = System.nanoTime();

        while (running) {
            tick(TICK_RATE_MS);

            long targetInterval = currentTickIntervalNanos();
            expectedTime += targetInterval;
            sleepUntilNanos(expectedTime);
        }
    }

    void tick(double deltaTime) {
        try {
            synchronized (worldLock) {
                world.update(deltaTime);
            }
        } catch (Exception e) {
            System.err.println("Simulation tick failed: " + e.getMessage());
            e.printStackTrace();
        }
    }

    private void sseBroadcastLoop() {
        long expectedTime = System.nanoTime();

        while (running) {
            expectedTime += SSE_BROADCAST_INTERVAL_NS;
            sleepUntilNanos(expectedTime);
            if (!running) break;

            try {
                SimulationState state;
                synchronized (worldLock) {
                    state = getSimulationState();
                }
                broadcast(state);
            } catch (Exception e) {
                System.err.println("SSE broadcast failed: " + e.getMessage());
                e.printStackTrace();
            }

            if (System.nanoTime() - expectedTime >= SSE_BROADCAST_INTERVAL_NS) {
                expectedTime = System.nanoTime();
            }
        }
    }

    private long currentTickIntervalNanos() {
        return (long) (TICK_RATE_MS * 1_000_000L / speedMultiplier);
    }

    private void sleepUntilNanos(long expectedTime) {
        long sleepTime = expectedTime - System.nanoTime();
        if (sleepTime <= 0) return;

        long millis = sleepTime / 1_000_000L;
        int nanos = (int) (sleepTime % 1_000_000L);
        try {
            Thread.sleep(millis, nanos);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            running = false;
        }
    }

    private void broadcast(SimulationState state) {
        for (SseEmitter emitter : emitters) {
            try {
                emitter.send(SseEmitter.event()
                        .name("state")
                        .data(state));
            } catch (IOException e) {
                emitter.complete();
                emitters.remove(emitter);
            }
        }
    }

    public synchronized SseEmitter subscribe() {
        SseEmitter emitter = new SseEmitter(0L); // No timeout

        emitter.onCompletion(() -> emitters.remove(emitter));
        emitter.onTimeout(() -> emitters.remove(emitter));
        emitter.onError(e -> emitters.remove(emitter));

        if (!running) {
            emitter.complete();
            return emitter;
        }
        emitters.add(emitter);
        return emitter;
    }

    @PreDestroy
    public synchronized void stopSimulation() {
        stopSimulationLocked();
    }

    private void stopSimulationLocked() {
        running = false;
        boolean simulationStopped = stopThread(simulationThread, "simulation");
        boolean sseBroadcastStopped = stopThread(sseBroadcastThread, "SSE broadcast");

        if (simulationStopped) simulationThread = null;
        if (sseBroadcastStopped) sseBroadcastThread = null;

        for (SseEmitter emitter : emitters) {
            emitter.complete();
        }
        emitters.clear();

        if (!simulationStopped || !sseBroadcastStopped) {
            throw new IllegalStateException("Simulation threads did not stop within the timeout.");
        }
    }

    private boolean stopThread(Thread thread, String threadName) {
        if (thread == null) return true;

        thread.interrupt();
        try {
            thread.join(1000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            System.err.println("Failed to join " + threadName + " thread");
            return false;
        }
        return !thread.isAlive();
    }

    SimulationState getSimulationState() {
        var agent = world.getAgent();
        var objects = Arrays.stream(ObjectKind.values()).flatMap(kind -> world.getObjects(kind).stream()).toList();
        var hiddenFood = world.getHiddenFood();

        var agentState = new SimulationState.AgentState(
                agent.getX(), agent.getY(), agent.getAngle()
        );

        var foodStates = objects.stream()
                .filter(o -> o.kind() == ObjectKind.FOOD)
                .map(f -> new SimulationState.FoodState(f.x(), f.y()))
                .toList();

        var objectStates = Stream.concat(
                objects.stream().map(o -> new SimulationState.ObjectState(o.kind(), o.x(), o.y(), world.radius(o.kind()), true)),
                hiddenFood.stream().map(o -> new SimulationState.ObjectState(o.kind(), o.x(), o.y(), world.radius(o.kind()), false))
        ).toList();

        var eatenCounts = world.getEatenCounts();
        int totalEaten = eatenCounts.values().stream().mapToInt(Integer::intValue).sum();
        var eatenStats = new SimulationState.EatenStats(totalEaten, eatenCounts);

        var geometry = world.getGeometry();
        return new SimulationState(world.getSimulationTimeMs(), geometry.width(), geometry.height(), agentState,
                foodStates, objectStates, eatenStats, agent.getSnnDiagnostics());
    }
}
