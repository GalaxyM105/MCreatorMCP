package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GameRuleToolsTest {

    @Test
    void createGameRuleSchemaExposesCanonicalInputs() throws Exception {
        CreateGameRuleTool tool = new CreateGameRuleTool(() -> null);

        assertEquals("mcpext_create_game_rule", tool.getName());
        assertTrue(tool.getDescription().contains("canonical schema-driven element pipeline"));
        assertTrue(tool.getDescription().contains("game-rule registration"));
        assertNotNull(CreateGameRuleTool.Args.class.getField("elementName"));
        assertNotNull(CreateGameRuleTool.Args.class.getField("displayName"));
        assertNotNull(CreateGameRuleTool.Args.class.getField("description"));
        assertNotNull(CreateGameRuleTool.Args.class.getField("category"));
        assertNotNull(CreateGameRuleTool.Args.class.getField("type"));
        assertNotNull(CreateGameRuleTool.Args.class.getField("defaultValueLogic"));
        assertNotNull(CreateGameRuleTool.Args.class.getField("defaultValueNumber"));
    }
}
