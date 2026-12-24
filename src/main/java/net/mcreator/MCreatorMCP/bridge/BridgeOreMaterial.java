package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.element.ModElementType;
import net.mcreator.element.parts.TextureHolder;
import net.mcreator.element.types.Block;
import net.mcreator.element.types.Feature;
import net.mcreator.element.types.Item;
import net.mcreator.element.types.LootTable;
import net.mcreator.element.types.Recipe;
import net.mcreator.java.JavaConventions;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.workspace.resources.TextureType;
import net.mcreator.util.StringUtils;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.elements.ModElement;

import javax.annotation.Nullable;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Atomic composition of a mineable ore, raw/processed materials, drops, world generation, and cooking recipes.
 */
final class BridgeOreMaterial {

    private static final Set<String> RARITIES = Set.of("COMMON", "UNCOMMON", "RARE", "EPIC");
    private static final Set<String> TOOL_TIERS = Set.of("NONE", "STONE", "IRON", "DIAMOND");
    private static final Set<String> HEIGHT_DISTRIBUTIONS = Set.of("uniform", "triangular");

    private BridgeOreMaterial() {
    }

    static Map<String, Object> createOreMaterial(MCreator mcreator, CreateOreMaterialTool.Args input) throws Exception {
        if (input == null)
            throw new IllegalArgumentException("Input must not be null");
        Workspace workspace = mcreator.getWorkspace();
        requireCovered(mcreator, ModElementType.ITEM, "item");
        requireCovered(mcreator, ModElementType.BLOCK, "block");
        requireCovered(mcreator, ModElementType.LOOTTABLE, "loot-table");
        requireCovered(mcreator, ModElementType.FEATURE, "feature");
        requireCovered(mcreator, ModElementType.RECIPE, "recipe");
        BridgeOreFeature.validateOreGeneratorSupport(mcreator);

        Names names = Names.resolve(mcreator, input);
        Config config = Config.resolve(input);
        validateTexture(workspace, input.oreTexture, TextureType.BLOCK, "oreTexture");
        validateTexture(workspace, input.rawItemTexture, TextureType.ITEM, "rawItemTexture");
        validateTexture(workspace, input.processedItemTexture, TextureType.ITEM, "processedItemTexture");

        CreateItemTool.Args rawItemArgs = new CreateItemTool.Args();
        rawItemArgs.elementName = names.rawItemElementName();
        rawItemArgs.texture = input.rawItemTexture;
        rawItemArgs.displayName = input.rawItemDisplayName;
        rawItemArgs.modelType = "Normal";
        rawItemArgs.creativeTab = "MATERIALS";
        rawItemArgs.rarity = config.materialRarity();
        rawItemArgs.stackSize = 64;

        CreateItemTool.Args processedItemArgs = new CreateItemTool.Args();
        processedItemArgs.elementName = names.processedItemElementName();
        processedItemArgs.texture = input.processedItemTexture;
        processedItemArgs.displayName = input.processedItemDisplayName;
        processedItemArgs.modelType = "Normal";
        processedItemArgs.creativeTab = "MATERIALS";
        processedItemArgs.rarity = config.materialRarity();
        processedItemArgs.stackSize = 64;

        CreateBlockTool.Args oreArgs = new CreateBlockTool.Args();
        oreArgs.elementName = names.oreElementName();
        oreArgs.texture = input.oreTexture;
        oreArgs.displayName = input.oreDisplayName;
        oreArgs.creativeTab = input.oreCreativeTab == null || input.oreCreativeTab.isBlank()
                ? "DECORATIONS" : input.oreCreativeTab;
        oreArgs.rarity = config.materialRarity();
        oreArgs.hardness = config.oreHardness();
        oreArgs.resistance = config.oreResistance();
        oreArgs.destroyTool = "pickaxe";
        oreArgs.vanillaToolTier = config.vanillaToolTier();
        oreArgs.requiresCorrectTool = config.requiresCorrectTool();
        oreArgs.useLootTableForDrops = true;
        oreArgs.xpAmountMin = config.oreXpAmountMin();
        oreArgs.xpAmountMax = config.oreXpAmountMax();

        List<BridgeElementCreation.CreatedElement> createdElements = new ArrayList<>();
        Map<String, Object> rawItemResult;
        Map<String, Object> processedItemResult;
        Map<String, Object> oreResult;
        Map<String, Object> lootTableResult;
        Map<String, Object> featureResult;
        Map<String, Object> smeltingResult = null;
        Map<String, Object> blastingResult = null;
        try {
            rawItemResult = BridgeItem.createItem(mcreator, rawItemArgs, createdElements);
            processedItemResult = BridgeItem.createItem(mcreator, processedItemArgs, createdElements);
            oreResult = BridgeBlock.createBlock(mcreator, oreArgs, createdElements);

            String oreRegistryName = new ModElement(workspace, names.oreElementName(), ModElementType.BLOCK)
                    .getRegistryName();
            CreateLootTableTool.Args lootArgs = new CreateLootTableTool.Args();
            lootArgs.elementName = names.lootTableElementName();
            lootArgs.namespace = "mod";
            lootArgs.type = "Block";
            lootArgs.name = "blocks/" + oreRegistryName;
            lootArgs.pools = new ArrayList<>();
            CreateLootTableTool.PoolSpec pool = new CreateLootTableTool.PoolSpec();
            pool.minRolls = 1;
            pool.maxRolls = 1;
            pool.entries = new ArrayList<>();
            if (config.silkTouchDropsOre()) {
                CreateLootTableTool.EntrySpec oreEntry = new CreateLootTableTool.EntrySpec();
                oreEntry.item = "CUSTOM:" + names.oreElementName();
                oreEntry.weight = 1;
                oreEntry.minCount = 1;
                oreEntry.maxCount = 1;
                oreEntry.silkTouchMode = "only_with";
                pool.entries.add(oreEntry);
            }
            CreateLootTableTool.EntrySpec rawEntry = new CreateLootTableTool.EntrySpec();
            rawEntry.item = "CUSTOM:" + names.rawItemElementName();
            rawEntry.weight = 1;
            rawEntry.minCount = config.rawDropCountMin();
            rawEntry.maxCount = config.rawDropCountMax();
            rawEntry.affectedByFortune = config.affectedByFortune();
            rawEntry.explosionDecay = config.explosionDecay();
            rawEntry.silkTouchMode = config.silkTouchDropsOre() ? "only_without" : "ignore";
            pool.entries.add(rawEntry);
            lootArgs.pools.add(pool);
            lootTableResult = BridgeLootTable.createLootTable(mcreator, lootArgs, createdElements);

            CreateOreFeatureTool.Args featureArgs = new CreateOreFeatureTool.Args();
            featureArgs.elementName = names.featureElementName();
            featureArgs.oreBlock = "CUSTOM:" + names.oreElementName();
            featureArgs.targetTag = input.targetTag;
            featureArgs.veinSize = config.veinSize();
            featureArgs.discardChanceOnAirExposure = config.discardChanceOnAirExposure();
            featureArgs.countPerChunk = config.countPerChunk();
            featureArgs.minY = config.minY();
            featureArgs.maxY = config.maxY();
            featureArgs.heightDistribution = config.heightDistribution();
            featureArgs.restrictionBiomes = input.restrictionBiomes;
            featureResult = BridgeOreFeature.createOreFeature(mcreator, featureArgs, createdElements);

            if (config.createSmeltingRecipe())
                smeltingResult = createCookingRecipe(mcreator, names, createdElements, "Smelting",
                        names.smeltingRecipeElementName(), config.smeltingXp(), config.smeltingCookingTime());
            if (config.createBlastingRecipe())
                blastingResult = createCookingRecipe(mcreator, names, createdElements, "Blasting",
                        names.blastingRecipeElementName(), config.blastingXp(), config.blastingCookingTime());

            verifyComposition(workspace, names, config);

            String modid = workspace.getWorkspaceSettings().getModID();
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("created", true);
            result.put("atomicRollback", true);
            result.put("materialName", names.materialName());
            result.put("oreElementName", names.oreElementName());
            result.put("oreRegistryName", oreRegistryName);
            result.put("oreBlockId", modid + ":" + oreRegistryName);
            result.put("rawItemElementName", names.rawItemElementName());
            result.put("rawItemId", itemId(workspace, names.rawItemElementName()));
            result.put("processedItemElementName", names.processedItemElementName());
            result.put("processedItemId", itemId(workspace, names.processedItemElementName()));
            result.put("lootTableElementName", names.lootTableElementName());
            result.put("lootTable", modid + ":blocks/" + oreRegistryName);
            result.put("featureElementName", names.featureElementName());
            result.put("featureId", modid + ":" + new ModElement(workspace, names.featureElementName(),
                    ModElementType.FEATURE).getRegistryName());
            result.put("smeltingRecipeElementName", config.createSmeltingRecipe() ? names.smeltingRecipeElementName() : null);
            result.put("blastingRecipeElementName", config.createBlastingRecipe() ? names.blastingRecipeElementName() : null);
            result.put("silkTouchDropsOre", config.silkTouchDropsOre());
            result.put("compositionVerified", true);
            result.put("rawItem", rawItemResult);
            result.put("processedItem", processedItemResult);
            result.put("oreBlock", oreResult);
            result.put("lootTableElement", lootTableResult);
            result.put("featureElement", featureResult);
            if (smeltingResult != null)
                result.put("smeltingRecipe", smeltingResult);
            if (blastingResult != null)
                result.put("blastingRecipe", blastingResult);
            return result;
        } catch (Exception e) {
            BridgeBossEncounter.rollbackCreatedElements(mcreator, createdElements, e);
            throw new IllegalStateException("Ore material creation failed; composed rollback completed: "
                    + e.getMessage(), e);
        }
    }

