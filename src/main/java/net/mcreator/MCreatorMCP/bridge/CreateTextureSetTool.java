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

public class CreateTextureSetTool extends MCreatorMcpTool<CreateTextureSetTool.Args> {

    public static class Args {
        @SchemaDescription("Textures to create atomically. Every entry is validated before any file is written; maximum 64 entries and 16,777,216 total output pixels per batch")
        public List<TextureDefinition> textures;
    }

    public static class TextureDefinition {
        @SchemaDescription("Lowercase texture resource name without .png or '/', using letters, digits, '_', '.' or '-'. Nested paths are rejected because MCreator's canonical texture lists scan direct texture-folder children. A single trailing .png is accepted and removed")
        public String name;
        @SchemaDescription("Texture type: block, item, entity, effect, particle, screen, or other. Armor is rejected because canonical armor textures use separate layer files")
        public String type;
        @SchemaDescription("Existing local PNG file to import. Exactly one of sourcePath or pngBase64 is required")
        @Nullable public String sourcePath;
        @SchemaDescription("Base64 PNG bytes or a PNG data URI. Exactly one of sourcePath or pngBase64 is required")
        @Nullable public String pngBase64;
        @SchemaDescription("Optional output width in pixels from 1 to 4096; when omitted, the source width is preserved. Per-texture and whole-batch output pixels are capped at 16,777,216")
        @Nullable public Integer width;
        @SchemaDescription("Optional output height in pixels from 1 to 4096; when omitted, the source height is preserved. Per-texture and whole-batch output pixels are capped at 16,777,216")
        @Nullable public Integer height;
        @SchemaDescription("Whether to write a canonical .png.mcmeta animation file beside the texture")
        @Nullable public Boolean animated;
        @SchemaDescription("Animation frame time in game ticks from 1 to 10000; valid only when animated=true")
        @Nullable public Integer frameTime;
        @SchemaDescription("Optional explicit zero-based animation frame order; valid only when animated=true. Every frame index must exist in the vertical texture strip")
        @Nullable public List<Integer> frames;
        @SchemaDescription("Whether vanilla texture animation interpolation is enabled; valid only when animated=true")
        @Nullable public Boolean interpolate;
    }

    public CreateTextureSetTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_texture_set";
    }

    @Override public String getDescription() {
        return "Creates a batch of workspace textures atomically using MCreator's canonical texture folders and image handling. It validates texture names/types, PNG input, resize dimensions, generator texture support, output collisions, and animation metadata before writing anything, then rolls back all created files if any write fails.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeTextureSet.createTextureSet(mcreator, input.textures);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return completedError("Interrupted while trying to create texture set");
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause() == null ? e : e.getCause();
            return completedError("Failed to create texture set: " + cause.getMessage());
        } catch (Exception e) {
            return completedError("Failed to create texture set: " + e.getMessage());
        }
    }
}
