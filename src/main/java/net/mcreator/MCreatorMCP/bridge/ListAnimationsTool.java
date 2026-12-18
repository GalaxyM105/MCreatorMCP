package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class ListAnimationsTool extends MCreatorMcpTool<ListAnimationsTool.Args> {

    private final Supplier<MCreator> currentMCreator;

    public static class Args {
    }

    public ListAnimationsTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
        this.currentMCreator = currentMCreator;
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

    @Override protected CompletableFuture<ToolResult> call(Args input) {
        // Read-only inventory must not trigger MCreatorMcpTool's one-time history checkpoint/project save.
        MCreator mcreator = currentMCreator.get();
        if (mcreator == null)
            return completedError("No workspace open or marked to be used by MCP server by user.");
        if (mcreator.getGradleConsole().isGradleSetupTaskRunning())
            return completedError("Workspace Gradle setup is running. Try again later.");
        return call(mcreator, input);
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
