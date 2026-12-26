package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class DeleteSoundEventTool extends MCreatorMcpTool<DeleteSoundEventTool.Args> {

    public static class Args {
        @SchemaDescription("Existing lowercase sound event resource name; may include '.', '/', '_' or '-' exactly as created")
        public String soundName;
        @SchemaDescription("Delete even when canonical or conservative sound references are found. Omitted/false rejects deletion before mutation")
        @Nullable public Boolean force;
    }

    public DeleteSoundEventTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_delete_sound_event";
    }

    @Override public String getDescription() {
        return "Deletes a workspace sound event through canonical SoundElement removal after validating the resource name, sound-file locations, writability, canonical element usages, serialized references, generated or locked-source references, split namespace/path Java lookups, and sounds.json event aliases. Referenced sound events are rejected unless force=true. Sound files shared with another sound event are preserved, existing exclusive .ogg files are byte-snapshotted and restored if deletion fails, and subtitle localization keys are left intact like canonical sound removal.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return true;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeAssetLifecycle.deleteSoundEvent(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to delete sound event: " + e.getMessage());
        }
    }
}
