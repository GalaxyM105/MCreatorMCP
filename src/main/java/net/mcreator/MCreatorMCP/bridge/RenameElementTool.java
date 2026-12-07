package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class RenameElementTool extends MCreatorMcpTool<RenameElementTool.Args> {

    public static class Args {
        @SchemaDescription("Name of the existing mod element to rename")
        public String elementName;
        @SchemaDescription("New CamelCase element name")
        public String newName;
    }

    public RenameElementTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_rename_element";
    }

    @Override public String getDescription() {
        return "Safely renames an unreferenced generated mod element by canonical clone-then-remove orchestration. Referenced elements are rejected instead of being silently broken.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return true;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeElementLifecycle.renameElement(mcreator, input.elementName, input.newName);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to rename element: " + e.getMessage());
        }
    }
}
