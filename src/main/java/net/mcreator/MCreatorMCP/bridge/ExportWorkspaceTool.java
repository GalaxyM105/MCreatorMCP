package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class ExportWorkspaceTool extends MCreatorMcpTool<ExportWorkspaceTool.Args> {

    public static class Args {
        @SchemaDescription("Output .zip path outside the workspace folder")
        public String outputPath;
        @SchemaDescription("Include run/runs directories in the archive (default false)")
        @Nullable public Boolean includeRunDir;
        @SchemaDescription("Replace an existing output ZIP (default false)")
        @Nullable public Boolean overwrite;
    }

    public ExportWorkspaceTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_export_workspace";
    }

    @Override public String getDescription() {
        return "Exports the workspace selected for MCP use as a shareable ZIP using MCreator's canonical archive exclusions.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeWorkspaceArchive.exportWorkspace(mcreator.getWorkspace(),
                    input.outputPath, input.includeRunDir != null && input.includeRunDir,
                    input.overwrite != null && input.overwrite);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to export workspace: " + e.getMessage());
        }
    }
}
