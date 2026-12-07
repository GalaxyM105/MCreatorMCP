package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.McpSchema;
import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.McpTool;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.MCreatorApplication;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class ImportWorkspaceTool extends McpTool<ImportWorkspaceTool.Args> {

    private final Supplier<MCreatorApplication> application;
    private final Supplier<MCreator> currentMCreator;

    public static class Args {
        @SchemaDescription("Path to a workspace ZIP containing exactly one .mcreator file")
        public String zipPath;
        @SchemaDescription("New or empty folder where the workspace should be extracted")
        public String targetFolder;
        @SchemaDescription("Open and focus the imported workspace after extraction (default false)")
        @Nullable public Boolean openWorkspace;
    }

    public ImportWorkspaceTool(Supplier<MCreatorApplication> application, Supplier<MCreator> currentMCreator) {
        super(Args.class);
        this.application = application;
        this.currentMCreator = currentMCreator;
    }

    @Override public String getName() {
        return "mcpext_import_workspace";
    }

    @Override public String getDescription() {
        return "Imports a workspace ZIP into a new or empty folder using MCreator's safe ZIP extraction, then optionally opens it without overriding the user's MCP workspace selection.";
    }

    @Override public McpSchema.ToolAnnotations getAnnotations() {
        return new McpSchema.ToolAnnotations(null, false, false);
    }

    @Override protected CompletableFuture<ToolResult> call(Args input) {
        try {
            Map<String, Object> result = BridgeWorkspaceArchive.importWorkspace(application.get(), currentMCreator,
                    input.zipPath, input.targetFolder, input.openWorkspace != null && input.openWorkspace);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to import workspace: " + e.getMessage());
        }
    }
}
