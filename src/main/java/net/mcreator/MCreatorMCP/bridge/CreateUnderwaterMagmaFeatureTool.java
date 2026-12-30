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

public class CreateUnderwaterMagmaFeatureTool extends MCreatorMcpTool<CreateUnderwaterMagmaFeatureTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase name for the new underwater magma feature element")
        public String elementName;
        @SchemaDescription("Placement radius around each valid floor position from 0 to 64; vanilla uses 1. Defaults to 1")
        @Nullable public Integer radius;
        @SchemaDescription("Vertical floor search range from 0 to 512; vanilla uses 5. Defaults to 5")
        @Nullable public Integer searchRange;
        @SchemaDescription("Placement probability per valid position 0.0-1.0; vanilla uses 0.5. Defaults to 0.5")
        @Nullable public Double probability;
        @SchemaDescription("Placement attempts per chunk from 1 to 128; vanilla uses a uniform 44-52 roll. Defaults to 48")
        @Nullable public Integer countPerChunk;
        @SchemaDescription("Canonical generation step. Defaults to UNDERGROUND_ORES matching vanilla underwater magma")
        @Nullable public String generationStep;
        @SchemaDescription("Optional individual vanilla or custom biome references restricting generation. Omit for all biomes supported by the generator")
        @Nullable public List<String> restrictionBiomes;
    }

    public CreateUnderwaterMagmaFeatureTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_underwater_magma_feature";
    }

    @Override public String getDescription() {
        return "Creates a validated canonical underwater magma feature element through MCreator's schema-driven validation and generation pipeline. It validates generator feature support, radius/search-range/probability ranges, generation step, biome restrictions, canonical feature XML, generated underwater_magma configuration output with exact radius/search-range/probability values, count/in-square/height-range(uniform above-bottom 0 to absolute 256)/surface-relative-threshold(OCEAN_FLOOR_WG, unbounded below, at most -2)/biome anchoring matching the vanilla underwater magma placement chain verified against 26.3 datapack data, biome attachment, and generated-output collisions before mutation; failed creation rolls back generated element state. Magma blocks are hardcoded by the canonical feature type, matching vanilla behavior.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeUnderwaterMagmaFeature.createUnderwaterMagmaFeature(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to create underwater magma feature: " + e.getMessage());
        }
    }
}
