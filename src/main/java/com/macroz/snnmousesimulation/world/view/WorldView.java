package com.macroz.snnmousesimulation.world.view;

import com.macroz.snnmousesimulation.world.Geometry;
import com.macroz.snnmousesimulation.world.ObjectKind;
import com.macroz.snnmousesimulation.world.World;
import com.macroz.snnmousesimulation.world.WorldObject;

import java.util.List;

public final class WorldView {

    private final World world;

    private WorldView(World world) {
        this.world = world;
    }

    public static WorldView from(World world) {
        return new WorldView(world);
    }

    public Geometry geometry() {
        return world.getGeometry();
    }

    public List<WorldObject> objects(ObjectKind kind) {
        return world.getObjects(kind);
    }
}
