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

public class CreateLakeFeatureTool extends MCreatorMcpTool<CreateLakeFeatureTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase name for the new lake feature element")
        public String elementName;
        @SchemaDescription("Fluid block placed in the lake. Use a Blocks.* datalist key, vanilla minecraft: block ID, or supported custom block element. Defaults to lava; water is rejected because MCreator warns that water lake features can crash during world generation")
        @Nullable public String fluidBlock;
        @SchemaDescription("Solid barrier block surrounding the lake. Use a Blocks.* datalist key, vanilla minecraft: block ID, or custom block element. Defaults to stone")
        @Nullable public String borderBlock;
        @SchemaDescription("Rarity filter chance from 1 to 1024. Lower values generate more lakes. Defaults to 8")
        @Nullable public Integer rarity;
        @SchemaDescription("Canonical generation step. Defaults to LAKES")
        @Nullable public String generationStep;
        @SchemaDescription("Optional individual vanilla or custom biome references restricting generation. Omit for all biomes supported by the generator")
        @Nullable public List<String> restrictionBiomes;
    }

    public CreateLakeFeatureTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_lake_feature";
    }

    @Override public String getDescription() {
        return "Creates a validated canonical lake feature element through MCreator's schema-driven validation and generation pipeline. It validates generator feature support, concrete non-water fluid and barrier block references, rarity and generation-step ranges, biome restrictions, canonical feature XML, generated lake configured-feature output, surface rarity placement, biome-attachment output, and generated-output collisions before mutation; failed creation rolls back generated element state. Water fluid is rejected because MCreator warns that water lake features can crash during world generation.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeLakeFeature.createLakeFeature(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to create lake feature: " + e.getMessage());
        }
    }
}