    private record Names(String materialName, String oreElementName, String rawItemElementName,
            String processedItemElementName, String lootTableElementName, String featureElementName,
            @Nullable String smeltingRecipeElementName, @Nullable String blastingRecipeElementName) {
        static Names resolve(MCreator mcreator, CreateOreMaterialTool.Args input) {
            if (input.materialName == null || input.materialName.isBlank())
                throw new IllegalArgumentException("materialName must not be empty");
            String materialName = normalizeMaterialBaseName(input.materialName);
            String oreElementName = uniqueElement(mcreator, defaulted(input.oreElementName, materialName + "Ore"),
                    ModElementType.BLOCK, "oreElementName");
            String rawItemElementName = uniqueElement(mcreator, defaulted(input.rawItemElementName, "Raw" + materialName),
                    ModElementType.ITEM, "rawItemElementName");
            String processedItemElementName = uniqueElement(mcreator,
                    defaulted(input.processedItemElementName, materialName + "Ingot"), ModElementType.ITEM,
                    "processedItemElementName");
            String lootTableElementName = uniqueElement(mcreator,
                    defaulted(input.lootTableElementName, materialName + "OreLoot"), ModElementType.LOOTTABLE,
                    "lootTableElementName");
            String featureElementName = uniqueElement(mcreator,
                    defaulted(input.featureElementName, materialName + "OreFeature"), ModElementType.FEATURE,
                    "featureElementName");
            boolean smelting = input.createSmeltingRecipe == null || input.createSmeltingRecipe;
            boolean blasting = input.createBlastingRecipe == null || input.createBlastingRecipe;
            if (!smelting && input.smeltingRecipeElementName != null && !input.smeltingRecipeElementName.isBlank())
                throw new IllegalArgumentException("smeltingRecipeElementName is ignored when createSmeltingRecipe=false");
            if (!blasting && input.blastingRecipeElementName != null && !input.blastingRecipeElementName.isBlank())
                throw new IllegalArgumentException("blastingRecipeElementName is ignored when createBlastingRecipe=false");
            if (!smelting && input.smeltingXp != null)
                throw new IllegalArgumentException("smeltingXp is ignored when createSmeltingRecipe=false");
            if (!smelting && input.smeltingCookingTime != null)
                throw new IllegalArgumentException("smeltingCookingTime is ignored when createSmeltingRecipe=false");
            if (!blasting && input.blastingXp != null)
                throw new IllegalArgumentException("blastingXp is ignored when createBlastingRecipe=false");
            if (!blasting && input.blastingCookingTime != null)
                throw new IllegalArgumentException("blastingCookingTime is ignored when createBlastingRecipe=false");
            if (!smelting && !blasting)
                throw new IllegalArgumentException("At least one of createSmeltingRecipe or createBlastingRecipe must be true");
            String smeltingRecipeElementName = !smelting ? null : uniqueElement(mcreator,
                    defaulted(input.smeltingRecipeElementName, materialName + "Smelting"), ModElementType.RECIPE,
                    "smeltingRecipeElementName");
            String blastingRecipeElementName = !blasting ? null : uniqueElement(mcreator,
                    defaulted(input.blastingRecipeElementName, materialName + "Blasting"), ModElementType.RECIPE,
                    "blastingRecipeElementName");

            Set<String> distinct = new HashSet<>();
            List<String> values = new ArrayList<>(List.of(oreElementName, rawItemElementName, processedItemElementName,
                    lootTableElementName, featureElementName));
            if (smeltingRecipeElementName != null)
                values.add(smeltingRecipeElementName);
            if (blastingRecipeElementName != null)
                values.add(blastingRecipeElementName);
            for (String value : values) {
                if (!distinct.add(value.toLowerCase(Locale.ROOT)))
                    throw new IllegalArgumentException("Ore-material element names must be distinct; duplicate: " + value);
            }
            return new Names(materialName, oreElementName, rawItemElementName, processedItemElementName,
                    lootTableElementName, featureElementName, smeltingRecipeElementName, blastingRecipeElementName);
        }

        private static String defaulted(@Nullable String input, String defaultValue) {
            return input == null || input.isBlank() ? defaultValue : input;
        }

        private static String uniqueElement(MCreator mcreator, String value, ModElementType<?> type, String field) {
            if (value == null || value.isBlank())
                throw new IllegalArgumentException(field + " must not be empty");
            String name = BridgeElementCreation.prepareNewElement(mcreator, value.trim(), type);
            if (mcreator.getWorkspace().getModElementByName(name) != null)
                throw new IllegalArgumentException(field + " resolves to an existing mod element: " + name);
            return name;
        }
    }

