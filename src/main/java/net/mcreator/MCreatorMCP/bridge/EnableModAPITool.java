package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class EnableModAPITool extends MCreatorMcpTool<EnableModAPITool.Args> {

    public static class Args {
        @SchemaDescription("API ID available for the current generator, such as geckolib.")
        public String apiId;
    }

    public EnableModAPITool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_enable_mod_api";
    }

    @Override public String getDescription() {
        return "Enables an available MCreator API dependency for the workspace selected for MCP use using canonical settings refactoring.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeWorkspaceSettings.setModApiEnabled(mcreator, input.apiId, true);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to enable mod API: " + e.getMessage());
        }
    }
}
