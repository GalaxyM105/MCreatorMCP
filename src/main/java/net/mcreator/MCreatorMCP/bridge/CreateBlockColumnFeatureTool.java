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

public class CreateBlockColumnFeatureTool extends MCreatorMcpTool<CreateBlockColumnFeatureTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase name for the new block-column feature element")
        public String elementName;
        @SchemaDescription("Column growth direction: up for floor-standing columns, down for ceiling-hanging columns. Defaults to down")
        @Nullable public String direction;
        @SchemaDescription("Ordered column layers from base to tip, each formatted '<block>' or '<block>,<minHeight>,<maxHeight>' (uniform height provider, default heights 1-3). Blocks use Blocks.* datalist keys, vanilla minecraft: block IDs, or supported custom block elements. Defaults to a single dripstone-block layer of heights 1-4")
        @Nullable public List<String> layers;
        @SchemaDescription("Whether the tip layer keeps its full height when space is limited, matching vanilla cave vines. Defaults to true")
        @Nullable public Boolean prioritizeTip;
        @SchemaDescription("Placement count per chunk from 1 to 16. Defaults to 1")
        @Nullable public Integer countPerChunk;
        @SchemaDescription("Canonical generation step. Defaults to VEGETAL_DECORATION")
        @Nullable public String generationStep;
        @SchemaDescription("Optional individual vanilla or custom biome references restricting generation. Omit for all biomes supported by the generator")
        @Nullable public List<String> restrictionBiomes;
    }

    public CreateBlockColumnFeatureTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_block_column_feature";
    }

    @Override public String getDescription() {
        return "Creates a validated canonical block-column feature element through MCreator's schema-driven validation and generation pipeline. It validates generator feature support, column direction, concrete layer block references with exact registry identities, layer count and uniform height ranges capped by the vanilla codec, generation step, biome restrictions, canonical feature XML, generated block-column configured-feature output with exact layer block registry identities, count/square/height-range/environment-scan/offset placement matching vanilla column placement (scan toward the anchoring surface in the direction opposite column growth), biome-attachment output, and generated-output collisions before mutation; failed creation rolls back generated element state.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeBlockColumnFeature.createBlockColumnFeature(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to create block-column feature: " + e.getMessage());
        }
    }
}
