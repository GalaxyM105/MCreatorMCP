package net.mcreator.MCreatorMCP.bridge;

import org.jnbt.CompoundTag;
import org.jnbt.ListTag;
import org.jnbt.NBTInputStream;
import org.jnbt.Tag;
import org.junit.jupiter.api.Test;

import java.io.FileInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TreasureStructureToolsTest {

    @Test
    void createTreasureStructureExposesTypedMutationMetadata() throws Exception {
        CreateTreasureStructureTool tool = new CreateTreasureStructureTool(() -> null);

        assertEquals("mcpext_create_treasure_structure", tool.getName());
        assertTrue(tool.getDescription().contains("treasure structure"));
        assertTrue(tool.getDescription().contains("rollback"));
        assertEquals(Boolean.FALSE, tool.getAnnotations().readOnlyHint());
        assertEquals(Boolean.FALSE, tool.getAnnotations().destructiveHint());
        assertNotNull(CreateTreasureStructureTool.Args.class.getField("treasureName"));
        assertNotNull(CreateTreasureStructureTool.Args.class.getField("lootTableName"));
        assertNotNull(CreateTreasureStructureTool.Args.class.getField("structure"));
        assertNotNull(CreateTreasureStructureTool.Args.class.getField("width"));
        assertNotNull(CreateTreasureStructureTool.Args.class.getField("depth"));
        assertNotNull(CreateTreasureStructureTool.Args.class.getField("height"));
        assertNotNull(CreateTreasureStructureTool.Args.class.getField("floorBlock"));
        assertNotNull(CreateTreasureStructureTool.Args.class.getField("wallBlock"));
        assertNotNull(CreateTreasureStructureTool.Args.class.getField("roofBlock"));
        assertNotNull(CreateTreasureStructureTool.Args.class.getField("lightBlock"));
        assertNotNull(CreateTreasureStructureTool.Args.class.getField("chestFacing"));
        assertNotNull(CreateTreasureStructureTool.Args.class.getField("lootPools"));
        assertNotNull(CreateTreasureStructureTool.Args.class.getField("biomes"));
    }

    @Test
    void treasureNbtEmbedsLootChestWithModernBlockStateKeys() throws Exception {
        Path output = Files.createTempFile("treasure-structure-test", ".nbt");
        try {
            BridgeTreasureStructure.writeTreasureNbt(output, 9, 9, 5, "minecraft:stone_bricks",
                    "minecraft:mossy_stone_bricks", "minecraft:cracked_stone_bricks", "minecraft:glowstone",
                    "east", "testmod:chests/treasure_test");

            try (NBTInputStream input = new NBTInputStream(new FileInputStream(output.toFile()))) {
                Tag rootTag = input.readTag();
                assertTrue(rootTag instanceof CompoundTag);
                Map<?, ?> root = ((CompoundTag) rootTag).getValue();
                assertEquals(5023, ((org.jnbt.IntTag) root.get("DataVersion")).getValue());
                assertEquals(List.of(9, 5, 9), intValues((ListTag) root.get("size")));
                assertEquals(0, ((ListTag) root.get("entities")).getValue().size());

                List<?> palette = ((ListTag) root.get("palette")).getValue();
                CompoundTag chestPalette = null;
                int airPaletteIndex = -1;
                int lightPaletteIndex = -1;
                for (int i = 0; i < palette.size(); i++) {
                    CompoundTag compound = (CompoundTag) palette.get(i);
                    if ("minecraft:chest".equals(compound.getValue().get("id").getValue()))
                        chestPalette = compound;
                    if ("minecraft:air".equals(compound.getValue().get("id").getValue()))
                        airPaletteIndex = i;
                    if ("minecraft:glowstone".equals(compound.getValue().get("id").getValue()))
                        lightPaletteIndex = i;
                }
                assertNotNull(chestPalette);
                assertTrue(airPaletteIndex >= 0);
                assertTrue(lightPaletteIndex >= 0);
                CompoundTag properties = (CompoundTag) chestPalette.getValue().get("properties");
                assertNotNull(properties);
                assertEquals("east", properties.getValue().get("facing").getValue());

                List<?> blocks = ((ListTag) root.get("blocks")).getValue();
                assertEquals(405, blocks.size());
                Map<List<Integer>, Integer> blockStates = new HashMap<>();
                for (Object entry : blocks) {
                    CompoundTag compound = (CompoundTag) entry;
                    blockStates.put(intValues((ListTag) compound.getValue().get("pos")),
                            ((org.jnbt.IntTag) compound.getValue().get("state")).getValue());
                }
                List<List<Integer>> lightPositions = List.of(List.of(0, 3, 1), List.of(8, 3, 1),
                        List.of(0, 3, 7), List.of(8, 3, 7));
                for (List<Integer> lightPosition : lightPositions) {
                    assertEquals(lightPaletteIndex, blockStates.get(lightPosition));
                    List<Integer> supportPosition = List.of(lightPosition.get(0), lightPosition.get(1) - 1,
                            lightPosition.get(2));
                    assertTrue(blockStates.containsKey(supportPosition)
                            && blockStates.get(supportPosition) != airPaletteIndex);
                }
                CompoundTag chestBlock = null;
                for (Object entry : blocks) {
                    CompoundTag compound = (CompoundTag) entry;
                    if (compound.getValue().get("nbt") instanceof CompoundTag)
                        chestBlock = compound;
                }
                assertNotNull(chestBlock);
                assertEquals(List.of(4, 1, 4), intValues((ListTag) chestBlock.getValue().get("pos")));
                int doorwayBlocks = 0;
                for (Object entry : blocks) {
                    CompoundTag compound = (CompoundTag) entry;
                    List<Integer> pos = intValues((ListTag) compound.getValue().get("pos"));
                    int state = ((org.jnbt.IntTag) compound.getValue().get("state")).getValue();
                    if (pos.get(0) == 4 && (pos.get(1) == 1 || pos.get(1) == 2) && pos.get(2) == 0
                            && state == airPaletteIndex)
                        doorwayBlocks++;
                }
                assertEquals(2, doorwayBlocks);
                CompoundTag chestNbt = (CompoundTag) chestBlock.getValue().get("nbt");
                assertEquals("minecraft:chest", chestNbt.getValue().get("id").getValue());
                assertEquals("testmod:chests/treasure_test", chestNbt.getValue().get("LootTable").getValue());
            }
        } finally {
            Files.deleteIfExists(output);
        }
    }

    @Test
    void treasureNbtUsesLegacyBlockStateKeysForMinecraft1211() throws Exception {
        Path output = Files.createTempFile("treasure-structure-legacy-test", ".nbt");
        try {
            BridgeTreasureStructure.writeTreasureNbt(output, 7, 7, 4, "minecraft:stone_bricks",
                    "minecraft:mossy_stone_bricks", "minecraft:cracked_stone_bricks", "minecraft:glowstone",
                    "south", "testmod:chests/legacy_treasure", 3955);

            try (NBTInputStream input = new NBTInputStream(new FileInputStream(output.toFile()))) {
                Map<?, ?> root = ((CompoundTag) input.readTag()).getValue();
                List<?> palette = ((ListTag) root.get("palette")).getValue();
                CompoundTag chestPalette = null;
                for (Object entry : palette) {
                    CompoundTag compound = (CompoundTag) entry;
                    if ("minecraft:chest".equals(compound.getValue().get("Name").getValue()))
                        chestPalette = compound;
                }
                assertNotNull(chestPalette);
                assertTrue(!chestPalette.getValue().containsKey("id"));
                CompoundTag properties = (CompoundTag) chestPalette.getValue().get("Properties");
                assertNotNull(properties);
                assertEquals("south", properties.getValue().get("facing").getValue());
            }
        } finally {
            Files.deleteIfExists(output);
        }
    }

    private static List<Integer> intValues(ListTag tag) {
        return tag.getValue().stream().map(value -> (Integer) value.getValue()).toList();
    }
}
