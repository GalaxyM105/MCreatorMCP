package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class CreateMusicDiscTool extends MCreatorMcpTool<CreateMusicDiscTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase name for the new music disc item element")
        public String elementName;
        @SchemaDescription("Existing workspace item texture used for the music disc icon, without .png")
        public String texture;
        @SchemaDescription("Human-readable item display name. Defaults to a readable form of elementName")
        @Nullable public String displayName;
        @SchemaDescription("Existing vanilla or workspace sound reference to use as the disc music; mutually exclusive with audioFiles")
        @Nullable public String soundEvent;
        @SchemaDescription("Resource name for a new workspace sound event when audioFiles is provided; defaults to the element registry name")
        @Nullable public String soundName;
        @SchemaDescription("One or more existing local .ogg files to import as a new workspace sound event for this disc")
        @Nullable public List<String> audioFiles;
        @SchemaDescription("Sound category for an imported sound event; defaults to record")
        @Nullable public String category;
        @SchemaDescription("Optional subtitle text for an imported sound event")
        @Nullable public String subtitle;
        @SchemaDescription("Jukebox song description shown by the music disc; defaults to displayName")
        @Nullable public String musicDiscDescription;
        @SchemaDescription("Song length in ticks from 1 to 72000; defaults to 100")
        @Nullable public Integer lengthInTicks;
        @SchemaDescription("Comparator analog output from 0 to 15; defaults to 0")
        @Nullable public Integer comparatorOutput;
        @SchemaDescription("Creative tab datalist key; defaults to TOOLS")
        @Nullable public String creativeTab;
        @SchemaDescription("Item rarity: COMMON, UNCOMMON, RARE, or EPIC; defaults to UNCOMMON")
        @Nullable public String rarity;
    }

    public CreateMusicDiscTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_music_disc";
    }

    @Override public String getDescription() {
        return "Creates a canonical music disc item and optionally imports its workspace sound event atomically. The helper validates sound references or .ogg imports, item textures, disc metadata, localization and generated-output collisions, creates canonical generated JSON through the item pipeline, verifies the jukebox song, sounds.json entry, music-disc tag, and rollback behavior, and preserves legacy endpoint behavior unchanged.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeMusicDisc.createMusicDisc(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return completedError("Interrupted while trying to create music disc");
        } catch (Exception e) {
            return completedError("Failed to create music disc: " + e.getMessage());
        }
    }
}
