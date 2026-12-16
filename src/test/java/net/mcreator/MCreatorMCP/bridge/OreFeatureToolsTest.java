package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class OreFeatureToolsTest {

    @Test
    void createOreFeatureSchemaExposesCanonicalInputs() throws Exception {
        assertEquals("mcpext_create_ore_feature", new CreateOreFeatureTool(() -> null).getName());
        assertNotNull(CreateOreFeatureTool.Args.class.getField("elementName"));
        assertNotNull(CreateOreFeatureTool.Args.class.getField("oreBlock"));
        assertNotNull(CreateOreFeatureTool.Args.class.getField("targetTag"));
        assertNotNull(CreateOreFeatureTool.Args.class.getField("veinSize"));
        assertNotNull(CreateOreFeatureTool.Args.class.getField("discardChanceOnAirExposure"));
        assertNotNull(CreateOreFeatureTool.Args.class.getField("countPerChunk"));
        assertNotNull(CreateOreFeatureTool.Args.class.getField("minY"));
        assertNotNull(CreateOreFeatureTool.Args.class.getField("maxY"));
        assertNotNull(CreateOreFeatureTool.Args.class.getField("heightDistribution"));
        assertNotNull(CreateOreFeatureTool.Args.class.getField("generationStep"));
        assertNotNull(CreateOreFeatureTool.Args.class.getField("restrictionBiomes"));
    }
}
