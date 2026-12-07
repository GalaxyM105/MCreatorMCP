package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class WorkspaceSettingsToolsTest {

    @Test
    void updateWorkspaceSettingsExposesMutatingNonDestructiveMetadata() {
        UpdateWorkspaceSettingsTool tool = new UpdateWorkspaceSettingsTool(() -> null);
        assertEquals("mcpext_update_workspace_settings", tool.getName());
        assertEquals(Boolean.FALSE, tool.getAnnotations().readOnlyHint());
        assertEquals(Boolean.FALSE, tool.getAnnotations().destructiveHint());
    }

    @Test
    void listModApisExposesReadOnlyMetadata() {
        ListModAPIsTool tool = new ListModAPIsTool(() -> null);
        assertEquals("mcpext_list_mod_apis", tool.getName());
        assertEquals(Boolean.TRUE, tool.getAnnotations().readOnlyHint());
    }

    @Test
    void modApiMutationsExposeMutatingNonDestructiveMetadata() {
        EnableModAPITool enable = new EnableModAPITool(() -> null);
        DisableModAPITool disable = new DisableModAPITool(() -> null);
        assertEquals("mcpext_enable_mod_api", enable.getName());
        assertEquals("mcpext_disable_mod_api", disable.getName());
        assertEquals(Boolean.FALSE, enable.getAnnotations().readOnlyHint());
        assertEquals(Boolean.FALSE, disable.getAnnotations().readOnlyHint());
        assertEquals(Boolean.FALSE, enable.getAnnotations().destructiveHint());
        assertEquals(Boolean.FALSE, disable.getAnnotations().destructiveHint());
    }

    @Test
    void applicationMetadataToolsExposeReadOnlyMetadata() {
        ListInstalledPluginsTool plugins = new ListInstalledPluginsTool();
        ListRecentWorkspacesTool workspaces = new ListRecentWorkspacesTool();
        assertEquals("mcpext_list_installed_plugins", plugins.getName());
        assertEquals("mcpext_list_recent_workspaces", workspaces.getName());
        assertEquals(Boolean.TRUE, plugins.getAnnotations().readOnlyHint());
        assertEquals(Boolean.TRUE, workspaces.getAnnotations().readOnlyHint());
        assertEquals(Boolean.FALSE, plugins.getAnnotations().destructiveHint());
        assertEquals(Boolean.FALSE, workspaces.getAnnotations().destructiveHint());
    }
    @Test
    void generatorMetadataToolExposesReadOnlyMetadata() {
        ListGeneratorsTool tool = new ListGeneratorsTool();
        assertEquals("mcpext_list_generators", tool.getName());
        assertEquals(Boolean.TRUE, tool.getAnnotations().readOnlyHint());
        assertEquals(Boolean.FALSE, tool.getAnnotations().destructiveHint());
    }

    @Test
    void workspaceLifecycleToolsExposeMutatingNonDestructiveMetadata() {
        CreateWorkspaceTool create = new CreateWorkspaceTool(() -> null, () -> null);
        OpenWorkspaceTool open = new OpenWorkspaceTool(() -> null, () -> null);
        assertEquals("mcpext_create_workspace", create.getName());
        assertEquals("mcpext_open_workspace", open.getName());
        assertEquals(Boolean.FALSE, create.getAnnotations().readOnlyHint());
        assertEquals(Boolean.FALSE, open.getAnnotations().readOnlyHint());
        assertEquals(Boolean.FALSE, create.getAnnotations().destructiveHint());
        assertEquals(Boolean.FALSE, open.getAnnotations().destructiveHint());
    }

    @Test
    void workspaceArchiveToolsExposeMutatingNonDestructiveMetadata() {
        ExportWorkspaceTool export = new ExportWorkspaceTool(() -> null);
        ImportWorkspaceTool importTool = new ImportWorkspaceTool(() -> null, () -> null);
        assertEquals("mcpext_export_workspace", export.getName());
        assertEquals("mcpext_import_workspace", importTool.getName());
        assertEquals(Boolean.FALSE, export.getAnnotations().readOnlyHint());
        assertEquals(Boolean.FALSE, importTool.getAnnotations().readOnlyHint());
        assertEquals(Boolean.FALSE, export.getAnnotations().destructiveHint());
        assertEquals(Boolean.FALSE, importTool.getAnnotations().destructiveHint());
    }

    @Test
    void elementLifecycleToolsExposeExpectedMetadata() {
        CloneElementTool clone = new CloneElementTool(() -> null);
        RenameElementTool rename = new RenameElementTool(() -> null);
        ExportElementTool export = new ExportElementTool(() -> null);
        ImportElementTool importTool = new ImportElementTool(() -> null);
        assertEquals("mcpext_clone_element", clone.getName());
        assertEquals("mcpext_rename_element", rename.getName());
        assertEquals("mcpext_export_element", export.getName());
        assertEquals("mcpext_import_element", importTool.getName());
        assertEquals(Boolean.FALSE, clone.getAnnotations().readOnlyHint());
        assertEquals(Boolean.FALSE, rename.getAnnotations().readOnlyHint());
        assertEquals(Boolean.FALSE, export.getAnnotations().readOnlyHint());
        assertEquals(Boolean.FALSE, importTool.getAnnotations().readOnlyHint());
        assertEquals(Boolean.FALSE, clone.getAnnotations().destructiveHint());
        assertEquals(Boolean.TRUE, rename.getAnnotations().destructiveHint());
        assertEquals(Boolean.FALSE, export.getAnnotations().destructiveHint());
        assertEquals(Boolean.FALSE, importTool.getAnnotations().destructiveHint());
    }
}
