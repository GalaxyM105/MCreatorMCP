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
 * Atomic orchestration of a chest loot table and a structure containing a loot chest.
 */
final class BridgeTreasureStructure {

    private static final int STRUCTURE_DATA_VERSION_26_3 = 5023;
    private static final int STRUCTURE_DATA_VERSION_1_21_1 = 3955;
    private static final String RESOURCE_NAME_PATTERN = "[a-z0-9_.-]+";
    private static final Set<String> CHEST_FACINGS = Set.of("north", "east", "south", "west");

    private BridgeTreasureStructure() {
    }

    static Map<String, Object> createTreasureStructure(MCreator mcreator, CreateTreasureStructureTool.Args input)
            throws Exception {
        if (input == null)
            throw new IllegalArgumentException("Input must not be null");
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.STRUCTURE))
            throw new IllegalArgumentException("Treasure structures require a generator that supports structure elements");
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.LOOTTABLE))
            throw new IllegalArgumentException("Treasure structures require a generator that supports loot-table elements");
        if (workspace.getFolderManager().getStructuresDir() == null)
            throw new IllegalArgumentException("The active generator does not support workspace structure resources");
        String structureExtension = workspace.getGeneratorConfiguration().getStructureExtension();
        if (!"nbt".equalsIgnoreCase(structureExtension))
            throw new IllegalArgumentException("Treasure structures require a generator whose structure resources use modern Java .nbt structure files");

        String structureElementName = BridgeBossEncounter.prepareUniqueElement(mcreator, input.treasureName,
                ModElementType.STRUCTURE, "treasureName");
        String lootInputName = input.lootTableName == null || input.lootTableName.isBlank()
                ? structureElementName + "Loot" : input.lootTableName;
        String lootElementName = BridgeBossEncounter.prepareUniqueElement(mcreator, lootInputName,
                ModElementType.LOOTTABLE, "lootTableName");
        if (structureElementName.equalsIgnoreCase(lootElementName))
            throw new IllegalArgumentException("treasureName and lootTableName must resolve to distinct element names");

        int width = validateDimension("width", input.width, 9, 5, 31);
        int depth = validateDimension("depth", input.depth, 9, 5, 31);
        int height = validateDimension("height", input.height, 5, 4, 12);
        String floorBlock = placeableBlockId(workspace, input.floorBlock, "minecraft:stone_bricks", "floorBlock");
        String wallBlock = placeableBlockId(workspace, input.wallBlock, "minecraft:mossy_stone_bricks", "wallBlock");
        String roofBlock = placeableBlockId(workspace, input.roofBlock, "minecraft:cracked_stone_bricks", "roofBlock");
        String lightBlock = placeableBlockId(workspace, input.lightBlock, "minecraft:glowstone", "lightBlock");
        String chestFacing = chestFacing(input.chestFacing);
        if (input.lootPools == null || input.lootPools.isEmpty())
            throw new IllegalArgumentException("lootPools must contain at least one pool");

        String structureResourceName = validateStructureResourceName(input.structure == null || input.structure.isBlank()
                ? RegistryNameFixer.fromCamelCase(structureElementName) : input.structure, "structure");
        Path targetStructureFile = workspace.getFolderManager().getStructuresDir().toPath()
                .resolve(structureResourceName + "." + structureExtension);
        if (Files.exists(targetStructureFile))
            throw new IllegalArgumentException("Workspace structure resource file already exists: "
                    + targetStructureFile.getFileName() + "; choose a different treasureName or structure");

        List<BridgeElementCreation.CreatedElement> createdElements = new ArrayList<>();
        Path temporaryStructureFile = Files.createTempFile("mcpext-treasure-structure-", "." + structureExtension);
        try {
            Map<String, Object> lootResult;
            Map<String, Object> structureResult;
            TreasureNbtSummary nbtSummary;
            try {
                CreateLootTableTool.Args lootArgs = new CreateLootTableTool.Args();
                lootArgs.elementName = lootElementName;
                lootArgs.type = "Chest";
                lootArgs.namespace = "mod";
                lootArgs.pools = input.lootPools;
                lootResult = BridgeLootTable.createLootTable(mcreator, lootArgs, createdElements);

                Object resourceLocation = lootResult.get("resourceLocation");
                if (!(resourceLocation instanceof String lootTableResource) || !lootTableResource.matches("[a-z0-9_.-]+:[a-z0-9_./-]+"))
                    throw new IllegalStateException("Created chest loot table did not report a valid resource location");
                nbtSummary = writeTreasureNbt(temporaryStructureFile, width, depth, height, floorBlock, wallBlock,
                        roofBlock, lightBlock, chestFacing, lootTableResource, structureDataVersion(workspace));

                CreateStructureTool.Args structureArgs = new CreateStructureTool.Args();
                structureArgs.elementName = structureElementName;
                structureArgs.structure = structureResourceName;
                structureArgs.structureFile = temporaryStructureFile.toString();
                structureArgs.overwriteStructureFile = false;
                structureArgs.biomes = input.biomes == null ? List.of("#minecraft:is_overworld") : input.biomes;
                structureArgs.spacing = input.spacing == null ? 24 : input.spacing;
                structureArgs.separation = input.separation == null ? 8 : input.separation;
                structureArgs.generationStep = input.generationStep;
                structureArgs.surfaceDetectionType = input.surfaceDetectionType;
                structureArgs.terrainAdaptation = input.terrainAdaptation;
                structureArgs.projection = input.projection;
                structureArgs.maxDistanceFromCenter = input.maxDistanceFromCenter;
                structureArgs.size = 1;
                structureResult = BridgeStructure.createStructure(mcreator, structureArgs, createdElements);
            } catch (Exception e) {
                int rolledBack = BridgeBossEncounter.rollbackCreatedElements(mcreator, createdElements, e);
                throw new IllegalStateException("Treasure structure creation failed; rolled back " + rolledBack
                        + " created element(s): " + e.getMessage(), e);
            }

            ModElement structureElement = workspace.getModElementByName(structureElementName);
            String modid = workspace.getWorkspaceSettings().getModID();
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("created", true);
            result.put("atomicRollback", true);
            result.put("treasureElementName", structureElementName);
            result.put("treasureRegistryName", structureElement == null ? null : structureElement.getRegistryName());
            result.put("structurePlaceCommand", structureElement == null ? null
                    : "place structure " + modid + ":" + structureElement.getRegistryName() + " ~ ~ ~");
            result.put("templatePlaceCommand", "place template " + modid + ":" + structureResourceName + " ~ ~ ~");
            result.put("lootTableElementName", lootElementName);
            result.put("lootTableResourceLocation", lootResult.get("resourceLocation"));
            result.put("lootCommand", "loot give @p loot " + lootResult.get("resourceLocation"));
            result.put("width", width);
            result.put("depth", depth);
            result.put("height", height);
            result.put("chestPosition", Map.of("x", width / 2, "y", 1, "z", depth / 2));
            result.put("chestFacing", chestFacing);
            result.put("structureBlockCount", nbtSummary.blockCount());
            result.put("chestCount", nbtSummary.chestCount());
            result.put("structureBlocks", Map.of(
                    "floor", floorBlock,
                    "wall", wallBlock,
                    "roof", roofBlock,
                    "light", lightBlock,
                    "chest", "minecraft:chest"));
            result.put("lootTable", lootResult);
            result.put("structure", structureResult);
            return result;
        } finally {
            Files.deleteIfExists(temporaryStructureFile);
        }
    }

    private static int validateDimension(String field, @Nullable Integer input, int defaultValue, int min, int max) {
        int value = input == null ? defaultValue : input;
        if (value < min || value > max)
            throw new IllegalArgumentException(field + " must be between " + min + " and " + max);
        return value;
    }

    private static String chestFacing(@Nullable String input) {
        String value = input == null || input.isBlank() ? "north" : input.trim().toLowerCase(Locale.ROOT);
        if (!CHEST_FACINGS.contains(value))
            throw new IllegalArgumentException("chestFacing must be one of north, east, south, west");
        return value;
    }

    private static String validateStructureResourceName(@Nullable String input, String field) {
        if (input == null || input.isBlank())
            throw new IllegalArgumentException(field + " must not be empty");
        String value = input.trim();
        if (value.endsWith(".nbt") || value.endsWith(".mcstructure"))
            throw new IllegalArgumentException(field + " must not include a structure file extension: " + input);
        if (!value.matches(RESOURCE_NAME_PATTERN) || value.contains("/"))
            throw new IllegalArgumentException(field + " must be a lowercase flat resource name using letters, digits, '_', '.' or '-': " + input);
        return value;
    }

    private static String placeableBlockId(Workspace workspace, @Nullable String input, String defaultValue, String field) {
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

    static TreasureNbtSummary writeTreasureNbt(Path target, int width, int depth, int height, String floorBlock,
            String wallBlock, String roofBlock, String lightBlock, String chestFacing, String lootTableResource)
            throws IOException {
        return writeTreasureNbt(target, width, depth, height, floorBlock, wallBlock, roofBlock, lightBlock, chestFacing,
                lootTableResource, STRUCTURE_DATA_VERSION_26_3);
    }

    static TreasureNbtSummary writeTreasureNbt(Path target, int width, int depth, int height, String floorBlock,
            String wallBlock, String roofBlock, String lightBlock, String chestFacing, String lootTableResource,
            int dataVersion) throws IOException {
        PaletteEntry floor = new PaletteEntry(floorBlock, Map.of());
        PaletteEntry wall = new PaletteEntry(wallBlock, Map.of());
        PaletteEntry roof = new PaletteEntry(roofBlock, Map.of());
        PaletteEntry light = new PaletteEntry(lightBlock, Map.of());
        PaletteEntry chest = new PaletteEntry("minecraft:chest", Map.of("facing", chestFacing));
        LinkedHashSet<PaletteEntry> paletteOrder = new LinkedHashSet<>(List.of(floor, wall, roof, light, chest));
        List<PaletteEntry> palette = new ArrayList<>(paletteOrder);
        Map<PaletteEntry, Integer> paletteIndexes = new LinkedHashMap<>();
        for (int i = 0; i < palette.size(); i++)
            paletteIndexes.put(palette.get(i), i);

        Map<BlockPosition, Integer> blocks = new LinkedHashMap<>();
        for (int x = 0; x < width; x++) {
            for (int z = 0; z < depth; z++) {
                blocks.put(new BlockPosition(x, 0, z), paletteIndexes.get(floor));
                blocks.put(new BlockPosition(x, height - 1, z), paletteIndexes.get(roof));
            }
        }
        int doorwayX = width / 2;
        for (int y = 1; y <= height - 2; y++) {
            for (int x = 0; x < width; x++) {
                if (!(x == doorwayX && y <= 2))
                    blocks.put(new BlockPosition(x, y, 0), paletteIndexes.get(wall));
                blocks.put(new BlockPosition(x, y, depth - 1), paletteIndexes.get(wall));
            }
            for (int z = 1; z < depth - 1; z++) {
                blocks.put(new BlockPosition(0, y, z), paletteIndexes.get(wall));
                blocks.put(new BlockPosition(width - 1, y, z), paletteIndexes.get(wall));
            }
        }
        int lightY = height - 2;
        blocks.put(new BlockPosition(1, lightY, 1), paletteIndexes.get(light));
        blocks.put(new BlockPosition(width - 2, lightY, 1), paletteIndexes.get(light));
        blocks.put(new BlockPosition(1, lightY, depth - 2), paletteIndexes.get(light));
        blocks.put(new BlockPosition(width - 2, lightY, depth - 2), paletteIndexes.get(light));
        BlockPosition chestPosition = new BlockPosition(width / 2, 1, depth / 2);
        blocks.put(chestPosition, paletteIndexes.get(chest));

        boolean legacyBlockStateKeys = dataVersion == STRUCTURE_DATA_VERSION_1_21_1;
        try (DataOutputStream output = new DataOutputStream(new GZIPOutputStream(Files.newOutputStream(target)))) {
            writeHeader(output, 10, "");
            writeIntListField(output, "size", width, height, depth);
            writeEmptyEntitiesField(output);
            writeBlocksField(output, blocks, chestPosition, lootTableResource);
            writePaletteField(output, palette, legacyBlockStateKeys);
            writeIntField(output, "DataVersion", dataVersion);
            output.writeByte(0);
        }
        if (!Files.isRegularFile(target) || Files.size(target) == 0)
            throw new IOException("Generated treasure structure NBT is missing or empty: " + target);
        return new TreasureNbtSummary(blocks.size(), 1);
    }

    private static int structureDataVersion(Workspace workspace) {
        String minecraftVersion = workspace.getGeneratorConfiguration().getGeneratorMinecraftVersion();
        if ("1.21.1".equals(minecraftVersion))
            return STRUCTURE_DATA_VERSION_1_21_1;
        return STRUCTURE_DATA_VERSION_26_3;
    }

    private static void writeEmptyEntitiesField(DataOutputStream output) throws IOException {
        writeHeader(output, 9, "entities");
        output.writeByte(10);
        output.writeInt(0);
    }

    private static void writeBlocksField(DataOutputStream output, Map<BlockPosition, Integer> blocks,
            BlockPosition chestPosition, String lootTableResource) throws IOException {
        writeHeader(output, 9, "blocks");
        output.writeByte(10);
        output.writeInt(blocks.size());
        for (Map.Entry<BlockPosition, Integer> block : blocks.entrySet()) {
            BlockPosition pos = block.getKey();
            writeIntListField(output, "pos", pos.x(), pos.y(), pos.z());
            writeIntField(output, "state", block.getValue());
            if (pos.equals(chestPosition)) {
                writeHeader(output, 10, "nbt");
                writeStringField(output, "id", "minecraft:chest");
                writeStringField(output, "LootTable", lootTableResource);
                output.writeByte(0);
            }
            output.writeByte(0);
        }
    }

    private static void writePaletteField(DataOutputStream output, List<PaletteEntry> palette,
            boolean legacyBlockStateKeys) throws IOException {
        writeHeader(output, 9, "palette");
        output.writeByte(10);
        output.writeInt(palette.size());
        for (PaletteEntry entry : palette) {
            writeStringField(output, legacyBlockStateKeys ? "Name" : "id", entry.id());
            if (!entry.properties().isEmpty()) {
                writeHeader(output, 10, legacyBlockStateKeys ? "Properties" : "properties");
                for (Map.Entry<String, String> property : entry.properties().entrySet())
                    writeStringField(output, property.getKey(), property.getValue());
                output.writeByte(0);
            }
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

    private record PaletteEntry(String id, Map<String, String> properties) {
    }

    private record BlockPosition(int x, int y, int z) {
    }

    record TreasureNbtSummary(int blockCount, int chestCount) {
    }
}
