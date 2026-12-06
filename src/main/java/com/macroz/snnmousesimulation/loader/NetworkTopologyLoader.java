package com.macroz.snnmousesimulation.loader;

import com.macroz.snnmousesimulation.core.IzhikevichParams;
import com.macroz.snnmousesimulation.core.PlasticityParams;
import com.macroz.snnmousesimulation.core.SnnNetworkData;
import com.macroz.snnmousesimulation.core.input.InputConfig;
import com.macroz.snnmousesimulation.core.output.OutputConfig;
import com.macroz.snnmousesimulation.core.reaction.ReactionConfig;
import com.macroz.snnmousesimulation.exception.ConfigErrorCollector;
import com.macroz.snnmousesimulation.exception.SnnParseException;
import com.macroz.snnmousesimulation.loader.structure.GroupInfo;
import com.macroz.snnmousesimulation.loader.structure.NeuronInfo;
import com.macroz.snnmousesimulation.config.ConfigParams;
import com.macroz.snnmousesimulation.config.ConfigValue;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.error.Mark;
import org.yaml.snakeyaml.error.MarkedYAMLException;
import org.yaml.snakeyaml.nodes.*;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;

public class NetworkTopologyLoader {

    private PlasticityParams plasticity;
    private final List<IzhikevichParams> neuronParamTypes = new ArrayList<>();
    private final Map<String, Integer> neuronTypeToIdMap = new HashMap<>();
    private boolean neuronTypesLoaded;
    private final List<Integer> globalNeuronTypeIds = new ArrayList<>();

    private final List<List<Integer>> synapticTargets = new ArrayList<>();
    private final List<List<Double>> synapticWeights = new ArrayList<>();

    // Helper to prevent duplicate connections during generation: existingConnections[srcIndex].contains(targetIndex)
    private final List<Set<Integer>> existingConnections = new ArrayList<>();

    private GroupInfo rootGroup;
    private int totalNeuronCount = 0;
    private final Random random = new Random();

    private final List<InputConfig> inputConfigs = new ArrayList<>();
    private final List<OutputConfig> outputConfigs = new ArrayList<>();
    private final List<ReactionConfig> reactionConfigs = new ArrayList<>();
    private final ConfigErrorCollector errors = new ConfigErrorCollector();

    public record GroupPair(GroupInfo from, GroupInfo to) {
    }

    public SnnNetworkData load(InputStream inputStream) {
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

        errors.collect(() -> requireOnlyKeys(root, List.of("plasticity", "neuron_types", "groups", "inputs", "outputs", "reactions", "connections")));
        errors.collect(() -> plasticity = loadPlasticity(getChildNodeRequired(root, "plasticity")));
        errors.collect(() -> loadNeuronTypes(getChildNodeRequired(root, "neuron_types")));

        rootGroup = new GroupInfo();
        rootGroup.setFullName("root");
        rootGroup.setStartIndex(0);

        errors.collect(() -> loadGroups(getChildNodeRequired(root, "groups"), rootGroup));
        rootGroup.setTotalCount(totalNeuronCount);

        for (int i = 0; i < totalNeuronCount; i++) {
            synapticTargets.add(new ArrayList<>());
            synapticWeights.add(new ArrayList<>());
            existingConnections.add(new HashSet<>());
        }

        Node connectionsNode = getChildNode(root, "connections");
        if (connectionsNode != null) {
            errors.collect(() -> loadConnections(connectionsNode));
        }

        Node inputsNode = getChildNode(root, "inputs");
        if (inputsNode != null) {
            errors.collect(() -> loadInputs(inputsNode));
        }

        Node outputsNode = getChildNode(root, "outputs");
        if (outputsNode != null) {
            errors.collect(() -> loadOutputs(outputsNode));
        }

        Node reactionsNode = getChildNode(root, "reactions");
        if (reactionsNode != null) {
            errors.collect(() -> loadReactions(reactionsNode));
        }

        errors.throwIfAny();
        return buildDto();
    }

