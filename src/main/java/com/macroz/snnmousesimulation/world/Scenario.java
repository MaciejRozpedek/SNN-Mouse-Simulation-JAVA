package com.macroz.snnmousesimulation.world;

import java.util.List;

public record Scenario(
        Geometry geometry,
        Long seed,
        List<ObjectSettings> objects
) {
}
