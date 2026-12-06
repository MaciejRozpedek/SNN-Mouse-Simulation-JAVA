package com.macroz.snnmousesimulation.loader;

import com.macroz.snnmousesimulation.config.ConfigParams;
import com.macroz.snnmousesimulation.exception.ConfigErrorCollector;
import com.macroz.snnmousesimulation.exception.SnnParseException;
import com.macroz.snnmousesimulation.world.Geometry;
import com.macroz.snnmousesimulation.world.ObjectKind;
import com.macroz.snnmousesimulation.world.ObjectSettings;
import com.macroz.snnmousesimulation.world.Scenario;
import org.yaml.snakeyaml.error.Mark;
import org.yaml.snakeyaml.nodes.MappingNode;
import org.yaml.snakeyaml.nodes.Node;
import org.yaml.snakeyaml.nodes.NodeTuple;
import org.yaml.snakeyaml.nodes.ScalarNode;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static com.macroz.snnmousesimulation.loader.YamlNodes.*;

public class ScenarioLoader {

    private record WorldSection(Geometry geometry, Long seed) {}

    private final ConfigErrorCollector errors = new ConfigErrorCollector();

    public Scenario load(InputStream inputStream) {
        Node root = compose(inputStream);

        errors.collect(() -> requireOnlyKeys(root, List.of("world", "objects")));
        WorldSection world = errors.collect(() -> loadWorld(getChildNodeRequired(root, "world")));
        Node objectsNode = getChildNode(root, "objects");
        List<ObjectSettings> objects = objectsNode == null ? List.of() : errors.collect(() -> loadObjects(objectsNode));

        errors.throwIfAny();
        return new Scenario(world.geometry(), world.seed(), objects);
    }

    private WorldSection loadWorld(Node node) {
        return params(node, "world").build(params -> new WorldSection(
                new Geometry(
                        params.getRequiredDouble("width").positive().get(),
                        params.getRequiredDouble("height").positive().get(),
                        params.getEnum("type", Geometry.Type.class, Geometry.Type.TORUS).get()),
                params.getOptionalLong("seed").get()));
    }

    private List<ObjectSettings> loadObjects(Node node) {
        if (!(node instanceof MappingNode mappingNode)) {
            throw new SnnParseException("section 'objects' must be a map.", node.getStartMark());
        }
        List<ObjectSettings> objects = new ArrayList<>();
        Set<ObjectKind> seen = EnumSet.noneOf(ObjectKind.class);
        for (NodeTuple tuple : mappingNode.getValue()) {
            errors.collect(() -> {
                ObjectKind kind = readObjectKind(tuple.getKeyNode());
                if (!seen.add(kind)) {
                    throw new SnnParseException("Duplicate key '" + kind.name().toLowerCase() + "'.", tuple.getKeyNode().getStartMark());
                }
                objects.add(loadObject(kind, tuple.getValueNode()));
            });
        }
        if (seen.contains(ObjectKind.CONTAINER) && !seen.contains(ObjectKind.FOOD)) {
            Node containerKey = mappingNode.getValue().stream()
                    .map(NodeTuple::getKeyNode)
                    .filter(key -> key instanceof ScalarNode scalar && scalar.getValue().equalsIgnoreCase("container"))
                    .findFirst()
                    .orElseThrow();
            throw new SnnParseException("A container needs a 'food' entry for the food inside (use count: 0 for no free food).",
                    containerKey.getStartMark());
        }
        return objects;
    }

    private ObjectKind readObjectKind(Node keyNode) {
        String key = nodeAs(keyNode, String.class);
        for (ObjectKind kind : ObjectKind.values()) {
            if (kind.name().equalsIgnoreCase(key)) {
                return kind;
            }
        }
        String allowed = Arrays.stream(ObjectKind.values()).map(kind -> kind.name().toLowerCase()).collect(Collectors.joining(", "));
        throw new SnnParseException("Unknown object kind '" + key + "'. Allowed kinds: " + allowed + ".", keyNode.getStartMark());
    }

    private ObjectSettings loadObject(ObjectKind kind, Node node) {
        return params(node, kind.name().toLowerCase()).build(params -> new ObjectSettings(
                kind,
                params.getRequiredInt("count").nonNegative().get(),
                params.getRequiredDouble("radius").positive().get(),
                kind == ObjectKind.CONTAINER ? params.getDouble("food_chance", 1.0).between(0.0, 1.0).get() : 0.0));
    }

    private ConfigParams params(Node node, String section) {
        Mark mark = node.getStartMark();
        return new ConfigParams(loadValues(node, section), mark.getLine() + 1, mark.getColumn() + 1);
    }
}
