package net.mcreator.MCreatorMCP.bridge;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import net.mcreator.element.ModElementType;
import net.mcreator.element.parts.AchievementEntry;
import net.mcreator.element.parts.MItemBlock;
import net.mcreator.element.types.Achievement;
import net.mcreator.generator.GeneratorFile;
import net.mcreator.generator.GeneratorUtils;
import net.mcreator.generator.GeneratorWrapper;
import net.mcreator.generator.mapping.NameMapper;
import net.mcreator.minecraft.DataListEntry;
import net.mcreator.minecraft.DataListLoader;
import net.mcreator.minecraft.ElementUtil;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.workspace.resources.TextureType;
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

final class BridgeAdvancement {

    private static final Set<String> FRAME_TYPES = Set.of("task", "goal", "challenge");
    private static final Set<String> TRIGGER_TYPES = Set.of("custom", "tick", "item_in_inventory", "item_consumed",
            "item_with_duration_used", "block_placed", "biome_entered", "dimension_entered", "dimension_left",
            "recipe_crafted", "recipe_unlocked");
    private static final Set<String> ITEM_TRIGGERS = Set.of("item_in_inventory", "item_consumed",
            "item_with_duration_used");
    private static final Set<String> DIMENSION_TRIGGERS = Set.of("dimension_entered", "dimension_left");
    private static final Set<String> RECIPE_TRIGGERS = Set.of("recipe_crafted", "recipe_unlocked");
    private static final String ROOT_PARENT = "No parent: root";

    private BridgeAdvancement() {
    }