    private SnnNetworkData buildDto() {
        int[] typeIdsArr = globalNeuronTypeIds.stream().mapToInt(i -> i).toArray();
        double[] vArr = globalNeuronTypeIds.stream().mapToDouble(typeId -> neuronParamTypes.get(typeId).v0()).toArray();
        double[] uArr = globalNeuronTypeIds.stream().mapToDouble(typeId -> neuronParamTypes.get(typeId).u0()).toArray();

        int[][] targetsArr = new int[totalNeuronCount][];
        double[][] weightsArr = new double[totalNeuronCount][];

        for (int i = 0; i < totalNeuronCount; i++) {
            List<Integer> tList = synapticTargets.get(i);
            List<Double> wList = synapticWeights.get(i);

            targetsArr[i] = tList.stream().mapToInt(v -> v).toArray();
            weightsArr[i] = wList.stream().mapToDouble(v -> v).toArray();
        }

        return new SnnNetworkData(
                new ArrayList<>(neuronParamTypes),
                typeIdsArr,
                vArr,
                uArr,
                targetsArr,
                weightsArr,
                plasticity,
                new ArrayList<>(inputConfigs),
                new ArrayList<>(outputConfigs),
                new ArrayList<>(reactionConfigs)
        );
    }

    private void loadInputs(Node node) {
        if (!(node instanceof SequenceNode sequenceNode)) {
            throw new SnnParseException("section 'inputs' must be a sequence.", node.getStartMark());
        }

        for (Node inputNode : sequenceNode.getValue()) {
            errors.collect(() -> loadInput(inputNode));
        }
    }

    private void loadInput(Node inputNode) {
        requireOnlyKeys(inputNode, List.of("name", "input_type", "target_group", "target_type", "params"));
        String name = nodeAs(getChildNodeRequired(inputNode, "name"), String.class);
        String type = nodeAs(getChildNodeRequired(inputNode, "input_type"), String.class);
        Node targetNode = getChildNodeRequired(inputNode, "target_group");
        String target = readGroupPattern(targetNode);
        int targetTypeId = readNeuronTypeId(inputNode, "target_type");

        Map<String, ConfigValue> params = loadParams(inputNode);

        var targetGroup = findMatchingGroups(target, target, false).stream()
                .filter(pair -> pair.from().getFullName().equals(pair.to().getFullName()))
                .map(GroupPair::from)
                .reduce((a, b) -> {
                    throw new SnnParseException("Input target group '" + target + "' is ambiguous.", targetNode.getStartMark());
                })
                .orElseThrow(() -> new SnnParseException("Input target group '" + target + "' not found.", targetNode.getStartMark()));

        List<Integer> targetNeurons = collectNeurons(targetGroup, targetTypeId);

        inputConfigs.add(new InputConfig(
                name,
                type,
                targetNeurons.stream().mapToInt(i -> i).toArray(),
                params,
                inputNode.getStartMark().getLine() + 1,
                inputNode.getStartMark().getColumn() + 1
        ));
    }

    private void loadOutputs(Node node) {
        if (!(node instanceof SequenceNode sequenceNode)) {
            throw new SnnParseException("section 'outputs' must be a sequence.", node.getStartMark());
        }

        for (Node outputNode : sequenceNode.getValue()) {
            errors.collect(() -> loadOutput(outputNode));
        }
    }

