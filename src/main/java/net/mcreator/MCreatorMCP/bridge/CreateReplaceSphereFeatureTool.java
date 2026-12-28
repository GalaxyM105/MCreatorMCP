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

public class CreateReplaceSphereFeatureTool extends MCreatorMcpTool<CreateReplaceSphereFeatureTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase name for the new replace-sphere feature element")
        public String elementName;
        @SchemaDescription("Target block the blob replaces. Use a Blocks.* datalist key, vanilla minecraft: block ID, or supported custom block element. Defaults to netherrack")
        @Nullable public String targetBlock;
        @SchemaDescription("Blob block replacing the target. Use a Blocks.* datalist key, vanilla minecraft: block ID, or supported custom block element. Defaults to basalt")
        @Nullable public String blobBlock;
        @SchemaDescription("Minimum blob radius from 0 to 12. Defaults to 3")
        @Nullable public Integer radiusMin;
        @SchemaDescription("Maximum blob radius from 0 to 12, not smaller than radiusMin. Defaults to 7")
        @Nullable public Integer radiusMax;
        @SchemaDescription("Placement count per chunk from 1 to 64. Defaults to 8")
        @Nullable public Integer countPerChunk;
        @SchemaDescription("Canonical generation step. Defaults to UNDERGROUND_DECORATION")
        @Nullable public String generationStep;
        @SchemaDescription("Optional individual vanilla or custom biome references restricting generation. Omit for all biomes supported by the generator")
        @Nullable public List<String> restrictionBiomes;
    }

    public CreateReplaceSphereFeatureTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_replace_sphere_feature";
    }

    @Override public String getDescription() {
        return "Creates a validated canonical replace-sphere (blob) feature element through MCreator's schema-driven validation and generation pipeline. It validates generator feature support, concrete target/blob block references, uniform radius ranges capped by the vanilla codec, generation step, biome restrictions, canonical feature XML, generated replace-blobs configured-feature output with exact block registry identities, count/square/full-range-height placement matching vanilla nether basalt/blackstone blobs, biome-attachment output, and generated-output collisions before mutation; failed creation rolls back generated element state.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeReplaceSphereFeature.createReplaceSphereFeature(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to create replace-sphere feature: " + e.getMessage());
        }
    }
}
