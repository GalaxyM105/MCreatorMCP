package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.McpSchema;
import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.McpTool;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.MCreatorApplication;

import javax.annotation.Nullable;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class OpenWorkspaceTool extends McpTool<OpenWorkspaceTool.Args> {

    private final Supplier<MCreatorApplication> application;
    private final Supplier<MCreator> currentMCreator;

    public static class Args {
        @SchemaDescription("Path to the workspace folder or .mcreator file to open")
        public String workspacePath;
        @SchemaDescription("Focus the workspace window after opening or finding it (default true)")
        @Nullable public Boolean focus;
    }

    public OpenWorkspaceTool(Supplier<MCreatorApplication> application, Supplier<MCreator> currentMCreator) {
        super(Args.class);
        this.application = application;
        this.currentMCreator = currentMCreator;
    }

    @Override public String getName() {
        return "mcpext_open_workspace";
    }

    @Override public String getDescription() {
        return "Opens or focuses a workspace window using MCreator's application-level workspace opener. The result reports whether that workspace is the one explicitly selected for built-in MCP use; this tool does not override the user's MCP workspace selection.";
    }

    @Override public McpSchema.ToolAnnotations getAnnotations() {
        return new McpSchema.ToolAnnotations(null, false, false);
    }

    @Override protected CompletableFuture<ToolResult> call(Args input) {
        try {
            return completedObject(BridgeWorkspaceLifecycle.openWorkspace(application.get(), currentMCreator,
                    input.workspacePath, input.focus == null || input.focus));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to open workspace: " + e.getMessage());
        }
    }
}
