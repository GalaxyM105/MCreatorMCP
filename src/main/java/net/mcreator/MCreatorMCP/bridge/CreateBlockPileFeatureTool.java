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

public class CreateBlockPileFeatureTool extends MCreatorMcpTool<CreateBlockPileFeatureTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase name for the new block pile feature element")
        public String elementName;
        @SchemaDescription("Pile block. Use a Blocks.* datalist key, vanilla minecraft: block ID, or custom block element. Defaults to hay block")
        @Nullable public String block;
        @SchemaDescription("Placement attempts per chunk from 1 to 16. Defaults to 2")
        @Nullable public Integer countPerChunk;
        @SchemaDescription("Canonical generation step. Defaults to VEGETAL_DECORATION")
        @Nullable public String generationStep;
        @SchemaDescription("Optional individual vanilla or custom biome references restricting generation. Omit for all biomes supported by the generator")
        @Nullable public List<String> restrictionBiomes;
    }

    public CreateBlockPileFeatureTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_block_pile_feature";
    }

    @Override public String getDescription() {
        return "Creates a validated canonical block pile feature element through MCreator's schema-driven validation and generation pipeline. It validates generator feature support, concrete pile block reference with exact registry identity, generation step, biome restrictions, canonical feature XML, generated block_pile configured-feature output with the exact state-provider block, count/in-square/heightmap(MOTION_BLOCKING)/biome canonical surface-scatter placement (vanilla piles are village-only with empty placement, so biome-attached generation uses the canonical surface-scatter chain), biome-attachment output, and generated-output collisions before mutation; failed creation rolls back generated element state.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeBlockPileFeature.createBlockPileFeature(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to create block pile feature: " + e.getMessage());
        }
    }
}
