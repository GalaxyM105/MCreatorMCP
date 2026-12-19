package net.mcreator.MCreatorMCP.bridge;

import org.jnbt.CompoundTag;
import org.jnbt.ListTag;
import org.jnbt.NBTInputStream;
import org.jnbt.Tag;
import org.junit.jupiter.api.Test;

import java.io.FileInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BossArenaToolsTest {

    @Test
    void createBossArenaExposesTypedMutationMetadata() throws Exception {
        CreateBossArenaTool tool = new CreateBossArenaTool(() -> null);

        assertEquals("mcpext_create_boss_arena", tool.getName());
        assertTrue(tool.getDescription().contains("boss arena"));
        assertTrue(tool.getDescription().contains("rollback"));
        assertEquals(Boolean.FALSE, tool.getAnnotations().readOnlyHint());
        assertEquals(Boolean.FALSE, tool.getAnnotations().destructiveHint());
        assertNotNull(CreateBossArenaTool.Args.class.getField("arenaName"));
        assertNotNull(CreateBossArenaTool.Args.class.getField("texture"));
        assertNotNull(CreateBossArenaTool.Args.class.getField("bossName"));
        assertNotNull(CreateBossArenaTool.Args.class.getField("arenaSize"));
        assertNotNull(CreateBossArenaTool.Args.class.getField("floorBlock"));
        assertNotNull(CreateBossArenaTool.Args.class.getField("wallBlock"));
        assertNotNull(CreateBossArenaTool.Args.class.getField("pillarBlock"));
        assertNotNull(CreateBossArenaTool.Args.class.getField("lightBlock"));
        assertNotNull(CreateBossArenaTool.Args.class.getField("includeBossInStructure"));
        assertNotNull(CreateBossArenaTool.Args.class.getField("biomes"));
        assertNotNull(CreateBossArenaTool.Args.class.getField("projectileHitCommand"));
    }

    @Test
    void arenaNbtUsesModernStructureListsAndEmbedsBoss() throws Exception {
        Path output = Files.createTempFile("boss-arena-test", ".nbt");
        try {
            BridgeBossArena.writeArenaNbt(output, 9, "minecraft:blackstone", "minecraft:obsidian",
                    "minecraft:crying_obsidian", "minecraft:glowstone", "testmod:arena_boss");

            try (NBTInputStream input = new NBTInputStream(new FileInputStream(output.toFile()))) {
                Tag rootTag = input.readTag();
                assertTrue(rootTag instanceof CompoundTag);
                Map<?, ?> root = ((CompoundTag) rootTag).getValue();
                assertEquals(5023, ((org.jnbt.IntTag) root.get("DataVersion")).getValue());
                assertEquals(List.of(9, 5, 9), intValues((ListTag) root.get("size")));

                List<?> palette = ((ListTag) root.get("palette")).getValue();
                assertEquals(4, palette.size());
                assertEquals("minecraft:blackstone", ((CompoundTag) palette.get(0)).getValue().get("id").getValue());

                List<?> blocks = ((ListTag) root.get("blocks")).getValue();
                assertEquals(153, blocks.size());

                List<?> entities = ((ListTag) root.get("entities")).getValue();
                assertEquals(1, entities.size());
                CompoundTag entity = (CompoundTag) entities.get(0);
                assertEquals(List.of(4.5, 1.0, 4.5), doubleValues((ListTag) entity.getValue().get("pos")));
                assertEquals(List.of(4, 1, 4), intValues((ListTag) entity.getValue().get("blockPos")));
                CompoundTag nbt = (CompoundTag) entity.getValue().get("nbt");
                assertEquals("testmod:arena_boss", nbt.getValue().get("id").getValue());
                assertEquals((byte) 1, nbt.getValue().get("PersistenceRequired").getValue());
            }
        } finally {
            Files.deleteIfExists(output);
        }
    }

    @Test
    void arenaNbtUsesLegacyBlockStateKeyForMinecraft1211() throws Exception {
        Path output = Files.createTempFile("boss-arena-legacy-test", ".nbt");
        try {
            BridgeBossArena.writeArenaNbt(output, 9, "minecraft:blackstone", "minecraft:obsidian",
                    "minecraft:crying_obsidian", "minecraft:glowstone", null, 3955);

            try (NBTInputStream input = new NBTInputStream(new FileInputStream(output.toFile()))) {
                Map<?, ?> root = ((CompoundTag) input.readTag()).getValue();
                List<?> palette = ((ListTag) root.get("palette")).getValue();
                Map<?, ?> firstPaletteEntry = ((CompoundTag) palette.get(0)).getValue();
                assertEquals("minecraft:blackstone", ((org.jnbt.StringTag) firstPaletteEntry.get("Name")).getValue());
                assertTrue(!firstPaletteEntry.containsKey("id"));
            }
        } finally {
            Files.deleteIfExists(output);
        }
    }

    private static List<Integer> intValues(ListTag tag) {
        return tag.getValue().stream().map(value -> (Integer) value.getValue()).toList();
    }

    private static List<Double> doubleValues(ListTag tag) {
        return tag.getValue().stream().map(value -> (Double) value.getValue()).toList();
    }
}
