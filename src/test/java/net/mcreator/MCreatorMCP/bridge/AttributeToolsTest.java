package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AttributeToolsTest {

    @Test
    void createAttributeSchemaExposesCanonicalInputs() throws Exception {
        CreateAttributeTool tool = new CreateAttributeTool(() -> null);

        assertEquals("mcpext_create_attribute", tool.getName());
        assertTrue(tool.getDescription().contains("canonical schema-driven element pipeline"));
        assertTrue(tool.getDescription().contains("attribute registration"));
        assertNotNull(CreateAttributeTool.Args.class.getField("elementName"));
        assertNotNull(CreateAttributeTool.Args.class.getField("displayName"));
        assertNotNull(CreateAttributeTool.Args.class.getField("minValue"));
        assertNotNull(CreateAttributeTool.Args.class.getField("maxValue"));
        assertNotNull(CreateAttributeTool.Args.class.getField("defaultValue"));
        assertNotNull(CreateAttributeTool.Args.class.getField("sentiment"));
        assertNotNull(CreateAttributeTool.Args.class.getField("addToAllEntities"));
        assertNotNull(CreateAttributeTool.Args.class.getField("addToPlayers"));
        assertNotNull(CreateAttributeTool.Args.class.getField("entities"));
    }
}
