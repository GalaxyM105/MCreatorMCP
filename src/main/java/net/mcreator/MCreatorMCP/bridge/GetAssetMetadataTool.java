package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import net.mcreator.io.mcp.tool.ToolResult;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.MCreatorMcpTool;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public class GetAssetMetadataTool extends MCreatorMcpTool<GetAssetMetadataTool.Args> {

    public static class Args {
        @SchemaDescription("Existing texture or model resource name. A matching .png/.json/.obj/.java/.geo.json/.mcm suffix may be included")
        public String assetName;
        @SchemaDescription("Asset type to inspect: texture or model")
        public String assetType;
        @SchemaDescription("Optional texture type used to disambiguate duplicate texture names: block, item, entity, effect, particle, screen, armor, or other")
        @Nullable public String textureType;
        @SchemaDescription("Optional model type used to disambiguate duplicate model names: json, obj, java, bedrock, or mcreator")
        @Nullable public String modelType;
    }

    public GetAssetMetadataTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_get_asset_metadata";
    }

    @Override public String getDescription() {
        return "Returns read-only canonical metadata for a workspace texture or model. Texture metadata resolves generator-supported texture types, armor layer pairs, image dimensions, byte sizes, animation metadata, editor metadata, and workspace-relative paths. Model metadata resolves exact canonical model resources with optional type disambiguation and reports the complete companion resource set and canonical texture mappings.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return true;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeAssetInspection.getAssetMetadata(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to get asset metadata: " + e.getMessage());
        }
    }
}
