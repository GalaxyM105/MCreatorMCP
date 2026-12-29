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

public class CreateSeagrassFeatureTool extends MCreatorMcpTool<CreateSeagrassFeatureTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase name for the new seagrass feature element")
        public String elementName;
        @SchemaDescription("Tall seagrass probability 0.0-1.0; the remaining fraction places short seagrass. Defaults to 0.4")
        @Nullable public Double probability;
        @SchemaDescription("Placement attempts per chunk from 1 to 128; vanilla seagrass uses 48-80 depending on biome. Defaults to 48")
        @Nullable public Integer countPerChunk;
        @SchemaDescription("Canonical generation step. Defaults to VEGETAL_DECORATION")
        @Nullable public String generationStep;
        @SchemaDescription("Optional individual vanilla or custom biome references restricting generation. Omit for all biomes supported by the generator")
        @Nullable public List<String> restrictionBiomes;
    }

    public CreateSeagrassFeatureTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_seagrass_feature";
    }

    @Override public String getDescription() {
        return "Creates a validated canonical seagrass feature element through MCreator's schema-driven validation and generation pipeline. It validates generator feature support, tall-seagrass probability range, generation step, biome restrictions, canonical feature XML, generated weighted_random_selector output with exact tall/short seagrass weights and nested water-above predicate (or legacy seagrass probability output), in-square/count/offset/heightmap(OCEAN_FLOOR)/water-predicate/biome anchoring matching vanilla seagrass placement with the canonical uniform horizontal offset approximation, biome-attachment output, and generated-output collisions before mutation; failed creation rolls back generated element state. Seagrass blocks are hardcoded by the canonical feature type, matching vanilla behavior.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeSeagrassFeature.createSeagrassFeature(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to create seagrass feature: " + e.getMessage());
        }
    }
}
