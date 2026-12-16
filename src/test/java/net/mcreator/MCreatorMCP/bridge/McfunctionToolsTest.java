package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class McfunctionToolsTest {

    @Test
    void createMcfunctionSchemaExposesCanonicalInputs() throws Exception {
        CreateMcfunctionTool tool = new CreateMcfunctionTool(() -> null);

        assertEquals("mcpext_create_mcfunction", tool.getName());
        assertTrue(tool.getDescription().contains("canonical Function element"));
        assertTrue(tool.getDescription().contains("rolls the new element back"));
        assertNotNull(CreateMcfunctionTool.Args.class.getField("elementName"));
        assertNotNull(CreateMcfunctionTool.Args.class.getField("functionName"));
        assertNotNull(CreateMcfunctionTool.Args.class.getField("commands"));
    }
}
