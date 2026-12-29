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

public class CreateAzaleaTreeFeatureTool extends MCreatorMcpTool<CreateAzaleaTreeFeatureTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase name for the new azalea tree feature element")
        public String elementName;
        @SchemaDescription("Dirt/soil block below the trunk. Use a Blocks.* datalist key, vanilla minecraft: block ID, or custom block element. Defaults to dirt")
        @Nullable public String dirtBlock;
        @SchemaDescription("Trunk block. Use a Blocks.* datalist key, vanilla minecraft: block ID, or custom block element. Defaults to oak log")
        @Nullable public String trunkBlock;
        @SchemaDescription("Foliage block. Use a Blocks.* datalist key, vanilla minecraft: block ID, or custom block element. Defaults to azalea leaves")
        @Nullable public String foliageBlock;
        @SchemaDescription("Leaf placement attempts 0-256 for the random-spread canopy; the exact vanilla codec bound for leaf_placement_attempts. Defaults to 50")
        @Nullable public Integer foliageDensity;
        @SchemaDescription("Minimum trunk bend length 1-16 (uniform provider, vanilla azalea uses 1); codec permits 1-64 but horizontal reach beyond the 16-block worldgen write area is clipped. Defaults to 1")
        @Nullable public Integer bendLengthMin;
        @SchemaDescription("Maximum trunk bend length 1-16 (uniform provider, vanilla azalea uses 2); must not fall below bendLengthMin. Defaults to 2")
        @Nullable public Integer bendLengthMax;
        @SchemaDescription("Minimum trunk height before leaves can appear, positive integer up to 4096 (the vanilla codec accepts any positive integer; values beyond the maximum achievable trunk height simply yield leafless trunks). Defaults to 3")
        @Nullable public Integer minHeightForLeaves;
        @SchemaDescription("Base trunk height from 0 to 32. Defaults to 4")
        @Nullable public Integer baseHeight;
        @SchemaDescription("First trunk height variation from 0 to 24. Defaults to 2")
        @Nullable public Integer heightVariationA;
        @SchemaDescription("Second trunk height variation from 0 to 24. Defaults to 0")
        @Nullable public Integer heightVariationB;
        @SchemaDescription("Chance 0.0-1.0 that a tree carries a bee nest. Defaults to 0.0 (vanilla spruce has no decorators); values above 0 add a beehive decorator")
        @Nullable public Double beehiveChance;
        @SchemaDescription("Whether the soil block is always forced below the trunk instead of using the modern cannot-replace-below-tree-trunk rule. Defaults to true")
        @Nullable public Boolean forceDirt;
        @SchemaDescription("Whether the tree ignores vines when placing. Defaults to false (matching the azalea template default)")
        @Nullable public Boolean ignoreVines;
        @SchemaDescription("Placement attempts per chunk from 1 to 16. Defaults to 1")
        @Nullable public Integer countPerChunk;
        @SchemaDescription("Canonical generation step. Defaults to VEGETAL_DECORATION")
        @Nullable public String generationStep;
        @SchemaDescription("Optional individual vanilla or custom biome references restricting generation. Omit for all biomes supported by the generator")
        @Nullable public List<String> restrictionBiomes;
    }

    public CreateAzaleaTreeFeatureTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_azalea_tree_feature";
    }

    @Override public String getDescription() {
        return "Creates a validated canonical azalea tree feature element through MCreator's schema-driven validation and generation pipeline. It validates generator feature support, concrete soil/trunk/foliage block references with exact registry identities, codec-bounded foliage density and bend-length uniform ranges, height ranges, generation step, biome restrictions, canonical feature XML, generated pine tree configured-feature output with bending trunk placer, random-spread foliage placer and exact block identities, optional beehive decorator, count/in-square/water-depth/heightmap/biome anchoring matching vanilla taiga tree placement, biome-attachment output, and generated-output collisions before mutation; failed creation rolls back generated element state.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeAzaleaTreeFeature.createAzaleaTreeFeature(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to create azalea tree feature: " + e.getMessage());
        }
    }
}
