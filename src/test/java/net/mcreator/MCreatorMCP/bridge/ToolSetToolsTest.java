package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ToolSetToolsTest {

    @Test
    void createToolSetExposesTypedMutationMetadata() throws Exception {
        CreateToolSetTool tool = new CreateToolSetTool(() -> null);

        assertEquals("mcpext_create_tool_set", tool.getName());
        assertTrue(tool.getDescription().contains("tool"));
        assertTrue(tool.getDescription().contains("rolls back"));
        assertEquals(Boolean.FALSE, tool.getAnnotations().readOnlyHint());
        assertEquals(Boolean.FALSE, tool.getAnnotations().destructiveHint());
        assertNotNull(CreateToolSetTool.Args.class.getField("setName"));
        assertNotNull(CreateToolSetTool.Args.class.getField("material"));
        assertNotNull(CreateToolSetTool.Args.class.getField("color"));
        assertNotNull(CreateToolSetTool.Args.class.getField("includeRecipes"));
        assertNotNull(CreateToolSetTool.Args.class.getField("enableSword"));
        assertNotNull(CreateToolSetTool.Args.class.getField("enablePickaxe"));
        assertNotNull(CreateToolSetTool.Args.class.getField("enableAxe"));
        assertNotNull(CreateToolSetTool.Args.class.getField("enableShovel"));
        assertNotNull(CreateToolSetTool.Args.class.getField("enableHoe"));
        assertNotNull(CreateToolSetTool.Args.class.getField("usageCount"));
        assertNotNull(CreateToolSetTool.Args.class.getField("efficiency"));
        assertNotNull(CreateToolSetTool.Args.class.getField("enchantability"));
        assertNotNull(CreateToolSetTool.Args.class.getField("blockDropsTier"));
        assertNotNull(CreateToolSetTool.Args.class.getField("rarity"));
        assertNotNull(CreateToolSetTool.Args.class.getField("immuneToFire"));
    }
}
