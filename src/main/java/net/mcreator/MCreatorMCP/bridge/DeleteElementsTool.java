package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class DeleteElementsTool extends MCreatorMcpTool<DeleteElementsTool.Args> {

    public static class Args {
        @SchemaDescription("Exact names of mod elements to delete. External references are prevalidated; references contained entirely inside the delete batch do not block deletion.")
        public List<String> elementNames;
    }

    public DeleteElementsTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_delete_elements";
    }

    @Override public String getDescription() {
        return "Deletes multiple mod elements after validating that no remaining workspace element references them, including conservative hidden locked-code and resource-reference checks.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return true;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeBatchLifecycle.deleteElements(mcreator, input.elementNames);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to delete elements: " + e.getMessage());
        }
    }
}
