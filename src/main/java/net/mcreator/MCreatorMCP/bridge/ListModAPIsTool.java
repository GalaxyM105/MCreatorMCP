package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class ListModAPIsTool extends MCreatorMcpTool<ListModAPIsTool.Args> {

    public static class Args {
    }

    public ListModAPIsTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_list_mod_apis";
    }

    @Override public String getDescription() {
        return "Lists MCreator API plugins/addons available for the selected workspace generator, including enabled state.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return true;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeWorkspaceSettings.listModApis(mcreator.getWorkspace());
            return completedObject(result);
        } catch (Exception e) {
            return completedError("Failed to list mod APIs: " + e.getMessage());
        }
    }
}
