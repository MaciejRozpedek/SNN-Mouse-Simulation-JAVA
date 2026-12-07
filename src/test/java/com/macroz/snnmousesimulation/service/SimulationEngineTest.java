package com.macroz.snnmousesimulation.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.macroz.snnmousesimulation.api.SimulationState;
import com.macroz.snnmousesimulation.core.SnnNetworkData;
import com.macroz.snnmousesimulation.loader.NetworkTopologyLoader;
import com.macroz.snnmousesimulation.loader.ScenarioProvider;
import com.macroz.snnmousesimulation.loader.SnnConfigProvider;
import com.macroz.snnmousesimulation.world.Geometry;
import com.macroz.snnmousesimulation.world.ObjectKind;
import com.macroz.snnmousesimulation.world.ObjectSettings;
import com.macroz.snnmousesimulation.world.Scenario;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SimulationEngineTest {

    private static final String NETWORK = """
            plasticity:
              stdp: {tau_plus_ms: 20, tau_minus_ms: 20, a_plus: 0.1, a_minus: 0.1, tau_eligibility_ms: 400, max_weight: 30}
              dopamine: {tau_ms: 50, tau_baseline_ms: 7000, initial_baseline: 0}
            neuron_types:
              RS: {a: 0.02, b: 0.2, c: -65.0, d: 8.0, v0: -70.0, u0: -14.0}
            groups:
              - {name: G, neurons: [{type: RS, count: 1}]}
            """;

    @Test
    void simulationStateIncludesEatenStatsAndResetsOnReload() throws Exception {
        SnnNetworkData networkData = new NetworkTopologyLoader()
                .load(new ByteArrayInputStream(NETWORK.getBytes(StandardCharsets.UTF_8)));
        Scenario scenario = new Scenario(
                new Geometry(1000, 800, Geometry.Type.TORUS),
                1L,
                List.of(
                        new ObjectSettings(ObjectKind.FOOD, 1, 5000, 0),
                        new ObjectSettings(ObjectKind.POISON, 1, 5000, 0)
                )
        );

        SnnConfigProvider configProvider = new SnnConfigProvider() {
            @Override
            public SnnNetworkData loadConfig() {
                return networkData;
            }
        };
        ScenarioProvider scenarioProvider = new ScenarioProvider() {
            @Override
            public Scenario load() {
                return scenario;
            }
        };

        SimulationEngine engine = new SimulationEngine(configProvider, scenarioProvider);

        SimulationState initialState = engine.getSimulationState();
        assertEquals(new SimulationState.EatenStats(0, Map.of(ObjectKind.FOOD, 0, ObjectKind.POISON, 0)),
                initialState.eatenStats());

        // Radius 5000 guarantees the agent touches both spawned objects on the first tick.
        engine.tick(1.0);

        SimulationState afterTick = engine.getSimulationState();
        assertEquals(2, afterTick.eatenStats().total());
        assertEquals(Map.of(ObjectKind.FOOD, 1, ObjectKind.POISON, 1), afterTick.eatenStats().byKind());

        JsonNode json = new ObjectMapper().valueToTree(afterTick);
        assertEquals(2, json.path("eatenStats").path("total").asInt());
        assertEquals(1, json.path("eatenStats").path("byKind").path("FOOD").asInt());
        assertEquals(1, json.path("eatenStats").path("byKind").path("POISON").asInt());

        engine.reloadSimulation();
        SimulationState afterReload = engine.getSimulationState();
        assertEquals(new SimulationState.EatenStats(0, Map.of(ObjectKind.FOOD, 0, ObjectKind.POISON, 0)),
                afterReload.eatenStats());
    }
}
