package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/**
 * Typed headless code-regeneration tool exposed through MCreator's built-in MCP server.
 */
public class RegenerateCodeTool extends MCreatorMcpTool<RegenerateCodeTool.Args> {

    public static class Args {
    }

    public RegenerateCodeTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_regenerate_code";
    }

    @Override public String getDescription() {
        return "Regenerates generated code and resources for the workspace selected for MCP use without starting a Gradle build, using MCreator's canonical regeneration sequence adapted for headless MCP operation.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return true;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeWorkspaceMaintenance.regenerateCode(mcreator);
            return completedObject(result);
        } catch (IllegalArgumentException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to regenerate code: " + e.getMessage());
        }
    }
}
