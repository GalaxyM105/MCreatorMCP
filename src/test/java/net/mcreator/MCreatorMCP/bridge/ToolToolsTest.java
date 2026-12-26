package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ToolToolsTest {

    @Test
    void createToolExposesTypedMutationMetadata() throws Exception {
        CreateToolTool tool = new CreateToolTool(() -> null);

        assertEquals("mcpext_create_tool", tool.getName());
        assertTrue(tool.getDescription().contains("tool"));
        assertTrue(tool.getDescription().contains("rolls back"));
        assertEquals(Boolean.FALSE, tool.getAnnotations().readOnlyHint());
        assertEquals(Boolean.FALSE, tool.getAnnotations().destructiveHint());
        assertNotNull(CreateToolTool.Args.class.getField("elementName"));
        assertNotNull(CreateToolTool.Args.class.getField("texture"));
        assertNotNull(CreateToolTool.Args.class.getField("displayName"));
        assertNotNull(CreateToolTool.Args.class.getField("guiTexture"));
        assertNotNull(CreateToolTool.Args.class.getField("toolType"));
        assertNotNull(CreateToolTool.Args.class.getField("creativeTab"));
        assertNotNull(CreateToolTool.Args.class.getField("specialInformation"));
        assertNotNull(CreateToolTool.Args.class.getField("rarity"));
        assertNotNull(CreateToolTool.Args.class.getField("usageCount"));
        assertNotNull(CreateToolTool.Args.class.getField("efficiency"));
        assertNotNull(CreateToolTool.Args.class.getField("attackSpeed"));
        assertNotNull(CreateToolTool.Args.class.getField("enchantability"));
        assertNotNull(CreateToolTool.Args.class.getField("damageVsEntity"));
        assertNotNull(CreateToolTool.Args.class.getField("blockDropsTier"));
        assertNotNull(CreateToolTool.Args.class.getField("immuneToFire"));
        assertNotNull(CreateToolTool.Args.class.getField("repairItems"));
        assertNotNull(CreateToolTool.Args.class.getField("reuseEmptyRepairTag"));
        assertNotNull(CreateToolTool.Args.class.getField("stayInGridWhenCrafting"));
        assertNotNull(CreateToolTool.Args.class.getField("damageOnCrafting"));
    }
}
