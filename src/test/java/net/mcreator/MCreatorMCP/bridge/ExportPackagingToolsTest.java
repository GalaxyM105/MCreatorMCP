package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ExportPackagingToolsTest {

    @Test
    void exportResourcePackExposesTypedMutationMetadata() {
        ExportResourcePackTool tool = new ExportResourcePackTool(() -> null);

        assertEquals("mcpext_export_resource_pack", tool.getName());
        assertTrue(tool.getDescription().contains("resource-pack"));
        assertEquals(Boolean.FALSE, tool.getAnnotations().readOnlyHint());
        assertEquals(Boolean.TRUE, tool.getAnnotations().destructiveHint());
    }

    @Test
    void exportBehaviorPackExposesTypedMutationMetadata() {
        ExportBehaviorPackTool tool = new ExportBehaviorPackTool(() -> null);

        assertEquals("mcpext_export_behavior_pack", tool.getName());
        assertTrue(tool.getDescription().contains("behavior/data"));
        assertEquals(Boolean.FALSE, tool.getAnnotations().readOnlyHint());
        assertEquals(Boolean.TRUE, tool.getAnnotations().destructiveHint());
    }

    @Test
    void exportModrinthExposesTypedMutationMetadata() {
        ExportModrinthTool tool = new ExportModrinthTool(() -> null);

        assertEquals("mcpext_export_modrinth", tool.getName());
        assertTrue(tool.getDescription().contains("Modrinth-compatible"));
        assertEquals(Boolean.FALSE, tool.getAnnotations().readOnlyHint());
        assertEquals(Boolean.TRUE, tool.getAnnotations().destructiveHint());
    }
}
