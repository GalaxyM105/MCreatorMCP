package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class CloneElementTool extends MCreatorMcpTool<CloneElementTool.Args> {

    public static class Args {
        @SchemaDescription("Name of the existing mod element to clone")
        public String sourceElementName;
        @SchemaDescription("CamelCase name for the new cloned element")
        public String newElementName;
    }

    public CloneElementTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_clone_element";
    }

    @Override public String getDescription() {
        return "Clones a generated mod element using MCreator's canonical duplicate-element behavior, including namespaced registry renaming and locked-code copying.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeElementLifecycle.cloneElement(mcreator, input.sourceElementName,
                    input.newElementName);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to clone element: " + e.getMessage());
        }
    }
}
