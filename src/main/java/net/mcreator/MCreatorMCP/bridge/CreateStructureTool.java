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

public class CreateStructureTool extends MCreatorMcpTool<CreateStructureTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase name for the new structure element")
        public String elementName;
        @SchemaDescription("Lowercase flat structure resource name without extension, using letters, digits, '_', '.' or '-'. Defaults to the snake_case registry name of elementName. Nested paths are rejected because MCreator's canonical structure list scans direct structure-folder children")
        @Nullable public String structure;
        @SchemaDescription("Optional existing .nbt or .mcstructure file to import as the main structure resource. The extension must match the active generator platform")
        @Nullable public String structureFile;
        @SchemaDescription("Allow replacing an existing structure resource file when structureFile is supplied. Defaults to false so existing files are never overwritten implicitly")
        @Nullable public Boolean overwriteStructureFile;
        @SchemaDescription("Biomes where the structure can generate. Use vanilla biome names or minecraft: IDs, custom biome element references, or exactly one biome tag such as #minecraft:is_overworld")
        public List<String> biomes;
        @SchemaDescription("Structure-set spacing from 1 to 4096; must be greater than separation. Defaults to 5")
        @Nullable public Integer spacing;
        @SchemaDescription("Structure-set separation from 0 to 4095; must be smaller than spacing. Defaults to 2")
        @Nullable public Integer separation;
        @SchemaDescription("World generation step such as SURFACE_STRUCTURES")
        @Nullable public String generationStep;
        @SchemaDescription("Heightmap used when useStartHeight is false: WORLD_SURFACE_WG, WORLD_SURFACE, OCEAN_FLOOR_WG, OCEAN_FLOOR, MOTION_BLOCKING, or MOTION_BLOCKING_NO_LEAVES")
        @Nullable public String surfaceDetectionType;
        @SchemaDescription("Use an explicit randomized start-height provider instead of projecting generation to the surface heightmap")
        @Nullable public Boolean useStartHeight;
        @SchemaDescription("Start height provider when useStartHeight is true: UNIFORM, BIASED_TO_BOTTOM, VERY_BIASED_TO_BOTTOM, or TRAPEZOID")
        @Nullable public String startHeightProviderType;
        @SchemaDescription("Minimum start height from -64 to 320; must not exceed startHeightMax when useStartHeight is true")
        @Nullable public Integer startHeightMin;
        @SchemaDescription("Maximum start height from -64 to 320; must not be below startHeightMin when useStartHeight is true")
        @Nullable public Integer startHeightMax;
        @SchemaDescription("Terrain adaptation: none, beard_thin, beard_box, bury, or encapsulate")
        @Nullable public String terrainAdaptation;
        @SchemaDescription("Main structure projection: rigid or terrain_matching")
        @Nullable public String projection;
        @SchemaDescription("Blocks ignored by the main structure processor. Defaults to Blocks.STRUCTURE_BLOCK; pass an empty list to ignore no blocks")
        @Nullable public List<String> ignoredBlocks;
        @SchemaDescription("Jigsaw size from 0 to 20. Defaults to 1")
        @Nullable public Integer size;
        @SchemaDescription("Maximum distance from center from 1 to 128, capped at 116 unless terrainAdaptation is none. Defaults to 64")
        @Nullable public Integer maxDistanceFromCenter;
        @SchemaDescription("Optional additional jigsaw template pools. Pool parts may reference existing workspace structure resources or the main imported structure")
        @Nullable public List<JigsawPoolSpec> jigsawPools;
    }

    public static class JigsawPoolSpec {
        @SchemaDescription("Lowercase flat pool name suffix using letters, digits, '_', '.' or '-'")
        public String poolName;
        @SchemaDescription("Optional fallback pool resource location. empty normalizes to minecraft:empty; an un-namespaced non-empty value is treated as a workspace pool path")
        @Nullable public String fallbackPool;
        @SchemaDescription("Weighted structure parts in this pool")
        public List<JigsawPartSpec> parts;
    }

    public static class JigsawPartSpec {
        @SchemaDescription("Existing workspace structure resource name used by this part")
        public String structure;
        @SchemaDescription("Part weight from 1 to 150. Defaults to 1")
        @Nullable public Integer weight;
        @SchemaDescription("Part projection: rigid or terrain_matching. Defaults to rigid")
        @Nullable public String projection;
        @SchemaDescription("Blocks ignored by this part's processor. Defaults to the main ignoredBlocks value")
        @Nullable public List<String> ignoredBlocks;
    }

    public CreateStructureTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_structure";
    }

    @Override public String getDescription() {
        return "Creates a validated canonical structure element and optionally imports its structure file into MCreator's canonical structure storage. It validates generator support, resource names/files, biome and block references, terrain/start-height/jigsaw ranges, generated-output collisions, and pool definitions before mutation; failed creation rolls back the element and any imported or overwritten structure file.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeStructure.createStructure(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to create structure: " + e.getMessage());
        }
    }
}
