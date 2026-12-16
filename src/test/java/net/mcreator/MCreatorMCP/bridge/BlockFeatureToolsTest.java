package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class BlockFeatureToolsTest {

    @Test
    void createBlockFeatureSchemaExposesCanonicalInputs() throws Exception {
        assertEquals("mcpext_create_block_feature", new CreateBlockFeatureTool(() -> null).getName());
        assertNotNull(CreateBlockFeatureTool.Args.class.getField("elementName"));
        assertNotNull(CreateBlockFeatureTool.Args.class.getField("featureType"));
        assertNotNull(CreateBlockFeatureTool.Args.class.getField("block"));
        assertNotNull(CreateBlockFeatureTool.Args.class.getField("countPerChunk"));
        assertNotNull(CreateBlockFeatureTool.Args.class.getField("minY"));
        assertNotNull(CreateBlockFeatureTool.Args.class.getField("maxY"));
        assertNotNull(CreateBlockFeatureTool.Args.class.getField("heightDistribution"));
        assertNotNull(CreateBlockFeatureTool.Args.class.getField("generationStep"));
        assertNotNull(CreateBlockFeatureTool.Args.class.getField("restrictionBiomes"));
        assertNotNull(CreateBlockFeatureTool.Args.class.getField("scheduleTick"));
        assertNotNull(CreateBlockFeatureTool.Args.class.getField("columnHeight"));
        assertNotNull(CreateBlockFeatureTool.Args.class.getField("direction"));
        assertNotNull(CreateBlockFeatureTool.Args.class.getField("prioritizeTip"));
    }
}