    private record Config(String materialRarity, double oreHardness, double oreResistance, String vanillaToolTier,
            boolean requiresCorrectTool, int oreXpAmountMin, int oreXpAmountMax, int rawDropCountMin,
            int rawDropCountMax, boolean affectedByFortune, boolean explosionDecay, boolean silkTouchDropsOre,
            int veinSize, double discardChanceOnAirExposure, int countPerChunk, int minY, int maxY,
            String heightDistribution, boolean createSmeltingRecipe, boolean createBlastingRecipe, double smeltingXp,
            double blastingXp, int smeltingCookingTime, int blastingCookingTime) {
        static Config resolve(CreateOreMaterialTool.Args input) {
            String rarity = validateChoice("materialRarity", input.materialRarity, "COMMON", RARITIES);
            double hardness = validateDouble("oreHardness", input.oreHardness, 3.0, 0.0, 64000.0);
            double resistance = validateDouble("oreResistance", input.oreResistance, 3.0, 0.0, 64000.0);
            String toolTier = validateChoice("vanillaToolTier", input.vanillaToolTier, "STONE", TOOL_TIERS);
            int xpMin = validateInt("oreXpAmountMin", input.oreXpAmountMin, 0, 0, 1024);
            int xpMax = validateInt("oreXpAmountMax", input.oreXpAmountMax, xpMin, 0, 1024);
            if (xpMin > xpMax)
                throw new IllegalArgumentException("oreXpAmountMin must be less than or equal to oreXpAmountMax");
            int dropMin = validateInt("rawDropCountMin", input.rawDropCountMin, 1, 1, 64);
            int dropMax = validateInt("rawDropCountMax", input.rawDropCountMax, dropMin, 1, 64);
            if (dropMin > dropMax)
                throw new IllegalArgumentException("rawDropCountMin must be less than or equal to rawDropCountMax");
            int veinSize = validateInt("veinSize", input.veinSize, 9, 1, 64);
            double discard = validateDouble("discardChanceOnAirExposure", input.discardChanceOnAirExposure, 0.0, 0.0, 1.0);
            int count = validateInt("countPerChunk", input.countPerChunk, 10, 1, 64);
            int minY = validateInt("minY", input.minY, 0, -2032, 2031);
            int maxY = validateInt("maxY", input.maxY, 64, -2032, 2031);
            if (minY > maxY)
                throw new IllegalArgumentException("minY must be less than or equal to maxY");
            String distribution = validateChoice("heightDistribution", input.heightDistribution, "uniform",
                    HEIGHT_DISTRIBUTIONS);
            boolean smelting = input.createSmeltingRecipe == null || input.createSmeltingRecipe;
            boolean blasting = input.createBlastingRecipe == null || input.createBlastingRecipe;
            double smeltingXp = validateDouble("smeltingXp", input.smeltingXp, 0.7, 0.0, 256.0);
            double blastingXp = validateDouble("blastingXp", input.blastingXp, smeltingXp, 0.0, 256.0);
            int smeltingTime = validateInt("smeltingCookingTime", input.smeltingCookingTime, 200, 1, 1000000);
            int blastingTime = validateInt("blastingCookingTime", input.blastingCookingTime, 100, 1, 1000000);
            return new Config(rarity, hardness, resistance, toolTier,
                    input.requiresCorrectTool == null || input.requiresCorrectTool, xpMin, xpMax, dropMin, dropMax,
                    input.affectedByFortune == null || input.affectedByFortune,
                    input.explosionDecay == null || input.explosionDecay,
                    input.silkTouchDropsOre == null || input.silkTouchDropsOre, veinSize, discard, count, minY, maxY,
                    distribution, smelting, blasting, smeltingXp, blastingXp, smeltingTime, blastingTime);
        }
    }

