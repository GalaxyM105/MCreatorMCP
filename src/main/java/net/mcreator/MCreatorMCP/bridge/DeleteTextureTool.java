package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class DeleteTextureTool extends MCreatorMcpTool<DeleteTextureTool.Args> {

    public static class Args {
        @SchemaDescription("Existing lowercase texture resource name without .png or '/'. For armor, use the base name to delete both layer files together, or an exact *_layer_1/*_layer_2 name to delete one layer")
        public String textureName;
        @SchemaDescription("Texture type: block, item, entity, effect, particle, screen, armor, or other")
        public String textureType;
        @SchemaDescription("Delete even when canonical or conservative references are found. Omitted/false rejects deletion before mutation")
        @Nullable public Boolean force;
    }

    public DeleteTextureTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_delete_texture";
    }

    @Override public String getDescription() {
        return "Deletes a workspace texture through canonical texture-resource resolution after validating the resource, generator-supported texture type, companion animation/editor metadata, writability, canonical element usages, serialized references, model texture mappings, and generated/locked-source references. Referenced textures are rejected unless force=true. Companion .png.mcmeta and image-editor metadata are deleted with the texture, and byte snapshots are restored if deletion fails.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return true;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeAssetLifecycle.deleteTexture(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to delete texture: " + e.getMessage());
        }
    }
}
