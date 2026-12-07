package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/**
 * Typed mod-element folder move tool exposed through MCreator's built-in MCP server.
 */
public class MoveElementsToFolderTool extends MCreatorMcpTool<MoveElementsToFolderTool.Args> {

    public static class Args {
        @SchemaDescription("Exact names of the mod elements to move. All names must exist or no elements are moved.")
        public List<String> elementNames;

        @SchemaDescription("Destination folder path. Omit, use an empty string, or use '~' for the workspace root.")
        @Nullable public String folderPath;
    }

    public MoveElementsToFolderTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_move_elements_to_folder";
    }

    @Override public String getDescription() {
        return "Moves one or more existing mod elements into an organization folder in the workspace selected for MCP use.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeFolderOrganization.moveElementsToFolder(mcreator.getWorkspace(),
                    input.elementNames, input.folderPath);
            return completedObject(result);
        } catch (IllegalArgumentException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to move elements: " + e.getMessage());
        }
    }
}
