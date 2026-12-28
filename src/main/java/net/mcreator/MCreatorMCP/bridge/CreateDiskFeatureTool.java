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

public class CreateDiskFeatureTool extends MCreatorMcpTool<CreateDiskFeatureTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase name for the new disk feature element")
        public String elementName;
        @SchemaDescription("Disk material block forming the patch. Use a Blocks.* datalist key, vanilla minecraft: block ID, or supported custom block element. Defaults to clay")
        @Nullable public String diskBlock;
        @SchemaDescription("Target blocks the disk replaces, as Blocks.* datalist keys, vanilla minecraft: block IDs, or supported custom block elements. Defaults to dirt")
        @Nullable public List<String> targetBlocks;
        @SchemaDescription("Optional underside block used where the disk hangs over air below, matching the vanilla sand-disk sandstone underside rule. Omit for a uniform disk")
        @Nullable public String undersideBlock;
        @SchemaDescription("Minimum disk radius from 0 to 8. Defaults to 2")
        @Nullable public Integer radiusMin;
        @SchemaDescription("Maximum disk radius from 0 to 8, not smaller than radiusMin. Defaults to 3")
        @Nullable public Integer radiusMax;
        @SchemaDescription("Disk half height from 0 to 4 controlling vertical thickness. Defaults to 1")
        @Nullable public Integer halfHeight;
        @SchemaDescription("Placement count per chunk from 1 to 16. Defaults to 1")
        @Nullable public Integer countPerChunk;
        @SchemaDescription("Canonical generation step. Defaults to UNDERGROUND_DECORATION")
        @Nullable public String generationStep;
        @SchemaDescription("Optional individual vanilla or custom biome references restricting generation. Omit for all biomes supported by the generator")
        @Nullable public List<String> restrictionBiomes;
    }

    public CreateDiskFeatureTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_disk_feature";
    }

    @Override public String getDescription() {
        return "Creates a validated canonical disk feature element through MCreator's schema-driven validation and generation pipeline. It validates generator feature support, concrete disk/target/underside block references, uniform radius and half-height ranges, generation step, biome restrictions, canonical disk feature XML, generated disk configured-feature output with exact block registry identities including the sandstone-style underside rule, count/square/surface-heightmap placement, biome-attachment output, and generated-output collisions before mutation; failed creation rolls back generated element state.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeDiskFeature.createDiskFeature(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to create disk feature: " + e.getMessage());
        }
    }
}
