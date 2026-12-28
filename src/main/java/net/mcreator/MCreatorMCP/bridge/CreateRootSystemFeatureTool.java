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

public class CreateRootSystemFeatureTool extends MCreatorMcpTool<CreateRootSystemFeatureTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase name for the new root-system feature element")
        public String elementName;
        @SchemaDescription("Nested tree shape: oak, acacia, dark oak, jungle bush, mega jungle, or fancy oak. Defaults to oak")
        @Nullable public String treeType;
        @SchemaDescription("Tree trunk block. Use a Blocks.* datalist key, vanilla minecraft: block ID, or supported custom block element. Defaults to oak_log")
        @Nullable public String trunkBlock;
        @SchemaDescription("Tree foliage block. Use a Blocks.* datalist key, vanilla minecraft: block ID, or supported custom block element. Defaults to oak_leaves")
        @Nullable public String foliageBlock;
        @SchemaDescription("Root column block placed below ground. Use a Blocks.* datalist key, vanilla minecraft: block ID, or supported custom block element. Defaults to rooted_dirt")
        @Nullable public String rootBlock;
        @SchemaDescription("Hanging root block placed beneath the root formation. Use a Blocks.* datalist key, vanilla minecraft: block ID, or supported custom block element. Defaults to hanging_roots")
        @Nullable public String hangingRootBlock;
        @SchemaDescription("Root formation radius from 1 to 64. Defaults to 3")
        @Nullable public Integer rootRadius;
        @SchemaDescription("Maximum root column height from 1 to 4096. Defaults to 100")
        @Nullable public Integer rootColumnMaxHeight;
        @SchemaDescription("Root placement attempts from 1 to 256. Defaults to 20")
        @Nullable public Integer rootPlacementAttempts;
        @SchemaDescription("Hanging root radius from 1 to 64. Defaults to 3")
        @Nullable public Integer hangingRootRadius;
        @SchemaDescription("Hanging roots vertical span from 1 to 16. Defaults to 2")
        @Nullable public Integer hangingRootsVerticalSpan;
        @SchemaDescription("Hanging root placement attempts from 1 to 256. Defaults to 20")
        @Nullable public Integer hangingRootPlacementAttempts;
        @SchemaDescription("Required vertical space for the tree from 1 to 64. Defaults to 3")
        @Nullable public Integer requiredVerticalSpaceForTree;
        @SchemaDescription("Allowed vertical water for the tree from 1 to 64. Defaults to 2")
        @Nullable public Integer allowedVerticalWaterForTree;
        @SchemaDescription("Placement count per chunk from 1 to 16. Defaults to 1")
        @Nullable public Integer countPerChunk;
        @SchemaDescription("Canonical generation step. Defaults to VEGETAL_DECORATION")
        @Nullable public String generationStep;
        @SchemaDescription("Optional individual vanilla or custom biome references restricting generation. Omit for all biomes supported by the generator")
        @Nullable public List<String> restrictionBiomes;
    }

    public CreateRootSystemFeatureTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_root_system_feature";
    }

    @Override public String getDescription() {
        return "Creates a validated canonical root-system feature element through MCreator's schema-driven validation and generation pipeline. It validates generator feature support, concrete trunk/foliage/root/hanging-root block references, root radius/column-height/placement-attempt ranges capped by the vanilla codec, generation step, biome restrictions, canonical feature XML, generated root-system configured-feature output with exact block registry identities and an inline simple-tree nested placed feature, count/square/height-range/environment-scan/offset placement matching vanilla rooted azalea trees, biome-attachment output, and generated-output collisions before mutation; failed creation rolls back generated element state.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeRootSystemFeature.createRootSystemFeature(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to create root-system feature: " + e.getMessage());
        }
    }
}
