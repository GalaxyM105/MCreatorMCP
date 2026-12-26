package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DamageTypeToolsTest {

    @Test
    void createDamageTypeSchemaExposesCanonicalInputs() throws Exception {
        CreateDamageTypeTool tool = new CreateDamageTypeTool(() -> null);

        assertEquals("mcpext_create_damage_type", tool.getName());
        assertTrue(tool.getDescription().contains("canonical schema-driven element pipeline"));
        assertTrue(tool.getDescription().contains("death-message localization"));
        assertNotNull(CreateDamageTypeTool.Args.class.getField("elementName"));
        assertNotNull(CreateDamageTypeTool.Args.class.getField("exhaustion"));
        assertNotNull(CreateDamageTypeTool.Args.class.getField("scaling"));
        assertNotNull(CreateDamageTypeTool.Args.class.getField("effects"));
        assertNotNull(CreateDamageTypeTool.Args.class.getField("normalDeathMessage"));
        assertNotNull(CreateDamageTypeTool.Args.class.getField("itemDeathMessage"));
        assertNotNull(CreateDamageTypeTool.Args.class.getField("playerDeathMessage"));
    }
}
