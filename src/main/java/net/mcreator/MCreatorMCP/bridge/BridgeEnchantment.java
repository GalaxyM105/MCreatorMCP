package net.mcreator.MCreatorMCP.bridge;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import net.mcreator.element.ModElementType;
import net.mcreator.element.parts.EquipmentSlotEntry;
import net.mcreator.element.parts.MItemBlock;
import net.mcreator.element.types.Enchantment;
import net.mcreator.generator.GeneratorFile;
import net.mcreator.generator.GeneratorUtils;
import net.mcreator.generator.mapping.NameMapper;
import net.mcreator.minecraft.DataListEntry;
import net.mcreator.minecraft.ElementUtil;
import net.mcreator.minecraft.DataListLoader;
import net.mcreator.ui.MCreator;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.elements.ModElement;

import javax.annotation.Nullable;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

final class BridgeEnchantment {

    private static final Set<String> SUPPORTED_SLOTS = Set.of("any", "mainhand", "offhand", "hand", "feet",
            "legs", "chest", "head", "armor", "body", "saddle");
    private static final String DEFAULT_SUPPORTED_ITEM = "TAG:minecraft:enchantable/sharp_weapon";

    private BridgeEnchantment() {
    }

    static Map<String, Object> createEnchantment(MCreator mcreator, CreateEnchantmentTool.Args input) throws Exception {
        if (input == null)
            throw new IllegalArgumentException("Input must not be null");
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.ENCHANTMENT))
            throw new IllegalArgumentException("The active generator does not support enchantment elements");

        String elementName = BridgeElementCreation.prepareNewElement(mcreator, input.elementName,
                ModElementType.ENCHANTMENT);
        Preflight preflight = preflight(workspace, input, elementName);

        ModElement modElement = new ModElement(workspace, elementName, ModElementType.ENCHANTMENT);
        Enchantment enchantment = buildEnchantment(workspace, modElement, preflight);
        List<GeneratorFile> preview = previewGeneratedOutputs(mcreator, enchantment);
        validateExpectedOutputs(modElement, preview);

        List<BridgeElementCreation.CreatedElement> createdElements = new ArrayList<>();
        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("displayName", enchantment.name);
        extra.put("weight", enchantment.weight);
        extra.put("anvilCost", enchantment.anvilCost);
        extra.put("maxLevel", enchantment.maxLevel);
        extra.put("supportedSlots", preflight.supportedSlots());
        extra.put("damageModifier", enchantment.damageModifier);
        extra.put("supportedItems", preflight.supportedItems());
        extra.put("incompatibleEnchantments", preflight.incompatibleEnchantments());
        extra.put("generatedOutputs", workspaceRelativePaths(workspace, preview));
        Map<String, Object> creationResult;
        try {
            creationResult = BridgeElementCreation.storeNewElement(mcreator, modElement, enchantment, extra,
                    createdElements);
            verifyGeneratedOutputs(preview);
            verifyManagedEnchantmentOutputs(mcreator, modElement, enchantment);
        } catch (Exception e) {
            int rolledBack = BridgeBossEncounter.rollbackCreatedElements(mcreator, createdElements, e);
            throw new IllegalStateException("Basic enchantment creation failed; rolled back " + rolledBack
                    + " created element(s): " + e.getMessage(), e);
        }

        String enchantmentId = workspace.getWorkspaceSettings().getModID() + ":" + modElement.getRegistryName();
        Map<String, Object> result = new LinkedHashMap<>();
        result.putAll(creationResult);
        result.put("atomicRollback", true);
        result.put("enchantmentId", enchantmentId);
        result.put("enchantCommand", "enchant @p " + enchantmentId + " 1");
        return result;
    }

    private record Preflight(String displayName, int weight, int anvilCost, int maxLevel, String supportedSlots,
            int damageModifier, List<String> supportedItems, List<String> incompatibleEnchantments,
            boolean treasure, boolean curse, boolean generateInLootTables, boolean villagerTrade) {
    }

    private static Preflight preflight(Workspace workspace, CreateEnchantmentTool.Args input, String elementName) {
        String displayName = displayName(input.displayName, input.elementName);
        validateText("displayName", displayName, 256);
        int weight = validateInt("weight", input.weight, 10, 1, 1024);
        int anvilCost = validateInt("anvilCost", input.anvilCost, 1, 1, 1024);
        int maxLevel = validateInt("maxLevel", input.maxLevel, 4, 1, 255);
        int damageModifier = validateInt("damageModifier", input.damageModifier, 0, 0, 1024);
        String slots = validateChoiceCaseInsensitive("supportedSlots", input.supportedSlots, "any", SUPPORTED_SLOTS);
        Map<?, ?> slotMappings = workspace.getGenerator().getMappings().getMapping("equipmentslots");
        if (slotMappings == null || !slotMappings.containsKey(slots))
            throw new IllegalArgumentException("supportedSlots is unsupported in the active generator: " + slots);
        List<String> supportedItems = supportedItems(workspace, input.supportedItems);
        List<String> incompatible = incompatibleEnchantments(workspace, input.incompatibleEnchantments, elementName);
        return new Preflight(displayName, weight, anvilCost, maxLevel, slots, damageModifier, supportedItems,
                incompatible, input.treasure != null && input.treasure, input.curse != null && input.curse,
                input.generateInLootTables == null || input.generateInLootTables,
                input.villagerTrade == null || input.villagerTrade);
    }

    private static Enchantment buildEnchantment(Workspace workspace, ModElement modElement, Preflight preflight) {
        Enchantment enchantment = new Enchantment(modElement);
        enchantment.name = preflight.displayName();
        enchantment.weight = preflight.weight();
        enchantment.anvilCost = preflight.anvilCost();
        enchantment.maxLevel = preflight.maxLevel();
        enchantment.supportedSlots = new EquipmentSlotEntry(workspace, preflight.supportedSlots());
        enchantment.damageModifier = preflight.damageModifier();
        enchantment.supportedItems = new ArrayList<>();
        for (String item : preflight.supportedItems())
            enchantment.supportedItems.add(new MItemBlock(workspace, item));
        enchantment.incompatibleEnchantments = new ArrayList<>();
        for (String incompatible : preflight.incompatibleEnchantments())
            enchantment.incompatibleEnchantments.add(new net.mcreator.element.parts.EnchantmentEntry(workspace, incompatible));
        enchantment.isTreasureEnchantment = preflight.treasure();
        enchantment.isCurse = preflight.curse();
        enchantment.canGenerateInLootTables = preflight.generateInLootTables();
        enchantment.canVillagerTrade = preflight.villagerTrade();
        return enchantment;
    }

    private static List<String> supportedItems(Workspace workspace, @Nullable List<String> input) {
        List<String> rawItems;
        if (input == null)
            rawItems = List.of(DEFAULT_SUPPORTED_ITEM);
        else if (input.isEmpty())
            throw new IllegalArgumentException("supportedItems must not be empty");
        else
            rawItems = input;
        if (rawItems.size() > 50)
            throw new IllegalArgumentException("supportedItems supports at most 50 references");
        List<String> result = new ArrayList<>();
        Set<String> unique = new HashSet<>();
        for (int i = 0; i < rawItems.size(); i++) {
            String raw = rawItems.get(i);
            if (raw == null || raw.isBlank())
                throw new IllegalArgumentException("supportedItems[" + i + "] must not be blank");
            raw = raw.trim();
            if (raw.startsWith("#"))
                raw = "TAG:" + raw.substring(1);
            String normalized = BridgeGuiCreation.normalizeItemBlockReference(workspace, raw, "supportedItems[" + i + "]");
            normalized = preferConcreteRuntimeSubtype(workspace, normalized, raw);
            if (normalized.isBlank() || normalized.equalsIgnoreCase("Blocks.AIR") || normalized.equalsIgnoreCase("Items.AIR")
                    || normalized.equalsIgnoreCase("Blocks.VOID_AIR") || normalized.equalsIgnoreCase("Blocks.CAVE_AIR"))
                throw new IllegalArgumentException("supportedItems[" + i + "] must not reference air");
            MItemBlock reference = new MItemBlock(workspace, normalized);
            boolean tag = reference.isTag() || normalized.startsWith("TAG:");
            if (tag && rawItems.size() > 1)
                throw new IllegalArgumentException("supportedItems must contain either one item tag or only concrete item entries");
            if (!normalized.startsWith("TAG:") && !normalized.startsWith("CUSTOM:")) {
                if (hasSubtypedVariants(normalized))
                    throw new IllegalArgumentException("supportedItems[" + i + "] must reference one concrete item/block, not wildcard or grouped item data: " + raw);
                validateGeneratorSupportedConcreteItem(workspace, normalized, "supportedItems[" + i + "]", raw);
            }
            if (!unique.add(normalized.toLowerCase(Locale.ROOT)))
                throw new IllegalArgumentException("supportedItems contains duplicate reference: " + raw);
            result.add(normalized);
        }
        return result;
    }

    private static List<String> incompatibleEnchantments(Workspace workspace, @Nullable List<String> input,
            String elementName) {
        if (input == null)
            return List.of();
        if (input.size() > 20)
            throw new IllegalArgumentException("incompatibleEnchantments supports at most 20 references");
        List<String> result = new ArrayList<>();
        Set<String> unique = new HashSet<>();
        for (int i = 0; i < input.size(); i++) {
            if (referencesNewElement(workspace, input.get(i), elementName))
                throw new IllegalArgumentException("incompatibleEnchantments[" + i + "] must not reference the new enchantment itself");
            String normalized = enchantmentReference(workspace, input.get(i), "incompatibleEnchantments[" + i + "]");
            if (normalized.equalsIgnoreCase("CUSTOM:" + elementName))
                throw new IllegalArgumentException("incompatibleEnchantments[" + i + "] must not reference the new enchantment itself");
            if (!unique.add(normalized.toLowerCase(Locale.ROOT)))
                throw new IllegalArgumentException("incompatibleEnchantments contains duplicate reference: " + input.get(i));
            result.add(normalized);
        }
        if (result.size() > 1) {
            for (String incompatible : result) {
                if (incompatible.startsWith("#"))
                    throw new IllegalArgumentException("incompatibleEnchantments must contain either one enchantment tag or only concrete enchantment entries");
            }
        }
        return result;
    }

    private static String preferConcreteRuntimeSubtype(Workspace workspace, String normalized, String raw) {
        if (normalized.contains("#") || raw.equalsIgnoreCase(normalized))
            return normalized;
        Map<String, DataListEntry> entries = DataListLoader.loadDataMap("blocksitems");
        if (entries == null)
            return normalized;
        String zeroKey = normalized + "#0";
        if (!entries.containsKey(zeroKey))
            return normalized;
        String mappedId = new NameMapper(workspace, "blocksitems").getMapping(zeroKey, 1);
        if (mappedId == null || mappedId.isBlank() || mappedId.startsWith("#"))
            return normalized;
        String path = raw.trim();
        int namespaceSeparator = path.indexOf(':');
        if (namespaceSeparator >= 0)
            path = path.substring(namespaceSeparator + 1);
        path = path.toLowerCase(Locale.ROOT).replace(' ', '_');
        String mappedPath = mappedId.startsWith("minecraft:") ? mappedId.substring("minecraft:".length()) : mappedId;
        return path.equalsIgnoreCase(mappedPath) ? zeroKey : normalized;
    }

    private static boolean hasSubtypedVariants(String normalized) {
        Map<String, DataListEntry> entries = DataListLoader.loadDataMap("blocksitems");
        if (entries == null)
            return false;
        String prefix = normalized + "#";
        for (String key : entries.keySet()) {
            if (key.startsWith(prefix))
                return true;
        }
        return false;
    }

    private static void validateGeneratorSupportedConcreteItem(Workspace workspace, String normalized, String field,
            String raw) {
        Map<?, ?> mappings = workspace.getGenerator().getMappings().getMapping("blocksitems");
        if (mappings == null || !mappings.containsKey(normalized))
            throw new IllegalArgumentException(field + " item/block is unsupported in the active generator: " + raw);
        String mappedId = new NameMapper(workspace, "blocksitems").getMapping(normalized, 1);
        if (mappedId == null || mappedId.isBlank() || mappedId.startsWith("#")
                || "minecraft:air".equalsIgnoreCase(mappedId) || "air".equalsIgnoreCase(mappedId))
            throw new IllegalArgumentException(field + " item/block is unsupported in the active generator: " + raw);
    }

    private static boolean referencesNewElement(Workspace workspace, @Nullable String input, String elementName) {
        if (input == null || input.isBlank())
            return false;
        String raw = input.trim();
        if (raw.startsWith("#") || raw.startsWith("TAG:") || !hasExplicitCustomNamespace(workspace, raw))
            return false;
        String candidate = stripCustomNamespace(workspace, raw);
        return candidate != null && candidate.equalsIgnoreCase(elementName);
    }

    private static String enchantmentReference(Workspace workspace, @Nullable String input, String field) {
        if (input == null || input.isBlank())
            throw new IllegalArgumentException(field + " must not be blank");
        String raw = input.trim();
        if (raw.startsWith("TAG:"))
            raw = "#" + raw.substring(4);
        if (raw.startsWith("#")) {
            String tag = raw.substring(1);
            if (!tag.matches("[a-z0-9_.-]+:[a-z0-9_./-]+"))
                throw new IllegalArgumentException(field + " invalid enchantment tag reference: " + input);
            return "#" + tag;
        }
        String customCandidate = stripCustomNamespace(workspace, raw);
        boolean explicitCustom = hasExplicitCustomNamespace(workspace, raw);
        if (explicitCustom && customCandidate != null) {
            ModElement element = findElementOfType(workspace, customCandidate, ModElementType.ENCHANTMENT);
            if (element != null)
                return "CUSTOM:" + element.getName();
            throw new IllegalArgumentException(field + " references missing custom enchantment element: " + input);
        }
        String candidate = raw.startsWith("minecraft:") ? raw.substring("minecraft:".length()) : raw;
        for (DataListEntry entry : ElementUtil.loadAllEnchantments(workspace)) {
            String name = entry.getName();
            if (!name.startsWith("CUSTOM:") && name.equalsIgnoreCase(candidate))
                return name;
        }
        Map<?, ?> mappings = workspace.getGenerator().getMappings().getMapping("enchantments");
        if (mappings != null) {
            NameMapper mapper = new NameMapper(workspace, "enchantments");
            for (DataListEntry entry : ElementUtil.loadAllEnchantments(workspace)) {
                String name = entry.getName();
                if (name.startsWith("CUSTOM:") || !mappings.containsKey(name))
                    continue;
                String mapped = mapper.getMapping(name, 1);
                String mappedPath = mapped != null && mapped.startsWith("minecraft:")
                        ? mapped.substring("minecraft:".length()) : mapped;
                if (mapped != null && (raw.equalsIgnoreCase(mapped) || candidate.equalsIgnoreCase(mapped)
                        || raw.equalsIgnoreCase(mappedPath) || candidate.equalsIgnoreCase(mappedPath)))
                    return name;
            }
        }
        if (customCandidate != null) {
            ModElement element = findElementOfType(workspace, customCandidate, ModElementType.ENCHANTMENT);
            if (element != null)
                return "CUSTOM:" + element.getName();
        }
        throw new IllegalArgumentException(field + " enchantment not found or unsupported in the active generator: " + input);
    }

    private static @Nullable ModElement findElementOfType(Workspace workspace, String input, ModElementType<?> type) {
        for (ModElement element : workspace.getModElementsByType(type)) {
            if (element.getName().equalsIgnoreCase(input) || element.getRegistryName().equalsIgnoreCase(input))
                return element;
        }
        return null;
    }

    private static boolean hasExplicitCustomNamespace(Workspace workspace, String raw) {
        if (raw.startsWith("CUSTOM:"))
            return true;
        int separator = raw.indexOf(':');
        if (separator < 0)
            return false;
        String namespace = raw.substring(0, separator);
        return "custom".equalsIgnoreCase(namespace)
                || namespace.equalsIgnoreCase(workspace.getWorkspaceSettings().getModID());
    }

    private static @Nullable String stripCustomNamespace(Workspace workspace, String raw) {
        if (raw.startsWith("CUSTOM:"))
            return raw.substring("CUSTOM:".length());
        int separator = raw.indexOf(':');
        if (separator < 0)
            return raw;
        String namespace = raw.substring(0, separator);
        if ("custom".equalsIgnoreCase(namespace) || namespace.equalsIgnoreCase(workspace.getWorkspaceSettings().getModID()))
            return raw.substring(separator + 1);
        return null;
    }

    private static List<GeneratorFile> previewGeneratedOutputs(MCreator mcreator, Enchantment enchantment) {
        List<GeneratorFile> files = BridgeElementCreation.dryRunGeneratedOutputs(mcreator, enchantment,
                "basic enchantment");
        if (files.isEmpty())
            throw new IllegalArgumentException("The active generator emits no output for basic enchantment elements");
        BridgeElementCreation.rejectExistingGeneratedOutputs(mcreator.getWorkspace(), files, "basic enchantment");
        return files;
    }

    private static void validateExpectedOutputs(ModElement modElement, List<GeneratorFile> preview) {
        boolean enchantmentOutput = false;
        for (GeneratorFile file : preview) {
            String path = file.getFile().getPath().replace(File.separatorChar, '/');
            if ((modElement.getRegistryName() + ".json").equals(file.getFile().getName())
                    && path.contains("/enchantment/"))
                enchantmentOutput = true;
        }
        if (!enchantmentOutput)
            throw new IllegalArgumentException("The active generator does not emit the expected enchantment JSON output");
    }

    private static void verifyGeneratedOutputs(List<GeneratorFile> previewFiles) throws IOException {
        for (GeneratorFile file : previewFiles) {
            File target = file.getFile();
            if (!target.isFile())
                throw new IllegalStateException("Basic enchantment generated-output verification failed; missing: "
                        + target.getAbsolutePath());
            String actual = Files.readString(target.toPath());
            if (!generatedContentsEqual(file, actual))
                throw new IllegalStateException("Basic enchantment generated-output verification failed; generated content differs from canonical generation preview: "
                        + target.getAbsolutePath());
        }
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


    private static void verifyManagedEnchantmentOutputs(MCreator mcreator, ModElement modElement,
            Enchantment enchantment) throws IOException {
        Workspace workspace = mcreator.getWorkspace();
        java.io.File resourceRoot = GeneratorUtils.getResourceRoot(workspace, workspace.getGeneratorConfiguration());
        if (resourceRoot == null)
            throw new IllegalStateException("Basic enchantment generated-output verification failed; the active generator has no resource root");
        String modid = workspace.getWorkspaceSettings().getModID();
        String registryName = modElement.getRegistryName();
        String enchantmentId = modid + ":" + registryName;
        java.io.File generatedFile = new java.io.File(resourceRoot,
                "data/" + modid + "/enchantment/" + registryName + ".json");
        if (!generatedFile.isFile())
            throw new IllegalStateException("Basic enchantment generated-output verification failed; missing generated enchantment JSON: "
                    + generatedFile.getAbsolutePath());
        JsonObject generated;
        try {
            generated = JsonParser.parseString(Files.readString(generatedFile.toPath())).getAsJsonObject();
        } catch (Exception e) {
            throw new IllegalStateException("Basic enchantment generated-output verification failed; generated enchantment JSON is invalid: "
                    + generatedFile.getAbsolutePath(), e);
        }
        if (generated.get("weight") == null || generated.get("weight").getAsInt() != enchantment.weight
                || generated.get("max_level") == null || generated.get("max_level").getAsInt() != enchantment.maxLevel
                || generated.get("anvil_cost") == null || generated.get("anvil_cost").getAsInt() != enchantment.anvilCost)
            throw new IllegalStateException("Basic enchantment generated-output verification failed; generated weight, level, or anvil cost does not match the canonical definition");
        if (generated.has("description") && generated.get("description").isJsonObject()
                && generated.getAsJsonObject("description").has("translate")) {
            String key = generated.getAsJsonObject("description").get("translate").getAsString();
            java.io.File langFile = new java.io.File(resourceRoot, "assets/" + modid + "/lang/en_us.json");
            if (!langFile.isFile())
                throw new IllegalStateException("Basic enchantment generated-output verification failed; missing localization file for " + key);
            try {
                JsonObject lang = JsonParser.parseString(Files.readString(langFile.toPath())).getAsJsonObject();
                if (!lang.has(key) || !enchantment.name.equals(lang.get(key).getAsString()))
                    throw new IllegalStateException("Basic enchantment generated-output verification failed; missing or mismatched localization value for " + key);
            } catch (IllegalStateException e) {
                throw e;
            } catch (Exception e) {
                throw new IllegalStateException("Basic enchantment generated-output verification failed; localization file is invalid: "
                        + langFile.getAbsolutePath(), e);
            }
        }
        verifyEnchantmentTag(resourceRoot, "tradeable", enchantmentId, enchantment.canVillagerTrade);
        verifyEnchantmentTag(resourceRoot, "curse", enchantmentId, enchantment.isCurse);
        verifyEnchantmentTag(resourceRoot, "on_random_loot", enchantmentId, enchantment.canGenerateInLootTables);
        verifyEnchantmentTag(resourceRoot, "treasure", enchantmentId, enchantment.isTreasureEnchantment);
        verifyEnchantmentTag(resourceRoot, "non_treasure", enchantmentId, !enchantment.isTreasureEnchantment);
    }

    private static void verifyEnchantmentTag(java.io.File resourceRoot, String tagName, String enchantmentId,
            boolean expected) throws IOException {
        java.io.File tagFile = new java.io.File(resourceRoot, "data/minecraft/tags/enchantment/" + tagName + ".json");
        boolean present = false;
        if (tagFile.isFile()) {
            try {
                JsonObject tag = JsonParser.parseString(Files.readString(tagFile.toPath())).getAsJsonObject();
                if (tag.has("values") && tag.get("values").isJsonArray()) {
                    for (JsonElement value : tag.getAsJsonArray("values")) {
                        if (value.isJsonPrimitive() && enchantmentId.equals(value.getAsString())) {
                            present = true;
                            break;
                        }
                    }
                }
            } catch (Exception e) {
                throw new IllegalStateException("Basic enchantment generated-output verification failed; enchantment tag is invalid: "
                        + tagFile.getAbsolutePath(), e);
            }
        }
        if (present != expected)
            throw new IllegalStateException("Basic enchantment generated-output verification failed; tag " + tagName
                    + (expected ? " does not contain " : " still contains ") + enchantmentId);
    }

    private static String displayName(@Nullable String input, @Nullable String elementName) {
        if (input != null && !input.isBlank())
            return input.trim();
        String base = elementName == null ? "Enchantment" : elementName.trim();
        return base.replaceAll("(?<!^)(?=[A-Z])", " ");
    }

    private static void validateText(String field, String value, int maxLength) {
        if (value.isEmpty() || value.length() > maxLength)
            throw new IllegalArgumentException(field + " must be 1-" + maxLength + " characters");
        if (value.indexOf('\n') >= 0 || value.indexOf('\r') >= 0)
            throw new IllegalArgumentException(field + " must be a single line");
    }

    private static String validateChoiceCaseInsensitive(String field, @Nullable String input, String defaultValue,
            Set<String> allowed) {
        if (input == null || input.isBlank())
            return defaultValue;
        String value = input.trim();
        for (String candidate : allowed) {
            if (candidate.equalsIgnoreCase(value))
                return candidate;
        }
        throw new IllegalArgumentException(field + " must be one of: " + String.join(", ", allowed));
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
