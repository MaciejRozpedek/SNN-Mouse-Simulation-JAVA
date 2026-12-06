package com.macroz.snnmousesimulation.api;

import com.macroz.snnmousesimulation.world.ObjectKind;

import java.util.List;

public record SimulationState(
    double simulationTimeMs,
    double worldWidth,
    double worldHeight,
    AgentState agent,
    List<FoodState> food,
    List<ObjectState> objects,
    SnnDiagnosticState snnDiagnostics
) {
    public record AgentState(double x, double y, double angle) {}
    public record FoodState(double x, double y) {}
    public record ObjectState(ObjectKind kind, double x, double y, double radius, boolean visible) {}
}
