package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import javax.annotation.Nullable;
import java.lang.reflect.InvocationTargetException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class CreateSoundEventTool extends MCreatorMcpTool<CreateSoundEventTool.Args> {

    public static class Args {
        @SchemaDescription("Resource name for the new sound event using lowercase letters, digits, '_', '/', '.', or '-' and starting with a lowercase letter")
        public String soundName;
        @SchemaDescription("One or more existing local .ogg files to copy into the workspace sounds folder")
        public List<String> audioFiles;
        @SchemaDescription("Optional vanilla sound category such as master, music, or hostile; defaults to MCreator's first sound category")
        @Nullable public String category;
        @SchemaDescription("Optional subtitle text stored at subtitles.<soundName>; when omitted, an existing translation for a recreated sound is preserved")
        @Nullable public String subtitle;
    }

    public CreateSoundEventTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_sound_event";
    }

    @Override public String getDescription() {
        return "Registers a workspace sound event using MCreator's canonical SoundElement behavior. It validates a unique resource name, copies one or more lowercase .ogg files without overwriting existing sounds, validates the category, and writes the canonical subtitle localization key.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeAssetCreation.createSoundEvent(mcreator, input.soundName,
                    input.audioFiles, input.category, input.subtitle);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return completedError("Interrupted while trying to create sound event");
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause() == null ? e : e.getCause();
            return completedError("Failed to create sound event: " + cause.getMessage());
        } catch (Exception e) {
            return completedError("Failed to create sound event: " + e.getMessage());
        }
    }
}