    private static Map<String, Object> createCookingRecipe(MCreator mcreator, Names names,
            List<BridgeElementCreation.CreatedElement> createdElements, String recipeType, String elementName,
            double xp, int cookingTime) throws Exception {
        CreateRecipeChainTool.RecipeStep step = new CreateRecipeChainTool.RecipeStep();
        step.elementName = elementName;
        step.recipeType = recipeType;
        step.inputs = List.of("CUSTOM:" + names.rawItemElementName());
        step.output = "CUSTOM:" + names.processedItemElementName();
        step.cookingBookCategory = "MISC";
        step.xpReward = xp;
        step.cookingTime = cookingTime;
        step.unlockingItems = List.of("CUSTOM:" + names.rawItemElementName());
        return BridgeRecipeChain.createRecipeChain(mcreator, elementName, List.of(step), createdElements);
    }

    private static void verifyComposition(Workspace workspace, Names names, Config config) {
        ModElement rawElement = workspace.getModElementByName(names.rawItemElementName());
        ModElement processedElement = workspace.getModElementByName(names.processedItemElementName());
        ModElement oreElement = workspace.getModElementByName(names.oreElementName());
        ModElement lootElement = workspace.getModElementByName(names.lootTableElementName());
        ModElement featureElement = workspace.getModElementByName(names.featureElementName());
        if (rawElement == null || rawElement.getType() != ModElementType.ITEM
                || !(rawElement.getGeneratableElement() instanceof Item))
            throw new IllegalStateException("Ore-material composition verification failed; missing canonical raw item");
        if (processedElement == null || processedElement.getType() != ModElementType.ITEM
                || !(processedElement.getGeneratableElement() instanceof Item))
            throw new IllegalStateException("Ore-material composition verification failed; missing canonical processed item");
        if (oreElement == null || oreElement.getType() != ModElementType.BLOCK
                || !(oreElement.getGeneratableElement() instanceof Block ore))
            throw new IllegalStateException("Ore-material composition verification failed; missing canonical ore block");
        if (!ore.useLootTableForDrops || !"pickaxe".equals(ore.destroyTool)
                || !config.vanillaToolTier().equals(ore.vanillaToolTier)
                || ore.requiresCorrectTool != config.requiresCorrectTool())
            throw new IllegalStateException("Ore-material composition verification failed; canonical ore mining/drop flags do not match the request");

        if (lootElement == null || lootElement.getType() != ModElementType.LOOTTABLE
                || !(lootElement.getGeneratableElement() instanceof LootTable lootTable))
            throw new IllegalStateException("Ore-material composition verification failed; missing canonical loot table");
        String oreRegistryName = oreElement.getRegistryName();
        if (!"Block".equals(lootTable.type) || !"mod".equals(lootTable.namespace)
                || !("blocks/" + oreRegistryName).equals(lootTable.name) || lootTable.pools.size() != 1)
            throw new IllegalStateException("Ore-material composition verification failed; canonical loot table is not the ore block table");
        String rawReference = "CUSTOM:" + names.rawItemElementName();
        String oreReference = "CUSTOM:" + names.oreElementName();
        boolean rawEntryFound = false;
        boolean oreEntryFound = false;
        for (LootTable.Pool.Entry entry : lootTable.pools.get(0).entries) {
            String item = entry.item.getUnmappedValue();
            if (rawReference.equalsIgnoreCase(item)) {
                rawEntryFound = true;
                if (entry.minCount != config.rawDropCountMin() || entry.maxCount != config.rawDropCountMax()
                        || entry.affectedByFortune != config.affectedByFortune()
                        || entry.explosionDecay != config.explosionDecay()
                        || entry.silkTouchMode != (config.silkTouchDropsOre() ? 2 : 0))
                    throw new IllegalStateException("Ore-material composition verification failed; raw-material loot entry does not match the request");
            }
            if (oreReference.equalsIgnoreCase(item)) {
                oreEntryFound = true;
                if (entry.minCount != 1 || entry.maxCount != 1 || entry.silkTouchMode != 1)
                    throw new IllegalStateException("Ore-material composition verification failed; silk-touch ore loot entry does not match the request");
            }
        }
        if (!rawEntryFound || (config.silkTouchDropsOre() && !oreEntryFound))
            throw new IllegalStateException("Ore-material composition verification failed; canonical loot table does not contain the expected ore/raw entries");

        if (featureElement == null || featureElement.getType() != ModElementType.FEATURE
                || !(featureElement.getGeneratableElement() instanceof Feature feature))
            throw new IllegalStateException("Ore-material composition verification failed; missing canonical ore feature");
        String xml = feature.featurexml == null ? "" : feature.featurexml;
        if (!xml.contains(oreReference) || !xml.contains("<field name=\"size\">" + config.veinSize() + "</field>")
                || !xml.contains("<field name=\"value\">" + config.countPerChunk() + "</field>"))
            throw new IllegalStateException("Ore-material composition verification failed; canonical feature does not reference the requested ore/generation values");

        if (config.createSmeltingRecipe())
            verifyCookingRecipe(workspace, names.smeltingRecipeElementName(), "Smelting", names, config.smeltingXp(),
                    config.smeltingCookingTime());
        if (config.createBlastingRecipe())
            verifyCookingRecipe(workspace, names.blastingRecipeElementName(), "Blasting", names, config.blastingXp(),
                    config.blastingCookingTime());
    }