    private void loadOutput(Node outputNode) {
        requireOnlyKeys(outputNode, List.of("name", "output_type", "source_group", "source_type", "params"));
        String name = nodeAs(getChildNodeRequired(outputNode, "name"), String.class);
        String strategyType = nodeAs(getChildNodeRequired(outputNode, "output_type"), String.class);
        Node sourceNode = getChildNodeRequired(outputNode, "source_group");
        String sourceGroupPattern = readGroupPattern(sourceNode);
        int sourceTypeId = readNeuronTypeId(outputNode, "source_type");

        Map<String, ConfigValue> params = loadParams(outputNode);

        var sourceGroup = findMatchingGroups(sourceGroupPattern, sourceGroupPattern, false).stream()
                .filter(pair -> pair.from().getFullName().equals(pair.to().getFullName()))
                .map(GroupPair::from)
                .reduce((a, b) -> {
                    throw new SnnParseException("Output source group '" + sourceGroupPattern + "' is ambiguous.", sourceNode.getStartMark());
                })
                .orElseThrow(() -> new SnnParseException("Output source group '" + sourceGroupPattern + "' not found.", sourceNode.getStartMark()));

        List<Integer> sourceNeurons = collectNeurons(sourceGroup, sourceTypeId);

        outputConfigs.add(new OutputConfig(
                name,
                strategyType,
                sourceNeurons.stream().mapToInt(i -> i).toArray(),
                params,
                outputNode.getStartMark().getLine() + 1,
                outputNode.getStartMark().getColumn() + 1
        ));
    }

    private void loadReactions(Node node) {
        if (!(node instanceof SequenceNode sequenceNode)) {
            throw new SnnParseException("section 'reactions' must be a sequence.", node.getStartMark());
        }

        for (Node reactionNode : sequenceNode.getValue()) {
            errors.collect(() -> loadReaction(reactionNode));
        }
    }

    private void loadReaction(Node reactionNode) {
        requireOnlyKeys(reactionNode, List.of("name", "reaction_type", "params"));
        reactionConfigs.add(new ReactionConfig(
                nodeAs(getChildNodeRequired(reactionNode, "name"), String.class),
                nodeAs(getChildNodeRequired(reactionNode, "reaction_type"), String.class),
                loadParams(reactionNode),
                reactionNode.getStartMark().getLine() + 1,
                reactionNode.getStartMark().getColumn() + 1
        ));
    }

    private Map<String, ConfigValue> loadParams(Node parentNode) {
        Node paramsNode = getChildNode(parentNode, "params");
        if (paramsNode == null || Tag.NULL.equals(paramsNode.getTag())) {
            return Map.of();
        }
        return loadValues(paramsNode, "params");
    }

