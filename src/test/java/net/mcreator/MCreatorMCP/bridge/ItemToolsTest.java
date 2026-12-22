package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ItemToolsTest {

    @Test
    void createItemExposesTypedMutationMetadata() throws Exception {
        CreateItemTool tool = new CreateItemTool(() -> null);

        assertEquals("mcpext_create_item", tool.getName());
        assertTrue(tool.getDescription().contains("canonical"));
        assertTrue(tool.getDescription().contains("rolls back"));
        assertEquals(Boolean.FALSE, tool.getAnnotations().readOnlyHint());
        assertEquals(Boolean.FALSE, tool.getAnnotations().destructiveHint());
        assertNotNull(CreateItemTool.Args.class.getField("elementName"));
        assertNotNull(CreateItemTool.Args.class.getField("texture"));
        assertNotNull(CreateItemTool.Args.class.getField("modelType"));
        assertNotNull(CreateItemTool.Args.class.getField("creativeTab"));
        assertNotNull(CreateItemTool.Args.class.getField("stackSize"));
        assertNotNull(CreateItemTool.Args.class.getField("damageCount"));
        assertNotNull(CreateItemTool.Args.class.getField("recipeRemainder"));
        assertNotNull(CreateItemTool.Args.class.getField("repairItems"));
        assertNotNull(CreateItemTool.Args.class.getField("reuseEmptyRepairTag"));
        assertNotNull(CreateItemTool.Args.class.getField("enableMeleeDamage"));
        assertNotNull(CreateItemTool.Args.class.getField("isFood"));
        assertNotNull(CreateItemTool.Args.class.getField("useAnimation"));
    }
}
