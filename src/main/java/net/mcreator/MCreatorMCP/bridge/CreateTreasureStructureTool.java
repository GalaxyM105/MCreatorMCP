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

public class CreateTreasureStructureTool extends MCreatorMcpTool<CreateTreasureStructureTool.Args> {

    public static class Args {
        @SchemaDescription("CamelCase treasure structure element name; the default loot-table element name is <treasureName>Loot")
        public String treasureName;
        @SchemaDescription("Optional CamelCase chest loot-table element name; defaults to <treasureName>Loot")
        @Nullable public String lootTableName;
        @SchemaDescription("Lowercase flat structure resource name without extension, using letters, digits, '_', '.' or '-'. Defaults to the snake_case registry name of treasureName")
        @Nullable public String structure;
        @SchemaDescription("Structure width in blocks from 5 through 31; defaults to 9")
        @Nullable public Integer width;
        @SchemaDescription("Structure depth in blocks from 5 through 31; defaults to 9")
        @Nullable public Integer depth;
        @SchemaDescription("Structure height in blocks from 4 through 12, including floor and roof; defaults to 5")
        @Nullable public Integer height;
        @SchemaDescription("Concrete floor block; defaults to minecraft:stone_bricks")
        @Nullable public String floorBlock;
        @SchemaDescription("Concrete perimeter wall block; defaults to minecraft:mossy_stone_bricks")
        @Nullable public String wallBlock;
        @SchemaDescription("Concrete roof block; defaults to minecraft:cracked_stone_bricks")
        @Nullable public String roofBlock;
        @SchemaDescription("Concrete interior light block; defaults to minecraft:glowstone")
        @Nullable public String lightBlock;
        @SchemaDescription("Chest facing direction: north, east, south, or west; defaults to north")
        @Nullable public String chestFacing;
        @SchemaDescription("Loot pools for the generated chest loot table. At least one pool is required and each pool needs at least one entry")
        public List<CreateLootTableTool.PoolSpec> lootPools;
        @SchemaDescription("Biome references or biome tags where the treasure structure generates; defaults to #minecraft:is_overworld")
        @Nullable public List<String> biomes;
        @SchemaDescription("Structure-set spacing from 1 to 4096; defaults to 24")
        @Nullable public Integer spacing;
        @SchemaDescription("Structure-set separation from 0 to 4095, smaller than spacing; defaults to 8")
        @Nullable public Integer separation;
        @SchemaDescription("World generation step such as SURFACE_STRUCTURES")
        @Nullable public String generationStep;
        @SchemaDescription("Heightmap used for surface projection: WORLD_SURFACE_WG, WORLD_SURFACE, OCEAN_FLOOR_WG, OCEAN_FLOOR, MOTION_BLOCKING, or MOTION_BLOCKING_NO_LEAVES")
        @Nullable public String surfaceDetectionType;
        @SchemaDescription("Terrain adaptation: none, beard_thin, beard_box, bury, or encapsulate")
        @Nullable public String terrainAdaptation;
        @SchemaDescription("Main structure projection: rigid or terrain_matching")
        @Nullable public String projection;
        @SchemaDescription("Maximum jigsaw distance from center from 1 to 128, capped at 116 unless terrainAdaptation is none")
        @Nullable public Integer maxDistanceFromCenter;
    }

    public CreateTreasureStructureTool(Supplier<MCreator> currentMCreator) {
        super(currentMCreator, Args.class);
    }

    @Override public String getName() {
        return "mcpext_create_treasure_structure";
    }

    @Override public String getDescription() {
        return "Creates an atomic treasure structure through MCreator's canonical schema-driven pipelines: a chest loot-table element plus a generated modern structure NBT containing a chest whose block entity references that loot table. It validates names, generator support, dimensions, blocks, chest orientation, loot pools, generation settings, and resource/generated-output collisions before mutation, then uses atomic rollback of created elements if any step fails.";
    }

    @Override protected Boolean getReadOnlyHint() {
        return false;
    }

    @Override protected Boolean getDestructiveHint() {
        return false;
    }

    @Override protected CompletableFuture<ToolResult> call(MCreator mcreator, Args input) {
        try {
            Map<String, Object> result = BridgeTreasureStructure.createTreasureStructure(mcreator, input);
            return completedObject(result);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return completedError(e.getMessage());
        } catch (Exception e) {
            return completedError("Failed to create treasure structure: " + e.getMessage());
        }
    }
}
