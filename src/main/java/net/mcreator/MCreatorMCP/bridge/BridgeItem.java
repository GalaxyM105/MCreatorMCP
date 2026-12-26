package net.mcreator.MCreatorMCP.bridge;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import net.mcreator.element.ModElementType;
import net.mcreator.element.parts.ItemUseAnimation;
import net.mcreator.element.parts.MItemBlock;
import net.mcreator.element.parts.Sound;
import net.mcreator.element.parts.TabEntry;
import net.mcreator.element.parts.TextureHolder;
import net.mcreator.element.parts.procedure.LogicProcedure;
import net.mcreator.element.parts.procedure.StringListProcedure;
import net.mcreator.element.types.Item;
import net.mcreator.generator.GeneratorFile;
import net.mcreator.generator.TagsUtils;
import net.mcreator.generator.mapping.NameMapper;
import net.mcreator.minecraft.DataListEntry;
import net.mcreator.minecraft.DataListLoader;
import net.mcreator.minecraft.ElementUtil;
import net.mcreator.minecraft.MCItem;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Pattern;

final class BridgeItem {

    private static final Set<String> RARITIES = Set.of("COMMON", "UNCOMMON", "RARE", "EPIC");
    private static final Set<String> MODEL_TYPES = Set.of("Normal", "Tool");
    private static final Pattern RESOURCE_ID = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");

    private BridgeItem() {
    }

    static Map<String, Object> createItem(MCreator mcreator, CreateItemTool.Args input) throws Exception {
        return createItem(mcreator, input, new ArrayList<>());
    }

    static Map<String, Object> createItem(MCreator mcreator, CreateItemTool.Args input,
            List<BridgeElementCreation.CreatedElement> createdElements) throws Exception {
        return createItem(mcreator, input, createdElements, null);
    }

