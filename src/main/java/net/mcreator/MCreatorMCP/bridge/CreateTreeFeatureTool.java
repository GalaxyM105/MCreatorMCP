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

public class CreateTreeFeatureTool extends MCreatorMcpTool<CreateTreeFeatureTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase name for the new tree feature element")
        public String elementName;
        @SchemaDescription("Simple tree shape: oak, acacia, dark oak, jungle bush, mega jungle, or fancy oak. Defaults to oak")
        @Nullable public String treeType;
        @SchemaDescription("Dirt/soil block below the trunk. Use a Blocks.* datalist key, vanilla minecraft: block ID, or custom block element. Defaults to dirt")
        @Nullable public String dirtBlock;
        @SchemaDescription("Trunk block. Use a Blocks.* datalist key, vanilla minecraft: block ID, or custom block element. Defaults to oak log")
        @Nullable public String trunkBlock;
        @SchemaDescription("Foliage block. Use a Blocks.* datalist key, vanilla minecraft: block ID, or custom block element. Defaults to oak leaves")
        @Nullable public String foliageBlock;
        @SchemaDescription("Base trunk height from 1 to 32. Defaults to 4")
        @Nullable public Integer baseHeight;
        @SchemaDescription("First trunk height variation from 0 to 24. Defaults to 2")
        @Nullable public Integer heightVariationA;
        @SchemaDescription("Second trunk height variation from 0 to 24. Defaults to 0")
        @Nullable public Integer heightVariationB;
        @SchemaDescription("Whether the soil block is always forced below the trunk instead of using the modern cannot-replace-below-tree-trunk rule. Defaults to false")
        @Nullable public Boolean forceDirt;
        @SchemaDescription("Whether the tree ignores vines when placing. Defaults to true")
        @Nullable public Boolean ignoreVines;
        @SchemaDescription("Placement attempts per chunk from 1 to 16. Defaults to 1")
        @Nullable public Integer countPerChunk;
        @SchemaDescription("Canonical generation step. Defaults to VEGETAL_DECORATION")
        @Nullable public String generationStep;
        @SchemaDescription("Optional individual vanilla or custom biome references restricting generation. Omit for all biomes supported by the generator")
        @Nullable public List<String> restrictionBiomes;
    }

    public CreateTreeFeatureTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_tree_feature";
    }

    @Override public String getDescription() {
        return "Creates a validated canonical simple tree feature element through MCreator's schema-driven validation and generation pipeline. It validates generator feature support, tree shape, concrete soil/trunk/foliage block references, height and count ranges, generation step, biome restrictions, canonical feature XML, valid tree provider/placer output, surface heightmap placement, biome-attachment output, and generated-output collisions before mutation; failed creation rolls back generated element state.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeTreeFeature.createTreeFeature(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to create tree feature: " + e.getMessage());
        }
    }
}
