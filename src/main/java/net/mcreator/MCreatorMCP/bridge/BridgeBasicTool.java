package net.mcreator.MCreatorMCP.bridge;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import net.mcreator.element.ModElementType;
import net.mcreator.element.parts.MItemBlock;
import net.mcreator.element.parts.TabEntry;
import net.mcreator.element.parts.TextureHolder;
import net.mcreator.element.parts.procedure.LogicProcedure;
import net.mcreator.element.parts.procedure.Procedure;
import net.mcreator.element.parts.procedure.StringListProcedure;
import net.mcreator.element.types.Tool;
import net.mcreator.generator.GeneratorFile;
import net.mcreator.generator.GeneratorUtils;
import net.mcreator.generator.TagsUtils;
import net.mcreator.generator.mapping.NameMapper;
import net.mcreator.minecraft.DataListEntry;
import net.mcreator.minecraft.DataListLoader;
import net.mcreator.minecraft.ElementUtil;
import net.mcreator.minecraft.MCItem;
import net.mcreator.minecraft.TagType;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.workspace.resources.TextureType;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.elements.ModElement;
import net.mcreator.workspace.elements.TagElement;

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
import java.util.regex.Pattern;

final class BridgeBasicTool {

    private static final Set<String> RARITIES = Set.of("COMMON", "UNCOMMON", "RARE", "EPIC");
    private static final Set<String> HARVEST_TIERS = Set.of("WOOD", "STONE", "IRON", "DIAMOND", "GOLD", "NETHERITE");
    private static final Pattern RESOURCE_ID = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");

    private enum ToolKind {
        SWORD("Sword", "Sword", 5.0, 1.6, 1.0, List.of("swords")),
        PICKAXE("Pickaxe", "Pickaxe", 3.0, 1.2, 6.0, List.of("pickaxes")),
        AXE("Axe", "Axe", 7.0, 0.9, 6.0, List.of("axes")),
        SHOVEL("Shovel", "Spade", 3.5, 1.0, 6.0, List.of("shovels")),
        HOE("Hoe", "Hoe", 1.0, 2.0, 6.0, List.of("hoes")),
        MULTI_TOOL("MultiTool", "MultiTool", 4.0, 1.6, 6.0, List.of("pickaxes", "axes", "swords"));

        private final String inputName;
        private final String mcreatorName;
        private final double defaultDamage;
        private final double defaultAttackSpeed;
        private final double defaultEfficiency;
        private final List<String> vanillaTagNames;

        ToolKind(String inputName, String mcreatorName, double defaultDamage, double defaultAttackSpeed,
                double defaultEfficiency, List<String> vanillaTagNames) {
            this.inputName = inputName;
            this.mcreatorName = mcreatorName;
            this.defaultDamage = defaultDamage;
            this.defaultAttackSpeed = defaultAttackSpeed;
            this.defaultEfficiency = defaultEfficiency;
            this.vanillaTagNames = vanillaTagNames;
        }
    }

    private BridgeBasicTool() {
    }

    static Map<String, Object> createTool(MCreator mcreator, CreateToolTool.Args input) throws Exception {
        return createTool(mcreator, input, null);
    }

