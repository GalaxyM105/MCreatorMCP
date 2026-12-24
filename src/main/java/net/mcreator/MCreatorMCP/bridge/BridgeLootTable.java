package net.mcreator.MCreatorMCP.bridge;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import net.mcreator.element.ModElementType;
import net.mcreator.element.parts.MItemBlock;
import net.mcreator.element.types.LootTable;
import net.mcreator.generator.GeneratorFile;
import net.mcreator.generator.GeneratorFlavor;
import net.mcreator.generator.mapping.NameMapper;
import net.mcreator.minecraft.DataListEntry;
import net.mcreator.minecraft.DataListLoader;
import net.mcreator.ui.MCreator;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.elements.ModElement;

import javax.annotation.Nullable;
import java.io.File;
import java.io.IOException;
import java.lang.module.ModuleDescriptor;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

final class BridgeLootTable {

    private static final Set<String> TYPES = Set.of("Block", "Entity", "Generic", "Chest", "Fishing", "Empty",
            "Advancement reward", "Gift", "Barter", "Archaeology");
    private static final Set<String> TOOL_CONTEXT_TYPES = Set.of("Block", "Generic", "Fishing", "Archaeology");

    private BridgeLootTable() {
    }

    static Map<String, Object> createLootTable(MCreator mcreator, CreateLootTableTool.Args input) throws Exception {
        return createLootTable(mcreator, input, new ArrayList<>());
    }

