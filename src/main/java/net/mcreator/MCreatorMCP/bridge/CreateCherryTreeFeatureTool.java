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

public class CreateCherryTreeFeatureTool extends MCreatorMcpTool<CreateCherryTreeFeatureTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase name for the new cherry tree feature element")
        public String elementName;
        @SchemaDescription("Dirt/soil block below the trunk. Use a Blocks.* datalist key, vanilla minecraft: block ID, or custom block element. Defaults to dirt")
        @Nullable public String dirtBlock;
        @SchemaDescription("Trunk block. Use a Blocks.* datalist key, vanilla minecraft: block ID, or custom block element. Defaults to cherry log")
        @Nullable public String trunkBlock;
        @SchemaDescription("Foliage block. Use a Blocks.* datalist key, vanilla minecraft: block ID, or custom block element. Defaults to cherry leaves")
        @Nullable public String foliageBlock;
        @SchemaDescription("Base trunk height from 0 to 32. Defaults to 7")
        @Nullable public Integer baseHeight;
        @SchemaDescription("First trunk height variation from 0 to 24. Defaults to 1")
        @Nullable public Integer heightVariationA;
        @SchemaDescription("Second trunk height variation from 0 to 24. Defaults to 0")
        @Nullable public Integer heightVariationB;
        @SchemaDescription("Cherry canopy foliage height from 4 to 16. Defaults to 5")
        @Nullable public Integer foliageHeight;
        @SchemaDescription("Minimum branch count 1-3 (uniform provider); vanilla codec bound. Defaults to 1")
        @Nullable public Integer branchCountMin;
        @SchemaDescription("Maximum branch count 1-3 (uniform provider); vanilla codec bound. Defaults to 3")
        @Nullable public Integer branchCountMax;
        @SchemaDescription("Minimum branch horizontal length 2-12 (uniform provider); vanilla codec minimum 2, capped at the worldgen write reach (16 minus the fixed foliage radius 4). Defaults to 2")
        @Nullable public Integer branchLengthMin;
        @SchemaDescription("Maximum branch horizontal length 2-12 (uniform provider); vanilla codec minimum 2, capped at the worldgen write reach (16 minus the fixed foliage radius 4). Defaults to 4")
        @Nullable public Integer branchLengthMax;
        @SchemaDescription("Chance 0.0-1.0 of hanging leaves below the canopy. Defaults to 0.166")
        @Nullable public Double hangingLeavesChance;
        @SchemaDescription("Chance 0.0-1.0 that hanging leaves extend further down. Defaults to 0.333")
        @Nullable public Double hangingLeavesExtensionChance;
        @SchemaDescription("Chance 0.0-1.0 of holes at canopy corners. Defaults to 0.25")
        @Nullable public Double cornerHoleChance;
        @SchemaDescription("Chance 0.0-1.0 of holes in the wide bottom canopy layer. Defaults to 0.25")
        @Nullable public Double bottomHoleChance;
        @SchemaDescription("Whether the soil block is always forced below the trunk instead of using the modern cannot-replace-below-tree-trunk rule. Defaults to false")
        @Nullable public Boolean forceDirt;
        @SchemaDescription("Whether the tree ignores vines when placing. Defaults to true")
        @Nullable public Boolean ignoreVines;
        @SchemaDescription("Chance 0.0-1.0 that a tree carries a bee nest (vanilla cherry groves use 0.05). Defaults to 0.0 for no beehive decorator")
        @Nullable public Double beehiveChance;
        @SchemaDescription("Placement attempts per chunk from 1 to 16. Defaults to 1")
        @Nullable public Integer countPerChunk;
        @SchemaDescription("Canonical generation step. Defaults to VEGETAL_DECORATION")
        @Nullable public String generationStep;
        @SchemaDescription("Optional individual vanilla or custom biome references restricting generation. Omit for all biomes supported by the generator")
        @Nullable public List<String> restrictionBiomes;
    }

    public CreateCherryTreeFeatureTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_cherry_tree_feature";
    }

    @Override public String getDescription() {
        return "Creates a validated canonical cherry tree feature element through MCreator's schema-driven validation and generation pipeline. It validates generator feature support, concrete soil/trunk/foliage block references with exact registry identities, height/branch/chance ranges, generation step, biome restrictions, canonical feature XML, generated cherry tree configured-feature output with cherry foliage/trunk placers and exact block identities, count/in-square/water-depth/heightmap/biome anchoring matching vanilla cherry grove placement, biome-attachment output, and generated-output collisions before mutation; failed creation rolls back generated element state.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeCherryTreeFeature.createCherryTreeFeature(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to create cherry tree feature: " + e.getMessage());
        }
    }
}