    static Map<String, Object> createAdvancement(MCreator mcreator, CreateAdvancementTool.Args input) throws Exception {
        if (input == null)
            throw new IllegalArgumentException("Input must not be null");
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.ADVANCEMENT))
            throw new IllegalArgumentException("The active generator does not support advancement elements");

        String elementName = BridgeElementCreation.prepareNewElement(mcreator, input.elementName,
                ModElementType.ADVANCEMENT);
        Preflight preflight = preflight(mcreator, input);

        ModElement modElement = new ModElement(workspace, elementName, ModElementType.ADVANCEMENT);
        Achievement advancement = buildAchievement(workspace, modElement, preflight);
        List<GeneratorFile> preview = previewGeneratedOutputs(mcreator, advancement);
        validateExpectedOutputs(modElement, preview);

        List<BridgeElementCreation.CreatedElement> createdElements = new ArrayList<>();
        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("displayName", advancement.achievementName);
        extra.put("description", advancement.achievementDescription);
        extra.put("frameType", advancement.achievementType);
        extra.put("parent", preflight.parent());
        extra.put("triggerType", preflight.trigger().type());
        extra.put("generatedOutputs", workspaceRelativePaths(workspace, preview));
        Map<String, Object> creationResult;
        try {
            creationResult = BridgeElementCreation.storeNewElement(mcreator, modElement, advancement, extra,
                    createdElements);
            verifyGeneratedOutputs(preview);
        } catch (Exception e) {
            int rolledBack = BridgeBossEncounter.rollbackCreatedElements(mcreator, createdElements, e);
            throw new IllegalStateException("Basic advancement creation failed; rolled back " + rolledBack
                    + " created element(s): " + e.getMessage(), e);
        }

        String advancementId = workspace.getWorkspaceSettings().getModID() + ":" + modElement.getRegistryName();
        Map<String, Object> result = new LinkedHashMap<>();
        result.putAll(creationResult);
        result.put("atomicRollback", true);
        result.put("advancementId", advancementId);
        result.put("grantCommand", "advancement grant @p only " + advancementId);
        result.put("revokeCommand", "advancement revoke @p only " + advancementId);
        return result;
    }

    private record Trigger(String type, @Nullable String item, @Nullable String block, @Nullable String biome,
            @Nullable String dimension, @Nullable String recipe, String xml) {
    }

    private record Preflight(String displayName, String description, String icon, String parent, String background,
            String frameType, boolean showToast, boolean announceToChat, boolean hidden, boolean disableDisplay,
            Trigger trigger, int rewardXP, @Nullable String rewardFunction, List<String> rewardLootTables,
            List<String> rewardRecipes) {
    }

    private static Preflight preflight(MCreator mcreator, CreateAdvancementTool.Args input) {
        Workspace workspace = mcreator.getWorkspace();
        String displayName = displayName(input.displayName, input.elementName);
        validateText("displayName", displayName, 256);
        String description = input.description == null || input.description.isBlank()
                ? "Complete the advancement" : input.description.trim();
        validateText("description", description, 512);

        boolean disableDisplay = input.disableDisplay != null && input.disableDisplay;
        if (disableDisplay) {
            if (input.frameType != null)
                throw new IllegalArgumentException("frameType is ignored when disableDisplay=true");
            if (input.showToast != null)
                throw new IllegalArgumentException("showToast is ignored when disableDisplay=true");
            if (input.announceToChat != null)
                throw new IllegalArgumentException("announceToChat is ignored when disableDisplay=true");
            if (input.hidden != null)
                throw new IllegalArgumentException("hidden is ignored when disableDisplay=true");
        }

        String parent = parentReference(workspace, input.parent);
        boolean root = ROOT_PARENT.equals(parent);
        if (!root && input.background != null)
            throw new IllegalArgumentException("background is ignored unless the advancement is a visible root advancement");
        if (disableDisplay && input.background != null)
            throw new IllegalArgumentException("background is ignored when disableDisplay=true");
        String background = root && !disableDisplay ? screenTexture(workspace, input.background) : "Default";

        Trigger trigger = trigger(workspace, input);
        int rewardXP = validateInt("rewardXP", input.rewardXP, 0, 0, 64000);
        String rewardFunction = optionalElementReference(workspace, input.rewardFunction, ModElementType.FUNCTION,
                "rewardFunction");
        List<String> rewardLootTables = elementReferenceList(workspace, input.rewardLootTables,
                ModElementType.LOOTTABLE, "rewardLootTables", 10);
        List<String> rewardRecipes = elementReferenceList(workspace, input.rewardRecipes, ModElementType.RECIPE,
                "rewardRecipes", 20);

        return new Preflight(displayName, description,
                concreteItemReference(workspace, input.icon, "icon", "Blocks.STONE#0"), parent, background,
                validateChoiceCaseInsensitive("frameType", input.frameType, "task", FRAME_TYPES),
                input.showToast == null || input.showToast,
                input.announceToChat == null || input.announceToChat,
                input.hidden != null && input.hidden, disableDisplay, trigger, rewardXP, rewardFunction,
                rewardLootTables, rewardRecipes);
    }

    private static Achievement buildAchievement(Workspace workspace, ModElement modElement, Preflight preflight) {
        Achievement advancement = new Achievement(modElement);
        advancement.achievementName = preflight.displayName();
        advancement.achievementDescription = preflight.description();
        advancement.achievementIcon = new MItemBlock(workspace, preflight.icon());
        advancement.background = preflight.background();
        advancement.disableDisplay = preflight.disableDisplay();
        advancement.showPopup = preflight.showToast();
        advancement.announceToChat = preflight.announceToChat();
        advancement.hideIfNotCompleted = preflight.hidden();
        advancement.rewardLoot = new ArrayList<>(preflight.rewardLootTables());
        advancement.rewardRecipes = new ArrayList<>(preflight.rewardRecipes());
        advancement.rewardFunction = preflight.rewardFunction();
        advancement.rewardXP = preflight.rewardXP();
        advancement.achievementType = preflight.frameType();
        advancement.parent = new AchievementEntry(workspace, preflight.parent());
        advancement.triggerxml = preflight.trigger().xml();
        return advancement;
    }

    private static Trigger trigger(Workspace workspace, CreateAdvancementTool.Args input) {
        String type = validateChoiceCaseInsensitive("triggerType", input.triggerType, "custom", TRIGGER_TYPES);
        if (!ITEM_TRIGGERS.contains(type) && input.triggerItem != null && !input.triggerItem.isBlank())
            throw new IllegalArgumentException("triggerItem is ignored unless triggerType is item_in_inventory, item_consumed, or item_with_duration_used");
        if (!"block_placed".equals(type) && input.triggerBlock != null && !input.triggerBlock.isBlank())
            throw new IllegalArgumentException("triggerBlock is ignored unless triggerType=block_placed");
        if (!"biome_entered".equals(type) && input.triggerBiome != null && !input.triggerBiome.isBlank())
            throw new IllegalArgumentException("triggerBiome is ignored unless triggerType=biome_entered");
        if (!DIMENSION_TRIGGERS.contains(type) && input.triggerDimension != null && !input.triggerDimension.isBlank())
            throw new IllegalArgumentException("triggerDimension is ignored unless triggerType is dimension_entered or dimension_left");
        if (!RECIPE_TRIGGERS.contains(type) && input.triggerRecipe != null && !input.triggerRecipe.isBlank())
            throw new IllegalArgumentException("triggerRecipe is ignored unless triggerType is recipe_crafted or recipe_unlocked");

        String item = null;
        String block = null;
        String biome = null;
        String dimension = null;
        String recipe = null;
        String body;
        switch (type) {
        case "custom" -> body = "<shadow type=\"custom_trigger\"></shadow>";
        case "tick" -> body = block("tick", "");
        case "item_in_inventory", "item_consumed", "item_with_duration_used" -> {
            item = concreteItemReference(workspace, input.triggerItem, "triggerItem", "Blocks.STONE#0");
            body = block(type, value("item", "mcitem_all", field("value", item)));
        }
        case "block_placed" -> {
            block = BridgeDimension.requiredBlock(workspace, input.triggerBlock, "Blocks.STONE#0", "triggerBlock")
                    .getUnmappedValue();
            body = block(type, value("block", "mcitem_allblocks", field("value", block)));
        }
        case "biome_entered" -> {
            biome = biomeReference(workspace, input.triggerBiome, "triggerBiome", "plains");
            body = block(type, field("biome", biome));
        }
        case "dimension_entered", "dimension_left" -> {
            dimension = dimensionReference(workspace, input.triggerDimension, "triggerDimension", "Surface");
            body = block(type, field("dimension", dimension));
        }
        case "recipe_crafted", "recipe_unlocked" -> {
            recipe = recipeResourceReference(workspace, input.triggerRecipe, "triggerRecipe");
            body = block(type, field("recipe", recipe));
        }
        default -> throw new IllegalArgumentException("triggerType must be one of: " + String.join(", ", TRIGGER_TYPES));
        }
        String xml = "<xml xmlns=\"https://developers.google.com/blockly/xml\"><block type=\"advancement_trigger\" deletable=\"false\" x=\"40\" y=\"80\"><next>"
                + body + "</next></block></xml>";
        return new Trigger(type, item, block, biome, dimension, recipe, xml);
    }

    private static String parentReference(Workspace workspace, @Nullable String input) {
        if (input == null || input.isBlank() || "none".equalsIgnoreCase(input.trim())
                || "root".equalsIgnoreCase(input.trim()) || ROOT_PARENT.equalsIgnoreCase(input.trim()))
            return ROOT_PARENT;
        String raw = input.trim();
        String customCandidate = stripCustomNamespace(workspace, raw);
        if (customCandidate != null) {
            ModElement element = findElementOfType(workspace, customCandidate, ModElementType.ADVANCEMENT);
            if (element != null)
                return "CUSTOM:" + element.getName();
            if (hasExplicitCustomNamespace(workspace, raw))
                throw new IllegalArgumentException("parent references missing custom advancement element: " + raw);
        }

        String candidate = raw.startsWith("minecraft:") ? raw.substring("minecraft:".length()) : raw;
        for (DataListEntry entry : ElementUtil.loadAllAchievements(workspace)) {
            String name = entry.getName();
            if (!name.startsWith("CUSTOM:") && name.equalsIgnoreCase(candidate))
                return name;
        }
        throw new IllegalArgumentException("parent advancement not found or unsupported in the active generator: " + raw
                + "; use No parent: root, a vanilla advancement path, or an existing custom advancement element");
    }

    private static String biomeReference(Workspace workspace, @Nullable String input, String field,
            String defaultValue) {
        String raw = input == null || input.isBlank() ? defaultValue : input.trim();
        String customCandidate = stripCustomNamespace(workspace, raw);
        boolean explicitCustom = hasExplicitCustomNamespace(workspace, raw);
        if (explicitCustom && customCandidate != null) {
            ModElement element = findElementOfType(workspace, customCandidate, ModElementType.BIOME);
            if (element != null)
                return "CUSTOM:" + element.getName();
            throw new IllegalArgumentException(field + " references missing custom biome element: " + raw);
        }
        String candidate = raw.startsWith("minecraft:") ? raw.substring("minecraft:".length()) : raw;
        for (DataListEntry entry : ElementUtil.loadAllBiomes(workspace)) {
            String name = entry.getName();
            if (!name.startsWith("CUSTOM:") && name.equalsIgnoreCase(candidate))
                return name;
        }
        Map<?, ?> biomeMappings = workspace.getGenerator().getMappings().getMapping("biomes");
        if (biomeMappings != null) {
            for (DataListEntry entry : ElementUtil.loadAllBiomes(workspace)) {
                String name = entry.getName();
                Object mapped = biomeMappings.get(name);
                if (!name.startsWith("CUSTOM:") && mapped != null
                        && (raw.equalsIgnoreCase(mapped.toString()) || candidate.equalsIgnoreCase(mapped.toString())))
                    return name;
            }
        }
        if (customCandidate != null) {
            ModElement element = findElementOfType(workspace, customCandidate, ModElementType.BIOME);
            if (element != null)
                return "CUSTOM:" + element.getName();
        }
        throw new IllegalArgumentException(field + " biome not found or unsupported in the active generator: " + raw);
    }

    private static String dimensionReference(Workspace workspace, @Nullable String input, String field,
            String defaultValue) {
        String raw = input == null || input.isBlank() ? defaultValue : input.trim();
        String customCandidate = stripCustomNamespace(workspace, raw);
        boolean explicitCustom = hasExplicitCustomNamespace(workspace, raw);
        if (explicitCustom && customCandidate != null) {
            ModElement element = findElementOfType(workspace, customCandidate, ModElementType.DIMENSION);
            if (element != null)
                return "CUSTOM:" + element.getName();
            throw new IllegalArgumentException(field + " references missing custom dimension element: " + raw);
        }
        String normalized = raw.toLowerCase(Locale.ROOT);
        String key = switch (normalized) {
        case "surface", "overworld", "minecraft:overworld" -> "Surface";
        case "nether", "the_nether", "minecraft:the_nether" -> "Nether";
        case "end", "the_end", "minecraft:the_end" -> "End";
        default -> null;
        };
        if (key != null) {
            String mapped = new NameMapper(workspace, "dimensions").getMapping(key, 1);
            if (mapped == null || mapped.isBlank())
                throw new IllegalArgumentException(field + " dimension is unsupported in the active generator: " + key);
            return key;
        }
        if (customCandidate != null) {
            ModElement element = findElementOfType(workspace, customCandidate, ModElementType.DIMENSION);
            if (element != null)
                return "CUSTOM:" + element.getName();
        }
        throw new IllegalArgumentException(field + " dimension not found: " + raw
                + "; use Surface/overworld, Nether, End, or an existing custom dimension element");
    }

    private static String recipeResourceReference(Workspace workspace, @Nullable String input, String field) {
        if (input == null || input.isBlank())
            throw new IllegalArgumentException(field + " is required for recipe triggers and must reference an existing workspace recipe element");
        String raw = input.trim();
        GeneratorWrapper generatorWrapper = new GeneratorWrapper(workspace.getGenerator());
        ModElement element = null;
        for (ModElement candidate : workspace.getModElementsByType(ModElementType.RECIPE)) {
            if (raw.equalsIgnoreCase(generatorWrapper.getResourceLocationForModElement(candidate))) {
                element = candidate;
                break;
            }
        }
        if (element == null && !hasExplicitResourceNamespace(raw)) {
            String customCandidate = stripCustomNamespace(workspace, raw);
            if (customCandidate != null)
                element = findElementOfType(workspace, customCandidate, ModElementType.RECIPE);
        }
        if (element == null)
            throw new IllegalArgumentException(field + " references missing workspace recipe element: " + raw);
        requireGeneratorSupports(workspace, ModElementType.RECIPE, field);
        validateGeneratedDataReference(workspace, element, ModElementType.RECIPE, field);
        return generatorWrapper.getResourceLocationForModElement(element);
    }

    private static @Nullable String optionalElementReference(Workspace workspace, @Nullable String input,
            ModElementType<?> type, String field) {
        if (input == null || input.isBlank())
            return null;
        String customCandidate = stripCustomNamespace(workspace, input.trim());
        if (customCandidate == null)
            customCandidate = input.trim();
        ModElement element = findElementOfType(workspace, customCandidate, type);
        if (element == null)
            throw new IllegalArgumentException(field + " references missing " + type.getRegistryName()
                    + " element: " + input);
        requireGeneratorSupports(workspace, type, field);
        validateGeneratedDataReference(workspace, element, type, field);
        return element.getName();
    }

    private static void validateGeneratedDataReference(Workspace workspace, ModElement element, ModElementType<?> type,
            String field) {
        String dataFolder;
        String extension;
        if (type == ModElementType.FUNCTION) {
            dataFolder = "function";
            extension = ".mcfunction";
        } else if (type == ModElementType.LOOTTABLE) {
            dataFolder = "loot_table";
            extension = ".json";
        } else if (type == ModElementType.RECIPE) {
            dataFolder = "recipe";
            extension = ".json";
        } else {
            return;
        }
        String resourceLocation = new GeneratorWrapper(workspace.getGenerator()).getResourceLocationForModElement(element);
        int separator = resourceLocation.indexOf(':');
        if (separator <= 0 || separator == resourceLocation.length() - 1)
            throw new IllegalArgumentException(field + " references an element with an invalid generated resource location: "
                    + resourceLocation);
        java.io.File resourceRoot = GeneratorUtils.getResourceRoot(workspace, workspace.getGeneratorConfiguration());
        if (resourceRoot == null)
            throw new IllegalArgumentException(field + " cannot validate generated data output because the active generator has no resource root");
        java.io.File generated = new java.io.File(resourceRoot, "data/" + resourceLocation.substring(0, separator)
                + "/" + dataFolder + "/" + resourceLocation.substring(separator + 1) + extension);
        if (!generated.isFile())
            throw new IllegalArgumentException(field + " references " + element.getName()
                    + ", but its generated data output is missing; regenerate that element before using it as an advancement reward or trigger: "
                    + workspace.getFolderManager().getPathInWorkspace(generated));
    }

    private static List<String> elementReferenceList(Workspace workspace, @Nullable List<String> input,
            ModElementType<?> type, String field, int max) {
        if (input == null)
            return List.of();
        if (input.size() > max)
            throw new IllegalArgumentException(field + " supports at most " + max + " references");
        List<String> result = new ArrayList<>();
        Set<String> unique = new HashSet<>();
        for (int i = 0; i < input.size(); i++) {
            String value = optionalElementReference(workspace, input.get(i), type, field + "[" + i + "]");
            if (value == null)
                throw new IllegalArgumentException(field + "[" + i + "] must not be blank");
            if (!unique.add(value.toLowerCase(Locale.ROOT)))
                throw new IllegalArgumentException(field + " contains duplicate element reference: " + input.get(i));
            result.add(value);
        }
        return result;
    }

    private static void requireGeneratorSupports(Workspace workspace, ModElementType<?> type, String field) {
        if (!workspace.getGenerator().getGeneratorStats().isModElementTypeCovered(type))
            throw new IllegalArgumentException(field + " references an element type unsupported by the active generator: "
                    + type.getRegistryName());
    }

    private static String concreteItemReference(Workspace workspace, @Nullable String input, String field,
            String defaultValue) {
        String raw = input == null || input.isBlank() ? defaultValue : input.trim();
        String normalized = BridgeGuiCreation.normalizeItemBlockReference(workspace, raw, field);
        if (normalized.isBlank() || normalized.equalsIgnoreCase("Blocks.AIR") || normalized.equalsIgnoreCase("Items.AIR")
                || normalized.equalsIgnoreCase("Blocks.VOID_AIR") || normalized.equalsIgnoreCase("Blocks.CAVE_AIR"))
            throw new IllegalArgumentException(field + " must reference a concrete item or item-form block, not air");
        MItemBlock reference = new MItemBlock(workspace, normalized);
        if (reference.isTag() || normalized.startsWith("TAG:"))
            throw new IllegalArgumentException(field + " must reference a concrete item or item-form block, not a tag");
        if (normalized.startsWith("CUSTOM:")) {
            ModElement element = resolveCustomElement(workspace, normalized.substring("CUSTOM:".length()));
            if (element == null)
                throw new IllegalArgumentException(field + " references missing custom item/block element: " + raw);
            if (!workspace.getGenerator().getGeneratorStats().isModElementTypeCovered(element.getType()))
                throw new IllegalArgumentException(field + " references a custom element type unsupported by the active generator: "
                        + element.getType().getRegistryName());
        } else {
            Map<String, DataListEntry> blocksitems = DataListLoader.loadDataMap("blocksitems");
            DataListEntry entry = blocksitems == null ? null : blocksitems.get(normalized);
            if (entry == null || !entry.isSupportedInWorkspace(workspace))
                throw new IllegalArgumentException(field + " references an item/block unavailable in the active generator: "
                        + raw + " (" + normalized + "); choose an item mapped by this generator");
        }
        return normalized;
    }

    private static @Nullable ModElement resolveCustomElement(Workspace workspace, String name) {
        ModElement direct = findModElementAlias(workspace, name);
        if (direct != null)
            return direct;
        int separator = name.lastIndexOf('.');
        while (separator > 0) {
            ModElement element = findModElementAlias(workspace, name.substring(0, separator));
            if (element != null)
                return element;
            separator = name.lastIndexOf('.', separator - 1);
        }
        return null;
    }

    private static @Nullable ModElement findElementOfType(Workspace workspace, String input, ModElementType<?> type) {
        for (ModElement element : workspace.getModElementsByType(type)) {
            if (element.getName().equalsIgnoreCase(input) || element.getRegistryName().equalsIgnoreCase(input))
                return element;
        }
        return null;
    }

    private static @Nullable ModElement findModElementAlias(Workspace workspace, String input) {
        for (ModElement element : workspace.getModElements()) {
            if (element.getName().equalsIgnoreCase(input) || element.getRegistryName().equalsIgnoreCase(input))
                return element;
        }
        return null;
    }


    private static boolean hasExplicitResourceNamespace(String raw) {
        int separator = raw.indexOf(':');
        if (separator < 0)
            return false;
        return !"custom".equalsIgnoreCase(raw.substring(0, separator));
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

    private static String screenTexture(Workspace workspace, @Nullable String input) {
        if (input == null || input.isBlank() || "Default".equalsIgnoreCase(input.trim()))
            return "Default";
        String value = input.trim();
        if (value.endsWith(".png"))
            value = value.substring(0, value.length() - 4);
        if (value.isEmpty() || value.contains("/") || value.contains("\\") || value.contains(":"))
            throw new IllegalArgumentException("background must be a simple workspace screen texture name without .png");
        if (!workspace.getFolderManager().getTextureFile(value, TextureType.SCREEN).isFile())
            throw new IllegalArgumentException("background screen texture does not exist in the workspace: " + input);
        return value + ".png";
    }

    private static List<GeneratorFile> previewGeneratedOutputs(MCreator mcreator, Achievement advancement) {
        List<GeneratorFile> files = BridgeElementCreation.dryRunGeneratedOutputs(mcreator, advancement,
                "basic advancement");
        if (files.isEmpty())
            throw new IllegalArgumentException("The active generator emits no output for basic advancement elements");
        BridgeElementCreation.rejectExistingGeneratedOutputs(mcreator.getWorkspace(), files, "basic advancement");
        return files;
    }

    private static void validateExpectedOutputs(ModElement modElement, List<GeneratorFile> preview) {
        boolean advancementOutput = false;
        for (GeneratorFile file : preview) {
            String path = file.getFile().getPath().replace(File.separatorChar, '/');
            if ((modElement.getRegistryName() + ".json").equals(file.getFile().getName())
                    && path.contains("/advancement/"))
                advancementOutput = true;
        }
        if (!advancementOutput)
            throw new IllegalArgumentException("The active generator does not emit the expected advancement JSON output");
    }

    private static void verifyGeneratedOutputs(List<GeneratorFile> previewFiles) throws IOException {
        for (GeneratorFile file : previewFiles) {
            File target = file.getFile();
            if (!target.isFile())
                throw new IllegalStateException("Basic advancement generated-output verification failed; missing: "
                        + target.getAbsolutePath());
            String actual = Files.readString(target.toPath());
            if (!generatedContentsEqual(file, actual))
                throw new IllegalStateException("Basic advancement generated-output verification failed; generated content differs from canonical generation preview: "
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

    private static String displayName(@Nullable String input, @Nullable String elementName) {
        if (input != null && !input.isBlank())
            return input.trim();
        String base = elementName == null ? "Advancement" : elementName.trim();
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

    private static String block(String type, String body) {
        return "<block type=\"" + type + "\">" + body + "</block>";
    }

    private static String value(String name, String blockType, String inner) {
        return "<value name=\"" + name + "\">" + block(blockType, inner) + "</value>";
    }

    private static String field(String name, String value) {
        return "<field name=\"" + name + "\">" + escapeXml(value) + "</field>";
    }

    private static String escapeXml(@Nullable String value) {
        if (value == null)
            return "";
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;");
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
