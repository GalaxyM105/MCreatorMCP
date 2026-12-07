package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class DisableModAPITool extends MCreatorMcpTool<DisableModAPITool.Args> {

    public static class Args {
        @SchemaDescription("API ID to remove from the workspace MCreator dependencies. Unknown IDs are accepted as a no-op removal; IDs available for the current generator are canonicalized.")
        public String apiId;
    }

    public DisableModAPITool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_disable_mod_api";
    }

    @Override public String getDescription() {
        return "Disables an MCreator API dependency for the workspace selected for MCP use using canonical settings refactoring.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            if (input.apiId == null || input.apiId.isBlank()) throw new IllegalArgumentException("apiId must not be empty");
            Map<String, Object> result;
            if (BridgeWorkspaceSettings.isApiAvailable(mcreator.getWorkspace(), input.apiId)) {
                result = BridgeWorkspaceSettings.setModApiEnabled(mcreator, input.apiId, false);
            } else {
                BridgeWorkspaceSettings.Patch patch = new BridgeWorkspaceSettings.Patch();
                java.util.List<String> dependencies = new java.util.ArrayList<>(
                        mcreator.getWorkspace().getWorkspaceSettings().getMCreatorDependenciesRaw());
                dependencies.removeIf(id -> id.equalsIgnoreCase(input.apiId));
                patch.mcreatorDependencies = dependencies;
                result = BridgeWorkspaceSettings.updateSettings(mcreator, patch);
                result.put("apiId", input.apiId);
                result.put("enabled", false);
            }
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to disable mod API: " + e.getMessage());
        }
    }
}
