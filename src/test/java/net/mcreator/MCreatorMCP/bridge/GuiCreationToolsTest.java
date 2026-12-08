package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GuiCreationToolsTest {

    @Test
    void createHudOverlayExposesTypedMutationMetadata() {
        CreateHudOverlayTool tool = new CreateHudOverlayTool(() -> null);

        assertEquals("mcpext_create_hud_overlay", tool.getName());
        assertTrue(tool.getDescription().contains("canonical schema-driven"));
        assertEquals(Boolean.FALSE, tool.getAnnotations().readOnlyHint());
        assertEquals(Boolean.FALSE, tool.getAnnotations().destructiveHint());
    }

    @Test
    void createInteractiveGuiExposesTypedMutationMetadata() {
        CreateInteractiveGuiTool tool = new CreateInteractiveGuiTool(() -> null);

        assertEquals("mcpext_create_interactive_gui", tool.getName());
        assertTrue(tool.getDescription().contains("input/output slots"));
        assertEquals(Boolean.FALSE, tool.getAnnotations().readOnlyHint());
        assertEquals(Boolean.FALSE, tool.getAnnotations().destructiveHint());
    }
}
