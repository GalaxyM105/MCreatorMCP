package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FluidToolsTest {

    @Test
    void createFluidExposesTypedMutationMetadata() throws Exception {
        CreateFluidTool tool = new CreateFluidTool(() -> null);

        assertEquals("mcpext_create_fluid", tool.getName());
        assertTrue(tool.getDescription().contains("fluid"));
        assertTrue(tool.getDescription().contains("rolls back"));
        assertEquals(Boolean.FALSE, tool.getAnnotations().readOnlyHint());
        assertEquals(Boolean.FALSE, tool.getAnnotations().destructiveHint());
        assertNotNull(CreateFluidTool.Args.class.getField("elementName"));
        assertNotNull(CreateFluidTool.Args.class.getField("fluidType"));
        assertNotNull(CreateFluidTool.Args.class.getField("color"));
        assertNotNull(CreateFluidTool.Args.class.getField("stillTexture"));
        assertNotNull(CreateFluidTool.Args.class.getField("flowingTexture"));
        assertNotNull(CreateFluidTool.Args.class.getField("bucketTexture"));
        assertNotNull(CreateFluidTool.Args.class.getField("generateBucket"));
        assertNotNull(CreateFluidTool.Args.class.getField("hasFog"));
        assertNotNull(CreateFluidTool.Args.class.getField("fogStartProcedure"));
        assertNotNull(CreateFluidTool.Args.class.getField("spawnParticles"));
        assertNotNull(CreateFluidTool.Args.class.getField("dripParticle"));
        assertNotNull(CreateFluidTool.Args.class.getField("flowRate"));
        assertNotNull(CreateFluidTool.Args.class.getField("viscosity"));
        assertNotNull(CreateFluidTool.Args.class.getField("temperature"));
        assertNotNull(CreateFluidTool.Args.class.getField("luminance"));
        assertNotNull(CreateFluidTool.Args.class.getField("mapColor"));
        assertNotNull(CreateFluidTool.Args.class.getField("flowCondition"));
        assertNotNull(CreateFluidTool.Args.class.getField("beforeReplacingBlock"));
    }
}
