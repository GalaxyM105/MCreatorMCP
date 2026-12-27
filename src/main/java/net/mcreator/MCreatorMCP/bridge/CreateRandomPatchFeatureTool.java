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

public class CreateRandomPatchFeatureTool extends MCreatorMcpTool<CreateRandomPatchFeatureTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase name for the new random-patch feature element")
        public String elementName;
        @SchemaDescription("Block placed by the patch. Use a Blocks.* datalist key, vanilla minecraft: block ID, or custom block element. Defaults to red tulip")
        @Nullable public String block;
        @SchemaDescription("Placement tries inside each patch invocation from 1 to 4096. Defaults to 128")
        @Nullable public Integer tries;
        @SchemaDescription("Horizontal patch spread radius from 0 to 16 blocks. Defaults to 7")
        @Nullable public Integer xzSpread;
        @SchemaDescription("Vertical patch spread radius from 0 to 16 blocks. Defaults to 3")
        @Nullable public Integer ySpread;
        @SchemaDescription("Placement condition: air, air_or_water, replaceable, solid, would_survive, or true. Defaults to air")
        @Nullable public String condition;
        @SchemaDescription("Whether the simple block placement schedules a block tick when supported by the generator. Defaults to false")
        @Nullable public Boolean scheduleTick;
        @SchemaDescription("Patch placement attempts per chunk from 1 to 16. Defaults to 1")
        @Nullable public Integer countPerChunk;
        @SchemaDescription("Canonical generation step. Defaults to VEGETAL_DECORATION")
        @Nullable public String generationStep;
        @SchemaDescription("Optional individual vanilla or custom biome references restricting generation. Omit for all biomes supported by the generator")
        @Nullable public List<String> restrictionBiomes;
    }

    public CreateRandomPatchFeatureTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_random_patch_feature";
    }

    @Override public String getDescription() {
        return "Creates a validated canonical random-patch feature element through MCreator's schema-driven validation and generation pipeline. It validates generator feature support, concrete patch block references, tries/spread/count ranges, placement conditions, generation step, biome restrictions, canonical feature XML, generated patch/simple-block output, surface heightmap placement, biome-attachment output, and generated-output collisions before mutation; failed creation rolls back generated element state.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeRandomPatchFeature.createRandomPatchFeature(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to create random-patch feature: " + e.getMessage());
        }
    }
}
