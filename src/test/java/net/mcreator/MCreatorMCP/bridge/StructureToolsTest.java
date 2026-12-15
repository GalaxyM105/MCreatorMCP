package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class StructureToolsTest {

    @Test
    void createStructureSchemaExposesCanonicalInputs() throws Exception {
        assertEquals("mcpext_create_structure", new CreateStructureTool(() -> null).getName());
        assertNotNull(CreateStructureTool.Args.class.getField("elementName"));
        assertNotNull(CreateStructureTool.Args.class.getField("structure"));
        assertNotNull(CreateStructureTool.Args.class.getField("structureFile"));
        assertNotNull(CreateStructureTool.Args.class.getField("biomes"));
        assertNotNull(CreateStructureTool.Args.class.getField("spacing"));
        assertNotNull(CreateStructureTool.Args.class.getField("separation"));
        assertNotNull(CreateStructureTool.Args.class.getField("generationStep"));
        assertNotNull(CreateStructureTool.Args.class.getField("jigsawPools"));
        assertNotNull(CreateStructureTool.JigsawPoolSpec.class.getField("poolName"));
        assertNotNull(CreateStructureTool.JigsawPoolSpec.class.getField("fallbackPool"));
        assertNotNull(CreateStructureTool.JigsawPoolSpec.class.getField("parts"));
        assertNotNull(CreateStructureTool.JigsawPartSpec.class.getField("structure"));
        assertNotNull(CreateStructureTool.JigsawPartSpec.class.getField("weight"));
        assertNotNull(CreateStructureTool.JigsawPartSpec.class.getField("projection"));
        assertNotNull(CreateStructureTool.JigsawPartSpec.class.getField("ignoredBlocks"));
    }
}
