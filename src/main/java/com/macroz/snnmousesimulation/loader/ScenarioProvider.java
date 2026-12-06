package com.macroz.snnmousesimulation.loader;

import com.macroz.snnmousesimulation.world.Scenario;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

@Component
public class ScenarioProvider {

    @Value("${snn.scenario.path:src/main/resources/config/Scenario.yaml}")
    private String scenarioPath;

    public Scenario load() {
        Path file = Path.of(scenarioPath);
        try (InputStream is = Files.exists(file) ? Files.newInputStream(file) : getClass().getResourceAsStream("/config/Scenario.yaml")) {
            return new ScenarioLoader().load(is);
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to read the scenario " + file, e);
        }
    }
}
