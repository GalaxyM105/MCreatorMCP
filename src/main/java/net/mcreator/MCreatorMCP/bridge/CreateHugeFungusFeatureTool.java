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

public class CreateHugeFungusFeatureTool extends MCreatorMcpTool<CreateHugeFungusFeatureTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase name for the new huge fungus feature element")
        public String elementName;
        @SchemaDescription("Ground block the fungus grows on (valid base block). Use a Blocks.* datalist key, vanilla minecraft: block ID, or supported custom block element. Defaults to crimson nylium")
        @Nullable public String groundBlock;
        @SchemaDescription("Stem block forming the fungus trunk. Use a Blocks.* datalist key, vanilla minecraft: block ID, or supported custom block element. Defaults to crimson stem")
        @Nullable public String stemBlock;
        @SchemaDescription("Hat block forming the fungus cap. Use a Blocks.* datalist key, vanilla minecraft: block ID, or supported custom block element. Defaults to nether wart block")
        @Nullable public String hatBlock;
        @SchemaDescription("Decor block scattered on the fungus cap. Use a Blocks.* datalist key, vanilla minecraft: block ID, or supported custom block element. Defaults to shroomlight")
        @Nullable public String decorBlock;
        @SchemaDescription("Whether the fungus is planted (bonemeal-grown behavior). Defaults to false for natural world generation")
        @Nullable public Boolean planted;
        @SchemaDescription("Placement count per chunk from 1 to 16. Defaults to 1")
        @Nullable public Integer countPerChunk;
        @SchemaDescription("Canonical generation step. Defaults to VEGETAL_DECORATION")
        @Nullable public String generationStep;
        @SchemaDescription("Optional individual vanilla or custom biome references restricting generation. Omit for all biomes supported by the generator")
        @Nullable public List<String> restrictionBiomes;
    }

    public CreateHugeFungusFeatureTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_huge_fungus_feature";
    }

    @Override public String getDescription() {
        return "Creates a validated canonical huge fungus feature element through MCreator's schema-driven validation and generation pipeline. It validates generator feature support, concrete ground/stem/hat/decor block references, planted flag, placement count range, generation step, biome restrictions, canonical huge fungus feature XML, generated huge-fungus configured-feature output, count/square/surface-heightmap placement, biome-attachment output, and generated-output collisions before mutation; failed creation rolls back generated element state.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeHugeFungusFeature.createHugeFungusFeature(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to create huge fungus feature: " + e.getMessage());
        }
    }
}