    private static void verifyCookingRecipe(Workspace workspace, @Nullable String elementName, String type,
            Names names, double xp, int cookingTime) {
        if (elementName == null)
            throw new IllegalStateException("Ore-material composition verification failed; missing " + type + " recipe name");
        ModElement element = workspace.getModElementByName(elementName);
        if (element == null || element.getType() != ModElementType.RECIPE
                || !(element.getGeneratableElement() instanceof Recipe recipe))
            throw new IllegalStateException("Ore-material composition verification failed; missing canonical " + type + " recipe");
        String input = "Smelting".equals(type) ? recipe.smeltingInputStack.getUnmappedValue()
                : recipe.blastingInputStack.getUnmappedValue();
        String output = "Smelting".equals(type) ? recipe.smeltingReturnStack.getUnmappedValue()
                : recipe.blastingReturnStack.getUnmappedValue();
        if (!type.equals(recipe.recipeType) || !("CUSTOM:" + names.rawItemElementName()).equalsIgnoreCase(input)
                || !("CUSTOM:" + names.processedItemElementName()).equalsIgnoreCase(output)
                || Double.compare(recipe.xpReward, xp) != 0 || recipe.cookingTime != cookingTime)
            throw new IllegalStateException("Ore-material composition verification failed; canonical " + type
                    + " recipe does not match the requested raw-to-processed wiring");
    }

