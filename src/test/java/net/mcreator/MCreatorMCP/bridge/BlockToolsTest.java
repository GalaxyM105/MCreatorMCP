package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BlockToolsTest {

    @Test
    void createBlockExposesTypedMutationMetadata() throws Exception {
        CreateBlockTool tool = new CreateBlockTool(() -> null);

        assertEquals("mcpext_create_block", tool.getName());
        assertTrue(tool.getDescription().contains("canonical"));
        assertTrue(tool.getDescription().contains("rolls back"));
        assertEquals(Boolean.FALSE, tool.getAnnotations().readOnlyHint());
        assertEquals(Boolean.FALSE, tool.getAnnotations().destructiveHint());
        assertNotNull(CreateBlockTool.Args.class.getField("elementName"));
        assertNotNull(CreateBlockTool.Args.class.getField("texture"));
        assertNotNull(CreateBlockTool.Args.class.getField("textureTop"));
        assertNotNull(CreateBlockTool.Args.class.getField("blockBase"));
        assertNotNull(CreateBlockTool.Args.class.getField("creativeTab"));
        assertNotNull(CreateBlockTool.Args.class.getField("hardness"));
        assertNotNull(CreateBlockTool.Args.class.getField("resistance"));
        assertNotNull(CreateBlockTool.Args.class.getField("luminance"));
        assertNotNull(CreateBlockTool.Args.class.getField("lightOpacity"));
        assertNotNull(CreateBlockTool.Args.class.getField("destroyTool"));
        assertNotNull(CreateBlockTool.Args.class.getField("customDrop"));
        assertNotNull(CreateBlockTool.Args.class.getField("transparencyType"));
        assertNotNull(CreateBlockTool.Args.class.getField("soundOnStep"));
        assertNotNull(CreateBlockTool.Args.class.getField("mapColor"));
        assertNotNull(CreateBlockTool.Args.class.getField("slipperiness"));
        assertNotNull(CreateBlockTool.Args.class.getField("reactionToPushing"));
    }
}
