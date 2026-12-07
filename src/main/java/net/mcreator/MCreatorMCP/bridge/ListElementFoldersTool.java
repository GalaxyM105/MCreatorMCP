package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/**
 * Typed folder-tree query exposed through MCreator's built-in MCP server.
 */
public class ListElementFoldersTool extends MCreatorMcpTool<ListElementFoldersTool.Args> {

    public static class Args {
    }

    public ListElementFoldersTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_list_element_folders";
    }

    @Override public String getDescription() {
        return "Lists the workspace mod-element folder tree for the workspace selected for MCP use.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return true;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        Map<String, Object> result = BridgeFolderOrganization.folderTree(mcreator.getWorkspace());
        return completedObject(result);
    }
}
