package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/**
 * Typed workspace validation tool exposed through MCreator's built-in MCP server.
 */
public class ValidateWorkspaceTool extends MCreatorMcpTool<ValidateWorkspaceTool.Args> {

    public static class Args {
    }

    public ValidateWorkspaceTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_validate_workspace";
    }

    @Override public String getDescription() {
        return "Validates the workspace selected for MCP use, applies MCreator safe automatic corrections where available, and returns structured warnings for missing textures, invalid references, and validation problems.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        Map<String, Object> result = BridgeDiagnostics.validateWorkspace(mcreator.getWorkspace());
        return completedObject(result);
    }
}
