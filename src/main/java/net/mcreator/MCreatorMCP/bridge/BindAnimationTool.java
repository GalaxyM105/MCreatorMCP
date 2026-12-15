package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class BindAnimationTool extends MCreatorMcpTool<BindAnimationTool.Args> {

    public static class Args {
        @SchemaDescription("Existing unlocked LivingEntity, Block, or Item mod element to animate. Block and item targets must already use canonical JAVA custom model render types")
        public String elementName;
        @SchemaDescription("Existing canonical Java animation class name in the workspace models/animations folder, optionally including .java")
        public String animationName;
        @SchemaDescription("AnimationDefinition field to bind. Accepts a bare field name, ClassName.FIELD, or CUSTOM:ClassName.FIELD. May be omitted only when the animation class contains exactly one subanimation")
        @Nullable public String subanimation;
        @SchemaDescription("Animation playback speed from 0 to 100, matching MCreator's animation editor. Defaults to 1")
        @Nullable public Double speed;
        @SchemaDescription("Whether this is a walking animation. Only valid for LivingEntity targets; defaults to false")
        @Nullable public Boolean walking;
        @SchemaDescription("Walking animation amplitude from 0 to 1000, matching MCreator's animation editor. Only meaningful for LivingEntity walking animations; defaults to 1")
        @Nullable public Double amplitude;
    }

    public BindAnimationTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_bind_animation";
    }

    @Override public String getDescription() {
        return "Binds an existing canonical Java workspace animation subanimation to an unlocked living entity, block, or item through the generated-JSON validation/update pipeline. It validates generator animation support, resource/subanimation existence, canonical references, target type and JAVA custom-model render prerequisites, duplicate entries, speed/amplitude ranges, and walking semantics before mutation, then uses checkpointed rollback. Initial bindings are unconditional; procedure-controlled conditions remain a separate migration area.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeAnimation.bindAnimation(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return completedError("Interrupted while trying to bind animation");
        } catch (Exception e) {
            return completedError("Failed to bind animation: " + e.getMessage());
        }
    }
}
