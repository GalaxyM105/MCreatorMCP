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

public class CreateNoOpFeatureTool extends MCreatorMcpTool<CreateNoOpFeatureTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase name for the new no-op feature element")
        public String elementName;
        @SchemaDescription("Placement attempts per chunk from 1 to 16. Defaults to 1")
        @Nullable public Integer countPerChunk;
        @SchemaDescription("Canonical generation step. Defaults to VEGETAL_DECORATION")
        @Nullable public String generationStep;
        @SchemaDescription("Optional individual vanilla or custom biome references restricting generation. Omit for all biomes supported by the generator")
        @Nullable public List<String> restrictionBiomes;
    }

    public CreateNoOpFeatureTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_no_op_feature";
    }

    @Override public String getDescription() {
        return "Creates a validated canonical no-op feature element through MCreator's schema-driven validation and generation pipeline. It validates generator feature support, generation step, biome restrictions, canonical feature XML, generated no_op configured-feature output with an empty configuration, count/in-square/heightmap(MOTION_BLOCKING)/biome canonical surface-scatter placement (vanilla ships no no-op exemplar, so biome-attached generation uses the canonical surface-scatter chain), biome-attachment output, and generated-output collisions before mutation; failed creation rolls back generated element state. No-op features intentionally place nothing and are useful as placement-test anchors and datapack placeholders.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeNoOpFeature.createNoOpFeature(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to create no-op feature: " + e.getMessage());
        }
    }
}
