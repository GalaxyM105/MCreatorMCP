package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class RandomPatchFeatureToolsTest {

    @Test
    void createRandomPatchFeatureSchemaExposesCanonicalInputs() throws Exception {
        assertEquals("mcpext_create_random_patch_feature", new CreateRandomPatchFeatureTool(() -> null).getName());
        assertNotNull(CreateRandomPatchFeatureTool.Args.class.getField("elementName"));
        assertNotNull(CreateRandomPatchFeatureTool.Args.class.getField("block"));
        assertNotNull(CreateRandomPatchFeatureTool.Args.class.getField("tries"));
        assertNotNull(CreateRandomPatchFeatureTool.Args.class.getField("xzSpread"));
        assertNotNull(CreateRandomPatchFeatureTool.Args.class.getField("ySpread"));
        assertNotNull(CreateRandomPatchFeatureTool.Args.class.getField("condition"));
        assertNotNull(CreateRandomPatchFeatureTool.Args.class.getField("scheduleTick"));
        assertNotNull(CreateRandomPatchFeatureTool.Args.class.getField("countPerChunk"));
        assertNotNull(CreateRandomPatchFeatureTool.Args.class.getField("generationStep"));
        assertNotNull(CreateRandomPatchFeatureTool.Args.class.getField("restrictionBiomes"));
    }
}
