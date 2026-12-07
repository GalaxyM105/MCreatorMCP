package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class RenameElementsTool extends MCreatorMcpTool<RenameElementsTool.Args> {

    public static class Args {
        @SchemaDescription("Rename mappings. References are prevalidated; completed renames are rolled back if execution fails. Chained renames into names occupied by other batch sources are not supported.")
        public List<BridgeBatchLifecycle.RenameMapping> mappings;
    }

    public RenameElementsTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_rename_elements";
    }

    @Override public String getDescription() {
        return "Atomically renames multiple unreferenced generated mod elements using canonical clone-localize-remove behavior, including hidden reference checks and rollback of completed renames on failure.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return true;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeBatchLifecycle.renameElements(mcreator, input.mappings);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to rename elements: " + e.getMessage());
        }
    }
}
