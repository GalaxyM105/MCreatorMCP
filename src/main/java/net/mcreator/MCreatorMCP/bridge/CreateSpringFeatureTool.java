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

public class CreateSpringFeatureTool extends MCreatorMcpTool<CreateSpringFeatureTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase name for the new spring feature element")
        public String elementName;
        @SchemaDescription("Fluid placed by the spring: WATER, LAVA, or a custom fluid element reference. Defaults to LAVA")
        @Nullable public String fluid;
        @SchemaDescription("Optional solid non-fluid blocks the spring can generate inside. Omit for the vanilla overworld spring set (stone variants, deepslate, tuff, calcite, dirt)")
        @Nullable public List<String> validBlocks;
        @SchemaDescription("Whether the spring requires solid block below the fluid (true/false, default true)")
        @Nullable public Boolean requiresBlockBelow;
        @SchemaDescription("Rock count radius around the fluid from 0 to 5. Defaults to 4")
        @Nullable public Integer rockCount;
        @SchemaDescription("Hole count around the fluid from 0 to 5. Defaults to 1")
        @Nullable public Integer holeCount;
        @SchemaDescription("Placement count per chunk from 1 to 256. Defaults to 20, matching vanilla springs")
        @Nullable public Integer count;
        @SchemaDescription("Canonical generation step. Defaults to FLUID_SPRINGS")
        @Nullable public String generationStep;
        @SchemaDescription("Optional individual vanilla or custom biome references restricting generation. Omit for all biomes supported by the generator")
        @Nullable public List<String> restrictionBiomes;
    }

    public CreateSpringFeatureTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_spring_feature";
    }

    @Override public String getDescription() {
        return "Creates a validated canonical spring feature element through MCreator's schema-driven validation and generation pipeline. It validates generator feature support, fluid references (water, lava, or custom fluid elements), concrete solid valid-block references, rock/hole/count ranges, generation step, biome restrictions, canonical feature XML, generated spring configured-feature output, count/square/biased-height placement, biome-attachment output, and generated-output collisions before mutation; failed creation rolls back generated element state.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeSpringFeature.createSpringFeature(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to create spring feature: " + e.getMessage());
        }
    }
}
