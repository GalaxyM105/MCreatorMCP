package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ElementFolderToolsTest {

    @Test
    void listElementFoldersExposesReadOnlyMetadata() {
        ListElementFoldersTool tool = new ListElementFoldersTool(() -> null);

        assertEquals("mcpext_list_element_folders", tool.getName());
        assertEquals(Boolean.TRUE, tool.getAnnotations().readOnlyHint());
    }

    @Test
    void createElementFolderExposesMutatingNonDestructiveMetadata() {
        CreateElementFolderTool tool = new CreateElementFolderTool(() -> null);

        assertEquals("mcpext_create_element_folder", tool.getName());
        assertEquals(Boolean.FALSE, tool.getAnnotations().readOnlyHint());
        assertEquals(Boolean.FALSE, tool.getAnnotations().destructiveHint());
    }

    @Test
    void moveElementsToFolderExposesMutatingNonDestructiveMetadata() {
        MoveElementsToFolderTool tool = new MoveElementsToFolderTool(() -> null);

        assertEquals("mcpext_move_elements_to_folder", tool.getName());
        assertEquals(Boolean.FALSE, tool.getAnnotations().readOnlyHint());
        assertEquals(Boolean.FALSE, tool.getAnnotations().destructiveHint());
    }
}
