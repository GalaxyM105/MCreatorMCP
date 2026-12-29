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

public class CreateBambooFeatureTool extends MCreatorMcpTool<CreateBambooFeatureTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase name for the new bamboo feature element")
        public String elementName;
        @SchemaDescription("Podzol conversion probability 0.0-1.0; vanilla bamboo_some_podzol uses 0.2 and bamboo_no_podzol uses 0.0. Defaults to 0.2")
        @Nullable public Double probability;
        @SchemaDescription("Placement attempts per chunk from 1 to 16. Defaults to 1")
        @Nullable public Integer countPerChunk;
        @SchemaDescription("Canonical generation step. Defaults to VEGETAL_DECORATION")
        @Nullable public String generationStep;
        @SchemaDescription("Optional individual vanilla or custom biome references restricting generation. Omit for all biomes supported by the generator")
        @Nullable public List<String> restrictionBiomes;
    }

    public CreateBambooFeatureTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_bamboo_feature";
    }

    @Override public String getDescription() {
        return "Creates a validated canonical bamboo feature element through MCreator's schema-driven validation and generation pipeline. It validates generator feature support, podzol conversion probability range, generation step, biome restrictions, canonical feature XML, generated bamboo configured-feature output with the exact probability, count/in-square/water-depth/heightmap/biome anchoring matching vanilla bamboo vegetation placement, biome-attachment output, and generated-output collisions before mutation; failed creation rolls back generated element state. Bamboo stalk and podzol blocks are hardcoded by the canonical bamboo feature type, matching vanilla behavior.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeBambooFeature.createBambooFeature(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to create bamboo feature: " + e.getMessage());
        }
    }
}
