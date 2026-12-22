package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlantToolsTest {

    @Test
    void createPlantExposesTypedMutationMetadata() throws Exception {
        CreatePlantTool tool = new CreatePlantTool(() -> null);

        assertEquals("mcpext_create_plant", tool.getName());
        assertTrue(tool.getDescription().contains("canonical"));
        assertTrue(tool.getDescription().contains("rolls back"));
        assertEquals(Boolean.FALSE, tool.getAnnotations().readOnlyHint());
        assertEquals(Boolean.FALSE, tool.getAnnotations().destructiveHint());
        assertNotNull(CreatePlantTool.Args.class.getField("elementName"));
        assertNotNull(CreatePlantTool.Args.class.getField("texture"));
        assertNotNull(CreatePlantTool.Args.class.getField("textureBottom"));
        assertNotNull(CreatePlantTool.Args.class.getField("plantType"));
        assertNotNull(CreatePlantTool.Args.class.getField("modelShape"));
        assertNotNull(CreatePlantTool.Args.class.getField("tintType"));
        assertNotNull(CreatePlantTool.Args.class.getField("creativeTab"));
        assertNotNull(CreatePlantTool.Args.class.getField("canBePlacedOn"));
        assertNotNull(CreatePlantTool.Args.class.getField("customDrop"));
        assertNotNull(CreatePlantTool.Args.class.getField("generateFeature"));
        assertNotNull(CreatePlantTool.Args.class.getField("restrictionBiomes"));
    }
}
