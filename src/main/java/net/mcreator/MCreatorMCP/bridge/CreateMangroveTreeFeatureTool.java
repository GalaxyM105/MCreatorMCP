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

public class CreateMangroveTreeFeatureTool extends MCreatorMcpTool<CreateMangroveTreeFeatureTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase name for the new mangrove tree feature element")
        public String elementName;
        @SchemaDescription("Dirt/soil block below the trunk. Use a Blocks.* datalist key, vanilla minecraft: block ID, or custom block element. Defaults to dirt")
        @Nullable public String dirtBlock;
        @SchemaDescription("Trunk block. Use a Blocks.* datalist key, vanilla minecraft: block ID, or custom block element. Defaults to mangrove log")
        @Nullable public String trunkBlock;
        @SchemaDescription("Foliage block. Use a Blocks.* datalist key, vanilla minecraft: block ID, or custom block element. Defaults to mangrove leaves")
        @Nullable public String foliageBlock;
        @SchemaDescription("Root block forming the propagule root system. Use a Blocks.* datalist key, vanilla minecraft: block ID, or custom block element. Defaults to mangrove roots")
        @Nullable public String rootBlock;
        @SchemaDescription("Muddy root block replacing dirt-tag ground inside the root system. Use a Blocks.* datalist key, vanilla minecraft: block ID, or custom block element. Defaults to muddy mangrove roots")
        @Nullable public String muddyRootsBlock;
        @SchemaDescription("Above-root cover block placed on top of roots (vanilla uses moss carpet). Use a Blocks.* datalist key, vanilla minecraft: block ID, or custom block element. Defaults to moss carpet")
        @Nullable public String aboveRootBlock;
        @SchemaDescription("Propagule block hanging below leaves (attached-to-leaves decorator). Use a Blocks.* datalist key, vanilla minecraft: block ID, or custom block element. Defaults to mangrove propagule")
        @Nullable public String propaguleBlock;
        @SchemaDescription("Whether to generate the tall mangrove variant (longer branch steps, larger minimum size). Defaults to false")
        @Nullable public Boolean tallVariant;
        @SchemaDescription("Random-spread foliage placement attempts (leaf density) from 1 to 256. Defaults to 70")
        @Nullable public Integer foliageDensity;
        @SchemaDescription("Base trunk height from 0 to 32. Defaults to 2")
        @Nullable public Integer baseHeight;
        @SchemaDescription("First trunk height variation from 0 to 24. Defaults to 1")
        @Nullable public Integer heightVariationA;
        @SchemaDescription("Second trunk height variation from 0 to 24. Defaults to 4")
        @Nullable public Integer heightVariationB;
        @SchemaDescription("Chance 0.0-1.0 of placing a branch per trunk log. Defaults to 0.5")
        @Nullable public Double branchPerLogProbability;
        @SchemaDescription("Minimum trunk vertical offset above the roots 0-8 (uniform provider). Defaults to 1")
        @Nullable public Integer trunkOffsetYMin;
        @SchemaDescription("Maximum trunk vertical offset above the roots 0-8 (uniform provider). Defaults to 3")
        @Nullable public Integer trunkOffsetYMax;
        @SchemaDescription("Maximum root length from 1 to 64; values above 12 can extend past the 16-block worldgen write reach. Defaults to 15")
        @Nullable public Integer maxRootLength;
        @SchemaDescription("Maximum root horizontal width from 1 to 8, capped at the worldgen write reach. Defaults to 8")
        @Nullable public Integer maxRootWidth;
        @SchemaDescription("Chance 0.0-1.0 of randomly skewing root directions. Defaults to 0.2")
        @Nullable public Double randomSkewChance;
        @SchemaDescription("Chance 0.0-1.0 of placing the above-root cover block on roots. Defaults to 0.5")
        @Nullable public Double aboveRootPlacementChance;
        @SchemaDescription("Chance 0.0-1.0 of hanging propagules below leaves (vanilla uses 0.14). Defaults to 0.14; set 0.0 to disable the propagule decorator")
        @Nullable public Double propaguleChance;
        @SchemaDescription("Chance 0.0-1.0 of leave vines (vanilla uses 0.125). Defaults to 0.125; set 0.0 to disable the leave-vine decorator")
        @Nullable public Double leaveVineChance;
        @SchemaDescription("Chance 0.0-1.0 that a tree carries a bee nest (vanilla mangroves use 0.01). Defaults to 0.01; set 0.0 to disable the beehive decorator")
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

    public CreateMangroveTreeFeatureTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_mangrove_tree_feature";
    }

    @Override public String getDescription() {
        return "Creates a validated canonical mangrove tree feature element through MCreator's schema-driven validation and generation pipeline. It validates generator feature support, concrete soil/trunk/foliage/root/muddy-root/above-root/propagule block references with exact registry identities, write-reach-bounded root width, height/offset/chance ranges, generation step, biome restrictions, canonical feature XML, generated mangrove tree configured-feature output with upwards-branching trunk placer, random-spread foliage placer, mangrove root placer, exact block identities, optional propagule/leave-vine/beehive decorators, count/in-square/water-depth/heightmap/biome anchoring matching vanilla mangrove placement, biome-attachment output, and generated-output collisions before mutation; failed creation rolls back generated element state.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeMangroveTreeFeature.createMangroveTreeFeature(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to create mangrove tree feature: " + e.getMessage());
        }
    }
}
