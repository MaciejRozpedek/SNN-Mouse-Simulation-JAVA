package com.macroz.snnmousesimulation.loader;

import com.macroz.snnmousesimulation.core.PlasticityParams;
import com.macroz.snnmousesimulation.core.SnnNetworkData;
import com.macroz.snnmousesimulation.exception.ConfigError;
import com.macroz.snnmousesimulation.exception.SnnParseException;
import com.macroz.snnmousesimulation.config.ConfigValue;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NetworkTopologyLoaderParamsTest {

    // Smallest network the loader accepts. Plasticity values are distinct so that swapped
    // parameters are detected. The loader does not resolve input types, so the input does
    // not need a real strategy.
    private static final String NETWORK = """
            plasticity:
              stdp: {tau_plus_ms: 21, tau_minus_ms: 22, a_plus: 0.1, a_minus: 0.2, tau_eligibility_ms: 400, max_weight: 30}
              dopamine: {tau_ms: 50, tau_baseline_ms: 7000, initial_baseline: -0.5}
            neuron_types:
              RS: {a: 0.02, b: 0.2, c: -65.0, d: 8.0, v0: -70.0, u0: -14.0}
            groups:
              - {name: G, neurons: [{type: RS, count: 1}]}
            connections: []
            inputs:
              - name: In
                input_type: ANY
                target_group: G
                target_type: RS
                params:
            """;

    private static String withParams(String params) {
        return NETWORK + params.indent(6);
    }

    private static SnnNetworkData load(String yaml) {
        return new NetworkTopologyLoader().load(new ByteArrayInputStream(yaml.getBytes(StandardCharsets.UTF_8)));
    }

    private static Map<String, ConfigValue> loadParams(String yaml) {
        return load(yaml).inputConfigs().getFirst().params();
    }

    // The value is kept as written and its position points to it in the YAML text
    private static void assertParam(String yaml, ConfigValue value, String raw, boolean quoted) {
        assertEquals(raw, value.raw());
        assertEquals(quoted, value.quoted());
        String written = quoted ? "\"" + raw + "\"" : raw;
        String textAtPosition = yaml.lines().toList().get(value.line() - 1).substring(value.column() - 1);
        assertTrue(textAtPosition.startsWith(written), textAtPosition);
    }

    private static void assertErrorAt(String yaml, ConfigError error, String text) {
        String textAtPosition = yaml.lines().toList().get(error.line() - 1).substring(error.column() - 1);
        assertTrue(textAtPosition.startsWith(text), error + " -> " + textAtPosition);
    }

    @Test
    void keepsRawValueQuotingAndPosition() {
        String yaml = withParams("""
                rate: 7
                seed: "123"
                """);
        Map<String, ConfigValue> params = loadParams(yaml);

        assertParam(yaml, params.get("rate"), "7", false);
        assertParam(yaml, params.get("seed"), "123", true);
    }

    @Test
    void rejectsListAndDuplicateParams() {
        var list = assertThrows(SnnParseException.class, () -> loadParams(withParams("values: [1, 2]")));
        assertTrue(list.getMessage().contains("'values'"), list.getMessage());

        var duplicate = assertThrows(SnnParseException.class, () -> loadParams(withParams("""
                seed: 1
                seed: 2
                """)));
        assertTrue(duplicate.getMessage().contains("'seed'"), duplicate.getMessage());
    }

    @Test
    void rejectsUnknownKeysInInputAndOutputEntries() {
        var input = assertThrows(SnnParseException.class, () -> load(NETWORK.replace("params:", "parms:")));
        assertTrue(input.getMessage().contains("'parms'"), input.getMessage());

        String output = "outputs:\n  - {name: Out, output_type: ANY, source_group: G, source_type: RS%s}\n";
        assertEquals(1, load(NETWORK + output.formatted("")).outputConfigs().size());
        var extra = assertThrows(SnnParseException.class, () -> load(NETWORK + output.formatted(", extra: 1")));
        assertTrue(extra.getMessage().contains("'extra'"), extra.getMessage());
    }

    @Test
    void reportsErrorsOfAllEntries() {
        String yaml = NETWORK.replace("params:", "parms:")
                + "outputs:\n  - {name: Out, output_type: ANY, source_group: G, source_type: RS, extra: 1}\n";
        var e = assertThrows(SnnParseException.class, () -> load(yaml));

        assertEquals(2, e.getErrors().size(), e.getMessage());
        assertErrorAt(yaml, e.getErrors().get(0), "parms");
        assertErrorAt(yaml, e.getErrors().get(1), "extra");
    }

    @Test
    void reportsInvalidNeuronTypeOnlyAtTheType() {
        String yaml = NETWORK.replace("a: 0.02", "a: x");
        var e = assertThrows(SnnParseException.class, () -> load(yaml));

        assertEquals(1, e.getErrors().size(), e.getMessage());
        assertErrorAt(yaml, e.getErrors().getFirst(), "x");

        String notAMap = NETWORK.replace("  RS: {a: 0.02, b: 0.2, c: -65.0, d: 8.0, v0: -70.0, u0: -14.0}\n", "  - RS\n");
        var section = assertThrows(SnnParseException.class, () -> load(notAMap));
        assertEquals(1, section.getErrors().size(), section.getMessage());
    }

    @Test
    void rejectsInvalidBoolean() {
        String yaml = NETWORK.replace("connections: []", """
                connections:
                  - {from: G, to: G, from_type: RS, to_type: all, weight: {fixed: 1}, rule: {type: all_to_all, allow_autapses: maybe}}""");
        var e = assertThrows(SnnParseException.class, () -> load(yaml));

        assertEquals(1, e.getErrors().size(), e.getMessage());
        assertErrorAt(yaml, e.getErrors().getFirst(), "maybe");
    }

    @Test
    void reportsYamlSyntaxErrorAtItsPosition() {
        String yaml = NETWORK + "outputs:\n\t- x\n";
        var e = assertThrows(SnnParseException.class, () -> load(yaml));

        assertEquals(1, e.getErrors().size(), e.getMessage());
        assertErrorAt(yaml, e.getErrors().getFirst(), "\t");
    }

    @Test
    void rejectsUnknownAndDuplicateKeys() {
        String yaml = NETWORK.replace("groups:", "grups: 1\ngroups:").replace("count: 1", "count: 1, colour: red");
        var e = assertThrows(SnnParseException.class, () -> load(yaml));

        assertEquals(2, e.getErrors().size(), e.getMessage());
        assertErrorAt(yaml, e.getErrors().get(0), "grups");
        assertErrorAt(yaml, e.getErrors().get(1), "colour");

        String duplicate = NETWORK + "inputs: []\n";
        var d = assertThrows(SnnParseException.class, () -> load(duplicate));
        assertErrorAt(duplicate, d.getErrors().getFirst(), "inputs: []");

        String plasticity = NETWORK.replace("  dopamine:", "  stpd: {}\n  dopamine:");
        var p = assertThrows(SnnParseException.class, () -> load(plasticity));
        assertEquals(1, p.getErrors().size(), p.getMessage());
        assertErrorAt(plasticity, p.getErrors().getFirst(), "stpd");
    }

    @Test
    void rejectsInvalidStructureValues() {
        String count = NETWORK.replace("count: 1", "count: -1");
        assertErrorAt(count, assertThrows(SnnParseException.class, () -> load(count)).getErrors().getFirst(), "-1");

        String quoted = NETWORK.replace("a: 0.02", "a: \"0.02\"");
        assertErrorAt(quoted, assertThrows(SnnParseException.class, () -> load(quoted)).getErrors().getFirst(), "\"0.02\"");

        String emptyPart = NETWORK.replace("target_group: G", "target_group: G.");
        assertErrorAt(emptyPart, assertThrows(SnnParseException.class, () -> load(emptyPart)).getErrors().getFirst(), "G.");

        String probability = NETWORK.replace("connections: []",
                "connections:\n  - {from: G, to: G, from_type: all, to_type: all, weight: {fixed: 1}, rule: {type: probabilistic, probability: 2}}");
        assertErrorAt(probability, assertThrows(SnnParseException.class, () -> load(probability)).getErrors().getFirst(), "2}");

        String wildcard = NETWORK.replace("connections: []",
                "connections:\n  - {from: \"G.[a-b]\", to: G, from_type: all, to_type: all, weight: {fixed: 1}, rule: {type: all_to_all}}");
        assertErrorAt(wildcard, assertThrows(SnnParseException.class, () -> load(wildcard)).getErrors().getFirst(), "\"G.[a-b]\"");

        String targetType = NETWORK.replace("target_type: RS", "target_type: XX");
        assertErrorAt(targetType, assertThrows(SnnParseException.class, () -> load(targetType)).getErrors().getFirst(), "XX");

        String groupName = NETWORK.replace("name: G", "name: G.1");
        assertErrorAt(groupName, assertThrows(SnnParseException.class, () -> load(groupName)).getErrors().getFirst(), "G.1");
    }

    @Test
    void treatsMissingOrEmptyOptionalSectionsAsEmpty() {
        var data = load(NETWORK.replace("connections: []\n", "") + "outputs:\nreactions:\n");

        assertTrue(data.outputConfigs().isEmpty());
        assertTrue(data.reactionConfigs().isEmpty());
    }

    @Test
    void sortsErrorsByPosition() {
        String yaml = "reactions:\n  - {name: Re, reaction_type: ANY, typo: 1}\n" + NETWORK.replace("params:", "parms:");
        var e = assertThrows(SnnParseException.class, () -> load(yaml));

        assertErrorAt(yaml, e.getErrors().get(0), "typo");
        assertErrorAt(yaml, e.getErrors().get(1), "parms");
    }

    @Test
    void recordsWhereAnEntryStarts() {
        var input = load(NETWORK).inputConfigs().getFirst();
        String textAtPosition = NETWORK.lines().toList().get(input.line() - 1).substring(input.column() - 1);
        assertTrue(textAtPosition.startsWith("name: In"), textAtPosition);
    }

    @Test
    void readsOptionalReactions() {
        assertTrue(load(NETWORK).reactionConfigs().isEmpty());

        String yaml = NETWORK + "reactions:\n  - name: Re\n    reaction_type: ANY\n    params:\n      amount: 2\n";
        var reaction = load(yaml).reactionConfigs().getFirst();
        assertEquals("Re", reaction.name());
        assertEquals("ANY", reaction.reactionType());
        assertParam(yaml, reaction.params().get("amount"), "2", false);
    }

    @Test
    void readsRequiredPlasticityParams() {
        PlasticityParams expected = new PlasticityParams(
                new PlasticityParams.Stdp(21.0, 22.0, 0.1, 0.2, 400.0, 30.0),
                new PlasticityParams.Dopamine(50.0, 7000.0, -0.5));
        assertEquals(expected, load(NETWORK).plasticity());

        var missing = assertThrows(SnnParseException.class, () -> load(NETWORK.replace("tau_ms: 50, ", "")));
        assertTrue(missing.getMessage().contains("'tau_ms'"), missing.getMessage());

        var both = assertThrows(SnnParseException.class, () -> load(NETWORK.replace("tau_ms: 50, ", "").replace("a_plus: 0.1, ", "")));
        assertEquals(2, both.getErrors().size(), both.getMessage());
        assertTrue(both.getErrors().get(0).message().contains("'a_plus'"), both.getMessage());
        assertTrue(both.getErrors().get(1).message().contains("'tau_ms'"), both.getMessage());
    }
}
