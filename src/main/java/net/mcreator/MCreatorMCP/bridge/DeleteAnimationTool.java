package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class DeleteAnimationTool extends MCreatorMcpTool<DeleteAnimationTool.Args> {

    public static class Args {
        @SchemaDescription("Exact Java animation class name; a trailing .java may be included")
        public String animationName;
        @SchemaDescription("Delete even when canonical or conservative references are found. Omitted/false rejects deletion before mutation")
        @Nullable public Boolean force;
    }

    public DeleteAnimationTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_delete_animation";
    }

    @Override public String getDescription() {
        return "Deletes a workspace Java animation through canonical animation-resource resolution after validating the resource, writability, canonical element usages, serialized references, and generated/locked-source references. Referenced animations are rejected unless force=true, and a byte snapshot is restored if deletion fails.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return true;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeAssetLifecycle.deleteAnimation(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to delete animation: " + e.getMessage());
        }
    }
}
