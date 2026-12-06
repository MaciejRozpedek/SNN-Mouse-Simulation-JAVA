package com.macroz.snnmousesimulation.world.event;

public sealed interface AgentEvent permits BoundaryHit, ObjectEaten, ObjectEntered {

    double timestampMs();
}