    static Map<String, Object> createLootTable(MCreator mcreator, CreateLootTableTool.Args input,
            List<BridgeElementCreation.CreatedElement> createdElements) throws Exception {
        if (input == null)
            throw new IllegalArgumentException("Input must not be null");
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.LOOTTABLE))
            throw new IllegalArgumentException("The active generator does not support loot-table elements");

        String elementName = BridgeElementCreation.prepareNewElement(mcreator, input.elementName,
                ModElementType.LOOTTABLE);
        ModElement modElement = new ModElement(workspace, elementName, ModElementType.LOOTTABLE);
        Preflight preflight = preflight(mcreator, input, modElement);
        rejectResourceCollision(workspace, preflight);

        LootTable lootTable = buildLootTable(workspace, modElement, preflight);
        List<GeneratorFile> preview = previewGeneratedOutputs(mcreator, lootTable);
        boolean addon = workspace.getGeneratorConfiguration().getGeneratorFlavor() == GeneratorFlavor.ADDON;
        boolean legacyFormat = isLegacyLootJsonFormat(workspace);
        validateExpectedOutputs(modElement, lootTable, preview, addon);

        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("resourceLocation", lootTable.getResourceLocation());
        extra.put("lootTableType", lootTable.type);
        extra.put("lootTableToModify", preflight.lootTableToModify());
        extra.put("poolCount", lootTable.pools.size());
        extra.put("entryCount", lootTable.pools.stream().mapToInt(pool -> pool.entries.size()).sum());
        extra.put("generatedOutputs", workspaceRelativePaths(workspace, preview));
        Map<String, Object> creationResult;
        try {
            creationResult = BridgeElementCreation.storeNewElement(mcreator, modElement, lootTable, extra,
                    createdElements);
            verifyGeneratedOutputs(preview, lootTable, addon, legacyFormat);
            verifyLegacyGlobalLootModifierRegistration(lootTable, legacyFormat);
        } catch (Exception e) {
            int rolledBack = BridgeBossEncounter.rollbackCreatedElements(mcreator, createdElements, e);
            throw new IllegalStateException("Basic loot-table creation failed; rolled back " + rolledBack
                    + " created element(s): " + e.getMessage(), e);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.putAll(creationResult);
        result.put("atomicRollback", true);
        if (!addon)
            result.put("lootCommand", "loot give @p loot " + lootTable.getResourceLocation());
        return result;
    }

    private record EntryData(String item, int weight, int minCount, int maxCount, int minEnchantmentLevel,
            int maxEnchantmentLevel, boolean affectedByFortune, boolean explosionDecay, int silkTouchMode) {
    }

    private record PoolData(int minRolls, int maxRolls, boolean hasBonusRolls, int minBonusRolls, int maxBonusRolls,
            List<EntryData> entries) {
    }

    private record Preflight(String type, String namespace, String name, @Nullable String lootTableToModify,
            List<PoolData> pools) {
    }

    private static Preflight preflight(MCreator mcreator, CreateLootTableTool.Args input, ModElement modElement) {
        Workspace workspace = mcreator.getWorkspace();
        GeneratorFlavor flavor = workspace.getGeneratorConfiguration().getGeneratorFlavor();
        boolean addon = flavor == GeneratorFlavor.ADDON;
        boolean java = flavor.getBaseLanguage() == GeneratorFlavor.BaseLanguage.JSON
                || flavor.getBaseLanguage() == GeneratorFlavor.BaseLanguage.JAVA;
        boolean legacyFormat = isLegacyLootJsonFormat(workspace);

        String type = type(input.type);
        if (addon && input.type != null && !input.type.isBlank())
            throw new IllegalArgumentException("type is not emitted by Bedrock loot-table generators; omit type for this generator");
        String namespace = namespace(workspace, input.namespace);
        if (addon && input.namespace != null && !input.namespace.isBlank() && !"mod".equals(namespace))
            throw new IllegalArgumentException("namespace is not emitted by Bedrock loot-table generators; omit namespace or use mod");
        String name = lootTableName(input.name, type, modElement);

        String lootTableToModify = lootTableToModify(input.lootTableToModify);
        if (lootTableToModify != null) {
            if (flavor != GeneratorFlavor.NEOFORGE)
                throw new IllegalArgumentException("lootTableToModify requires a NeoForge mod generator; the active generator does not emit global loot modifiers");
            String ownResource = effectiveNamespace(workspace, namespace) + ":" + name;
            String modifiedResource = NameMapper.resolveModNamespace(lootTableToModify, workspace);
            if (!modifiedResource.contains(":"))
                modifiedResource = "minecraft:" + modifiedResource;
            if (ownResource.equalsIgnoreCase(modifiedResource))
                throw new IllegalArgumentException("lootTableToModify must not reference the loot table being created");
        }

        if (input.pools == null || input.pools.isEmpty())
            throw new IllegalArgumentException("pools must contain at least one pool");
        if (input.pools.size() > 16)
            throw new IllegalArgumentException("pools supports at most 16 pools");
        List<PoolData> pools = new ArrayList<>();
        for (int i = 0; i < input.pools.size(); i++)
            pools.add(pool(workspace, input.pools.get(i), i, type, java && !addon, legacyFormat));
        return new Preflight(type, namespace, name, lootTableToModify, pools);
    }

    private static PoolData pool(Workspace workspace, CreateLootTableTool.PoolSpec input, int index, String type,
            boolean enforceJavaToolContext, boolean legacyFormat) {
        String field = "pools[" + index + "]";
        if (input == null)
            throw new IllegalArgumentException(field + " must not be null");
        int minRolls = validateInt(field + ".minRolls", input.minRolls, 1, 0, 64000);
        int maxRolls = validateInt(field + ".maxRolls", input.maxRolls, minRolls, 0, 64000);
        if (minRolls > maxRolls)
            throw new IllegalArgumentException(field + ".minRolls must not exceed maxRolls");

        boolean suppliedBonusBounds = input.minBonusRolls != null || input.maxBonusRolls != null;
        boolean hasBonusRolls = input.hasBonusRolls == null ? suppliedBonusBounds : input.hasBonusRolls;
        if (!hasBonusRolls && suppliedBonusBounds)
            throw new IllegalArgumentException(field + " bonus roll bounds are ignored when hasBonusRolls=false");
        int minBonusRolls = 0;
        int maxBonusRolls = 0;
        if (hasBonusRolls) {
            minBonusRolls = validateInt(field + ".minBonusRolls", input.minBonusRolls, 1, 0, 64000);
            maxBonusRolls = validateInt(field + ".maxBonusRolls", input.maxBonusRolls, minBonusRolls, 0, 64000);
            if (minBonusRolls > maxBonusRolls)
                throw new IllegalArgumentException(field + ".minBonusRolls must not exceed maxBonusRolls");
        }

        if (input.entries == null || input.entries.isEmpty())
            throw new IllegalArgumentException(field + ".entries must contain at least one entry");
        if (input.entries.size() > 32)
            throw new IllegalArgumentException(field + ".entries supports at most 32 entries");
        List<EntryData> entries = new ArrayList<>();
        for (int i = 0; i < input.entries.size(); i++)
            entries.add(entry(workspace, input.entries.get(i), field + ".entries[" + i + "]", type,
                    enforceJavaToolContext, legacyFormat));
        return new PoolData(minRolls, maxRolls, hasBonusRolls, minBonusRolls, maxBonusRolls, entries);
    }

    private static EntryData entry(Workspace workspace, CreateLootTableTool.EntrySpec input, String field, String type,
            boolean enforceJavaToolContext, boolean legacyFormat) {
        if (input == null)
            throw new IllegalArgumentException(field + " must not be null");
        int weight = validateInt(field + ".weight", input.weight, 1, 0, 64000);
        int minCount = validateInt(field + ".minCount", input.minCount, 1, 0, 64000);
        int maxCount = validateInt(field + ".maxCount", input.maxCount, minCount, 0, 64000);
        if (minCount > maxCount)
            throw new IllegalArgumentException(field + ".minCount must not exceed maxCount");
        int minEnchantmentLevel = validateInt(field + ".minEnchantmentLevel", input.minEnchantmentLevel, 0, 0, 64000);
        int maxEnchantmentLevel = validateInt(field + ".maxEnchantmentLevel", input.maxEnchantmentLevel,
                minEnchantmentLevel, 0, 64000);
        if (minEnchantmentLevel > maxEnchantmentLevel)
            throw new IllegalArgumentException(field + ".minEnchantmentLevel must not exceed maxEnchantmentLevel");
        boolean affectedByFortune = input.affectedByFortune != null && input.affectedByFortune;
        boolean explosionDecay = input.explosionDecay != null && input.explosionDecay;
        int silkTouchMode = silkTouchMode(input.silkTouchMode, field);
        boolean toolContext = TOOL_CONTEXT_TYPES.contains(type) && (!legacyFormat || !"Archaeology".equals(type));
        if (enforceJavaToolContext && !toolContext) {
            String validTypes = legacyFormat ? "Block, Generic, or Fishing" : "Block, Generic, Fishing, or Archaeology";
            if (affectedByFortune)
                throw new IllegalArgumentException(field + ".affectedByFortune is not emitted for loot-table type " + type
                        + "; use " + validTypes);
            if (silkTouchMode != 0)
                throw new IllegalArgumentException(field + ".silkTouchMode is not emitted for loot-table type " + type
                        + "; use " + validTypes);
        }
        return new EntryData(itemReference(workspace, input.item, field + ".item"), weight, minCount, maxCount,
                minEnchantmentLevel, maxEnchantmentLevel, affectedByFortune, explosionDecay, silkTouchMode);
    }

    private static LootTable buildLootTable(Workspace workspace, ModElement modElement, Preflight preflight) {
        LootTable lootTable = new LootTable(modElement);
        lootTable.type = preflight.type();
        lootTable.namespace = preflight.namespace();
        lootTable.name = preflight.name();
        lootTable.lootTableToModify = preflight.lootTableToModify();
        lootTable.pools = new ArrayList<>();
        for (PoolData poolData : preflight.pools()) {
            LootTable.Pool pool = new LootTable.Pool();
            pool.minrolls = poolData.minRolls();
            pool.maxrolls = poolData.maxRolls();
            pool.hasbonusrolls = poolData.hasBonusRolls();
            pool.minbonusrolls = poolData.minBonusRolls();
            pool.maxbonusrolls = poolData.maxBonusRolls();
            pool.entries = new ArrayList<>();
            for (EntryData entryData : poolData.entries()) {
                LootTable.Pool.Entry entry = new LootTable.Pool.Entry();
                entry.type = "item";
                entry.item = new MItemBlock(workspace, entryData.item());
                entry.weight = entryData.weight();
                entry.minCount = entryData.minCount();
                entry.maxCount = entryData.maxCount();
                entry.minEnchantmentLevel = entryData.minEnchantmentLevel();
                entry.maxEnchantmentLevel = entryData.maxEnchantmentLevel();
                entry.affectedByFortune = entryData.affectedByFortune();
                entry.explosionDecay = entryData.explosionDecay();
                entry.silkTouchMode = entryData.silkTouchMode();
                pool.entries.add(entry);
            }
            lootTable.pools.add(pool);
        }
        return lootTable;
    }

    private static String type(@Nullable String input) {
        if (input == null || input.isBlank())
            return "Block";
        String normalized = input.trim().toLowerCase(Locale.ROOT).replace('_', ' ').replace('-', ' ');
        normalized = normalized.replaceAll("\\s+", " ");
        for (String candidate : TYPES) {
            if (candidate.toLowerCase(Locale.ROOT).equals(normalized))
                return candidate;
        }
        throw new IllegalArgumentException("type must be one of: " + String.join(", ", TYPES));
    }

    private static String namespace(Workspace workspace, @Nullable String input) {
        String modid = workspace.getWorkspaceSettings().getModID();
        if (input == null || input.isBlank())
            return "mod";
        String value = input.trim();
        if ("mod".equals(value) || modid.equals(value) || "minecraft".equals(value))
            return "mod".equals(value) || modid.equals(value) ? "mod" : value;
        throw new IllegalArgumentException("namespace must be mod, minecraft, or the workspace modid; the canonical loot-table editor does not preserve custom namespaces");
    }

    private static String lootTableName(@Nullable String input, String type, ModElement modElement) {
        String value;
        if (input == null || input.isBlank()) {
            String prefix = switch (type) {
            case "Block" -> "blocks";
            case "Chest" -> "chests";
            case "Entity", "Gift", "Barter", "Advancement reward" -> "entities";
            case "Archaeology" -> "archaeology";
            default -> "gameplay";
            };
            value = prefix + "/" + modElement.getRegistryName();
        } else {
            value = input.trim();
        }
        if (value.length() > 64 || !value.matches("[a-z][a-z0-9_]*(?:/[a-z0-9_][a-z0-9_]*)*"))
            throw new IllegalArgumentException("name must be a lowercase loot-table path using letters, digits, underscores, and slashes, with no empty path segments");
        return value;
    }

    private static @Nullable String lootTableToModify(@Nullable String input) {
        if (input == null || input.isBlank())
            return null;
        String value = input.trim();
        if (value.length() > 64 || value.endsWith(":") || value.chars().filter(ch -> ch == ':').count() > 1)
            throw new IllegalArgumentException("lootTableToModify must be a valid resource location");
        String namespace = value.contains(":") ? value.substring(0, value.indexOf(':')) : "minecraft";
        String path = value.contains(":") ? value.substring(value.indexOf(':') + 1) : value;
        boolean validPath = value.contains(":")
                ? path.matches("[a-z0-9_-]+(?:/[a-z0-9_-]+)*")
                : path.matches("[a-z][a-z0-9_-]*(?:/[a-z0-9_-]+)*");
        if (!namespace.matches("[a-z][a-z0-9_-]*") || !validPath)
            throw new IllegalArgumentException("lootTableToModify must use lowercase namespace/path characters with no empty path segments");
        return value.contains(":") ? namespace + ":" + path : value;
    }

    private static String itemReference(Workspace workspace, @Nullable String input, String field) {
        if (input == null || input.isBlank())
            throw new IllegalArgumentException(field + " must not be empty");
        String raw = input.trim();
        if ("air".equalsIgnoreCase(raw) || "empty".equalsIgnoreCase(raw))
            return "Blocks.AIR";
        String normalized = BridgeGuiCreation.normalizeItemBlockReference(workspace, raw, field);
        if (normalized.isBlank())
            normalized = "Blocks.AIR";
        MItemBlock itemBlock = new MItemBlock(workspace, normalized);
        if (normalized.startsWith("TAG:") || itemBlock.isTag() || itemBlock.getMappedValue(0).startsWith("#")
                || itemBlock.getMappedValue(1).startsWith("#"))
            throw new IllegalArgumentException(field + " must reference a concrete item or item-form block, not a tag");
        validateWorkspaceSupportedItemReference(workspace, normalized, field, raw);
        return normalized;
    }

    private static void validateWorkspaceSupportedItemReference(Workspace workspace, String normalized, String field,
            String raw) {
        if (normalized.startsWith("CUSTOM:"))
            return;
        Map<String, DataListEntry> blocksitems = DataListLoader.loadDataMap("blocksitems");
        DataListEntry entry = blocksitems == null ? null : blocksitems.get(normalized);
        Map<?, ?> generatorMappings = workspace.getGenerator().getMappings().getMapping("blocksitems");
        if ((generatorMappings != null && !generatorMappings.containsKey(normalized))
                || (entry != null && !entry.isSupportedInWorkspace(workspace)))
            throw new IllegalArgumentException(field + " references an item/block unavailable in the active generator: "
                    + raw + " (" + normalized + "); choose an item mapped by this generator");
    }

    private static int silkTouchMode(@Nullable String input, String field) {
        if (input == null || input.isBlank())
            return 0;
        String normalized = input.trim().toLowerCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
        return switch (normalized) {
        case "ignore", "ignore_silk_touch" -> 0;
        case "only_with", "only_with_silk_touch" -> 1;
        case "only_without", "only_without_silk_touch" -> 2;
        default -> throw new IllegalArgumentException(field + ".silkTouchMode must be ignore, only_with, or only_without");
        };
    }

    private static void rejectResourceCollision(Workspace workspace, Preflight preflight) {
        String resource = effectiveNamespace(workspace, preflight.namespace()) + ":" + preflight.name();
        for (ModElement existing : workspace.getModElementsByType(ModElementType.LOOTTABLE)) {
            if (existing.getGeneratableElement() instanceof LootTable lootTable) {
                String existingResource = lootTable.getNamespace() + ":" + lootTable.getName();
                if (resource.equalsIgnoreCase(existingResource))
                    throw new IllegalArgumentException("Loot-table resource location already exists in the workspace: "
                            + resource + " (" + existing.getName() + ")");
            }
        }
    }

    private static boolean isLegacyLootJsonFormat(Workspace workspace) {
        return ModuleDescriptor.Version.parse(workspace.getGeneratorConfiguration().getGeneratorMinecraftVersion())
                .compareTo(ModuleDescriptor.Version.parse("26.3")) < 0;
    }

    private static String effectiveNamespace(Workspace workspace, String namespace) {
        return "mod".equals(namespace) ? workspace.getWorkspaceSettings().getModID() : namespace;
    }

    private static List<GeneratorFile> previewGeneratedOutputs(MCreator mcreator, LootTable lootTable) {
        List<GeneratorFile> files = BridgeElementCreation.dryRunGeneratedOutputs(mcreator, lootTable,
                "basic loot table");
        if (files.isEmpty())
            throw new IllegalArgumentException("The active generator emits no output for basic loot-table elements");
        BridgeElementCreation.rejectExistingGeneratedOutputs(mcreator.getWorkspace(), files, "basic loot table");
        return files;
    }

    private static void validateExpectedOutputs(ModElement modElement, LootTable lootTable, List<GeneratorFile> preview,
            boolean addon) {
        int baseOutputs = 0;
        int modifierOutputs = 0;
        for (GeneratorFile file : preview) {
            String path = file.getFile().getPath().replace(File.separatorChar, '/');
            boolean base = isBaseLootTableOutput(file, lootTable, addon);
            boolean modifier = !base && isLootModifierOutput(file, modElement);
            if (base) {
                baseOutputs++;
                if (file.writer() != GeneratorFile.Writer.JSON)
                    throw new IllegalArgumentException("The active generator emits non-JSON loot-table output");
            } else if (modifier) {
                modifierOutputs++;
                if (file.writer() != GeneratorFile.Writer.JSON)
                    throw new IllegalArgumentException("The active generator emits non-JSON loot-modifier output");
            } else {
                throw new IllegalArgumentException("The active generator emits an unexpected basic loot-table output: "
                        + path);
            }
        }
        if (baseOutputs != 1)
            throw new IllegalArgumentException("The active generator does not emit exactly one loot-table JSON output");
        int expectedModifierOutputs = lootTable.hasLootModifier() ? 1 : 0;
        if (modifierOutputs != expectedModifierOutputs)
            throw new IllegalArgumentException("The active generator does not emit the expected loot-modifier output set");
    }

    private static boolean isBaseLootTableOutput(GeneratorFile file, LootTable lootTable, boolean addon) {
        String expectedBaseName = lootTable.getName().substring(lootTable.getName().lastIndexOf('/') + 1) + ".json";
        String path = file.getFile().getPath().replace(File.separatorChar, '/');
        return expectedBaseName.equals(file.getFile().getName())
                && path.contains(addon ? "/loot_tables/" : "/loot_table/");
    }

    private static boolean isLootModifierOutput(GeneratorFile file, ModElement modElement) {
        String path = file.getFile().getPath().replace(File.separatorChar, '/');
        return (modElement.getRegistryName() + ".json").equals(file.getFile().getName())
                && path.contains("/loot_modifiers/");
    }

    private static void verifyGeneratedOutputs(List<GeneratorFile> previewFiles, LootTable lootTable, boolean addon,
            boolean legacyFormat) throws IOException {
        for (GeneratorFile file : previewFiles) {
            File target = file.getFile();
            if (!target.isFile())
                throw new IllegalStateException("Basic loot-table generated-output verification failed; missing: "
                        + target.getAbsolutePath());
            String actual = Files.readString(target.toPath());
            if (!generatedContentsEqual(file, actual))
                throw new IllegalStateException("Basic loot-table generated-output verification failed; generated content differs from canonical generation preview: "
                        + target.getAbsolutePath());
            String path = target.getPath().replace(File.separatorChar, '/');
            JsonObject json = JsonParser.parseString(actual).getAsJsonObject();
            if (!isBaseLootTableOutput(file, lootTable, addon)
                    && isLootModifierOutput(file, lootTable.getModElement()))
                verifyLootModifierJson(json, lootTable, legacyFormat);
            else
                verifyLootTableJson(json, lootTable, addon, legacyFormat, target.getAbsolutePath());
        }
    }

    private static void verifyLootTableJson(JsonObject json, LootTable lootTable, boolean addon, boolean legacyFormat,
            String path) {
        if (!addon) {
            String expectedType = "minecraft:" + lootTable.type.toLowerCase(Locale.ROOT).replace(' ', '_');
            if (!json.has("type") || !expectedType.equals(json.get("type").getAsString()))
                throw new IllegalStateException("Basic loot-table generated-output verification failed; type mismatch: " + path);
            if (!json.has("random_sequence") || !lootTable.getResourceLocation().equals(
                    json.get("random_sequence").getAsString()))
                throw new IllegalStateException("Basic loot-table generated-output verification failed; random sequence mismatch: " + path);
        }
        if (!json.has("pools") || !json.get("pools").isJsonArray())
            throw new IllegalStateException("Basic loot-table generated-output verification failed; pools are missing: " + path);
        JsonArray pools = json.getAsJsonArray("pools");
        if (pools.size() != lootTable.pools.size())
            throw new IllegalStateException("Basic loot-table generated-output verification failed; pool count mismatch: " + path);
        for (int i = 0; i < pools.size(); i++)
            verifyPoolJson(pools.get(i).getAsJsonObject(), lootTable.pools.get(i), addon, legacyFormat, path, i);
    }

    private static void verifyPoolJson(JsonObject json, LootTable.Pool pool, boolean addon, boolean legacyFormat,
            String path, int index) {
        verifyNumberProvider(json.get("rolls"), pool.minrolls, pool.maxrolls,
                "pools[" + index + "].rolls", path);
        if (pool.hasbonusrolls) {
            if (!json.has("bonus_rolls"))
                throw new IllegalStateException("Basic loot-table generated-output verification failed; bonus rolls missing: " + path);
            verifyNumberProvider(json.get("bonus_rolls"), pool.minbonusrolls, pool.maxbonusrolls,
                    "pools[" + index + "].bonus_rolls", path);
        } else if (json.has("bonus_rolls")) {
            throw new IllegalStateException("Basic loot-table generated-output verification failed; unexpected bonus rolls: " + path);
        }
        if (!json.has("entries") || !json.get("entries").isJsonArray())
            throw new IllegalStateException("Basic loot-table generated-output verification failed; entries missing: " + path);
        JsonArray entries = json.getAsJsonArray("entries");
        if (entries.size() != pool.entries.size())
            throw new IllegalStateException("Basic loot-table generated-output verification failed; entry count mismatch: " + path);
        for (int i = 0; i < entries.size(); i++)
            verifyEntryJson(entries.get(i).getAsJsonObject(), pool.entries.get(i), addon, legacyFormat, path, index, i);
    }

    private static void verifyEntryJson(JsonObject json, LootTable.Pool.Entry entry, boolean addon, boolean legacyFormat,
            String path, int poolIndex, int entryIndex) {
        String location = "pools[" + poolIndex + "].entries[" + entryIndex + "]";
        String expectedType = entry.item.isAir() ? (addon ? "empty" : "minecraft:empty")
                : (addon ? "item" : "minecraft:item");
        if (!json.has("type") || !expectedType.equals(json.get("type").getAsString()))
            throw new IllegalStateException("Basic loot-table generated-output verification failed; entry type mismatch at "
                    + location + ": " + path);
        if (!json.has("weight") || json.get("weight").getAsInt() != entry.weight)
            throw new IllegalStateException("Basic loot-table generated-output verification failed; entry weight mismatch at "
                    + location + ": " + path);
        String functionsKey = addon || legacyFormat ? "functions" : "modifier";
        JsonArray functions = json.has(functionsKey) && json.get(functionsKey).isJsonArray()
                ? json.getAsJsonArray(functionsKey) : null;
        if (functions == null)
            throw new IllegalStateException("Basic loot-table generated-output verification failed; entry functions missing at "
                    + location + ": " + path);
        boolean setCount = false;
        boolean enchantLevels = false;
        boolean explosionDecay = false;
        boolean fortune = false;
        for (JsonElement functionElement : functions) {
            if (!functionElement.isJsonObject())
                continue;
            JsonObject function = functionElement.getAsJsonObject();
            String kindKey = addon || legacyFormat ? "function" : "type";
            String kind = function.has(kindKey) ? function.get(kindKey).getAsString() : "";
            if (kind.endsWith("set_count")) {
                setCount = true;
                verifyNumberProvider(function.get("count"), entry.minCount, entry.maxCount,
                        location + ".count", path);
            } else if (kind.endsWith("enchant_with_levels")) {
                enchantLevels = true;
                verifyNumberProvider(function.get("levels"), entry.minEnchantmentLevel, entry.maxEnchantmentLevel,
                        location + ".levels", path);
            } else if (kind.endsWith("explosion_decay")) {
                explosionDecay = true;
            } else if (kind.endsWith("apply_bonus")) {
                fortune = true;
            }
        }
        if (!setCount)
            throw new IllegalStateException("Basic loot-table generated-output verification failed; set_count missing at "
                    + location + ": " + path);
        if (enchantLevels != (entry.minEnchantmentLevel != 0 || entry.maxEnchantmentLevel != 0))
            throw new IllegalStateException("Basic loot-table generated-output verification failed; enchantment-level function mismatch at "
                    + location + ": " + path);
        if (explosionDecay != entry.explosionDecay)
            throw new IllegalStateException("Basic loot-table generated-output verification failed; explosion-decay function mismatch at "
                    + location + ": " + path);
        if (fortune != entry.affectedByFortune)
            throw new IllegalStateException("Basic loot-table generated-output verification failed; fortune function mismatch at "
                    + location + ": " + path);
        if (!addon) {
            String conditionKey = legacyFormat ? "conditions" : "condition";
            if (entry.silkTouchMode == 0 && json.has(conditionKey))
                throw new IllegalStateException("Basic loot-table generated-output verification failed; unexpected silk-touch condition at "
                        + location + ": " + path);
            if (entry.silkTouchMode != 0 && !json.has(conditionKey))
                throw new IllegalStateException("Basic loot-table generated-output verification failed; silk-touch condition missing at "
                        + location + ": " + path);
        } else {
            if (entry.silkTouchMode == 0 && json.has("conditions"))
                throw new IllegalStateException("Basic loot-table generated-output verification failed; unexpected silk-touch conditions at "
                        + location + ": " + path);
            if (entry.silkTouchMode != 0 && !json.has("conditions"))
                throw new IllegalStateException("Basic loot-table generated-output verification failed; silk-touch conditions missing at "
                        + location + ": " + path);
        }
    }

    private static void verifyNumberProvider(JsonElement element, int min, int max, String location, String path) {
        if (element != null && element.isJsonPrimitive()) {
            if (min == max && element.getAsInt() == min)
                return;
            throw new IllegalStateException("Basic loot-table generated-output verification failed; numeric value mismatch at "
                    + location + ": " + path);
        }
        if (element == null || !element.isJsonObject())
            throw new IllegalStateException("Basic loot-table generated-output verification failed; numeric range missing at "
                    + location + ": " + path);
        JsonObject object = element.getAsJsonObject();
        if (!object.has("min") || object.get("min").getAsInt() != min || !object.has("max")
                || object.get("max").getAsInt() != max)
            throw new IllegalStateException("Basic loot-table generated-output verification failed; numeric range mismatch at "
                    + location + ": " + path);
    }

    private static void verifyLootModifierJson(JsonObject json, LootTable lootTable, boolean legacyFormat) {
        if (!json.has("type") || !"neoforge:add_table".equals(json.get("type").getAsString()))
            throw new IllegalStateException("Basic loot-table generated-output verification failed; loot-modifier type mismatch");
        if (!json.has("table") || !lootTable.getResourceLocation().equals(json.get("table").getAsString()))
            throw new IllegalStateException("Basic loot-table generated-output verification failed; loot-modifier table mismatch");
        JsonObject condition = null;
        if (legacyFormat) {
            if (json.has("conditions") && json.get("conditions").isJsonArray()
                    && !json.getAsJsonArray("conditions").isEmpty()
                    && json.getAsJsonArray("conditions").get(0).isJsonObject())
                condition = json.getAsJsonArray("conditions").get(0).getAsJsonObject();
        } else if (json.has("condition") && json.get("condition").isJsonObject()) {
            condition = json.getAsJsonObject("condition");
        }
        if (condition == null)
            throw new IllegalStateException("Basic loot-table generated-output verification failed; loot-modifier condition missing");
        if (!condition.has("loot_table_id") || !NameMapper.resolveModNamespace(lootTable.lootTableToModify,
                lootTable.getModElement().getWorkspace()).equals(condition.get("loot_table_id").getAsString()))
            throw new IllegalStateException("Basic loot-table generated-output verification failed; loot-modifier target mismatch");
    }

    private static void verifyLegacyGlobalLootModifierRegistration(LootTable lootTable, boolean legacyFormat) {
        if (!legacyFormat || !lootTable.hasLootModifier())
            return;
        Workspace workspace = lootTable.getModElement().getWorkspace();
        File globalFile = new File(workspace.getWorkspaceFolder(),
                "src/main/resources/data/neoforge/loot_modifiers/global_loot_modifiers.json");
        if (!globalFile.isFile())
            throw new IllegalStateException("Basic loot-table generated-output verification failed; missing legacy global loot-modifier registration");
        try {
            JsonObject json = JsonParser.parseString(Files.readString(globalFile.toPath())).getAsJsonObject();
            String expected = workspace.getWorkspaceSettings().getModID() + ":"
                    + lootTable.getModElement().getRegistryName();
            if (json.has("entries") && json.get("entries").isJsonArray()) {
                for (JsonElement entry : json.getAsJsonArray("entries")) {
                    if (entry.isJsonPrimitive() && expected.equals(entry.getAsString()))
                        return;
                }
            }
        } catch (Exception e) {
            throw new IllegalStateException("Basic loot-table generated-output verification failed; invalid legacy global loot-modifier registration", e);
        }
        throw new IllegalStateException("Basic loot-table generated-output verification failed; legacy global loot-modifier registration missing created modifier");
    }

    private static boolean generatedContentsEqual(GeneratorFile file, String actual) {
        String expected = file.contents();
        if (expected.equals(actual))
            return true;
        if (file.writer() != GeneratorFile.Writer.JSON)
            return false;
        try {
            return normalizedJson(JsonParser.parseString(expected)).equals(normalizedJson(JsonParser.parseString(actual)));
        } catch (Exception e) {
            return false;
        }
    }

    private static JsonElement normalizedJson(JsonElement element) {
        if (element == null || element.isJsonNull())
            return element;
        if (element.isJsonObject()) {
            JsonObject result = new JsonObject();
            for (Map.Entry<String, JsonElement> entry : element.getAsJsonObject().entrySet())
                result.add(entry.getKey(), normalizedJson(entry.getValue()));
            return result;
        }
        if (element.isJsonArray()) {
            JsonArray result = new JsonArray();
            for (JsonElement child : element.getAsJsonArray())
                result.add(normalizedJson(child));
            return result;
        }
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isNumber())
            return new JsonPrimitive(element.getAsBigDecimal().stripTrailingZeros());
        return element;
    }

    private static int validateInt(String field, @Nullable Integer input, int defaultValue, int min, int max) {
        int value = input == null ? defaultValue : input;
        if (value < min || value > max)
            throw new IllegalArgumentException(field + " must be between " + min + " and " + max);
        return value;
    }

    private static List<String> workspaceRelativePaths(Workspace workspace, List<GeneratorFile> files) {
        List<String> result = new ArrayList<>();
        for (GeneratorFile file : files)
            result.add(displayWorkspacePath(workspace, file.getFile()));
        return result;
    }

    private static String displayWorkspacePath(Workspace workspace, File file) {
        String workspaceRoot = workspace.getWorkspaceFolder().toPath().toAbsolutePath().normalize().toString();
        String path = file.toPath().toAbsolutePath().normalize().toString();
        if (path.startsWith(workspaceRoot + File.separator))
            return path.substring(workspaceRoot.length() + 1).replace(File.separatorChar, '/');
        return path.replace(File.separatorChar, '/');
    }
}
