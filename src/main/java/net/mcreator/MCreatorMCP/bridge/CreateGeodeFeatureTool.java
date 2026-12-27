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

public class CreateGeodeFeatureTool extends MCreatorMcpTool<CreateGeodeFeatureTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase name for the new geode feature element")
        public String elementName;
        @SchemaDescription("Geode filling block. Supports minecraft:air for hollow geodes. Defaults to air")
        @Nullable public String fillingBlock;
        @SchemaDescription("Inner geode shell layer block. Defaults to amethyst block")
        @Nullable public String innerLayerBlock;
        @SchemaDescription("Alternate inner geode shell layer block. Defaults to budding amethyst")
        @Nullable public String alternateInnerLayerBlock;
        @SchemaDescription("Middle geode shell layer block. Defaults to calcite")
        @Nullable public String middleLayerBlock;
        @SchemaDescription("Outer geode shell layer block. Defaults to smooth basalt")
        @Nullable public String outerLayerBlock;
        @SchemaDescription("Crystal/inner-placement blocks in placement order. Defaults to vanilla small/medium/large amethyst buds and amethyst cluster")
        @Nullable public List<String> crystalBlocks;
        @SchemaDescription("Geode scale from 0.01 to 1.0, scaling canonical layer radii. Defaults to 1.0")
        @Nullable public Double size;
        @SchemaDescription("Maximum invalid surrounding blocks tolerated before placement fails, from 0 to 4096. Defaults to 1")
        @Nullable public Integer invalidBlocksThreshold;
        @SchemaDescription("One-in-N chunk rarity filter from 1 to 1024. Defaults to 24")
        @Nullable public Integer rarity;
        @SchemaDescription("Minimum absolute Y level for generation from -2032 to 2031. Defaults to -58")
        @Nullable public Integer minY;
        @SchemaDescription("Maximum absolute Y level for generation from -2032 to 2031. Defaults to 30")
        @Nullable public Integer maxY;
        @SchemaDescription("Canonical generation step. Defaults to LOCAL_MODIFICATIONS")
        @Nullable public String generationStep;
        @SchemaDescription("Optional individual vanilla or custom biome references restricting generation. Omit for all biomes supported by the generator")
        @Nullable public List<String> restrictionBiomes;
    }

    public CreateGeodeFeatureTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_geode_feature";
    }

    @Override public String getDescription() {
        return "Creates a validated canonical geode feature element through MCreator's schema-driven validation and generation pipeline. It validates generator feature support, concrete shell/filling/crystal block references including hollow air filling, layer scale and invalid-block threshold ranges, rarity/height placement, generation step, biome restrictions, canonical geode feature XML, generated layered geode output, biome-attachment output, and generated-output collisions before mutation; failed creation rolls back generated element state.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeGeodeFeature.createGeodeFeature(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to create geode feature: " + e.getMessage());
        }
    }
}