    // Values are kept raw; their users convert them to the types they expect
    private Map<String, ConfigValue> loadValues(Node node, String sectionName) {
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

    private PlasticityParams loadPlasticity(Node node) {
        if (!(node instanceof MappingNode)) {
            throw new SnnParseException("section 'plasticity' must be a map.", node.getStartMark());
        }

        errors.collect(() -> requireOnlyKeys(node, List.of("stdp", "dopamine")));
        PlasticityParams.Stdp stdp = errors.collect(() -> loadStdp(node));
        PlasticityParams.Dopamine dopamine = errors.collect(() -> loadDopamine(node));

        return new PlasticityParams(stdp, dopamine);
    }

    private PlasticityParams.Stdp loadStdp(Node node) {
        Node stdpNode = getChildNodeRequired(node, "stdp");
        Mark stdpMark = stdpNode.getStartMark();
        ConfigParams stdpParams = new ConfigParams(loadValues(stdpNode, "stdp"), stdpMark.getLine() + 1, stdpMark.getColumn() + 1);
        return stdpParams.build(params -> new PlasticityParams.Stdp(
                params.getRequiredDouble("tau_plus_ms").positive().get(),
                params.getRequiredDouble("tau_minus_ms").positive().get(),
                params.getRequiredDouble("a_plus").nonNegative().get(),
                params.getRequiredDouble("a_minus").nonNegative().get(),
                params.getRequiredDouble("tau_eligibility_ms").positive().get(),
                params.getRequiredDouble("max_weight").positive().get()));
    }

    private PlasticityParams.Dopamine loadDopamine(Node node) {
        Node dopamineNode = getChildNodeRequired(node, "dopamine");
        Mark dopamineMark = dopamineNode.getStartMark();
        ConfigParams dopamineParams = new ConfigParams(loadValues(dopamineNode, "dopamine"), dopamineMark.getLine() + 1, dopamineMark.getColumn() + 1);
        return dopamineParams.build(params -> new PlasticityParams.Dopamine(
                params.getRequiredDouble("tau_ms").positive().get(),
                params.getRequiredDouble("tau_baseline_ms").positive().get(),
                params.getRequiredDouble("initial_baseline").get()));
    }

    private void loadNeuronTypes(Node node) {
        if (!(node instanceof MappingNode mappingNode)) {
            throw new SnnParseException("section 'neuron_types' must be a map.", node.getStartMark());
        }

        for (NodeTuple tuple : mappingNode.getValue()) {
            String typeName = nodeAs(tuple.getKeyNode(), String.class);
            if (neuronTypeToIdMap.containsKey(typeName)) {
                throw new SnnParseException("Duplicate neuron type: " + typeName, tuple.getKeyNode().getStartMark());
            }
            int typeId = neuronParamTypes.size();
            neuronTypeToIdMap.put(typeName, typeId);
            neuronParamTypes.add(null);
            errors.collect(() -> neuronParamTypes.set(typeId, loadNeuronParams(tuple.getValueNode())));
        }
        neuronTypesLoaded = true;
    }

    private IzhikevichParams loadNeuronParams(Node paramsNode) {
        requireOnlyKeys(paramsNode, List.of("a", "b", "c", "d", "v0", "u0"));
        double a = nodeAs(getChildNodeRequired(paramsNode, "a"), Double.class);
        double b = nodeAs(getChildNodeRequired(paramsNode, "b"), Double.class);
        double c = nodeAs(getChildNodeRequired(paramsNode, "c"), Double.class);
        double d = nodeAs(getChildNodeRequired(paramsNode, "d"), Double.class);
        double v0 = nodeAs(getChildNodeRequired(paramsNode, "v0"), Double.class);
        double u0 = nodeAs(getChildNodeRequired(paramsNode, "u0"), Double.class);

        return new IzhikevichParams(a, b, c, d, v0, u0);
    }

    private void loadGroups(Node node, GroupInfo parentGroup) {
        if (!(node instanceof SequenceNode sequenceNode)) {
            throw new SnnParseException((parentGroup == rootGroup ? "section 'groups'" : "'subgroups'") + " must be a sequence.", node.getStartMark());
        }

        for (Node groupNode : sequenceNode.getValue()) {
            errors.collect(() -> loadGroup(groupNode, parentGroup));
        }
    }

    private void loadGroup(Node groupNode, GroupInfo parentGroup) {
        Node nameNode = getChildNodeRequired(groupNode, "name");
        String name = nodeAs(nameNode, String.class);
        if (!name.matches("[A-Za-z0-9_-]+")) {
            throw new SnnParseException("Invalid group name '" + name + "': only letters, digits, '_' and '-' are allowed.", nameNode.getStartMark());
        }

        GroupInfo subgroup = new GroupInfo();
        subgroup.setName(name);
        subgroup.setFullName(parentGroup.getFullName().equals("root") ? name : parentGroup.getFullName() + "." + name);
        subgroup.setStartIndex(totalNeuronCount);
        parentGroup.getSubgroups().add(subgroup);

        requireOnlyKeys(groupNode, List.of("name", "neurons", "subgroups"));
        Node neuronsNode = getChildNode(groupNode, "neurons");
        Node subgroupsNode = getChildNode(groupNode, "subgroups");

        if (neuronsNode != null && subgroupsNode != null) {
            throw new SnnParseException("Group '" + subgroup.getFullName() + "' cannot have both 'neurons' and 'subgroups'.", groupNode.getStartMark());
        }

        if (neuronsNode != null) {
            loadNeuronData(neuronsNode, subgroup);
        } else if (subgroupsNode != null) {
            loadGroups(subgroupsNode, subgroup);
        }

        subgroup.setTotalCount(totalNeuronCount - subgroup.getStartIndex());
    }

    private void loadNeuronData(Node neuronsNode, GroupInfo groupInfo) {
        if (!(neuronsNode instanceof SequenceNode sequenceNode)) {
            throw new SnnParseException("'neurons' must be a sequence.", neuronsNode.getStartMark());
        }

        for (Node nNode : sequenceNode.getValue()) {
            errors.collect(() -> loadNeuronEntry(nNode, groupInfo));
        }
    }

    private void loadNeuronEntry(Node nNode, GroupInfo groupInfo) {
        requireOnlyKeys(nNode, List.of("type", "count"));
        Node typeNode = getChildNodeRequired(nNode, "type");
        String typeName = nodeAs(typeNode, String.class);
        int count = getCount(nNode);

        if (count == 0) {
            return;
        }
        int typeId = getNeuronTypeId(typeName, typeNode);

        NeuronInfo nInfo = new NeuronInfo(typeId, count, totalNeuronCount);
        groupInfo.getNeurons().add(nInfo);

        for (int i = 0; i < count; i++) {
            globalNeuronTypeIds.add(typeId);
        }
        totalNeuronCount += count;
    }

    private void loadConnections(Node node) {
        if (!(node instanceof SequenceNode sequenceNode)) {
            throw new SnnParseException("section 'connections' must be a sequence.", node.getStartMark());
        }

        for (Node connectionNode : sequenceNode.getValue()) {
            errors.collect(() -> loadConnection(connectionNode));
        }
    }

    private void loadConnection(Node connectionNode) {
        requireOnlyKeys(connectionNode, List.of("from", "to", "from_type", "to_type", "exclude_self", "weight", "rule"));
        String fromGroup = readGroupPattern(getChildNodeRequired(connectionNode, "from"));
        String toGroup = readGroupPattern(getChildNodeRequired(connectionNode, "to"));
        int fromTypeId = readNeuronTypeId(connectionNode, "from_type");
        int toTypeId = readNeuronTypeId(connectionNode, "to_type");

        boolean excludeSelf = false;
        Node excludeNode = getChildNode(connectionNode, "exclude_self");
        if (excludeNode != null) {
            excludeSelf = nodeAs(excludeNode, Boolean.class);
        }

        Node ruleNode = getChildNodeRequired(connectionNode, "rule");
        requireOnlyKeys(ruleNode, List.of("type", "allow_autapses", "probability", "count"));
        Node weightNode = getChildNodeRequired(connectionNode, "weight");

        WeightGenerator weightGen = createWeightGenerator(weightNode);

        List<GroupPair> matchedPairs = findMatchingGroups(fromGroup, toGroup, excludeSelf);

        for (GroupPair pair : matchedPairs) {
            createConnectionsBetweenGroups(pair.from(), pair.to(), fromTypeId, toTypeId, ruleNode, weightGen);
        }
    }

    private void createConnectionsBetweenGroups(GroupInfo fromGroup, GroupInfo toGroup,
                                                int fromTypeId, int toTypeId,
                                                Node ruleNode, WeightGenerator weightGen) {

        List<Integer> fromNeurons = collectNeurons(fromGroup, fromTypeId);
        List<Integer> toNeurons = collectNeurons(toGroup, toTypeId);

        if (fromNeurons.isEmpty() || toNeurons.isEmpty()) return;

        String ruleType = nodeAs(getChildNodeRequired(ruleNode, "type"), String.class);

        Boolean allowAutapses = false;

        Node autapsesNode = getChildNode(ruleNode, "allow_autapses");
        if (autapsesNode != null) {
            allowAutapses = nodeAs(autapsesNode, Boolean.class);
        }


        switch (ruleType) {
            case "all_to_all" -> {
                for (int src : fromNeurons) {
                    for (int tgt : toNeurons) {
                        addConnection(src, tgt, weightGen, allowAutapses);
                    }
                }
            }
            case "one_to_one" -> {
                if (fromNeurons.size() != toNeurons.size()) {
                    throw new SnnParseException("Size mismatch for 'one_to_one' rule.", ruleNode.getStartMark());
                }
                for (int i = 0; i < fromNeurons.size(); i++) {
                    addConnection(fromNeurons.get(i), toNeurons.get(i), weightGen, allowAutapses);
                }
            }
            case "probabilistic" -> {
                Node probabilityNode = getChildNodeRequired(ruleNode, "probability");
                double probability = nodeAs(probabilityNode, Double.class);
                if (!(probability >= 0 && probability <= 1)) {
                    throw new SnnParseException("Probability must be between 0 and 1, got " + probability + ".", probabilityNode.getStartMark());
                }
                for (int src : fromNeurons) {
                    for (int tgt : toNeurons) {
                        if (random.nextDouble() < probability) {
                            addConnection(src, tgt, weightGen, allowAutapses);
                        }
                    }
                }
            }
            case "fixed_out_degree" -> {
                int count = getCount(ruleNode);
                for (int src : fromNeurons) {
                    List<Integer> candidates = new ArrayList<>();
                    for (int tgt : toNeurons) {
                        if (!isValidConnection(src, tgt, allowAutapses)) continue;
                        candidates.add(tgt);
                    }
                    Collections.shuffle(candidates, random);
                    int limit = Math.min(count, candidates.size());
                    for (int k = 0; k < limit; k++) {
                        addConnection(src, candidates.get(k), weightGen, allowAutapses);
                    }
                }
            }
            case "fixed_in_degree" -> {
                int count = getCount(ruleNode);
                for (int tgt : toNeurons) {
                    List<Integer> candidates = new ArrayList<>();
                    for (int src : fromNeurons) {
                        if (!isValidConnection(src, tgt, allowAutapses)) continue;
                        candidates.add(src);
                    }
                    Collections.shuffle(candidates, random);
                    int limit = Math.min(count, candidates.size());
                    for (int k = 0; k < limit; k++) {
                        addConnection(candidates.get(k), tgt, weightGen, allowAutapses);
                    }
                }
            }
            default -> throw new SnnParseException("Unknown rule type: " + ruleType, ruleNode.getStartMark());
        }
    }

    @SuppressWarnings("BooleanMethodIsAlwaysInverted")
    private boolean isValidConnection(int src, int tgt, boolean allowAutapses) {
        if (!allowAutapses && src == tgt) return false;
        return !existingConnections.get(src).contains(tgt);
    }

    private void addConnection(int src, int tgt, WeightGenerator weightGen, boolean allowAutapses) {
        if (!isValidConnection(src, tgt, allowAutapses)) return;

        if (existingConnections.get(src).contains(tgt)) return;

        synapticTargets.get(src).add(tgt);
        synapticWeights.get(src).add(weightGen.generate());
        existingConnections.get(src).add(tgt);
    }

    private List<Integer> collectNeurons(GroupInfo group, int typeId) {
        List<Integer> indices = new ArrayList<>();
        collectNeuronsRecursive(group, typeId, indices);
        return indices;
    }

    private void collectNeuronsRecursive(GroupInfo group, int typeId, List<Integer> indices) {
        if (!group.getSubgroups().isEmpty()) {
            for (GroupInfo sub : group.getSubgroups()) {
                collectNeuronsRecursive(sub, typeId, indices);
            }
        }
        for (NeuronInfo nInfo : group.getNeurons()) {
            if (typeId == -1 || nInfo.getTypeId() == typeId) {
                for (int i = 0; i < nInfo.getCount(); i++) {
                    indices.add(nInfo.getStartIndex() + i);
                }
            }
        }
    }

    private int readNeuronTypeId(Node parent, String key) {
        Node node = getChildNodeRequired(parent, key);
        String typeName = nodeAs(node, String.class);
        return typeName.equals("all") ? -1 : getNeuronTypeId(typeName, node);
    }

    private int getNeuronTypeId(String typeName, Node context) {
        if (!neuronTypeToIdMap.containsKey(typeName) && neuronTypesLoaded) {
            throw new SnnParseException("Unknown neuron type: " + typeName, context.getStartMark());
        }
        return neuronTypeToIdMap.getOrDefault(typeName, -1);
    }

    private int getCount(Node parent) {
        Node countNode = getChildNodeRequired(parent, "count");
        int count = nodeAs(countNode, Integer.class);
        if (count < 0) {
            throw new SnnParseException("Count must be non-negative, got " + count + ".", countNode.getStartMark());
        }
        return count;
    }

    private WeightGenerator createWeightGenerator(Node weightNode) {
        try {
            if (!(weightNode instanceof MappingNode)) {
                throw new SnnParseException("Weight definition must be a map.", weightNode.getStartMark());
            }
            requireOnlyKeys(weightNode, List.of("fixed", "uniform", "normal"));

            Node fixedNode = getChildNode(weightNode, "fixed");
            Node uniformNode = getChildNode(weightNode, "uniform");
            Node normalNode = getChildNode(weightNode, "normal");

            int count = 0;
            if (fixedNode != null) count++;
            if (uniformNode != null) count++;
            if (normalNode != null) count++;

            if (count != 1) {
                throw new SnnParseException("Exactly one weight type must be specified (fixed, uniform, or normal).", weightNode.getStartMark());
            }

            if (fixedNode != null) {
                return WeightGenerator.createFixed(nodeAs(fixedNode, Double.class));
            }

            if (uniformNode != null) {
                double min = nodeAs(getChildNodeRequired(uniformNode, "min"), Double.class);
                double max = nodeAs(getChildNodeRequired(uniformNode, "max"), Double.class);
                return WeightGenerator.createUniform(min, max);
            }

            if (normalNode != null) {
                double mean = nodeAs(getChildNodeRequired(normalNode, "mean"), Double.class);
                double std = nodeAs(getChildNodeRequired(normalNode, "std"), Double.class);
                return WeightGenerator.createNormal(mean, std);
            }

            throw new SnnParseException("Unknown weight type. Expected fixed, uniform or normal.", weightNode.getStartMark());

        } catch (SnnParseException e) {
            throw e;
        } catch (Exception e) {
            throw new SnnParseException("Unexpected error during weight generation: " + e.getMessage(), weightNode.getStartMark());
        }
    }

    protected List<GroupPair> findMatchingGroups(String fromPattern, String toPattern, boolean excludeSelf) {
        List<GroupPair> matchedPairs = new ArrayList<>();
        Map<String, String> wildcardValues = new HashMap<>(); // wildcard id ("x" in "[x]") -> name of the group it matched

        String[] fromSegments = fromPattern.split("\\.");
        String[] toSegments = toPattern.split("\\.");

        findMatchingGroupsRecursive(rootGroup, rootGroup, fromSegments, toSegments, 0, wildcardValues, excludeSelf, matchedPairs);
        return matchedPairs;
    }

    private void findMatchingGroupsRecursive(GroupInfo currentFrom, GroupInfo rootForTo,
                                             String[] fromSegments, String[] toSegments,
                                             int index, Map<String, String> wildcardValues,
                                             boolean excludeSelf, List<GroupPair> matchedPairs) {

        if (index == fromSegments.length) {
            findMatchingToGroups(currentFrom, rootForTo, toSegments, 0, wildcardValues, excludeSelf, matchedPairs);
            return;
        }

        String segment = fromSegments[index];

        if (isWildcard(segment)) {
            String wildcardId = getWildcardId(segment);

            if (wildcardValues.containsKey(wildcardId)) {
                String expectedName = wildcardValues.get(wildcardId);
                for (GroupInfo sub : currentFrom.getSubgroups()) {
                    if (sub.getName().equals(expectedName)) {
                        findMatchingGroupsRecursive(sub, rootForTo, fromSegments, toSegments, index + 1, wildcardValues, excludeSelf, matchedPairs);
                    }
                }
            } else {
                for (GroupInfo sub : currentFrom.getSubgroups()) {
                    Map<String, String> nextWildcards = new HashMap<>(wildcardValues);
                    nextWildcards.put(wildcardId, sub.getName());
                    findMatchingGroupsRecursive(sub, rootForTo, fromSegments, toSegments, index + 1, nextWildcards, excludeSelf, matchedPairs);
                }
            }
        } else {
            for (GroupInfo sub : currentFrom.getSubgroups()) {
                if (sub.getName().equals(segment)) {
                    findMatchingGroupsRecursive(sub, rootForTo, fromSegments, toSegments, index + 1, wildcardValues, excludeSelf, matchedPairs);
                }
            }
        }
    }

    private void findMatchingToGroups(GroupInfo fixedFrom, GroupInfo currentTo,
                                      String[] toSegments, int index,
                                      Map<String, String> wildcardValues,
                                      boolean excludeSelf, List<GroupPair> matchedPairs) {

        if (index == toSegments.length) {
            if (excludeSelf && fixedFrom.getFullName().equals(currentTo.getFullName())) {
                return;
            }
            matchedPairs.add(new GroupPair(fixedFrom, currentTo));
            return;
        }

        String segment = toSegments[index];

        if (isWildcard(segment)) {
            String wildcardId = getWildcardId(segment);
            if (wildcardValues.containsKey(wildcardId)) {
                String expectedName = wildcardValues.get(wildcardId);
                for (GroupInfo sub : currentTo.getSubgroups()) {
                    if (sub.getName().equals(expectedName)) {
                        findMatchingToGroups(fixedFrom, sub, toSegments, index + 1, wildcardValues, excludeSelf, matchedPairs);
                    }
                }
            } else {
                for (GroupInfo sub : currentTo.getSubgroups()) {
                    Map<String, String> nextWildcards = new HashMap<>(wildcardValues);
                    nextWildcards.put(wildcardId, sub.getName());
                    findMatchingToGroups(fixedFrom, sub, toSegments, index + 1, nextWildcards, excludeSelf, matchedPairs);
                }
            }
        } else {
            for (GroupInfo sub : currentTo.getSubgroups()) {
                if (sub.getName().equals(segment)) {
                    findMatchingToGroups(fixedFrom, sub, toSegments, index + 1, wildcardValues, excludeSelf, matchedPairs);
                }
            }
        }
    }

    private String readGroupPattern(Node node) {
        String pattern = nodeAs(node, String.class);
        for (String segment : pattern.split("\\.", -1)) {
            if (segment.isEmpty()) {
                throw new SnnParseException("Invalid group path '" + pattern + "': empty part between dots.", node.getStartMark());
            }
            if (isWildcard(segment) && !getWildcardId(segment).matches("[A-Za-z0-9]+")) {
                throw new SnnParseException("Invalid wildcard '" + segment + "': only letters and digits are allowed.", node.getStartMark());
            }
        }
        return pattern;
    }

    private boolean isWildcard(String segment) {
        return segment.startsWith("[") && segment.endsWith("]");
    }

    private String getWildcardId(String segment) {
        return segment.substring(1, segment.length() - 1);
    }

    private Node getChildNode(Node parent, String key) {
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

    private Node getChildNodeRequired(Node parent, String key) {
        Node child = getChildNode(parent, key);
        if (child == null) {
            throw new SnnParseException("Missing required key '" + key + "'.", parent.getStartMark());
        }
        return child;
    }

    private void requireOnlyKeys(Node node, List<String> allowed) {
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
    private <T> T nodeAs(Node node, Class<T> clazz) {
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
