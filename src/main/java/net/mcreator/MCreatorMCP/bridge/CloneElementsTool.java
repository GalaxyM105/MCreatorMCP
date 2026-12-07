package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class CloneElementsTool extends MCreatorMcpTool<CloneElementsTool.Args> {

    public static class Args {
        @SchemaDescription("Clone mappings. All mappings are validated together; if execution fails, completed clones are rolled back.")
        public List<BridgeBatchLifecycle.CloneMapping> mappings;
    }

    public CloneElementsTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_clone_elements";
    }

    @Override public String getDescription() {
        return "Atomically clones multiple generated mod elements using the canonical mcpext_clone_element behavior, with batch target/registry collision validation and rollback of completed clones on failure.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeBatchLifecycle.cloneElements(mcreator, input.mappings);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to clone elements: " + e.getMessage());
        }
    }
}
