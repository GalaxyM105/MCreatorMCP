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

public class GenerateMcmetaTool extends MCreatorMcpTool<GenerateMcmetaTool.Args> {

    public static class Args {
        @SchemaDescription("Existing lowercase texture resource name without .png or '/', using letters, digits, '_', '.' or '-'. A single trailing .png is accepted and removed")
        public String textureName;
        @SchemaDescription("Texture type: block, item, entity, effect, particle, screen, or other. Armor is rejected because canonical armor textures use separate layer files")
        public String textureType;
        @SchemaDescription("Animation frame time in game ticks from 1 to 10000. Defaults to 1")
        @Nullable public Integer frameTime;
        @SchemaDescription("Whether vanilla texture animation interpolation is enabled")
        @Nullable public Boolean interpolate;
        @SchemaDescription("Optional frame width in pixels. Defaults to the texture width; custom widths must fit inside the texture")
        @Nullable public Integer width;
        @SchemaDescription("Optional frame height in pixels. Defaults to the texture width; the texture height must be an exact multiple producing at least two frames")
        @Nullable public Integer height;
        @SchemaDescription("Optional explicit zero-based animation frame order. Every frame index must exist in the vertical texture strip")
        @Nullable public List<Integer> frames;
    }

    public GenerateMcmetaTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_generate_mcmeta";
    }

    @Override public String getDescription() {
        return "Generates or updates canonical .png.mcmeta animation metadata for an existing workspace texture. It validates texture type/name, PNG dimensions, generator texture support, frame size/count/order, frame time, and output writability before mutation, writes a verified replacement, and restores the prior metadata state on failure.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return true;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeTextureProcessing.generateMcmeta(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return completedError("Interrupted while trying to generate animation metadata");
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause() == null ? e : e.getCause();
            return completedError("Failed to generate animation metadata: " + cause.getMessage());
        } catch (Exception e) {
            return completedError("Failed to generate animation metadata: " + e.getMessage());
        }
    }
}
