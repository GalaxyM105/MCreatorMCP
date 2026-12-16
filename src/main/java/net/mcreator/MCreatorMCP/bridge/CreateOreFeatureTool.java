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

public class CreateOreFeatureTool extends MCreatorMcpTool<CreateOreFeatureTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase name for the new ore feature element")
        public String elementName;
        @SchemaDescription("Ore block to place. Use a Blocks.* datalist key, vanilla minecraft: block ID, or custom block element. Defaults to iron ore")
        @Nullable public String oreBlock;
        @SchemaDescription("Block tag that the ore can replace, such as stone_ore_replaceables, minecraft:stone_ore_replaceables, or an existing workspace block tag in the mod namespace. Defaults to stone_ore_replaceables")
        @Nullable public String targetTag;
        @SchemaDescription("Ore vein size from 1 to 64. Defaults to 9")
        @Nullable public Integer veinSize;
        @SchemaDescription("Discard chance when the ore is exposed to air, from 0 to 1. Defaults to 0")
        @Nullable public Double discardChanceOnAirExposure;
        @SchemaDescription("Ore vein placement attempts per chunk from 1 to 64. Defaults to 10")
        @Nullable public Integer countPerChunk;
        @SchemaDescription("Minimum absolute Y level from -2048 to 2047. Defaults to 0")
        @Nullable public Integer minY;
        @SchemaDescription("Maximum absolute Y level from -2048 to 2047. Defaults to 64")
        @Nullable public Integer maxY;
        @SchemaDescription("Height distribution: uniform or triangular. Defaults to uniform")
        @Nullable public String heightDistribution;
        @SchemaDescription("Canonical generation step. Defaults to UNDERGROUND_ORES")
        @Nullable public String generationStep;
        @SchemaDescription("Optional individual vanilla or custom biome references restricting generation. Omit for all biomes supported by the generator")
        @Nullable public List<String> restrictionBiomes;
    }

    public CreateOreFeatureTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_ore_feature";
    }

    @Override public String getDescription() {
        return "Creates a validated canonical ore feature element through MCreator's schema-driven validation and generation pipeline. It validates generator feature support, ore block and target-tag references, vein/count/height ranges, height distribution, generation step, biome restrictions, canonical feature XML, and generated-output collisions before mutation; failed creation rolls back generated element state.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeOreFeature.createOreFeature(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to create ore feature: " + e.getMessage());
        }
    }
}
