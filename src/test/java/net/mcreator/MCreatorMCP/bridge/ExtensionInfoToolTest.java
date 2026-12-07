package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ExtensionInfoToolTest {

    @Test
    void exposesPrefixedReadOnlyMetadata() {
        ExtensionInfoTool tool = new ExtensionInfoTool(() -> null, "test-version", () -> 5175);

        assertEquals("mcpext_extension_info", tool.getName());
        assertTrue(tool.getDescription().contains("MCreatorMCP Extension"));
        assertNotNull(tool.getAnnotations());
        assertEquals(Boolean.TRUE, tool.getAnnotations().readOnlyHint());
        assertEquals(Boolean.FALSE, tool.getAnnotations().destructiveHint());
    }
}
