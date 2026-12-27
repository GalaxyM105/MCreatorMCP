package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class TreeFeatureToolsTest {

    @Test
    void createTreeFeatureSchemaExposesCanonicalInputs() throws Exception {
        assertEquals("mcpext_create_tree_feature", new CreateTreeFeatureTool(() -> null).getName());
        assertNotNull(CreateTreeFeatureTool.Args.class.getField("elementName"));
        assertNotNull(CreateTreeFeatureTool.Args.class.getField("treeType"));
        assertNotNull(CreateTreeFeatureTool.Args.class.getField("dirtBlock"));
        assertNotNull(CreateTreeFeatureTool.Args.class.getField("trunkBlock"));
        assertNotNull(CreateTreeFeatureTool.Args.class.getField("foliageBlock"));
        assertNotNull(CreateTreeFeatureTool.Args.class.getField("baseHeight"));
        assertNotNull(CreateTreeFeatureTool.Args.class.getField("heightVariationA"));
        assertNotNull(CreateTreeFeatureTool.Args.class.getField("heightVariationB"));
        assertNotNull(CreateTreeFeatureTool.Args.class.getField("forceDirt"));
        assertNotNull(CreateTreeFeatureTool.Args.class.getField("ignoreVines"));
        assertNotNull(CreateTreeFeatureTool.Args.class.getField("countPerChunk"));
        assertNotNull(CreateTreeFeatureTool.Args.class.getField("generationStep"));
        assertNotNull(CreateTreeFeatureTool.Args.class.getField("restrictionBiomes"));
    }
}
