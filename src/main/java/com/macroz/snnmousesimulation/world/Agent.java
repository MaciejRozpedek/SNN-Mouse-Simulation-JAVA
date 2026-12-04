package com.macroz.snnmousesimulation.world;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.macroz.snnmousesimulation.api.SnnDiagnosticState;
import com.macroz.snnmousesimulation.config.ConfigValue;
import com.macroz.snnmousesimulation.core.SnnDiagnosticTracker;
import com.macroz.snnmousesimulation.core.SnnEngine;
import com.macroz.snnmousesimulation.core.SnnNetworkData;
import com.macroz.snnmousesimulation.core.input.InputConfig;
import com.macroz.snnmousesimulation.core.input.InputFrame;
import com.macroz.snnmousesimulation.core.input.InputStrategy;
import com.macroz.snnmousesimulation.core.input.InputSystem;
import com.macroz.snnmousesimulation.core.output.OutputConfig;
import com.macroz.snnmousesimulation.core.output.OutputStrategy;
import com.macroz.snnmousesimulation.core.output.OutputSystem;
import com.macroz.snnmousesimulation.core.reaction.ReactionConfig;
import com.macroz.snnmousesimulation.core.reaction.ReactionStrategy;
import com.macroz.snnmousesimulation.exception.AgentConfigurationException;
import com.macroz.snnmousesimulation.exception.AgentConfigurationException.StrategyType;
import com.macroz.snnmousesimulation.exception.ConfigErrorCollector;
import com.macroz.snnmousesimulation.exception.SnnParseException;
import com.macroz.snnmousesimulation.registry.Registries;

import lombok.Getter;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Getter
public class Agent implements AgentEffects {
    @Setter
    private double x;
    @Setter
    private double y;
    @Setter
    private double angle;
    // SNN instance
    @JsonIgnore
    private final SnnEngine engine;
    @JsonIgnore
    private final SnnDiagnosticTracker diagnosticTracker;
    @JsonIgnore
    private final InputSystem inputSystem;
    @JsonIgnore
    private final OutputSystem outputSystem;
    @JsonIgnore
    private final List<ReactionStrategy> reactions = new ArrayList<>();

    public Agent(double startX, double startY, SnnNetworkData data) {
        this.x = startX;
        this.y = startY;
        this.angle = 0;
        // SNN initialization
        this.engine = new SnnEngine(data);
        this.diagnosticTracker = new SnnDiagnosticTracker(engine);
        this.inputSystem = new InputSystem();
        this.outputSystem = new OutputSystem();

        ConfigErrorCollector errors = new ConfigErrorCollector();

        for (InputConfig config : data.inputConfigs()) {
            errors.collect(() -> {
                InputStrategy input = Registries.INPUTS.create(config.sensorType(), config.params(), config.line(), config.column());
                initAt(StrategyType.INPUT, config.sensorType(), config.params(), config.line(), config.column(),
                        () -> input.init(config.targetNeuronIndices().length));
                inputSystem.addInput(config.targetNeuronIndices(), input);
            });
        }

        for (OutputConfig config : data.outputConfigs()) {
            errors.collect(() -> {
                OutputStrategy output = Registries.OUTPUTS.create(config.outputType(), config.params(), config.line(), config.column());
                initAt(StrategyType.OUTPUT, config.outputType(), config.params(), config.line(), config.column(),
                        () -> output.init(config.sourceNeuronIndices().length));
                outputSystem.addOutput(config.sourceNeuronIndices(), output);
            });
        }

        for (ReactionConfig config : data.reactionConfigs()) {
            errors.collect(() -> {
                ReactionStrategy reaction = Registries.REACTIONS.create(config.reactionType(), config.params(), config.line(), config.column());
                initAt(StrategyType.REACTION, config.reactionType(), config.params(), config.line(), config.column(),
                        reaction::init);
                reactions.add(reaction);
            });
        }

        errors.throwIfAny();
    }

    private static void initAt(StrategyType kind, String type, Map<String, ConfigValue> params, int line, int column, Runnable init) {
        try {
            init.run();
        } catch (IllegalArgumentException e) {
            throw new SnnParseException(e.getMessage(), line, column);
        } catch (RuntimeException e) {
            throw new AgentConfigurationException(kind, type, params, e);
        }
    }

    public void update(InputFrame frame) {
        // 1. REACTIONS - Act on the agent directly, without the network
        for (ReactionStrategy reaction : reactions) {
            reaction.apply(frame, this);
        }

        // 2. SENSORS - Get sensory inputs and convert to currents
        var registeredInputs = inputSystem.calculateFrameInputs(frame);
        for (var input : registeredInputs) {
            engine.addInputCurrent(input.indices(), input.currents());
        }

        // 3. BRAIN PROCESS - Run one time step
        List<Integer> firedIndices = engine.step(frame.deltaTimeMs());
        diagnosticTracker.registerStep(frame.deltaTimeMs(), firedIndices);

        // 4. RESPONSE - Interpret outputs and move
        outputSystem.processOutputs(this, firedIndices, frame.deltaTimeMs());
    }

    public SnnDiagnosticState getSnnDiagnostics() {
        return diagnosticTracker.snapshot();
    }

    @Override
    public void injectDopamine(double amount) {
        engine.injectDopamine(amount);
    }

    @Override
    public void move(double distance, double rotationRadians) {
        this.angle += rotationRadians;
        this.x += Math.cos(this.angle) * distance;
        this.y += Math.sin(this.angle) * distance;
    }
}
