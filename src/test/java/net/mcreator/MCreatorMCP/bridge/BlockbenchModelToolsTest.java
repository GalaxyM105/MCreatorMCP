package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BlockbenchModelToolsTest {

    @Test
    void convertBlockbenchModelSchemaExposesCanonicalInputs() throws Exception {
        ConvertBlockbenchModelTool tool = new ConvertBlockbenchModelTool(() -> null);

        assertEquals("mcpext_convert_blockbench_model", tool.getName());
        assertTrue(tool.getDescription().contains("canonical JSON model storage"));
        assertTrue(tool.getDescription().contains("rolls back created model files"));
        assertNotNull(ConvertBlockbenchModelTool.Args.class.getField("sourcePath"));
        assertNotNull(ConvertBlockbenchModelTool.Args.class.getField("name"));
        assertNotNull(ConvertBlockbenchModelTool.Args.class.getField("textures"));
        assertNotNull(ConvertBlockbenchModelTool.Args.class.getField("textureIdVariables"));
        assertNotNull(ConvertBlockbenchModelTool.Args.class.getField("bindElementName"));
    }
}
