package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/**
 * Typed folder creation tool exposed through MCreator's built-in MCP server.
 */
public class CreateElementFolderTool extends MCreatorMcpTool<CreateElementFolderTool.Args> {

    public static class Args {
        @SchemaDescription("Name of one folder to create. This must not be a path and must not contain '/'.")
        public String folderName;

        @SchemaDescription("Parent folder path. Omit, use an empty string, or use '~' for the workspace root.")
        @Nullable public String parentPath;
    }

    public CreateElementFolderTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_element_folder";
    }

    @Override public String getDescription() {
        return "Creates a mod-element organization folder in the workspace selected for MCP use.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeFolderOrganization.createFolder(mcreator.getWorkspace(),
                    input.folderName, input.parentPath);
            return completedObject(result);
        } catch (IllegalArgumentException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to create folder: " + e.getMessage());
        }
    }
}
