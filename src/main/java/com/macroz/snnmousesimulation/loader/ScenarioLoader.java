package com.macroz.snnmousesimulation.loader;

import com.macroz.snnmousesimulation.config.ConfigParams;
import com.macroz.snnmousesimulation.exception.ConfigErrorCollector;
import com.macroz.snnmousesimulation.world.Geometry;
import com.macroz.snnmousesimulation.world.Scenario;
import org.yaml.snakeyaml.error.Mark;
import org.yaml.snakeyaml.nodes.Node;

import java.io.InputStream;
import java.util.List;

import static com.macroz.snnmousesimulation.loader.YamlNodes.*;

public class ScenarioLoader {

    private record WorldSection(Geometry geometry, Long seed) {}
    private record FoodSection(int count, double eatRadius) {}

    public Scenario load(InputStream inputStream) {
        Node root = compose(inputStream);
        ConfigErrorCollector errors = new ConfigErrorCollector();

        errors.collect(() -> requireOnlyKeys(root, List.of("world", "food")));
        WorldSection world = errors.collect(() -> loadWorld(getChildNodeRequired(root, "world")));
        Node foodNode = getChildNode(root, "food");
        FoodSection food = foodNode == null ? new FoodSection(0, 30.0) : errors.collect(() -> loadFood(foodNode));

        errors.throwIfAny();
        return new Scenario(world.geometry(), world.seed(), food.count(), food.eatRadius());
    }


    private WorldSection loadWorld(Node node) {
        return params(node, "world").build(params -> new WorldSection(
                new Geometry(
                        params.getRequiredDouble("width").positive().get(),
                        params.getRequiredDouble("height").positive().get(),
                        params.getEnum("type", Geometry.Type.class, Geometry.Type.TORUS).get()),
                params.getOptionalLong("seed").get()));
    }

    private FoodSection loadFood(Node node) {
        return params(node, "food").build(params -> new FoodSection(
                params.getRequiredInt("count").nonNegative().get(),
                params.getDouble("eat_radius", 30.0).positive().get()));
    }

    private ConfigParams params(Node node, String section) {
        Mark mark = node.getStartMark();
        return new ConfigParams(loadValues(node, section), mark.getLine() + 1, mark.getColumn() + 1);
    }
}
