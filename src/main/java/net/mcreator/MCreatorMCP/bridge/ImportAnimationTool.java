package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class ImportAnimationTool extends MCreatorMcpTool<ImportAnimationTool.Args> {

    public static class Args {
        @SchemaDescription("Path to a .java model animation source containing at least one public static initialized AnimationDefinition field and AnimationChannel keyframes. The canonical importer normalizes the class into the workspace animations folder; existing animation names are rejected rather than overwritten")
        public String sourcePath;
    }

    public ImportAnimationTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_import_animation";
    }

    @Override public String getDescription() {
        return "Imports a validated Java keyframe animation into MCreator's canonical workspace animation storage. It validates generator support, parseable public Java classes, animation markers, canonical class names, public static non-null initialized AnimationDefinition fields, file collisions, and writability before import; uses MCreator's canonical Java animation importer; verifies the written resource and parsed subanimations; and removes partial files if import fails. Existing animations are not overwritten.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeAnimation.importAnimation(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to import animation: " + e.getMessage());
        }
    }
}
