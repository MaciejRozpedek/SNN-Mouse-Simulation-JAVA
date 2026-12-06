package com.macroz.snnmousesimulation.world.event;

import com.macroz.snnmousesimulation.world.ObjectKind;

public record ObjectEaten(double timestampMs, ObjectKind kind) implements AgentEvent {}
