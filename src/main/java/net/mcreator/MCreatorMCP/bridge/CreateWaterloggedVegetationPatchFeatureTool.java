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

public class CreateWaterloggedVegetationPatchFeatureTool extends MCreatorMcpTool<CreateWaterloggedVegetationPatchFeatureTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase name for the new waterlogged-vegetation-patch feature element")
        public String elementName;
        @SchemaDescription("Patch surface: floor or ceiling. Defaults to floor")
        @Nullable public String surface;
        @SchemaDescription("Minimum horizontal patch radius 1-16 (uniform provider). Defaults to 4")
        @Nullable public Integer xzRadiusMin;
        @SchemaDescription("Maximum horizontal patch radius 1-16 (uniform provider). Defaults to 7")
        @Nullable public Integer xzRadiusMax;
        @SchemaDescription("Vertical range scanned for replaceable blocks 1-256. Defaults to 5")
        @Nullable public Integer verticalRange;
        @SchemaDescription("Chance 0.0-1.0 that a ground position grows vegetation. Defaults to 0.1")
        @Nullable public Double vegetationChance;
        @SchemaDescription("Vegetation block placed on converted ground using a Blocks.* key, vanilla minecraft: ID, or supported custom block element. Defaults to minecraft:seagrass on floor patches, minecraft:hanging_roots on ceiling patches")
        @Nullable public String vegetationBlock;
        @SchemaDescription("Ground block replacing the target surface using a Blocks.* key, vanilla minecraft: ID, or supported custom block element. Defaults to minecraft:clay")
        @Nullable public String groundBlock;
        @SchemaDescription("Minimum conversion depth 1-128 (uniform provider). Defaults to 3")
        @Nullable public Integer depthMin;
        @SchemaDescription("Maximum conversion depth 1-128 (uniform provider). Defaults to 3")
        @Nullable public Integer depthMax;
        @SchemaDescription("Block tag the patch may replace, with optional leading '#'. Defaults to minecraft:lush_ground_replaceable")
        @Nullable public String replaceableTag;
        @SchemaDescription("Chance 0.0-1.0 of an extra ground block below the conversion depth. Defaults to 0.8")
        @Nullable public Double extraBottomBlockChance;
        @SchemaDescription("Chance 0.0-1.0 of an extra ground column at patch edges. Defaults to 0.7")
        @Nullable public Double extraEdgeColumnChance;
        @SchemaDescription("Placement count per chunk from 1 to 16. Defaults to 1")
        @Nullable public Integer countPerChunk;
        @SchemaDescription("Canonical generation step. Defaults to VEGETAL_DECORATION")
        @Nullable public String generationStep;
        @SchemaDescription("Optional individual vanilla or custom biome references restricting generation. Omit for all biomes supported by the generator")
        @Nullable public List<String> restrictionBiomes;
    }

    public CreateWaterloggedVegetationPatchFeatureTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_waterlogged_vegetation_patch_feature";
    }

    @Override public String getDescription() {
        return "Creates a validated canonical waterlogged-vegetation-patch feature element through MCreator's schema-driven validation and generation pipeline. It validates generator feature support, floor/ceiling surface selection, concrete vegetation and ground block references with exact registry identities, uniform radius/depth ranges, vertical range, chance ranges, replaceable target tag, generation step, biome restrictions, canonical feature XML, generated waterlogged-vegetation-patch configured-feature output with exact block registry identities and an inline simple-block nested vegetation feature, count/in-square/height-range/environment-scan/offset/biome anchoring matching vanilla lush-caves waterlogged-vegetation-patch placement, biome-attachment output, and generated-output collisions before mutation; failed creation rolls back generated element state.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeWaterloggedVegetationPatchFeature.createWaterloggedVegetationPatchFeature(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to create waterlogged-vegetation-patch feature: " + e.getMessage());
        }
    }
}
