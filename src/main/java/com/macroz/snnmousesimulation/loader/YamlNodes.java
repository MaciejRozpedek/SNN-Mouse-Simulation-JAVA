package com.macroz.snnmousesimulation.loader;

import com.macroz.snnmousesimulation.config.ConfigValue;
import com.macroz.snnmousesimulation.exception.SnnParseException;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.error.Mark;
import org.yaml.snakeyaml.error.MarkedYAMLException;
import org.yaml.snakeyaml.nodes.MappingNode;
import org.yaml.snakeyaml.nodes.Node;
import org.yaml.snakeyaml.nodes.NodeTuple;
import org.yaml.snakeyaml.nodes.ScalarNode;
import org.yaml.snakeyaml.nodes.Tag;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class YamlNodes {

    private YamlNodes() {
    }

    static Node compose(InputStream inputStream) {
        Yaml yaml = new Yaml();
        if (inputStream == null) throw new SnnParseException("Wrong path to YAML file.");
        Node root;
        try {
            root = yaml.compose(new InputStreamReader(inputStream, StandardCharsets.UTF_8));
        } catch (MarkedYAMLException e) {
            throw new SnnParseException(e.getProblem(), e.getProblemMark());
        }
        if (root == null) throw new SnnParseException("Empty YAML file.");
        if (!(root instanceof MappingNode)) throw new SnnParseException("Root must be a map.", root.getStartMark());
        return root;
    }

    // Values are kept raw; their users convert them to the types they expect
    static Map<String, ConfigValue> loadValues(Node node, String sectionName) {
        if (!(node instanceof MappingNode mappingNode)) {
            throw new SnnParseException("'" + sectionName + "' must be a map.", node.getStartMark());
        }

        Map<String, ConfigValue> params = new LinkedHashMap<>();
        for (NodeTuple tuple : mappingNode.getValue()) {
            String name = nodeAs(tuple.getKeyNode(), String.class);
            if (!(tuple.getValueNode() instanceof ScalarNode valueNode)) {
                throw new SnnParseException("Parameter '" + name + "' must be a single value.", tuple.getValueNode().getStartMark());
            }
            if (params.containsKey(name)) {
                throw new SnnParseException("Duplicate parameter '" + name + "'.", tuple.getKeyNode().getStartMark());
            }
            Mark mark = valueNode.getStartMark();
            params.put(name, new ConfigValue(valueNode.getValue(), !valueNode.isPlain(), mark.getLine() + 1, mark.getColumn() + 1));
        }
        return Collections.unmodifiableMap(params);
    }

    static Node getChildNode(Node parent, String key) {
        if (!(parent instanceof MappingNode mappingNode)) {
            return null;
        }
        for (NodeTuple tuple : mappingNode.getValue()) {
            if (tuple.getKeyNode() instanceof ScalarNode keyNode) {
                if (keyNode.getValue().equals(key)) {
                    return Tag.NULL.equals(tuple.getValueNode().getTag()) ? null : tuple.getValueNode();
                }
            }
        }
        return null;
    }

    static Node getChildNodeRequired(Node parent, String key) {
        Node child = getChildNode(parent, key);
        if (child == null) {
            throw new SnnParseException("Missing required key '" + key + "'.", parent.getStartMark());
        }
        return child;
    }

    static void requireOnlyKeys(Node node, List<String> allowed) {
        if (!(node instanceof MappingNode mappingNode)) {
            return;
        }
        Set<String> seen = new HashSet<>();
        for (NodeTuple tuple : mappingNode.getValue()) {
            String key = nodeAs(tuple.getKeyNode(), String.class);
            if (!allowed.contains(key)) {
                throw new SnnParseException("Unknown key '" + key + "'. Allowed keys: " + String.join(", ", allowed) + ".",
                        tuple.getKeyNode().getStartMark());
            }
            if (!seen.add(key)) {
                throw new SnnParseException("Duplicate key '" + key + "'.", tuple.getKeyNode().getStartMark());
            }
        }
    }

    @SuppressWarnings("unchecked")
    static <T> T nodeAs(Node node, Class<T> clazz) {
        if (!(node instanceof ScalarNode scalarNode)) {
            throw new SnnParseException("Expected a single value.", node.getStartMark());
        }
        String value = scalarNode.getValue();
        if (clazz != String.class && !scalarNode.isPlain()) {
            throw new SnnParseException("Invalid format for type " + clazz.getSimpleName() + ": \"" + value + "\"", node.getStartMark());
        }
        try {
            if (clazz == Double.class) {
                double parsed = Double.parseDouble(value);
                if (!value.matches("[-+]?[0-9.]+([eE][-+]?[0-9]+)?") || !Double.isFinite(parsed)) {
                    throw new NumberFormatException(value);
                }
                return (T) Double.valueOf(parsed);
            }
            if (clazz == Integer.class) return (T) Integer.valueOf(value);
            if (clazz == String.class) return (T) value;
            if (clazz == Boolean.class) {
                if (value.equalsIgnoreCase("true")) return (T) Boolean.TRUE;
                if (value.equalsIgnoreCase("false")) return (T) Boolean.FALSE;
                throw new SnnParseException("Invalid format for type Boolean: " + value, node.getStartMark());
            }
        } catch (NumberFormatException e) {
            throw new SnnParseException("Invalid format for type " + clazz.getSimpleName() + ": " + value, node.getStartMark());
        }
        throw new IllegalArgumentException("Unsupported type: " + clazz);
    }
}
