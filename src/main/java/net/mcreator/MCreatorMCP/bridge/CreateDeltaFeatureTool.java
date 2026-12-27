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

public class CreateDeltaFeatureTool extends MCreatorMcpTool<CreateDeltaFeatureTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase name for the new delta feature element")
        public String elementName;
        @SchemaDescription("Contents block placed inside the delta formation. Use a Blocks.* datalist key, vanilla minecraft: block ID, or supported custom block element. Defaults to lava")
        @Nullable public String contentsBlock;
        @SchemaDescription("Rim block surrounding the delta contents. Use a Blocks.* datalist key, vanilla minecraft: block ID, or supported custom block element. Defaults to magma block")
        @Nullable public String rimBlock;
        @SchemaDescription("Delta formation size from 1 to 16. Defaults to 5")
        @Nullable public Integer size;
        @SchemaDescription("Delta rim size from 1 to 16. Defaults to 1")
        @Nullable public Integer rimSize;
        @SchemaDescription("Rarity filter chance from 1 to 1024. Lower values generate more deltas. Defaults to 8")
        @Nullable public Integer rarity;
        @SchemaDescription("Heightmap used for surface placement. Defaults to WORLD_SURFACE_WG")
        @Nullable public String heightmap;
        @SchemaDescription("Canonical generation step. Defaults to SURFACE_STRUCTURES")
        @Nullable public String generationStep;
        @SchemaDescription("Optional individual vanilla or custom biome references restricting generation. Omit for all biomes supported by the generator")
        @Nullable public List<String> restrictionBiomes;
    }

    public CreateDeltaFeatureTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_delta_feature";
    }

    @Override public String getDescription() {
        return "Creates a validated canonical delta feature element through MCreator's schema-driven validation and generation pipeline. It validates generator feature support, concrete contents/rim block references, size/rim-size/rarity ranges, surface heightmap, generation step, biome restrictions, canonical delta feature XML, generated delta configured-feature output, surface rarity/heightmap/solid-scan placement, biome-attachment output, and generated-output collisions before mutation; failed creation rolls back generated element state.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeDeltaFeature.createDeltaFeature(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to create delta feature: " + e.getMessage());
        }
    }
}