    static Map<String, Object> createTool(MCreator mcreator, CreateToolTool.Args input,
            @Nullable List<BridgeElementCreation.CreatedElement> composedCreatedElements) throws Exception {
        if (input == null)
            throw new IllegalArgumentException("Input must not be null");
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.TOOL))
            throw new IllegalArgumentException("The active generator does not support tool elements");

        String elementName = BridgeElementCreation.prepareNewElement(mcreator, input.elementName, ModElementType.TOOL);
        Preflight preflight = preflight(mcreator, input);
        validateRegistrationCollisions(workspace, elementName);

        ModElement modElement = new ModElement(workspace, elementName, ModElementType.TOOL);
        RepairTagTarget repairTagTarget = repairTagTarget(workspace, modElement);
        validateRepairTagTargetAvailable(repairTagTarget, input.reuseEmptyRepairTag != null && input.reuseEmptyRepairTag);
        validateSharedToolTagFiles(workspace, preflight.kind());
        Tool tool = buildTool(workspace, modElement, preflight);
        List<GeneratorFile> preview = previewGeneratedOutputs(mcreator, tool);
        validateExpectedOutputs(modElement, preview);

        List<BridgeElementCreation.CreatedElement> createdElements = composedCreatedElements == null
                ? new ArrayList<>() : composedCreatedElements;
        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("displayName", tool.name);
        extra.put("texture", tool.texture.getRawTextureName());
        extra.put("toolType", preflight.kind().inputName);
        extra.put("creativeTab", preflight.creativeTab().getUnmappedValue());
        extra.put("usageCount", tool.usageCount);
        extra.put("efficiency", tool.efficiency);
        extra.put("attackSpeed", tool.attackSpeed);
        extra.put("damageVsEntity", tool.damageVsEntity);
        extra.put("enchantability", tool.enchantability);
        extra.put("blockDropsTier", tool.blockDropsTier);
        extra.put("repairItems", preflight.repairItems());
        extra.put("generatedOutputs", workspaceRelativePaths(workspace, preview));
        Map<String, Object> creationResult;
        try {
            creationResult = BridgeElementCreation.storeNewElement(mcreator, modElement, tool, extra, createdElements);
            verifyGeneratedOutputs(preview);
            verifyManagedToolOutputs(mcreator, modElement, tool, preflight, preview);
        } catch (Exception e) {
            int rolledBack = BridgeBossEncounter.rollbackCreatedElements(mcreator, createdElements, e);
            rollbackRepairTag(workspace, repairTagTarget, e);
            throw new IllegalStateException("Basic tool creation failed; rolled back " + rolledBack
                    + " created element(s): " + e.getMessage(), e);
        }

        String registryName = modElement.getRegistryName();
        String itemId = workspace.getWorkspaceSettings().getModID() + ":" + registryName;
        Map<String, Object> result = new LinkedHashMap<>();
        result.putAll(creationResult);
        result.put("atomicRollback", true);
        result.put("toolItemId", itemId);
        result.put("giveCommand", "give @p " + itemId);
        return result;
    }

    private record RepairTagTarget(TagElement tagElement, TagElement modNamespaceTagElement,
            @Nullable File tagFile, boolean tagElementExisted, boolean tagElementEmpty,
            boolean modNamespaceTagElementExisted, boolean modNamespaceTagElementEmpty,
            boolean fileExisted, boolean fileEmpty, byte[] fileContents) {
    }

    private record Preflight(String displayName, TextureHolder texture, @Nullable TextureHolder guiTexture,
            ToolKind kind, TabEntry creativeTab, List<String> specialInformation, String rarity, int usageCount,
            double efficiency, double attackSpeed, int enchantability, double damageVsEntity, String blockDropsTier,
            boolean immuneToFire, List<String> repairItems, boolean stayInGridWhenCrafting, boolean damageOnCrafting) {
    }

    private static Preflight preflight(MCreator mcreator, CreateToolTool.Args input) {
        Workspace workspace = mcreator.getWorkspace();
        ToolKind kind = toolKind(input.toolType);
        String displayName = displayName(input.displayName, input.elementName);
        validateDisplayName(displayName);
        int usageCount = validateInt("usageCount", input.usageCount, 450, 0, 128000);
        boolean stayInGridWhenCrafting = input.stayInGridWhenCrafting != null && input.stayInGridWhenCrafting;
        boolean damageOnCrafting = input.damageOnCrafting != null && input.damageOnCrafting;
        if (damageOnCrafting && !stayInGridWhenCrafting)
            throw new IllegalArgumentException("damageOnCrafting requires stayInGridWhenCrafting=true so the tool remains in the crafting grid");
        if (damageOnCrafting && usageCount <= 0)
            throw new IllegalArgumentException("damageOnCrafting requires usageCount above zero so the tool has durability to consume");
        List<String> repairItems = repairItemReferences(workspace, input.repairItems);
        return new Preflight(displayName, requiredTexture(workspace, input.texture, "texture"),
                optionalTexture(workspace, input.guiTexture, "guiTexture"), kind,
                creativeTab(workspace, input.creativeTab), validateSpecialInformation(input.specialInformation),
                validateChoice("rarity", input.rarity, "COMMON", RARITIES), usageCount,
                validateDouble("efficiency", input.efficiency, kind.defaultEfficiency, 0, 1024),
                validateDouble("attackSpeed", input.attackSpeed, kind.defaultAttackSpeed, 0, 1024),
                validateInt("enchantability", input.enchantability, 10, 1, 128000),
                validateDouble("damageVsEntity", input.damageVsEntity, kind.defaultDamage, 1, 1024),
                validateChoice("blockDropsTier", input.blockDropsTier, "IRON", HARVEST_TIERS),
                input.immuneToFire != null && input.immuneToFire, repairItems,
                stayInGridWhenCrafting, damageOnCrafting);
    }

    private static Tool buildTool(Workspace workspace, ModElement modElement, Preflight preflight) {
        Tool tool = new Tool(modElement);
        tool.toolType = preflight.kind().mcreatorName;
        tool.renderType = 0;
        tool.blockingRenderType = 0;
        tool.texture = preflight.texture();
        tool.customModelName = "Normal";
        tool.blockingModelName = "Normal blocking";
        tool.guiTexture = preflight.guiTexture() == null ? new TextureHolder(workspace, "") : preflight.guiTexture();
        tool.name = preflight.displayName();
        tool.rarity = preflight.rarity();
        tool.specialInformation = new StringListProcedure(null, preflight.specialInformation());
        tool.creativeTabs = new ArrayList<>(List.of(preflight.creativeTab()));
        tool.efficiency = preflight.efficiency();
        tool.attackSpeed = preflight.attackSpeed();
        tool.enchantability = preflight.enchantability();
        tool.damageVsEntity = preflight.damageVsEntity();
        tool.usageCount = preflight.usageCount();
        tool.glowCondition = new LogicProcedure(null, false);
        tool.repairItems = new ArrayList<>();
        for (String repairItem : preflight.repairItems())
            tool.repairItems.add(new MItemBlock(workspace, repairItem));
        tool.immuneToFire = preflight.immuneToFire();
        tool.blockDropsTier = preflight.blockDropsTier();
        tool.additionalDropCondition = new Procedure(null);
        tool.blocksAffected = new ArrayList<>();
        tool.attributeModifiers = new ArrayList<>();
        tool.stayInGridWhenCrafting = preflight.stayInGridWhenCrafting();
        tool.damageOnCrafting = preflight.damageOnCrafting();
        tool.onRightClickedInAir = new Procedure(null);
        tool.onRightClickedOnBlock = new Procedure(null);
        tool.onCrafted = new Procedure(null);
        tool.onEntityHitWith = new Procedure(null);
        tool.onItemInInventoryTick = new Procedure(null);
        tool.onItemInUseTick = new Procedure(null);
        tool.onBlockDestroyedWithTool = new Procedure(null);
        tool.onEntitySwing = new Procedure(null);
        tool.onDroppedByPlayer = new Procedure(null);
        tool.onItemEntityDestroyed = new Procedure(null);
        return tool;
    }

    private static RepairTagTarget repairTagTarget(Workspace workspace, ModElement modElement) throws IOException {
        TagElement tagElement = TagElement.fromString("ITEMS:" + workspace.getWorkspaceSettings().getModID() + ":"
                + modElement.getRegistryName() + "_repair_items");
        TagElement modNamespaceTagElement = TagElement.fromString("ITEMS:mod:" + modElement.getRegistryName()
                + "_repair_items");
        File tagFile = TagsUtils.getTagFileFor(workspace, tagElement);
        boolean fileExisted = tagFile != null && tagFile.exists();
        boolean regularFile = tagFile != null && tagFile.isFile();
        byte[] fileContents = regularFile ? Files.readAllBytes(tagFile.toPath()) : new byte[0];
        return new RepairTagTarget(tagElement, modNamespaceTagElement, tagFile,
                workspace.getTagElements().containsKey(tagElement), tagEntriesEmpty(workspace, tagElement),
                workspace.getTagElements().containsKey(modNamespaceTagElement),
                tagEntriesEmpty(workspace, modNamespaceTagElement), fileExisted,
                regularFile && emptyTagFileContents(fileContents), fileContents);
    }

    private static boolean tagEntriesEmpty(Workspace workspace, TagElement tagElement) {
        List<?> entries = workspace.getTagElements().get(tagElement);
        return entries == null || entries.isEmpty();
    }

    private static boolean emptyTagFileContents(byte[] contents) {
        try {
            JsonElement parsed = JsonParser.parseString(new String(contents, java.nio.charset.StandardCharsets.UTF_8));
            if (!parsed.isJsonObject())
                return false;
            JsonObject object = parsed.getAsJsonObject();
            JsonElement values = object.get("values");
            JsonElement replace = object.get("replace");
            return object.entrySet().size() == 2 && replace != null && replace.isJsonPrimitive()
                    && replace.getAsJsonPrimitive().isBoolean() && !replace.getAsBoolean()
                    && values != null && values.isJsonArray() && values.getAsJsonArray().size() == 0;
        } catch (Exception e) {
            return false;
        }
    }

    private static void validateRepairTagTargetAvailable(RepairTagTarget target, boolean reuseEmptyRepairTag) {
        boolean workspaceCollision = target.tagElementExisted() && !target.tagElementEmpty()
                || target.modNamespaceTagElementExisted() && !target.modNamespaceTagElementEmpty();
        if (workspaceCollision)
            throw new IllegalArgumentException("Tool repair tag already exists and would be modified: "
                    + target.tagElement().resourcePath());
        if (target.fileExisted() && !target.fileEmpty())
            throw new IllegalArgumentException("Tool repair-tag output already exists and would be overwritten: "
                    + target.tagFile().getPath());
        boolean emptyTargetExists = target.tagElementExisted() && target.tagElementEmpty()
                || target.modNamespaceTagElementExisted() && target.modNamespaceTagElementEmpty()
                || target.fileExisted() && target.fileEmpty();
        if (emptyTargetExists && !reuseEmptyRepairTag)
            throw new IllegalArgumentException("Empty tool repair tag already exists and would be reused: "
                    + target.tagElement().resourcePath()
                    + "; remove it first or pass reuseEmptyRepairTag=true only when it is a generated empty leftover");
    }

    private static void rollbackRepairTag(Workspace workspace, RepairTagTarget target, Exception cause) {
        restoreTagElement(workspace, target.tagElement(), target.tagElementExisted(), cause);
        restoreTagElement(workspace, target.modNamespaceTagElement(), target.modNamespaceTagElementExisted(), cause);
        if (target.tagFile() != null) {
            try {
                if (target.fileExisted()) {
                    File parent = target.tagFile().getParentFile();
                    if (parent != null)
                        Files.createDirectories(parent.toPath());
                    Files.write(target.tagFile().toPath(), target.fileContents());
                } else {
                    Files.deleteIfExists(target.tagFile().toPath());
                    File parent = target.tagFile().getParentFile();
                    if (parent != null && parent.isDirectory()) {
                        File[] children = parent.listFiles();
                        if (children != null && children.length == 0)
                            Files.deleteIfExists(parent.toPath());
                    }
                }
            } catch (IOException rollbackFailure) {
                cause.addSuppressed(rollbackFailure);
            }
        }
    }

    private static void restoreTagElement(Workspace workspace, TagElement tagElement, boolean existed,
            Exception cause) {
        try {
            if (existed) {
                if (!workspace.getTagElements().containsKey(tagElement))
                    workspace.addTagElement(tagElement);
                List<?> tagEntries = workspace.getTagElements().get(tagElement);
                if (tagEntries != null && !tagEntries.isEmpty())
                    tagEntries.clear();
            } else {
                workspace.removeTagElement(tagElement);
            }
        } catch (Exception rollbackFailure) {
            cause.addSuppressed(rollbackFailure);
        }
    }

    private static void validateRegistrationCollisions(Workspace workspace, String elementName) {
        String modid = workspace.getWorkspaceSettings().getModID();
        String targetId = modid + ":" + new ModElement(workspace, elementName, ModElementType.TOOL).getRegistryName();
        for (ModElement element : workspace.getModElements()) {
            if ("code".equals(element.getTypeString()) && targetId.equals(modid + ":" + element.getRegistryName()))
                throw new IllegalArgumentException("Tool registry id " + targetId
                        + " conflicts with custom Java element " + element.getName()
                        + "; custom Java may register item registry entries opaquely");
            for (MCItem mcItem : element.getMCItems()) {
                String type = mcItem.getType() == null ? "" : mcItem.getType().toLowerCase(Locale.ROOT);
                if ("block_without_item".equals(type) || (!type.contains("item") && !type.contains("block")))
                    continue;
                String itemId = runtimeItemIdentifier(workspace, mcItem.getName());
                if (targetId.equals(itemId))
                    throw new IllegalArgumentException("Tool registry id " + itemId
                            + " conflicts with existing item-providing element " + element.getName());
            }
        }
    }

    private static @Nullable String runtimeItemIdentifier(Workspace workspace, String normalized) {
        if (normalized.startsWith("CUSTOM:") || normalized.startsWith("TAG:"))
            return customRuntimeItemIdentifier(workspace, normalized);
        String mapped = new NameMapper(workspace, "blocksitems").getMapping(normalized, 1);
        if (mapped == null || mapped.isBlank() || mapped.startsWith("#"))
            return null;
        if (!mapped.contains(":"))
            mapped = "minecraft:" + mapped;
        return RESOURCE_ID.matcher(mapped).matches() ? mapped : null;
    }

    private static @Nullable String customRuntimeItemIdentifier(Workspace workspace, String normalized) {
        if (!normalized.startsWith("CUSTOM:"))
            return null;
        String modid = workspace.getWorkspaceSettings().getModID();
        String custom = normalized.substring("CUSTOM:".length());
        String elementPart = custom;
        String suffix = null;
        int dot = custom.indexOf('.');
        if (dot >= 0) {
            elementPart = custom.substring(0, dot);
            suffix = custom.substring(dot + 1);
        }
        ModElement element = workspace.getModElementByName(elementPart);
        if (element == null)
            return null;
        if (suffix != null) {
            suffix = suffix.toLowerCase(Locale.ROOT).replace('.', '_');
            if (element.getType() == ModElementType.ARMOR) {
                if ("body".equals(suffix))
                    suffix = "chestplate";
                else if ("legs".equals(suffix))
                    suffix = "leggings";
            }
        }
        return modid + ":" + element.getRegistryName() + (suffix == null ? "" : "_" + suffix);
    }

    private static List<GeneratorFile> previewGeneratedOutputs(MCreator mcreator, Tool tool) {
        List<GeneratorFile> files = BridgeElementCreation.dryRunGeneratedOutputs(mcreator, tool, "basic tool");
        if (files.isEmpty())
            throw new IllegalArgumentException("The active generator emits no output for basic tool elements");
        BridgeElementCreation.rejectExistingGeneratedOutputs(mcreator.getWorkspace(), files, "basic tool");
        return files;
    }

    private static void validateExpectedOutputs(ModElement modElement, List<GeneratorFile> preview) {
        boolean javaOutput = false;
        boolean itemModelOutput = false;
        for (GeneratorFile file : preview) {
            String path = file.getFile().getPath().replace(File.separatorChar, '/');
            if ((modElement.getName() + "Item.java").equals(file.getFile().getName()))
                javaOutput = true;
            if ((modElement.getRegistryName() + ".json").equals(file.getFile().getName()) && path.contains("models/item"))
                itemModelOutput = true;
        }
        if (!javaOutput || !itemModelOutput)
            throw new IllegalArgumentException("The active generator does not emit expected tool Java and item-model outputs");
    }

    private static void verifyGeneratedOutputs(List<GeneratorFile> previewFiles) throws IOException {
        for (GeneratorFile file : previewFiles) {
            File target = file.getFile();
            if (!target.isFile())
                throw new IllegalStateException("Basic tool generated-output verification failed; missing: "
                        + target.getAbsolutePath());
            String actual = Files.readString(target.toPath());
            if (!generatedContentsEqual(file, actual))
                throw new IllegalStateException("Basic tool generated-output verification failed; generated content differs from canonical generation preview: "
                        + target.getAbsolutePath());
        }
    }

    private static boolean generatedContentsEqual(GeneratorFile file, String actual) {
        String expected = file.contents();
        if (expected.equals(actual))
            return true;
        if (file.writer() == GeneratorFile.Writer.JAVA)
            return javaTokenStream(stripOrganizedImports(expected)).equals(javaTokenStream(stripOrganizedImports(actual)));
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

    private static String stripOrganizedImports(String source) {
        return source.replaceAll("(?m)^\\s*import\\s+[^;]+;\\s*\\R?", "");
    }

    private static List<String> javaTokenStream(String source) {
        List<String> tokens = new ArrayList<>();
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("[A-Za-z_$][A-Za-z0-9_$]*|\\d+|\\S")
                .matcher(source);
        while (matcher.find())
            tokens.add(matcher.group());
        return tokens;
    }

    private static void verifyManagedToolOutputs(MCreator mcreator, ModElement modElement, Tool tool,
            Preflight preflight, List<GeneratorFile> preview) throws IOException {
        Workspace workspace = mcreator.getWorkspace();
        File resourceRoot = GeneratorUtils.getResourceRoot(workspace, workspace.getGeneratorConfiguration());
        if (resourceRoot == null)
            throw new IllegalStateException("Basic tool generated-output verification failed; the active generator has no resource root");
        String generatedJava = "";
        for (GeneratorFile file : preview) {
            if ((modElement.getName() + "Item.java").equals(file.getFile().getName()))
                generatedJava = Files.readString(file.getFile().toPath());
        }
        verifyLocalization(resourceRoot, workspace, modElement, tool);
        verifyRepairIngredientOutput(workspace, modElement, preflight.repairItems(), generatedJava);
        verifyToolTypeTags(workspace, modElement, preflight.kind());
    }

    private static void verifyLocalization(File resourceRoot, Workspace workspace, ModElement modElement, Tool tool)
            throws IOException {
        String modid = workspace.getWorkspaceSettings().getModID();
        File langFile = new File(resourceRoot, "assets/" + modid + "/lang/en_us.json");
        if (!langFile.isFile())
            throw new IllegalStateException("Basic tool generated-output verification failed; missing localization file: "
                    + langFile.getAbsolutePath());
        try {
            JsonObject lang = JsonParser.parseString(Files.readString(langFile.toPath())).getAsJsonObject();
            String key = "item." + modid + "." + modElement.getRegistryName();
            if (!lang.has(key) || !tool.name.equals(lang.get(key).getAsString()))
                throw new IllegalStateException("Basic tool generated-output verification failed; missing or mismatched localization value for " + key);
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Basic tool generated-output verification failed; localization file is invalid: "
                    + langFile.getAbsolutePath(), e);
        }
    }

    private static void verifyRepairIngredientOutput(Workspace workspace, ModElement modElement, List<String> repairItems,
            String generatedJava) throws IOException {
        boolean generatorUsesRepairTag = generatedJava.contains(modElement.getRegistryName() + "_repair_items");
        if (!generatorUsesRepairTag) {
            if (!repairItems.isEmpty() && !generatedJava.contains("getRepairIngredient"))
                throw new IllegalStateException("Basic tool generated-output verification failed; generated tool Java neither references the canonical repair tag nor defines a repair ingredient");
            return;
        }
        verifyRepairTag(workspace, modElement, repairItems);
    }

    private static void verifyRepairTag(Workspace workspace, ModElement modElement, List<String> repairItems)
            throws IOException {
        TagElement tagElement = TagElement.fromString("ITEMS:" + workspace.getWorkspaceSettings().getModID() + ":"
                + modElement.getRegistryName() + "_repair_items");
        File tagFile = TagsUtils.getTagFileFor(workspace, tagElement);
        if ((tagFile == null || !tagFile.isFile()) && !repairItems.isEmpty())
            throw new IllegalStateException("Basic tool generated-output verification failed; missing repair tag file: "
                    + (tagFile == null ? tagElement.resourcePath() : tagFile.getAbsolutePath()));
        if (tagFile == null || !tagFile.isFile())
            return;
        JsonObject tag;
        try {
            tag = JsonParser.parseString(Files.readString(tagFile.toPath())).getAsJsonObject();
        } catch (Exception e) {
            throw new IllegalStateException("Basic tool generated-output verification failed; repair tag is invalid JSON: "
                    + tagFile.getAbsolutePath(), e);
        }
        if (!tag.has("values") || !tag.get("values").isJsonArray())
            throw new IllegalStateException("Basic tool generated-output verification failed; repair tag lacks a values array");
        List<String> expected = new ArrayList<>();
        for (String repairItem : repairItems)
            expected.add(expectedRepairTagValue(workspace, repairItem));
        List<String> actual = new ArrayList<>();
        for (JsonElement value : tag.getAsJsonArray("values"))
            actual.add(repairTagEntryValue(value));
        expected.sort(null);
        actual.sort(null);
        if (!expected.equals(actual))
            throw new IllegalStateException("Basic tool generated-output verification failed; repair tag values " + actual
                    + " do not match expected values " + expected);
    }

    private static String repairTagEntryValue(JsonElement value) {
        if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isString())
            return value.getAsString();
        if (value.isJsonObject()) {
            JsonObject object = value.getAsJsonObject();
            JsonElement id = object.get("id");
            JsonElement required = object.get("required");
            if (id != null && id.isJsonPrimitive() && id.getAsJsonPrimitive().isString()
                    && required != null && required.isJsonPrimitive() && required.getAsJsonPrimitive().isBoolean()
                    && !required.getAsBoolean())
                return id.getAsString();
        }
        throw new IllegalStateException("Basic tool generated-output verification failed; repair tag contains an unsupported value: "
                + value);
    }

    private static String expectedRepairTagValue(Workspace workspace, String normalized) {
        if (normalized.startsWith("TAG:"))
            return "#" + NameMapper.resolveModNamespace(normalized.substring("TAG:".length()), workspace);
        return runtimeItemId(workspace, new MItemBlock(workspace, normalized));
    }

    private static String runtimeItemId(Workspace workspace, MItemBlock item) {
        return generatedRegistryItemId(workspace, item);
    }

    private static String generatedRegistryItemId(Workspace workspace, MItemBlock item) {
        String unmapped = item.getUnmappedValue();
        if (unmapped.startsWith("CUSTOM:")) {
            String reference = unmapped.substring("CUSTOM:".length());
            String elementPart = reference;
            String extension = null;
            int suffixSeparator = reference.indexOf('.');
            if (suffixSeparator >= 0) {
                elementPart = reference.substring(0, suffixSeparator);
                extension = reference.substring(suffixSeparator + 1);
            }
            ModElement element = workspace.getModElementByName(elementPart);
            if (element == null)
                return "minecraft:air";
            String registryName = element.getRegistryName();
            if (extension != null && !extension.isEmpty()) {
                if ("body".equals(extension))
                    extension = "chestplate";
                else if ("legs".equals(extension))
                    extension = "leggings";
                if ("wall".equals(extension)) {
                    if (registryName.endsWith("hanging_sign"))
                        registryName = registryName.substring(0, registryName.length() - "hanging_sign".length()) + "wall_hanging_sign";
                    else if (registryName.endsWith("sign"))
                        registryName = registryName.substring(0, registryName.length() - "sign".length()) + "wall_sign";
                    else
                        registryName = "wall_" + registryName;
                } else {
                    registryName += "_" + extension;
                }
            }
            return workspace.getWorkspaceSettings().getModID() + ":" + registryName;
        }
        String mapped = item.getMappedValue(1);
        return mapped.contains(":") ? mapped : "minecraft:" + mapped;
    }

    private static void validateSharedToolTagFiles(Workspace workspace, ToolKind kind) throws IOException {
        for (String tagName : kind.vanillaTagNames) {
            TagElement tagElement = TagElement.fromString("ITEMS:minecraft:" + tagName);
            BridgeTagFileGuard.validateManagedTagFile(workspace, tagElement, "Basic tool",
                    "minecraft:" + tagName + " tool tag", generatedToolTagValues(workspace, tagName));
        }
    }

    private static Set<String> generatedToolTagValues(Workspace workspace, String tagName) {
        Set<String> generated = new HashSet<>();
        String modid = workspace.getWorkspaceSettings().getModID();
        for (ModElement element : workspace.getModElements()) {
            if (element.getType() == ModElementType.TOOL
                    && element.getGeneratableElement() instanceof Tool existingTool
                    && toolTypeUsesTag(existingTool.toolType, tagName))
                generated.add(modid + ":" + element.getRegistryName());
        }
        return generated;
    }

    private static boolean toolTypeUsesTag(String toolType, String tagName) {
        if ("pickaxes".equals(tagName))
            return "Pickaxe".equals(toolType) || "Special".equals(toolType) || "MultiTool".equals(toolType);
        if ("axes".equals(tagName))
            return "Axe".equals(toolType) || "MultiTool".equals(toolType);
        if ("swords".equals(tagName))
            return "Sword".equals(toolType) || "MultiTool".equals(toolType);
        if ("shovels".equals(tagName))
            return "Spade".equals(toolType);
        if ("hoes".equals(tagName))
            return "Hoe".equals(toolType);
        return false;
    }

    private static void verifyToolTypeTags(Workspace workspace, ModElement modElement, ToolKind kind) throws IOException {
        String itemId = workspace.getWorkspaceSettings().getModID() + ":" + modElement.getRegistryName();
        for (String tagName : kind.vanillaTagNames) {
            TagElement tagElement = TagElement.fromString("ITEMS:minecraft:" + tagName);
            File tagFile = TagsUtils.getTagFileFor(workspace, tagElement);
            boolean present = false;
            if (tagFile != null && tagFile.isFile()) {
                try {
                    JsonObject tag = JsonParser.parseString(Files.readString(tagFile.toPath())).getAsJsonObject();
                    if (tag.has("values") && tag.get("values").isJsonArray()) {
                        for (JsonElement value : tag.getAsJsonArray("values")) {
                            if (value.isJsonPrimitive() && itemId.equals(value.getAsString())) {
                                present = true;
                                break;
                            }
                        }
                    }
                } catch (Exception e) {
                    throw new IllegalStateException("Basic tool generated-output verification failed; vanilla tool tag is invalid: "
                            + tagFile.getAbsolutePath(), e);
                }
            }
            if (!present)
                throw new IllegalStateException("Basic tool generated-output verification failed; minecraft:" + tagName
                        + " does not contain " + itemId);
        }
    }

    private static ToolKind toolKind(@Nullable String input) {
        if (input == null || input.isBlank())
            return ToolKind.SWORD;
        String value = input.trim();
        for (ToolKind kind : ToolKind.values()) {
            if (kind.inputName.equalsIgnoreCase(value) || kind.mcreatorName.equalsIgnoreCase(value))
                return kind;
        }
        throw new IllegalArgumentException("toolType must be one of Sword, Pickaxe, Axe, Shovel, Hoe, or MultiTool; got: " + input);
    }

    private static TextureHolder requiredTexture(Workspace workspace, @Nullable String input, String field) {
        if (input == null || input.isBlank())
            throw new IllegalArgumentException(field + " is required and must name an existing workspace item texture without .png");
        String value = input.trim();
        if (value.endsWith(".png"))
            value = value.substring(0, value.length() - 4);
        if (value.isEmpty() || value.contains("/") || value.contains("\\") || value.contains(":"))
            throw new IllegalArgumentException(field + " must be a simple workspace texture name without .png: " + input);
        TextureHolder texture = new TextureHolder(workspace, value);
        try {
            if (!texture.toFile(TextureType.ITEM).isFile())
                throw new IllegalArgumentException(field + " texture does not exist in the workspace item textures: " + input);
        } catch (IOException e) {
            throw new IllegalArgumentException(field + " texture could not be resolved: " + input, e);
        }
        return texture;
    }

    private static @Nullable TextureHolder optionalTexture(Workspace workspace, @Nullable String input, String field) {
        return input == null || input.isBlank() ? null : requiredTexture(workspace, input, field);
    }

    private static TabEntry creativeTab(Workspace workspace, @Nullable String input) {
        String raw = input == null || input.isBlank() ? "TOOLS" : input.trim();
        for (DataListEntry entry : ElementUtil.loadAllTabs(workspace)) {
            if (entry.getName().equalsIgnoreCase(raw))
                return new TabEntry(workspace, entry.getName());
        }
        throw new IllegalArgumentException("creativeTab reference not found or unsupported in the active generator: " + raw);
    }

    private static List<String> repairItemReferences(Workspace workspace, @Nullable List<String> input) {
        if (input == null)
            return List.of();
        if (input.size() > 20)
            throw new IllegalArgumentException("repairItems supports at most 20 references");
        List<String> result = new ArrayList<>();
        for (int i = 0; i < input.size(); i++) {
            String raw = input.get(i);
            if (raw == null || raw.isBlank())
                throw new IllegalArgumentException("repairItems[" + i + "] must not be blank");
            String normalized = BridgeGuiCreation.normalizeItemBlockReference(workspace, raw, "repairItems[" + i + "]");
            if ("Blocks.WHEAT".equals(normalized))
                normalized = "Items.WHEAT_SEEDS";
            if (normalized.isBlank() || isAirReference(normalized))
                throw new IllegalArgumentException("repairItems[" + i + "] must reference a concrete item/block or tag, not air");
            validateGeneratorSupportedVanillaReference(workspace, normalized, raw, "repairItems[" + i + "]");
            if (result.contains(normalized))
                throw new IllegalArgumentException("repairItems contains a duplicate reference: " + raw);
            result.add(normalized);
        }
        return result;
    }

    private static boolean isAirReference(String normalized) {
        if (normalized.startsWith("CUSTOM:") || normalized.startsWith("TAG:"))
            return false;
        return "Blocks.AIR".equalsIgnoreCase(normalized) || "Items.AIR".equalsIgnoreCase(normalized);
    }

    private static void validateGeneratorSupportedVanillaReference(Workspace workspace, String normalized, String input,
            String field) {
        if (normalized.startsWith("CUSTOM:") || normalized.startsWith("TAG:"))
            return;
        Map<String, DataListEntry> blocksitems = DataListLoader.loadDataMap("blocksitems");
        DataListEntry entry = blocksitems == null ? null : blocksitems.get(normalized);
        if (entry == null || !entry.isSupportedInWorkspace(workspace))
            throw new IllegalArgumentException(field + " references an item/block unavailable in the active generator: "
                    + input + " (" + normalized + "); choose an item mapped by this generator");
        String mapped = new NameMapper(workspace, "blocksitems").getMapping(normalized, 1);
        if (mapped != null && mapped.startsWith("#"))
            throw new IllegalArgumentException(field + " references grouped vanilla content rather than one concrete item/block: "
                    + input + " (" + normalized + "); choose a concrete subtype or use an explicit TAG: reference");
    }

    private static String displayName(@Nullable String input, @Nullable String elementName) {
        if (input != null && !input.isBlank())
            return input.trim();
        String base = elementName == null ? "Tool" : elementName.trim();
        return base.replaceAll("(?<!^)(?=[A-Z])", " ");
    }

    private static void validateDisplayName(String value) {
        if (value.isEmpty() || value.length() > 256)
            throw new IllegalArgumentException("displayName must be 1-256 characters");
        if (value.indexOf('\n') >= 0 || value.indexOf('\r') >= 0)
            throw new IllegalArgumentException("displayName must be a single line");
    }

    private static List<String> validateSpecialInformation(@Nullable List<String> input) {
        if (input == null)
            return List.of();
        if (input.size() > 20)
            throw new IllegalArgumentException("specialInformation supports at most 20 lines");
        List<String> lines = new ArrayList<>();
        for (int i = 0; i < input.size(); i++) {
            String line = input.get(i);
            if (line == null)
                throw new IllegalArgumentException("specialInformation[" + i + "] must not be null");
            if (line.isBlank())
                throw new IllegalArgumentException("specialInformation[" + i + "] must not be blank");
            if (line.length() > 256)
                throw new IllegalArgumentException("specialInformation[" + i + "] exceeds 256 characters");
            lines.add(line);
        }
        return lines;
    }

    private static String validateChoice(String field, @Nullable String input, String defaultValue,
            Set<String> allowed) {
        if (input == null || input.isBlank())
            return defaultValue;
        String value = input.trim();
        if (!allowed.contains(value))
            throw new IllegalArgumentException(field + " must be one of: " + String.join(", ", allowed));
        return value;
    }

    private static int validateInt(String field, @Nullable Integer input, int defaultValue, int min, int max) {
        int value = input == null ? defaultValue : input;
        if (value < min || value > max)
            throw new IllegalArgumentException(field + " must be between " + min + " and " + max);
        return value;
    }

    private static double validateDouble(String field, @Nullable Double input, double defaultValue, double min, double max) {
        double value = input == null ? defaultValue : input;
        if (!Double.isFinite(value) || value < min || value > max)
            throw new IllegalArgumentException(field + " must be finite and between " + min + " and " + max);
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
