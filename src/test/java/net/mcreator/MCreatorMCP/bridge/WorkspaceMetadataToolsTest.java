package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class WorkspaceMetadataToolsTest {

    @Test
    void updateVariableExposesTypedMutationMetadata() {
        UpdateVariableTool tool = new UpdateVariableTool(() -> null);

        assertEquals("mcpext_update_variable", tool.getName());
        assertTrue(tool.getDescription().contains("existing workspace variable"));
        assertEquals(Boolean.FALSE, tool.getAnnotations().readOnlyHint());
    }

    @Test
    void deleteTagExposesDestructiveMutationMetadata() {
        DeleteTagTool tool = new DeleteTagTool(() -> null);

        assertEquals("mcpext_delete_tag", tool.getName());
        assertTrue(tool.getDescription().contains("canonical workspace removal"));
        assertEquals(Boolean.FALSE, tool.getAnnotations().readOnlyHint());
        assertEquals(Boolean.TRUE, tool.getAnnotations().destructiveHint());
    }

    @Test
    void listCreativeTabsExposesReadOnlyMetadata() {
        ListCreativeTabsTool tool = new ListCreativeTabsTool(() -> null);

        assertEquals("mcpext_list_creative_tabs", tool.getName());
        assertTrue(tool.getDescription().contains("overridden element ordering"));
        assertEquals(Boolean.TRUE, tool.getAnnotations().readOnlyHint());
    }

    @Test
    void updateCreativeTabOrderExposesCanonicalMutationMetadata() {
        UpdateCreativeTabOrderTool tool = new UpdateCreativeTabOrderTool(() -> null);

        assertEquals("mcpext_update_creative_tab_order", tool.getName());
        assertTrue(tool.getDescription().contains("canonical CreativeTabsOrder"));
        assertEquals(Boolean.FALSE, tool.getAnnotations().readOnlyHint());
    }
}
