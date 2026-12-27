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

public class CreateHugeMushroomFeatureTool extends MCreatorMcpTool<CreateHugeMushroomFeatureTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase name for the new huge mushroom feature element")
        public String elementName;
        @SchemaDescription("Mushroom variant: RED or BROWN. Controls the vanilla feature type and default cap block/radius. Defaults to RED")
        @Nullable public String mushroomType;
        @SchemaDescription("Cap block forming the mushroom cap. Use a Blocks.* datalist key, vanilla minecraft: block ID, or supported custom block element. Defaults to red or brown mushroom block matching the variant")
        @Nullable public String capBlock;
        @SchemaDescription("Stem block forming the mushroom trunk. Use a Blocks.* datalist key, vanilla minecraft: block ID, or supported custom block element. Defaults to mushroom stem")
        @Nullable public String stemBlock;
        @SchemaDescription("Cap foliage radius from 0 to 8. Defaults to 2 for RED or 3 for BROWN")
        @Nullable public Integer radius;
        @SchemaDescription("Placement count per chunk from 1 to 16. Defaults to 1")
        @Nullable public Integer countPerChunk;
        @SchemaDescription("Canonical generation step. Defaults to VEGETAL_DECORATION")
        @Nullable public String generationStep;
        @SchemaDescription("Optional individual vanilla or custom biome references restricting generation. Omit for all biomes supported by the generator")
        @Nullable public List<String> restrictionBiomes;
    }

    public CreateHugeMushroomFeatureTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_huge_mushroom_feature";
    }

    @Override public String getDescription() {
        return "Creates a validated canonical huge mushroom feature element through MCreator's schema-driven validation and generation pipeline. It validates generator feature support, RED/BROWN variant, concrete cap/stem block references, foliage radius and placement count ranges, generation step, biome restrictions, canonical huge mushroom feature XML, generated huge-mushroom configured-feature output with exact block registry identities, count/square/surface-heightmap placement, biome-attachment output, and generated-output collisions before mutation; failed creation rolls back generated element state.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeHugeMushroomFeature.createHugeMushroomFeature(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to create huge mushroom feature: " + e.getMessage());
        }
    }
}
