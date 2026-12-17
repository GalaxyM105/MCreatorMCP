package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import javax.annotation.Nullable;
import java.lang.reflect.InvocationTargetException;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class ProcessTextureTool extends MCreatorMcpTool<ProcessTextureTool.Args> {

    public static class Args {
        @SchemaDescription("Existing lowercase texture resource name without .png or '/', using letters, digits, '_', '.' or '-'. A single trailing .png is accepted and removed")
        public String textureName;
        @SchemaDescription("Texture type: block, item, entity, effect, particle, screen, or other. Armor is rejected because canonical armor textures use separate layer files")
        public String textureType;
        @SchemaDescription("Image operations to apply in canonical legacy-compatible order: resize, then pad, then recolor, then rotate")
        public Operations operations;
    }

    public static class Operations {
        @SchemaDescription("Optional resize operation. At least one of width or height is required; an omitted dimension preserves the current dimension before resizing")
        @Nullable public Resize resize;
        @SchemaDescription("Optional transparent padding operation. At least one side must be positive")
        @Nullable public Pad pad;
        @SchemaDescription("Optional color overlay operation applied over the current image")
        @Nullable public Recolor recolor;
        @SchemaDescription("Optional rotation in degrees from -360 to 360, applied around the image center while preserving dimensions")
        @Nullable public Double rotate;
    }

    public static class Resize {
        @SchemaDescription("Output width in pixels from 1 to 4096; omitted means current width")
        @Nullable public Integer width;
        @SchemaDescription("Output height in pixels from 1 to 4096; omitted means current height")
        @Nullable public Integer height;
    }

    public static class Pad {
        @SchemaDescription("Transparent pixels to add above the image, from 0 to 4096")
        @Nullable public Integer top;
        @SchemaDescription("Transparent pixels to add below the image, from 0 to 4096")
        @Nullable public Integer bottom;
        @SchemaDescription("Transparent pixels to add left of the image, from 0 to 4096")
        @Nullable public Integer left;
        @SchemaDescription("Transparent pixels to add right of the image, from 0 to 4096")
        @Nullable public Integer right;
    }

    public static class Recolor {
        @SchemaDescription("Overlay color as #RRGGBB or #AARRGGBB. Defaults to #FFFFFF")
        @Nullable public String color;
        @SchemaDescription("Overlay opacity from 0 to 1. Defaults to 0.5")
        @Nullable public Double opacity;
    }

    public ProcessTextureTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_process_texture";
    }

    @Override public String getDescription() {
        return "Processes an existing workspace texture in place through MCreator's canonical texture folders and image handling. It validates texture type/name, PNG bytes and dimensions, generator texture support, resize/pad/recolor/rotate input, output limits, and compatibility of any existing animation metadata before mutation, writes through a verified replacement, and restores the original texture on failure.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return true;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeTextureProcessing.processTexture(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return completedError("Interrupted while trying to process texture");
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause() == null ? e : e.getCause();
            return completedError("Failed to process texture: " + cause.getMessage());
        } catch (Exception e) {
            return completedError("Failed to process texture: " + e.getMessage());
        }
    }
}
