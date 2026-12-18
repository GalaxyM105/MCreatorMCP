package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class ListAnimationsTool extends MCreatorMcpTool<ListAnimationsTool.Args> {

    public static class Args {
    }

    public ListAnimationsTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_list_animations";
    }

    @Override public String getDescription() {
        return "Lists canonical workspace Java model animation resources with names, workspace-relative file paths, sizes, and parsed AnimationDefinition subanimations. This read-only inventory helps choose inputs for mcpext_bind_animation without parsing loose legacy text output.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return true;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeAnimation.listAnimations(mcreator.getWorkspace());
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to list animations: " + e.getMessage());
        }
    }
}
