package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ObjModelToolsTest {

    @Test
    void convertObjModelSchemaExposesCanonicalInputs() throws Exception {
        ConvertObjModelTool tool = new ConvertObjModelTool(() -> null);

        assertEquals("mcpext_convert_obj_model", tool.getName());
        assertTrue(tool.getDescription().contains("canonical model storage"));
        assertTrue(tool.getDescription().contains("rolls back created model files"));
        assertNotNull(ConvertObjModelTool.Args.class.getField("sourcePath"));
        assertNotNull(ConvertObjModelTool.Args.class.getField("name"));
        assertNotNull(ConvertObjModelTool.Args.class.getField("textures"));
        assertNotNull(ConvertObjModelTool.Args.class.getField("textureVariable"));
        assertNotNull(ConvertObjModelTool.Args.class.getField("parent"));
        assertNotNull(ConvertObjModelTool.Args.class.getField("bindElementName"));
    }
}