    static Map<String, Object> createItem(MCreator mcreator, CreateItemTool.Args input,
            List<BridgeElementCreation.CreatedElement> createdElements, @Nullable Consumer<Item> itemCustomizer)
            throws Exception {
        if (input == null)
            throw new IllegalArgumentException("Input must not be null");
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.ITEM))
            throw new IllegalArgumentException("The active generator does not support item elements");

        String elementName = BridgeElementCreation.prepareNewElement(mcreator, input.elementName, ModElementType.ITEM);
        Preflight preflight = preflight(mcreator, input);
        validateRegistrationCollisions(workspace, elementName);

        ModElement modElement = new ModElement(workspace, elementName, ModElementType.ITEM);
        RepairTagTarget repairTagTarget = repairTagTarget(workspace, modElement, preflight.repairItems());
        validateRepairTagTargetAvailable(repairTagTarget, input.reuseEmptyRepairTag != null && input.reuseEmptyRepairTag);
        Item item = buildItem(workspace, modElement, preflight);
        if (itemCustomizer != null)
            itemCustomizer.accept(item);
        List<GeneratorFile> preview = previewGeneratedOutputs(mcreator, item);
        validateExpectedOutputs(modElement, preview);

        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("displayName", item.name);
        extra.put("texture", item.texture.getRawTextureName());
        extra.put("modelType", preflight.modelType());
        extra.put("creativeTab", preflight.creativeTab().getUnmappedValue());
        extra.put("generatedOutputs", workspaceRelativePaths(workspace, preview));
        Map<String, Object> creationResult;
        try {
            creationResult = BridgeElementCreation.storeNewElement(mcreator, modElement, item, extra, createdElements);
            verifyGeneratedOutputs(preview);
        } catch (Exception e) {
            int rolledBack = BridgeBossEncounter.rollbackCreatedElements(mcreator, createdElements, e);
            rollbackRepairTag(workspace, repairTagTarget, e);
            throw new IllegalStateException("Basic item creation failed; rolled back " + rolledBack
                    + " created element(s): " + e.getMessage(), e);
        }

        String registryName = modElement.getRegistryName();
        String itemId = workspace.getWorkspaceSettings().getModID() + ":" + registryName;
        Map<String, Object> result = new LinkedHashMap<>();
        result.putAll(creationResult);
        result.put("atomicRollback", true);
        result.put("itemId", itemId);
        result.put("giveCommand", "give @p " + itemId);
        return result;
    }

    private record RepairTagTarget(TagElement tagElement, TagElement modNamespaceTagElement,
            @Nullable File tagFile, boolean tagElementExisted, boolean tagElementEmpty,
            boolean modNamespaceTagElementExisted, boolean modNamespaceTagElementEmpty,
            boolean fileExisted, boolean fileEmpty, byte[] fileContents) {
    }

    private record Preflight(String displayName, TextureHolder texture, @Nullable TextureHolder guiTexture,
            String modelType, TabEntry creativeTab, List<String> specialInformation, String rarity, int stackSize,
            int enchantability, int useDuration, double toolType, int damageCount, String recipeRemainder,
            boolean destroyAnyBlock, boolean immuneToFire, boolean isPiglinCurrency, List<String> repairItems,
            boolean stayInGridWhenCrafting, boolean damageOnCrafting, boolean enableMeleeDamage, double damageVsEntity,
            double attackSpeed, boolean isFood, int nutritionalValue, double saturation, String eatResultItem,
            boolean isMeat, boolean isAlwaysEdible, ItemUseAnimation useAnimation) {
    }

    static void validateInput(MCreator mcreator, CreateItemTool.Args input) {
        preflight(mcreator, input);
        validateRegistrationCollisions(mcreator.getWorkspace(), input.elementName);
    }

    private static Preflight preflight(MCreator mcreator, CreateItemTool.Args input) {
        Workspace workspace = mcreator.getWorkspace();
        String modelType = validateChoiceCaseInsensitive("modelType", input.modelType, "Normal", MODEL_TYPES);
        boolean isFood = input.isFood != null && input.isFood;
        if (!isFood) {
            rejectFoodOnly(input);
        }
        boolean enableMeleeDamage = input.enableMeleeDamage != null && input.enableMeleeDamage;
        if (!enableMeleeDamage && input.damageVsEntity != null)
            throw new IllegalArgumentException("damageVsEntity is ignored unless enableMeleeDamage=true");
        if (!enableMeleeDamage && input.attackSpeed != null)
            throw new IllegalArgumentException("attackSpeed is ignored unless enableMeleeDamage=true");
        int stackSize = validateInt("stackSize", input.stackSize, 64, 1, 99);
        int damageCount = validateInt("damageCount", input.damageCount, 0, 0, 128000);
        if (damageCount > 0 && stackSize != 1)
            throw new IllegalArgumentException("stackSize must be 1 when damageCount enables item durability");
        boolean damageOnCrafting = input.damageOnCrafting != null && input.damageOnCrafting;
        if (damageOnCrafting && damageCount <= 0)
            throw new IllegalArgumentException("damageOnCrafting requires damageCount above zero so the item has durability to consume");
        String displayName = displayName(input.displayName, input.elementName);
        validateDisplayName(displayName);
        String recipeRemainder = concreteItemReference(workspace, input.recipeRemainder, "recipeRemainder");
        String eatResultItem = concreteItemReference(workspace, input.eatResultItem, "eatResultItem");
        List<String> repairItems = repairItemReferences(workspace, input.repairItems);
        boolean stayInGridWhenCrafting = input.stayInGridWhenCrafting != null && input.stayInGridWhenCrafting;
        if (!stayInGridWhenCrafting && !recipeRemainder.isEmpty())
            throw new IllegalArgumentException("recipeRemainder is ignored unless stayInGridWhenCrafting=true");
        if (!stayInGridWhenCrafting && damageOnCrafting)
            throw new IllegalArgumentException("damageOnCrafting requires stayInGridWhenCrafting=true so the item remains in the crafting grid");
        if (damageOnCrafting && !recipeRemainder.isEmpty())
            throw new IllegalArgumentException("damageOnCrafting is ignored when recipeRemainder is set; choose one crafting-remainder behavior");
        if (!repairItems.isEmpty() && damageCount <= 0)
            throw new IllegalArgumentException("repairItems is ignored unless damageCount enables item durability");
        if (repairItems.isEmpty() && input.reuseEmptyRepairTag != null && input.reuseEmptyRepairTag)
            throw new IllegalArgumentException("reuseEmptyRepairTag is ignored unless repairItems is set");
        int useDuration = validateInt("useDuration", input.useDuration, isFood ? 32 : 0, 0, 128000);
        ItemUseAnimation useAnimation = useAnimation(workspace, input.useAnimation, isFood);
        if (!isFood && useDuration == 0 && !"none".equalsIgnoreCase(useAnimation.getUnmappedValue()))
            throw new IllegalArgumentException("useAnimation is ignored for ordinary items unless useDuration is above zero");
        return new Preflight(displayName, requiredTexture(workspace, input.texture, "texture"),
                optionalTexture(workspace, input.guiTexture, "guiTexture"), modelType,
                creativeTab(workspace, input.creativeTab, modelType),
                validateSpecialInformation(input.specialInformation),
                validateChoice("rarity", input.rarity, "COMMON", RARITIES), stackSize,
                validateInt("enchantability", input.enchantability, 0, 0, 128000), useDuration,
                validateDouble("toolType", input.toolType, 1.0, -100.0, 128000.0), damageCount, recipeRemainder,
                input.destroyAnyBlock != null && input.destroyAnyBlock,
                input.immuneToFire != null && input.immuneToFire,
                input.isPiglinCurrency != null && input.isPiglinCurrency, repairItems,
                stayInGridWhenCrafting, damageOnCrafting,
                enableMeleeDamage,
                validateDouble("damageVsEntity", input.damageVsEntity, 4.0, 0.0, 128000.0),
                validateDouble("attackSpeed", input.attackSpeed, 1.6, 0.0, 128000.0), isFood,
                validateInt("nutritionalValue", input.nutritionalValue, 4, -1000, 1000),
                validateDouble("saturation", input.saturation, 0.3, -1000.0, 1000.0), eatResultItem,
                input.isMeat != null && input.isMeat,
                input.isAlwaysEdible != null && input.isAlwaysEdible,
                useAnimation);
    }

    private static void rejectFoodOnly(CreateItemTool.Args input) {
        if (input.nutritionalValue != null)
            throw new IllegalArgumentException("nutritionalValue is ignored unless isFood=true");
        if (input.saturation != null)
            throw new IllegalArgumentException("saturation is ignored unless isFood=true");
        if (input.eatResultItem != null && !input.eatResultItem.isBlank())
            throw new IllegalArgumentException("eatResultItem is ignored unless isFood=true");
        if (input.isMeat != null && input.isMeat)
            throw new IllegalArgumentException("isMeat is ignored unless isFood=true");
        if (input.isAlwaysEdible != null && input.isAlwaysEdible)
            throw new IllegalArgumentException("isAlwaysEdible is ignored unless isFood=true");
    }

    private static Item buildItem(Workspace workspace, ModElement modElement, Preflight preflight) {
        Item item = new Item(modElement);
        item.renderType = 0;
        item.texture = preflight.texture();
        item.customModelName = preflight.modelType();
        item.guiTexture = preflight.guiTexture() == null ? new TextureHolder(workspace, "") : preflight.guiTexture();
        item.customProperties = new LinkedHashMap<>();
        item.states = new ArrayList<>();
        item.animations = new ArrayList<>();
        item.name = preflight.displayName();
        item.rarity = preflight.rarity();
        item.creativeTabs = new ArrayList<>(List.of(preflight.creativeTab()));
        item.stackSize = preflight.stackSize();
        item.enchantability = preflight.enchantability();
        item.useDuration = preflight.useDuration();
        item.toolType = preflight.toolType();
        item.damageCount = preflight.damageCount();
        item.recipeRemainder = new MItemBlock(workspace, preflight.recipeRemainder());
        item.destroyAnyBlock = preflight.destroyAnyBlock();
        item.immuneToFire = preflight.immuneToFire();
        item.isPiglinCurrency = preflight.isPiglinCurrency();
        item.repairItems = new ArrayList<>();
        for (String repairItem : preflight.repairItems())
            item.repairItems.add(new MItemBlock(workspace, repairItem));
        item.stayInGridWhenCrafting = preflight.stayInGridWhenCrafting();
        item.damageOnCrafting = preflight.damageOnCrafting();
        item.enableMeleeDamage = preflight.enableMeleeDamage();
        item.damageVsEntity = preflight.damageVsEntity();
        item.attackSpeed = preflight.attackSpeed();
        item.specialInformation = new StringListProcedure(null, preflight.specialInformation());
        item.glowCondition = new LogicProcedure(null, false);
        item.openGUIOnRightClick = new LogicProcedure(null, false);
        item.inventorySize = 9;
        item.inventoryStackSize = 99;
        item.enableRanged = false;
        item.shootConstantly = false;
        item.rangedItemChargesPower = false;
        item.projectileDisableAmmoCheck = false;
        item.isFood = preflight.isFood();
        item.nutritionalValue = preflight.nutritionalValue();
        item.saturation = preflight.saturation();
        item.eatResultItem = new MItemBlock(workspace, preflight.eatResultItem());
        item.isMeat = preflight.isMeat();
        item.isAlwaysEdible = preflight.isAlwaysEdible();
        item.animation = preflight.useAnimation();
        item.isMusicDisc = false;
        item.musicDiscMusic = new Sound(workspace, "");
        item.musicDiscDescription = "";
        item.musicDiscLengthInTicks = 100;
        item.musicDiscAnalogOutput = 0;
        item.providedBannerPatterns = new ArrayList<>();
        item.attributeModifiers = new ArrayList<>();
        return item;
    }

    private static @Nullable RepairTagTarget repairTagTarget(Workspace workspace, ModElement modElement,
            List<String> repairItems) throws IOException {
        if (repairItems.isEmpty())
            return null;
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

    private static void validateRepairTagTargetAvailable(@Nullable RepairTagTarget target, boolean reuseEmptyRepairTag) {
        if (target == null)
            return;
        boolean workspaceCollision = target.tagElementExisted() && !target.tagElementEmpty()
                || target.modNamespaceTagElementExisted() && !target.modNamespaceTagElementEmpty();
        if (workspaceCollision)
            throw new IllegalArgumentException("Item repair tag already exists and would be modified: "
                    + target.tagElement().resourcePath());
        if (target.fileExisted() && !target.fileEmpty())
            throw new IllegalArgumentException("Item repair-tag output already exists and would be overwritten: "
                    + target.tagFile().getPath());
        boolean emptyTargetExists = target.tagElementExisted() && target.tagElementEmpty()
                || target.modNamespaceTagElementExisted() && target.modNamespaceTagElementEmpty()
                || target.fileExisted() && target.fileEmpty();
        if (emptyTargetExists && !reuseEmptyRepairTag)
            throw new IllegalArgumentException("Empty item repair tag already exists and would be reused: "
                    + target.tagElement().resourcePath()
                    + "; remove it first or pass reuseEmptyRepairTag=true only when it is a generated empty leftover");
    }

    private static void rollbackRepairTag(Workspace workspace, @Nullable RepairTagTarget target, Exception cause) {
        if (target == null)
            return;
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
        String targetId = modid + ":" + new ModElement(workspace, elementName, ModElementType.ITEM).getRegistryName();
        for (ModElement element : workspace.getModElements()) {
            if ("code".equals(element.getTypeString()) && targetId.equals(modid + ":" + element.getRegistryName()))
                throw new IllegalArgumentException("Item registry id " + targetId
                        + " conflicts with custom Java element " + element.getName()
                        + "; custom Java may register item registry entries opaquely");
            for (MCItem mcItem : element.getMCItems()) {
                String type = mcItem.getType() == null ? "" : mcItem.getType().toLowerCase(Locale.ROOT);
                if ("block_without_item".equals(type) || (!type.contains("item") && !type.contains("block")))
                    continue;
                String itemId = runtimeItemIdentifier(workspace, mcItem.getName());
                if (targetId.equals(itemId))
                    throw new IllegalArgumentException("Item registry id " + itemId
                            + " conflicts with existing item-providing element " + element.getName());
            }
        }
    }

    private static @Nullable String runtimeItemIdentifier(Workspace workspace, String normalized) {
        String modid = workspace.getWorkspaceSettings().getModID();
        if (normalized.startsWith("CUSTOM:")) {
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
        String mapped = new NameMapper(workspace, "blocksitems").getMapping(normalized, 1);
        if (mapped == null || mapped.isBlank() || mapped.startsWith("#"))
            return null;
        if (!mapped.contains(":"))
            mapped = "minecraft:" + mapped;
        return RESOURCE_ID.matcher(mapped).matches() ? mapped : null;
    }

    private static List<GeneratorFile> previewGeneratedOutputs(MCreator mcreator, Item item) {
        List<GeneratorFile> files = BridgeElementCreation.dryRunGeneratedOutputs(mcreator, item, "basic item");
        if (files.isEmpty())
            throw new IllegalArgumentException("The active generator emits no output for basic item elements");
        BridgeElementCreation.rejectExistingGeneratedOutputs(mcreator.getWorkspace(), files, "basic item");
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
            throw new IllegalArgumentException("The active generator does not emit expected item Java and item-model outputs");
    }

    private static void verifyGeneratedOutputs(List<GeneratorFile> previewFiles) throws IOException {
        for (GeneratorFile file : previewFiles) {
            File target = file.getFile();
            if (!target.isFile())
                throw new IllegalStateException("Basic item generated-output verification failed; missing: "
                        + target.getAbsolutePath());
            String actual = Files.readString(target.toPath());
            if (!generatedContentsEqual(file, actual))
                throw new IllegalStateException("Basic item generated-output verification failed; generated content differs from canonical generation preview: "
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

    private static TabEntry creativeTab(Workspace workspace, @Nullable String input, String modelType) {
        String defaultTab = "Tool".equals(modelType) ? "TOOLS" : "MATERIALS";
        String raw = input == null || input.isBlank() ? defaultTab : input.trim();
        for (DataListEntry entry : ElementUtil.loadAllTabs(workspace)) {
            if (entry.getName().equalsIgnoreCase(raw))
                return new TabEntry(workspace, entry.getName());
        }
        throw new IllegalArgumentException("creativeTab reference not found or unsupported in the active generator: " + raw);
    }

    private static ItemUseAnimation useAnimation(Workspace workspace, @Nullable String input, boolean food) {
        String raw = input == null || input.isBlank() ? (food ? "eat" : "none") : input.trim();
        for (DataListEntry entry : ElementUtil.loadItemUseAnimations(workspace)) {
            if (entry.getName().equalsIgnoreCase(raw))
                return new ItemUseAnimation(workspace, entry.getName());
        }
        throw new IllegalArgumentException("useAnimation reference not found or unsupported in the active generator: " + raw);
    }

    private static String concreteItemReference(Workspace workspace, @Nullable String input, String field) {
        if (input == null || input.isBlank())
            return "";
        String normalized = BridgeGuiCreation.normalizeItemBlockReference(workspace, input, field);
        if (normalized.isBlank() || isAirReference(workspace, normalized))
            throw new IllegalArgumentException(field + " must reference a concrete item or item-form block, not air or an empty reference");
        MItemBlock reference = new MItemBlock(workspace, normalized);
        if (reference.isTag())
            throw new IllegalArgumentException(field + " must reference a concrete item or item-form block, not a tag");
        validateGeneratorSupportedVanillaReference(workspace, normalized, input, field);
        return normalized;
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
            if (normalized.isBlank() || isAirReference(workspace, normalized))
                throw new IllegalArgumentException("repairItems[" + i + "] must reference a concrete item/block or tag, not air");
            validateGeneratorSupportedVanillaReference(workspace, normalized, raw, "repairItems[" + i + "]");
            if (result.contains(normalized))
                throw new IllegalArgumentException("repairItems contains a duplicate reference: " + raw);
            result.add(normalized);
        }
        return result;
    }

    private static boolean isAirReference(Workspace workspace, String normalized) {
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
    }

    private static String displayName(@Nullable String input, @Nullable String elementName) {
        if (input != null && !input.isBlank())
            return input.trim();
        String base = elementName == null ? "Item" : elementName.trim();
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

    private static @Nullable String validateChoice(String field, @Nullable String input, @Nullable String defaultValue,
            Set<String> allowed) {
        if (input == null || input.isBlank())
            return defaultValue;
        String value = input.trim();
        if (!allowed.contains(value))
            throw new IllegalArgumentException(field + " must be one of: " + String.join(", ", allowed));
        return value;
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
