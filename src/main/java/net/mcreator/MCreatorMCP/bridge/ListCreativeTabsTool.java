package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class ListCreativeTabsTool extends MCreatorMcpTool<ListCreativeTabsTool.EmptyArgs> {

    public static class EmptyArgs {
    }

    public ListCreativeTabsTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, EmptyArgs.class);
    }

    @Override public String getName() {
        return "mcpext_list_creative_tabs";
    }

    @Override public String getDescription() {
        return "Lists custom creative tab elements and overridden element ordering in the workspace selected for MCP use.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return true;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, EmptyArgs input) {
        try {
            Map<String, Object> result = BridgeWorkspaceMetadata.listCreativeTabs(mcreator.getWorkspace());
            return completedObject(result);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return completedError("Interrupted while trying to list creative tabs");
        } catch (Exception e) {
            return completedError("Failed to list creative tabs: " + e.getMessage());
        }
    }
}
