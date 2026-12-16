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

public class CreateBlockFeatureTool extends MCreatorMcpTool<CreateBlockFeatureTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase name for the new block feature element")
        public String elementName;
        @SchemaDescription("Feature type: simple_block or block_column. Defaults to simple_block")
        @Nullable public String featureType;
        @SchemaDescription("Block to place. Use a Blocks.* datalist key, vanilla minecraft: block ID, or custom block element. Defaults to stone")
        @Nullable public String block;
        @SchemaDescription("Placement attempts per chunk from 1 to 64. Defaults to 10")
        @Nullable public Integer countPerChunk;
        @SchemaDescription("Minimum absolute Y level from -2032 to 2031. Defaults to 0")
        @Nullable public Integer minY;
        @SchemaDescription("Maximum absolute Y level from -2032 to 2031. Defaults to 64")
        @Nullable public Integer maxY;
        @SchemaDescription("Height distribution: uniform or triangular. Defaults to uniform")
        @Nullable public String heightDistribution;
        @SchemaDescription("Canonical generation step. Defaults to UNDERGROUND_DECORATION")
        @Nullable public String generationStep;
        @SchemaDescription("Optional individual vanilla or custom biome references restricting generation. Omit for all biomes supported by the generator")
        @Nullable public List<String> restrictionBiomes;
        @SchemaDescription("For simple_block only: whether the placed block schedules a block tick. Defaults to false")
        @Nullable public Boolean scheduleTick;
        @SchemaDescription("For block_column only: column height from 1 to 64. Defaults to 5")
        @Nullable public Integer columnHeight;
        @SchemaDescription("For block_column only: column direction DOWN, UP, NORTH, SOUTH, WEST, or EAST. Defaults to UP")
        @Nullable public String direction;
        @SchemaDescription("For block_column only: whether layer height priority is applied at the column tip. Defaults to false")
        @Nullable public Boolean prioritizeTip;
    }

    public CreateBlockFeatureTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_block_feature";
    }

    @Override public String getDescription() {
        return "Creates a validated canonical simple-block or block-column feature element through MCreator's schema-driven validation and generation pipeline. It validates generator feature support, concrete block references, count/height ranges, height distribution, generation step, biome restrictions, feature-specific option applicability, canonical feature XML, biome-attachment output, and generated-output collisions before mutation; failed creation rolls back generated element state.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeBlockFeature.createBlockFeature(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to create block feature: " + e.getMessage());
        }
    }
}
