package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AdvancementToolsTest {

    @Test
    void createAdvancementExposesTypedMutationMetadata() throws Exception {
        CreateAdvancementTool tool = new CreateAdvancementTool(() -> null);

        assertEquals("mcpext_create_advancement", tool.getName());
        assertTrue(tool.getDescription().contains("canonical"));
        assertTrue(tool.getDescription().contains("rolls back"));
        assertEquals(Boolean.FALSE, tool.getAnnotations().readOnlyHint());
        assertEquals(Boolean.FALSE, tool.getAnnotations().destructiveHint());
        assertNotNull(CreateAdvancementTool.Args.class.getField("elementName"));
        assertNotNull(CreateAdvancementTool.Args.class.getField("displayName"));
        assertNotNull(CreateAdvancementTool.Args.class.getField("description"));
        assertNotNull(CreateAdvancementTool.Args.class.getField("icon"));
        assertNotNull(CreateAdvancementTool.Args.class.getField("parent"));
        assertNotNull(CreateAdvancementTool.Args.class.getField("background"));
        assertNotNull(CreateAdvancementTool.Args.class.getField("frameType"));
        assertNotNull(CreateAdvancementTool.Args.class.getField("triggerType"));
        assertNotNull(CreateAdvancementTool.Args.class.getField("triggerItem"));
        assertNotNull(CreateAdvancementTool.Args.class.getField("triggerBlock"));
        assertNotNull(CreateAdvancementTool.Args.class.getField("triggerBiome"));
        assertNotNull(CreateAdvancementTool.Args.class.getField("triggerDimension"));
        assertNotNull(CreateAdvancementTool.Args.class.getField("triggerRecipe"));
        assertNotNull(CreateAdvancementTool.Args.class.getField("rewardXP"));
        assertNotNull(CreateAdvancementTool.Args.class.getField("rewardFunction"));
        assertNotNull(CreateAdvancementTool.Args.class.getField("rewardLootTables"));
        assertNotNull(CreateAdvancementTool.Args.class.getField("rewardRecipes"));
    }
}