    private static String itemId(Workspace workspace, String elementName) {
        ModElement element = workspace.getModElementByName(elementName);
        return workspace.getWorkspaceSettings().getModID() + ":"
                + (element == null ? "missing" : element.getRegistryName());
    }

    private static void validateTexture(Workspace workspace, @Nullable String input, TextureType type, String field) {
        if (input == null || input.isBlank())
            throw new IllegalArgumentException(field + " is required and must name an existing workspace texture without .png");
        String value = input.trim();
        if (value.endsWith(".png"))
            value = value.substring(0, value.length() - 4);
        if (value.isEmpty() || value.contains("/") || value.contains("\\") || value.contains(":"))
            throw new IllegalArgumentException(field + " must be a simple workspace texture name without .png: " + input);
        try {
            if (!new TextureHolder(workspace, value).toFile(type).isFile())
                throw new IllegalArgumentException(field + " does not exist in the workspace "
                        + type.name().toLowerCase(Locale.ROOT) + " textures: " + input);
        } catch (IOException e) {
            throw new IllegalArgumentException(field + " could not be resolved: " + input, e);
        }
    }

    private static void requireCovered(MCreator mcreator, ModElementType<?> type, String label) {
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(type))
            throw new IllegalArgumentException("The active generator does not support " + label + " elements");
    }

    private static String normalizeMaterialBaseName(String input) {
        String canonical = JavaConventions.convertToValidClassName(input.trim());
        if (canonical == null || canonical.isEmpty())
            throw new IllegalArgumentException("Invalid mod element name");
        if (!JavaConventions.isValidJavaIdentifier(canonical))
            throw new IllegalArgumentException("Invalid mod element name: not a valid Java identifier");
        if (JavaConventions.isStringReservedJavaWord(canonical))
            throw new IllegalArgumentException("Invalid mod element name: contains reserved Java keyword");
        if (net.mcreator.ui.validation.validators.JavaMemberNameValidator.VANILLA_NAMES.contains(canonical))
            throw new IllegalArgumentException(
                    "Invalid mod element name: do not use vanilla names, this can cause build problems");
        if (JavaConventions.containsInvalidJavaNameCharacters(canonical))
            throw new IllegalArgumentException("Invalid mod element name: contains characters that are not allowed");
        if (!StringUtils.isUppercaseLetter(canonical.charAt(0)))
            throw new IllegalArgumentException(
                    "Invalid mod element name: must start with an uppercase letter (CamelCase)");
        return canonical;
    }

    private static int validateInt(String field, @Nullable Integer input, int defaultValue, int min, int max) {
        int value = input == null ? defaultValue : input;
        if (value < min || value > max)
            throw new IllegalArgumentException(field + " must be between " + min + " and " + max);
        return value;
    }

    private static double validateDouble(String field, @Nullable Double input, double defaultValue, double min,
            double max) {
        double value = input == null ? defaultValue : input;
        if (!Double.isFinite(value) || value < min || value > max)
            throw new IllegalArgumentException(field + " must be between " + min + " and " + max);
        return value;
    }

    private static String validateChoice(String field, @Nullable String input, String defaultValue, Set<String> choices) {
        String value = input == null || input.isBlank() ? defaultValue : input.trim();
        for (String choice : choices) {
            if (choice.equalsIgnoreCase(value))
                return choice;
        }
        throw new IllegalArgumentException(field + " must be one of " + choices);
    }
}
