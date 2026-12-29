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

public class CreatePineTreeFeatureTool extends MCreatorMcpTool<CreatePineTreeFeatureTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase name for the new pine tree feature element")
        public String elementName;
        @SchemaDescription("Dirt/soil block below the trunk. Use a Blocks.* datalist key, vanilla minecraft: block ID, or custom block element. Defaults to dirt")
        @Nullable public String dirtBlock;
        @SchemaDescription("Trunk block. Use a Blocks.* datalist key, vanilla minecraft: block ID, or custom block element. Defaults to spruce log")
        @Nullable public String trunkBlock;
        @SchemaDescription("Foliage block. Use a Blocks.* datalist key, vanilla minecraft: block ID, or custom block element. Defaults to spruce leaves")
        @Nullable public String foliageBlock;
        @SchemaDescription("Tree variant: 'pine' (straight trunk, pointed canopy) or 'mega pine' (2x2 giant trunk, large pointed crown). Defaults to pine")
        @Nullable public String variant;
        @SchemaDescription("Minimum foliage height 0-24 (uniform provider, vanilla pine uses 3); the exact vanilla codec bound; maps to crown_height for mega pine. Defaults to 3")
        @Nullable public Integer foliageHeightMin;
        @SchemaDescription("Maximum foliage height 0-24 (uniform provider, vanilla pine uses 4); must not fall below foliageHeightMin. Defaults to 4")
        @Nullable public Integer foliageHeightMax;
        @SchemaDescription("Base trunk height from 0 to 32. Defaults to 6")
        @Nullable public Integer baseHeight;
        @SchemaDescription("First trunk height variation from 0 to 24. Defaults to 4")
        @Nullable public Integer heightVariationA;
        @SchemaDescription("Second trunk height variation from 0 to 24. Defaults to 0")
        @Nullable public Integer heightVariationB;
        @SchemaDescription("Chance 0.0-1.0 that a tree carries a bee nest. Defaults to 0.0 (vanilla spruce has no decorators); values above 0 add a beehive decorator")
        @Nullable public Double beehiveChance;
        @SchemaDescription("Whether the soil block is always forced below the trunk instead of using the modern cannot-replace-below-tree-trunk rule. Defaults to false")
        @Nullable public Boolean forceDirt;
        @SchemaDescription("Whether the tree ignores vines when placing. Defaults to true")
        @Nullable public Boolean ignoreVines;
        @SchemaDescription("Placement attempts per chunk from 1 to 16. Defaults to 1")
        @Nullable public Integer countPerChunk;
        @SchemaDescription("Canonical generation step. Defaults to VEGETAL_DECORATION")
        @Nullable public String generationStep;
        @SchemaDescription("Optional individual vanilla or custom biome references restricting generation. Omit for all biomes supported by the generator")
        @Nullable public List<String> restrictionBiomes;
    }

    public CreatePineTreeFeatureTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_pine_tree_feature";
    }

    @Override public String getDescription() {
        return "Creates a validated canonical pine tree feature element through MCreator's schema-driven validation and generation pipeline. It validates generator feature support, concrete soil/trunk/foliage block references with exact registry identities, codec-bounded foliage height uniform ranges, height ranges, generation step, biome restrictions, canonical feature XML, generated spruce tree configured-feature output with straight or giant trunk placer, pine or mega-pine foliage placer and exact block identities, optional beehive decorator, count/in-square/water-depth/heightmap/biome anchoring matching vanilla taiga tree placement, biome-attachment output, and generated-output collisions before mutation; failed creation rolls back generated element state.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgePineTreeFeature.createPineTreeFeature(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to create pine tree feature: " + e.getMessage());
        }
    }
}
