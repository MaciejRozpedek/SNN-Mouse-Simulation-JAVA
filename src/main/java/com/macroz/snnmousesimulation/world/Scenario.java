package com.macroz.snnmousesimulation.world;

public record Scenario(
        Geometry geometry,
        Long seed,
        int foodCount,
        double eatRadius
) {
}
