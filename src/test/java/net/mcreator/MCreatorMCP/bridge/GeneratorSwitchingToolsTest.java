package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GeneratorSwitchingToolsTest {

    @Test
    void switchGeneratorExposesDestructiveTypedMetadata() {
        SwitchGeneratorTool tool = new SwitchGeneratorTool(() -> null);

        assertEquals("mcpext_switch_generator", tool.getName());
        assertTrue(tool.getDescription().contains("canonical cleanup"));
        assertTrue(tool.getDescription().contains("mcpext_generator_switch_status"));
        assertEquals(Boolean.FALSE, tool.getAnnotations().readOnlyHint());
        assertEquals(Boolean.TRUE, tool.getAnnotations().destructiveHint());
    }

    @Test
    void generatorSwitchStatusExposesApplicationLevelReadOnlyMetadata() {
        GeneratorSwitchStatusTool tool = new GeneratorSwitchStatusTool();

        assertEquals("mcpext_generator_switch_status", tool.getName());
        assertTrue(tool.getDescription().contains("most recent"));
        assertEquals(Boolean.TRUE, tool.getAnnotations().readOnlyHint());
        assertNull(tool.getAnnotations().destructiveHint());
    }

    @Test
    void accessTransformerMergePreservesGeneratedContentAndCustomBlock() {
        String existing = "# generated\npublic example.Generated field\n"
                + "# Start of user code block custom ATs\n"
                + "public example.Old removed\n"
                + "# End of user code block custom ATs\n";
        String custom = "public example.Custom field\n# user note\n";

        String merged = BridgeGeneratorSwitching.mergeCustomAccessTransformerUserCode(existing, custom);

        assertTrue(merged.contains("public example.Generated field"));
        assertTrue(merged.contains("public example.Custom field"));
        assertTrue(merged.contains("# user note"));
        assertFalse(merged.contains("public example.Old removed"));
    }

    @Test
    void accessTransformerMergeCreatesBlockWhenMissing() {
        String merged = BridgeGeneratorSwitching.mergeCustomAccessTransformerUserCode("# generated\n",
                "public example.Custom field\n");

        assertTrue(merged.startsWith("# generated\n"));
        assertTrue(merged.contains("# Start of user code block custom ATs\npublic example.Custom field\n"
                + "# End of user code block custom ATs"));
    }
}
