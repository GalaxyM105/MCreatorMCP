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
}
