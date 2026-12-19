package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.element.ModElementType;
import net.mcreator.generator.mapping.NameMapper;
import net.mcreator.minecraft.ElementUtil;
import net.mcreator.minecraft.MCItem;
import net.mcreator.minecraft.RegistryNameFixer;
import net.mcreator.ui.MCreator;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.elements.ModElement;

import javax.annotation.Nullable;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.GZIPOutputStream;

/**
 * Atomic orchestration of a generated boss arena structure and canonical boss encounter.
 */
final class BridgeBossArena {

    private static final int MIN_ARENA_SIZE = 9;
    private static final int MAX_ARENA_SIZE = 41;
    private static final int DEFAULT_ARENA_SIZE = 21;
    private static final int ARENA_HEIGHT = 5;
    private static final int STRUCTURE_DATA_VERSION_26_3 = 5023;
    private static final int STRUCTURE_DATA_VERSION_1_21_1 = 3955;

    private BridgeBossArena() {
    }

    static Map<String, Object> createBossArena(MCreator mcreator, CreateBossArenaTool.Args input) throws Exception {
        if (input == null)
            throw new IllegalArgumentException("Input must not be null");
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.STRUCTURE))
            throw new IllegalArgumentException("Boss arenas require a generator that supports structure elements");
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.LIVINGENTITY))
            throw new IllegalArgumentException("Boss arenas require a generator that supports living entity elements");
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.PROJECTILE))
            throw new IllegalArgumentException("Boss arenas require a generator that supports projectile elements");
        if (workspace.getFolderManager().getStructuresDir() == null)
            throw new IllegalArgumentException("The active generator does not support workspace structure resources");
        String structureExtension = workspace.getGeneratorConfiguration().getStructureExtension();
        if (!"nbt".equalsIgnoreCase(structureExtension))
            throw new IllegalArgumentException("Boss arenas require a generator whose structure resources use modern Java .nbt structure files");

        String arenaElementName = BridgeBossEncounter.prepareUniqueElement(mcreator, input.arenaName,
                ModElementType.STRUCTURE, "arenaName");
        String bossInputName = input.bossName == null || input.bossName.isBlank()
                ? arenaElementName + "Boss" : input.bossName;
        String bossElementName = BridgeBossEncounter.prepareUniqueElement(mcreator, bossInputName,
                ModElementType.LIVINGENTITY, "bossName");
        String projectileInputName = input.projectileName == null || input.projectileName.isBlank()
                ? bossElementName + "Bolt" : input.projectileName;
        String projectileElementName = BridgeBossEncounter.prepareUniqueElement(mcreator, projectileInputName,
                ModElementType.PROJECTILE, "projectileName");

        boolean hitProcedure = input.projectileHitCommand != null && !input.projectileHitCommand.isEmpty();
        boolean arrivalProcedure = input.arrivalCommand == null || !input.arrivalCommand.isEmpty();
        boolean auraProcedure = input.auraCommand == null || !input.auraCommand.isEmpty();
        String hitProcedureName = hitProcedure ? BridgeBossEncounter.prepareUniqueElement(mcreator,
                bossElementName + "HitProcedure", ModElementType.PROCEDURE, "projectileHitCommand") : null;
        String arrivalProcedureName = arrivalProcedure ? BridgeBossEncounter.prepareUniqueElement(mcreator,
                bossElementName + "ArrivalProcedure", ModElementType.PROCEDURE, "arrivalCommand") : null;
        String auraProcedureName = auraProcedure ? BridgeBossEncounter.prepareUniqueElement(mcreator,
                bossElementName + "AuraProcedure", ModElementType.PROCEDURE, "auraCommand") : null;
        BridgeBossEncounter.validateDistinctNames(arenaElementName, bossElementName, projectileElementName,
                hitProcedureName, arrivalProcedureName, auraProcedureName);

        int arenaSize = validateArenaSize(input.arenaSize);
        String floorBlock = arenaBlockId(workspace, input.floorBlock, "minecraft:blackstone", "floorBlock");
        String wallBlock = arenaBlockId(workspace, input.wallBlock, "minecraft:obsidian", "wallBlock");
        String pillarBlock = arenaBlockId(workspace, input.pillarBlock, "minecraft:crying_obsidian", "pillarBlock");
        String lightBlock = arenaBlockId(workspace, input.lightBlock, "minecraft:glowstone", "lightBlock");
        boolean includeBoss = input.includeBossInStructure == null || input.includeBossInStructure;

        String structureResourceName = RegistryNameFixer.fromCamelCase(arenaElementName);
        Path targetStructureFile = workspace.getFolderManager().getStructuresDir().toPath()
                .resolve(structureResourceName + "." + structureExtension);
        if (Files.exists(targetStructureFile))
            throw new IllegalArgumentException("Workspace structure resource file already exists: "
                    + targetStructureFile.getFileName() + "; choose a different arenaName");

        ModElement bossTypeElement = new ModElement(workspace, bossElementName, ModElementType.LIVINGENTITY);
        String bossEntityId = workspace.getWorkspaceSettings().getModID() + ":" + bossTypeElement.getRegistryName();

        Path temporaryStructureFile = Files.createTempFile("mcpext-boss-arena-", "." + structureExtension);
        try {
            ArenaNbtSummary nbtSummary = writeArenaNbt(temporaryStructureFile, arenaSize, floorBlock, wallBlock,
                    pillarBlock, lightBlock, includeBoss ? bossEntityId : null, structureDataVersion(workspace));

            List<BridgeElementCreation.CreatedElement> createdElements = new ArrayList<>();
            Map<String, Object> encounterResult;
            Map<String, Object> structureResult;
            try {
                CreateBossEncounterTool.Args bossArgs = new CreateBossEncounterTool.Args();
                bossArgs.encounterName = bossElementName;
                bossArgs.texture = input.texture;
                bossArgs.model = input.model;
                bossArgs.projectileName = projectileElementName;
                bossArgs.projectileItem = input.projectileItem;
                bossArgs.projectileShowParticles = input.projectileShowParticles;
                bossArgs.projectileIgniteFire = input.projectileIgniteFire;
                bossArgs.projectileDisableGravity = input.projectileDisableGravity;
                bossArgs.projectilePower = input.projectilePower;
                bossArgs.projectileDamage = input.projectileDamage;
                bossArgs.projectileKnockback = input.projectileKnockback;
                bossArgs.aiBase = input.aiBase;
                bossArgs.mobCreatureType = input.mobCreatureType;
                bossArgs.health = input.health;
                bossArgs.attackStrength = input.attackStrength;
                bossArgs.attackKnockback = input.attackKnockback;
                bossArgs.movementSpeed = input.movementSpeed;
                bossArgs.followRange = input.followRange;
                bossArgs.bossBarColor = input.bossBarColor;
                bossArgs.bossBarType = input.bossBarType;
                bossArgs.knockbackResistance = input.knockbackResistance;
                bossArgs.armorBaseValue = input.armorBaseValue;
                bossArgs.trackingRange = input.trackingRange;
                bossArgs.xpAmount = input.xpAmount;
                bossArgs.rangedAttackInterval = input.rangedAttackInterval;
                bossArgs.rangedAttackRadius = input.rangedAttackRadius;
                bossArgs.projectileHitCommand = input.projectileHitCommand;
                bossArgs.arrivalCommand = input.arrivalCommand;
                bossArgs.auraCommand = input.auraCommand;
                encounterResult = BridgeBossEncounter.createBossEncounter(mcreator, bossArgs, createdElements);

                CreateStructureTool.Args structureArgs = new CreateStructureTool.Args();
                structureArgs.elementName = arenaElementName;
                structureArgs.structure = structureResourceName;
                structureArgs.structureFile = temporaryStructureFile.toString();
                structureArgs.overwriteStructureFile = false;
                structureArgs.biomes = input.biomes == null ? List.of("#minecraft:is_overworld") : input.biomes;
                structureArgs.spacing = input.spacing == null ? 32 : input.spacing;
                structureArgs.separation = input.separation == null ? 12 : input.separation;
                structureArgs.generationStep = input.generationStep;
                structureArgs.surfaceDetectionType = input.surfaceDetectionType;
                structureArgs.terrainAdaptation = input.terrainAdaptation;
                structureArgs.projection = input.projection;
                structureArgs.maxDistanceFromCenter = input.maxDistanceFromCenter;
                structureArgs.size = 1;
                structureResult = BridgeStructure.createStructure(mcreator, structureArgs, createdElements);
            } catch (Exception e) {
                int rolledBack = BridgeBossEncounter.rollbackCreatedElements(mcreator, createdElements, e);
                throw new IllegalStateException("Boss arena creation failed; rolled back " + rolledBack
                        + " created element(s): " + e.getMessage(), e);
            }

            ModElement arenaElement = workspace.getModElementByName(arenaElementName);
            ModElement bossElement = workspace.getModElementByName(bossElementName);
            String modid = workspace.getWorkspaceSettings().getModID();
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("created", true);
            result.put("atomicRollback", true);
            result.put("arenaElementName", arenaElementName);
            result.put("arenaRegistryName", arenaElement == null ? null : arenaElement.getRegistryName());
            result.put("arenaPlaceCommand", arenaElement == null ? null
                    : "place structure " + modid + ":" + arenaElement.getRegistryName() + " ~ ~ ~");
            result.put("templatePlaceCommand", "place template " + modid + ":" + structureResourceName + " ~ ~ ~");
            result.put("bossElementName", bossElementName);
            result.put("bossRegistryName", bossElement == null ? null : bossElement.getRegistryName());
            result.put("bossSummonCommand", bossElement == null ? null
                    : "summon " + modid + ":" + bossElement.getRegistryName() + " ~ ~ ~");
            result.put("bossEmbeddedInStructure", includeBoss);
            result.put("bossEntityId", includeBoss ? bossEntityId : null);
            result.put("arenaSize", arenaSize);
            result.put("arenaHeight", ARENA_HEIGHT);
            result.put("arenaBlockCount", nbtSummary.blockCount());
            result.put("arenaEntityCount", nbtSummary.entityCount());
            result.put("arenaBlocks", Map.of(
                    "floor", floorBlock,
                    "wall", wallBlock,
                    "pillar", pillarBlock,
                    "light", lightBlock));
            result.put("encounter", encounterResult);
            result.put("structure", structureResult);
            return result;
        } finally {
            Files.deleteIfExists(temporaryStructureFile);
        }
    }

    private static int validateArenaSize(@Nullable Integer input) {
        int size = input == null ? DEFAULT_ARENA_SIZE : input;
        if (size < MIN_ARENA_SIZE || size > MAX_ARENA_SIZE)
            throw new IllegalArgumentException("arenaSize must be between " + MIN_ARENA_SIZE + " and " + MAX_ARENA_SIZE);
        if (size % 2 == 0)
            throw new IllegalArgumentException("arenaSize must be odd so the boss can be centered in the arena");
        return size;
    }

    private static String arenaBlockId(Workspace workspace, @Nullable String input, String defaultValue, String field) {
        String normalized = BridgeGuiCreation.normalizeItemBlockReference(workspace,
                input == null || input.isBlank() ? defaultValue : input, field, true);
        if (normalized.isEmpty() || normalized.startsWith("TAG:"))
            throw new IllegalArgumentException(field + " must be a concrete block, not air or a tag");

        NameMapper mapper = new NameMapper(workspace, "blocksitems");
        String itemMappedId = normalized.startsWith("Items.") ? mapper.getMapping(normalized, 1) : null;
        if (itemMappedId != null && ("air".equalsIgnoreCase(itemMappedId) || "minecraft:air".equalsIgnoreCase(itemMappedId)))
            itemMappedId = null;
        String blockKey = null;
        for (MCItem block : ElementUtil.loadBlocks(workspace)) {
            if (normalized.equals(block.getName())) {
                blockKey = block.getName();
                break;
            }
            if (itemMappedId != null) {
                String blockMappedId = mapper.getMapping(block.getName(), 1);
                if (itemMappedId.equalsIgnoreCase(blockMappedId)) {
                    blockKey = block.getName();
                    break;
                }
            }
        }
        if (blockKey == null)
            throw new IllegalArgumentException(field + " must be a block with a placeable default state: "
                    + (input == null ? defaultValue : input));

        if (blockKey.startsWith("CUSTOM:")) {
            String elementName = blockKey.substring("CUSTOM:".length());
            ModElement element = workspace.getModElementByName(elementName);
            if (element == null)
                throw new IllegalArgumentException(field + " references missing custom block element: " + elementName);
            return workspace.getWorkspaceSettings().getModID() + ":" + element.getRegistryName();
        }

        String mapped = mapper.getMapping(blockKey, 1);
        if (mapped == null || mapped.isBlank() || mapped.startsWith("#") || "air".equalsIgnoreCase(mapped)
                || "minecraft:air".equalsIgnoreCase(mapped))
            throw new IllegalArgumentException(field + " has no generated block mapping in the active generator: " + blockKey);
        return mapped.contains(":") ? mapped.toLowerCase(Locale.ROOT) : "minecraft:" + mapped.toLowerCase(Locale.ROOT);
    }

    static ArenaNbtSummary writeArenaNbt(Path target, int size, String floorBlock, String wallBlock,
            String pillarBlock, String lightBlock, @Nullable String bossEntityId) throws IOException {
        return writeArenaNbt(target, size, floorBlock, wallBlock, pillarBlock, lightBlock, bossEntityId,
                STRUCTURE_DATA_VERSION_26_3);
    }

    static ArenaNbtSummary writeArenaNbt(Path target, int size, String floorBlock, String wallBlock,
            String pillarBlock, String lightBlock, @Nullable String bossEntityId, int dataVersion) throws IOException {
        LinkedHashSet<String> paletteOrder = new LinkedHashSet<>(List.of(floorBlock, wallBlock, pillarBlock, lightBlock));
        List<String> palette = new ArrayList<>(paletteOrder);
        Map<String, Integer> paletteIndexes = new LinkedHashMap<>();
        for (int i = 0; i < palette.size(); i++)
            paletteIndexes.put(palette.get(i), i);

        Map<BlockPosition, Integer> blocks = new LinkedHashMap<>();
        for (int x = 0; x < size; x++) {
            for (int z = 0; z < size; z++)
                blocks.put(new BlockPosition(x, 0, z), paletteIndexes.get(floorBlock));
        }
        for (int y = 1; y <= 2; y++) {
            for (int x = 0; x < size; x++) {
                blocks.put(new BlockPosition(x, y, 0), paletteIndexes.get(wallBlock));
                blocks.put(new BlockPosition(x, y, size - 1), paletteIndexes.get(wallBlock));
            }
            for (int z = 1; z < size - 1; z++) {
                blocks.put(new BlockPosition(0, y, z), paletteIndexes.get(wallBlock));
                blocks.put(new BlockPosition(size - 1, y, z), paletteIndexes.get(wallBlock));
            }
        }
        for (int y = 1; y <= 4; y++) {
            blocks.put(new BlockPosition(0, y, 0), paletteIndexes.get(pillarBlock));
            blocks.put(new BlockPosition(0, y, size - 1), paletteIndexes.get(pillarBlock));
            blocks.put(new BlockPosition(size - 1, y, 0), paletteIndexes.get(pillarBlock));
            blocks.put(new BlockPosition(size - 1, y, size - 1), paletteIndexes.get(pillarBlock));
        }
        int center = size / 2;
        blocks.put(new BlockPosition(center, 2, 0), paletteIndexes.get(lightBlock));
        blocks.put(new BlockPosition(center, 2, size - 1), paletteIndexes.get(lightBlock));
        blocks.put(new BlockPosition(0, 2, center), paletteIndexes.get(lightBlock));
        blocks.put(new BlockPosition(size - 1, 2, center), paletteIndexes.get(lightBlock));

        try (DataOutputStream output = new DataOutputStream(new GZIPOutputStream(Files.newOutputStream(target)))) {
            writeHeader(output, 10, "");
            writeIntListField(output, "size", size, ARENA_HEIGHT, size);
            writeEntitiesField(output, center, bossEntityId);
            writeBlocksField(output, blocks);
            writePaletteField(output, palette, dataVersion == STRUCTURE_DATA_VERSION_1_21_1);
            writeIntField(output, "DataVersion", dataVersion);
            output.writeByte(0);
        }
        if (!Files.isRegularFile(target) || Files.size(target) == 0)
            throw new IOException("Generated arena structure NBT is missing or empty: " + target);
        return new ArenaNbtSummary(blocks.size(), bossEntityId == null ? 0 : 1);
    }

    private static int structureDataVersion(Workspace workspace) {
        String minecraftVersion = workspace.getGeneratorConfiguration().getGeneratorMinecraftVersion();
        if ("1.21.1".equals(minecraftVersion))
            return STRUCTURE_DATA_VERSION_1_21_1;
        return STRUCTURE_DATA_VERSION_26_3;
    }

    private static void writeEntitiesField(DataOutputStream output, int center, @Nullable String bossEntityId)
            throws IOException {
        writeHeader(output, 9, "entities");
        output.writeByte(bossEntityId == null ? 0 : 10);
        output.writeInt(bossEntityId == null ? 0 : 1);
        if (bossEntityId == null)
            return;
        writeDoubleListField(output, "pos", center + 0.5, 1.0, center + 0.5);
        writeIntListField(output, "blockPos", center, 1, center);
        writeHeader(output, 10, "nbt");
        writeStringField(output, "id", bossEntityId);
        writeByteField(output, "PersistenceRequired", (byte) 1);
        output.writeByte(0);
        output.writeByte(0);
    }

    private static void writeBlocksField(DataOutputStream output, Map<BlockPosition, Integer> blocks) throws IOException {
        writeHeader(output, 9, "blocks");
        output.writeByte(10);
        output.writeInt(blocks.size());
        for (Map.Entry<BlockPosition, Integer> block : blocks.entrySet()) {
            BlockPosition pos = block.getKey();
            writeIntListField(output, "pos", pos.x(), pos.y(), pos.z());
            writeIntField(output, "state", block.getValue());
            output.writeByte(0);
        }
    }

    private static void writePaletteField(DataOutputStream output, List<String> palette, boolean legacyBlockStateKeys)
            throws IOException {
        writeHeader(output, 9, "palette");
        output.writeByte(10);
        output.writeInt(palette.size());
        for (String blockId : palette) {
            writeStringField(output, legacyBlockStateKeys ? "Name" : "id", blockId);
            output.writeByte(0);
        }
    }

    private static void writeHeader(DataOutputStream output, int type, String name) throws IOException {
        output.writeByte(type);
        output.writeUTF(name);
    }

    private static void writeStringField(DataOutputStream output, String name, String value) throws IOException {
        writeHeader(output, 8, name);
        output.writeUTF(value);
    }

    private static void writeByteField(DataOutputStream output, String name, byte value) throws IOException {
        writeHeader(output, 1, name);
        output.writeByte(value);
    }

    private static void writeIntField(DataOutputStream output, String name, int value) throws IOException {
        writeHeader(output, 3, name);
        output.writeInt(value);
    }

    private static void writeIntListField(DataOutputStream output, String name, int... values) throws IOException {
        writeHeader(output, 9, name);
        output.writeByte(3);
        output.writeInt(values.length);
        for (int value : values)
            output.writeInt(value);
    }

    private static void writeDoubleListField(DataOutputStream output, String name, double... values) throws IOException {
        writeHeader(output, 9, name);
        output.writeByte(6);
        output.writeInt(values.length);
        for (double value : values)
            output.writeDouble(value);
    }

    private record BlockPosition(int x, int y, int z) {
    }

    private record ArenaNbtSummary(int blockCount, int entityCount) {
    }
}
