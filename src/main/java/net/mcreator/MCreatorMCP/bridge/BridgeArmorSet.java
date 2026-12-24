package net.mcreator.MCreatorMCP.bridge;

import com.google.gson.JsonParser;
import net.mcreator.element.ModElementType;
import net.mcreator.element.parts.MItemBlock;
import net.mcreator.element.parts.Sound;
import net.mcreator.element.parts.TabEntry;
import net.mcreator.element.parts.TextureHolder;
import net.mcreator.element.parts.procedure.LogicProcedure;
import net.mcreator.element.parts.procedure.Procedure;
import net.mcreator.element.parts.procedure.StringListProcedure;
import net.mcreator.element.types.Armor;
import net.mcreator.element.types.Recipe;
import net.mcreator.generator.GeneratorFile;
import net.mcreator.generator.mapping.NameMapper;
import net.mcreator.minecraft.DataListEntry;
import net.mcreator.minecraft.ElementUtil;
import net.mcreator.minecraft.MCItem;
import net.mcreator.minecraft.RegistryNameFixer;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.init.ArmorMakerTexturesCache;
import net.mcreator.ui.views.ArmorImageMakerView;
import net.mcreator.ui.workspace.resources.TextureType;
import net.mcreator.util.StringUtils;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.elements.ModElement;
import net.mcreator.workspace.elements.TagElement;

import javax.annotation.Nullable;
import java.awt.Color;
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

/**
 * Atomic canonical armor-set orchestration exposed through MCreator's built-in MCP.
 */
final class BridgeArmorSet {

    private static final String DEFAULT_COLOR = "#6A5ACD";
    private static final Set<String> RARITIES = Set.of("COMMON", "UNCOMMON", "RARE", "EPIC");
    private static final Pattern HEX_COLOR = Pattern.compile("#?[0-9a-fA-F]{6}");
    private static final Pattern RESOURCE_ID = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");

    private BridgeArmorSet() {
    }

    static Map<String, Object> createArmorSet(MCreator mcreator, CreateArmorSetTool.Args input) throws Exception {
        return createArmorSet(mcreator, input, null);
    }

    static Map<String, Object> createArmorSet(MCreator mcreator, CreateArmorSetTool.Args input,
            @Nullable List<BridgeElementCreation.CreatedElement> sharedCreatedElements) throws Exception {
        if (input == null)
            throw new IllegalArgumentException("Input must not be null");
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.ARMOR))
            throw new IllegalArgumentException("Armor sets require a generator that supports armor elements");
        boolean includeRecipes = input.includeRecipes == null || input.includeRecipes;
        if (includeRecipes && !mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.RECIPE))
            throw new IllegalArgumentException("Armor-set recipes require a generator that supports recipe elements");
        if (input.setName == null || input.setName.isBlank())
            throw new IllegalArgumentException("setName must not be empty");
        if (input.material == null || input.material.isBlank())
            throw new IllegalArgumentException("material is required and must be a concrete item or item-form block reference");

        String armorElementName = prepareUniqueElement(mcreator, input.setName.trim() + "Armor",
                ModElementType.ARMOR, "setName");
        String canonicalSetName = armorElementName.substring(0, armorElementName.length() - "Armor".length());
        PieceSelection pieces = new PieceSelection(input);
        List<RecipeSpec> recipeSpecs = prepareRecipeSpecs(mcreator, canonicalSetName, pieces, includeRecipes);
        validateDistinctNames(armorElementName, recipeSpecs);

        Preflight preflight = preflight(workspace, input, canonicalSetName, pieces);
        validateArmorItemRegistrationCollisions(workspace, armorElementName, pieces);
        validateTextureTargetsAvailable(workspace, preflight.textureBase());

        ModElement armorModElement = new ModElement(workspace, armorElementName, ModElementType.ARMOR);
        File repairTagFile = repairTagFile(workspace, armorModElement);
        if (repairTagFile.exists())
            throw new IllegalArgumentException("Armor repair-tag output already exists and would be overwritten: "
                    + displayWorkspacePath(workspace, repairTagFile));
        TagElement repairTagElement = repairTagElement(workspace, armorModElement);
        boolean repairTagExisted = workspace.getTagElements().containsKey(repairTagElement);
        Armor armor = buildArmor(workspace, armorModElement, preflight, pieces);
        List<GeneratorFile> armorPreview = previewGeneratedOutputs(mcreator, armor, "armor set");
        boolean armorModelOutput = false;
        for (GeneratorFile file : armorPreview) {
            if (file.getFile().getPath().contains("models") && file.getFile().getName().endsWith(".json"))
                armorModelOutput = true;
        }
        if (!armorModelOutput)
            throw new IllegalArgumentException("The active generator does not emit expected armor item model outputs");

        List<File> textureFiles = textureFiles(workspace, preflight.textureBase());
        List<BridgeElementCreation.CreatedElement> createdElements = sharedCreatedElements == null
                ? new ArrayList<>() : sharedCreatedElements;
        boolean texturesWritten = false;
        Map<String, Object> armorResult;
        List<Map<String, Object>> recipeResults = new ArrayList<>();
        try {
            texturesWritten = true;
            ArmorImageMakerView.generateArmorImages(workspace, preflight.textureBase(), preflight.textureTemplate(),
                    preflight.color(), !preflight.lockSaturationBrightness());
            armorPreview = previewGeneratedOutputs(mcreator, armor, "armor set");

            Map<String, Object> armorExtra = new LinkedHashMap<>();
            armorExtra.put("setName", canonicalSetName);
            armorExtra.put("displayName", preflight.displayName());
            armorExtra.put("textureBase", preflight.textureBase());
            armorExtra.put("textureTemplate", preflight.textureTemplate());
            armorExtra.put("color", preflight.colorHex());
            armorExtra.put("enabledPieces", pieces.enabledNames());
            armorExtra.put("material", preflight.material());
            armorExtra.put("creativeTab", preflight.creativeTab().getUnmappedValue());
            armorExtra.put("rarity", preflight.rarity());
            armorExtra.put("maxDamage", preflight.maxDamage());
            armorExtra.put("enchantability", preflight.enchantability());
            armorExtra.put("toughness", preflight.toughness());
            armorExtra.put("knockbackResistance", preflight.knockbackResistance());
            armorExtra.put("generatedOutputs", workspaceRelativePaths(workspace, armorPreview));
            armorResult = BridgeElementCreation.storeNewElement(mcreator, armorModElement, armor, armorExtra,
                    createdElements);
            BridgeElementCreation.CreatedElement armorCreated = BridgeElementCreation.findCreatedElement(createdElements,
                    armorModElement);
            try {
                verifyGeneratedOutputs(armorPreview, "Armor set");
            } catch (Exception e) {
                BridgeElementLifecycle.removeNewElementAndRestoreBase(mcreator, armorModElement, e,
                        () -> BridgeElementCreation.restoreCreatedElementLocalizations(workspace,
                                armorCreated == null ? List.of() : List.of(armorCreated)));
                throw e;
            }

            for (RecipeSpec spec : recipeSpecs) {
                ModElement recipeElement = new ModElement(workspace, spec.elementName(), ModElementType.RECIPE);
                Recipe recipe = buildRecipe(workspace, recipeElement, preflight.material(), spec, armorElementName);
                List<GeneratorFile> recipePreview = previewGeneratedOutputs(mcreator, recipe, spec.elementName());
                Map<String, Object> recipeExtra = new LinkedHashMap<>();
                recipeExtra.put("piece", spec.piece());
                recipeExtra.put("recipeType", "Crafting");
                recipeExtra.put("output", spec.outputReference(armorElementName));
                recipeExtra.put("generatedOutputs", workspaceRelativePaths(workspace, recipePreview));
                Map<String, Object> recipeResult = BridgeElementCreation.storeNewElement(mcreator, recipeElement,
                        recipe, recipeExtra, createdElements);
                BridgeElementCreation.CreatedElement recipeCreated = BridgeElementCreation.findCreatedElement(createdElements,
                        recipeElement);
                try {
                    verifyGeneratedOutputs(recipePreview, "Armor recipe");
                } catch (Exception e) {
                    BridgeElementLifecycle.removeNewElementAndRestoreBase(mcreator, recipeElement, e,
                            () -> BridgeElementCreation.restoreCreatedElementLocalizations(workspace,
                                    recipeCreated == null ? List.of() : List.of(recipeCreated)));
                    throw e;
                }
                recipeResults.add(recipeResult);
            }
        } catch (Exception e) {
            int rolledBack = BridgeBossEncounter.rollbackCreatedElements(mcreator, createdElements, e);
            if (texturesWritten)
                deleteTextureFiles(textureFiles, e);
            if (!repairTagExisted) {
                try {
                    List<?> tagEntries = workspace.getTagElements().get(repairTagElement);
                    if (tagEntries == null || tagEntries.isEmpty())
                        workspace.removeTagElement(repairTagElement);
                } catch (Exception rollbackFailure) {
                    e.addSuppressed(rollbackFailure);
                }
                deleteRollbackArtifact(repairTagFile, e);
            }
            throw new IllegalStateException("Armor set creation failed; rolled back " + rolledBack
                    + " created element(s): " + e.getMessage(), e);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("created", true);
        result.put("atomicRollback", true);
        result.put("setName", canonicalSetName);
        result.put("armorElementName", armorElementName);
        result.put("armorRegistryName", armorModElement.getRegistryName());
        result.put("textureBase", preflight.textureBase());
        result.put("textureFiles", workspaceRelativeFilePaths(workspace, textureFiles));
        result.put("enabledPieces", pieces.enabledNames());
        result.put("pieceItemIds", pieceItemIds(workspace, armorModElement, pieces));
        result.put("giveCommands", giveCommands(workspace, armorModElement, pieces));
        result.put("includeRecipes", includeRecipes);
        result.put("recipeCount", recipeResults.size());
        result.put("recipes", recipeResults);
        result.put("armor", armorResult);
        return result;
    }

    private static Preflight preflight(Workspace workspace, CreateArmorSetTool.Args input, String canonicalSetName,
            PieceSelection pieces) {
        String displayName = input.displayName == null || input.displayName.isBlank()
                ? StringUtils.machineToReadableName(canonicalSetName) : input.displayName.trim();
        if (displayName.isEmpty() || displayName.length() > 256)
            throw new IllegalArgumentException("displayName must be between 1 and 256 characters");
        String material = BridgeGuiCreation.normalizeItemBlockReference(workspace, input.material, "material");
        if (material.isEmpty() || material.startsWith("TAG:"))
            throw new IllegalArgumentException("material must be a concrete item or item-form block, not air or a tag");
        validateConcreteArmorMaterial(workspace, material);
        validateVanillaRecipeCollision(workspace, material, pieces, input.includeRecipes == null || input.includeRecipes);
        TabEntry creativeTab = creativeTab(workspace, input.creativeTab);
        String template = textureTemplate(input.textureTemplate);
        Color color = parseColor(input.color == null || input.color.isBlank() ? DEFAULT_COLOR : input.color.trim());
        String colorHex = input.color == null || input.color.isBlank() ? DEFAULT_COLOR.toUpperCase(Locale.ROOT)
                : normalizeHexColor(input.color.trim());
        boolean lockSaturationBrightness = input.lockSaturationBrightness == null || input.lockSaturationBrightness;
        int maxDamage = validateInt("maxDamage", input.maxDamage, 15, 0, 1024);
        int enchantability = validateInt("enchantability", input.enchantability, 9, 1, 128000);
        double toughness = validateDouble("toughness", input.toughness, 0, 0, 1024);
        double knockbackResistance = validateDouble("knockbackResistance", input.knockbackResistance, 0, 0, 5);
        int helmet = pieces.helmet() ? validateInt("damageValueHelmet", input.damageValueHelmet, 2, 0, 1024) : 0;
        int body = pieces.body() ? validateInt("damageValueBody", input.damageValueBody, 6, 0, 1024) : 0;
        int leggings = pieces.leggings() ? validateInt("damageValueLeggings", input.damageValueLeggings, 5, 0, 1024) : 0;
        int boots = pieces.boots() ? validateInt("damageValueBoots", input.damageValueBoots, 2, 0, 1024) : 0;
        String rarity = validateChoice("rarity", input.rarity, "COMMON", RARITIES);
        Sound equipSound = equipSound(workspace, input.equipSound);
        String textureBase = RegistryNameFixer.fromCamelCase(canonicalSetName);
        if (textureBase == null || textureBase.isBlank())
            throw new IllegalArgumentException("setName does not produce a valid armor texture registry base");
        return new Preflight(displayName, material, creativeTab, template, color, colorHex, lockSaturationBrightness,
                textureBase, maxDamage, enchantability, toughness, knockbackResistance, helmet, body, leggings, boots,
                rarity, equipSound, input.immuneToFire != null && input.immuneToFire);
    }

    private static void validateConcreteArmorMaterial(Workspace workspace, String material) {
        if (material.startsWith("CUSTOM:"))
            return;
        String mappedId = new NameMapper(workspace, "blocksitems").getMapping(material, 1);
        if (mappedId == null || mappedId.isBlank() || mappedId.startsWith("#") || "minecraft:air".equalsIgnoreCase(mappedId))
            throw new IllegalArgumentException("material must resolve to one concrete item or item-form block, not a grouped/tag-mapped datalist entry: "
                    + material);
    }

    private static void validateVanillaRecipeCollision(Workspace workspace, String material, PieceSelection pieces,
            boolean includeRecipes) {
        if (!includeRecipes || material.startsWith("CUSTOM:"))
            return;
        String mappedId = new NameMapper(workspace, "blocksitems").getMapping(material, 1);
        if (mappedId == null)
            return;
        String normalizedId = mappedId.toLowerCase(Locale.ROOT);
        String itemPath = normalizedId.substring(normalizedId.indexOf(':') + 1);
        boolean anyPiece = pieces.helmet() || pieces.body() || pieces.leggings() || pieces.boots();
        boolean fullSetConflict = switch (itemPath) {
            case "leather", "iron_ingot", "gold_ingot", "diamond" -> anyPiece;
            case "copper_ingot" -> anyPiece && vanillaCopperArmorExists(workspace);
            default -> false;
        };
        boolean helmetOnlyConflict = "turtle_scute".equals(itemPath) && pieces.helmet();
        if (fullSetConflict || helmetOnlyConflict)
            throw new IllegalArgumentException("material uses the same standard crafting pattern as vanilla armor and would shadow the existing recipe output: "
                    + normalizedId + "; choose a custom/unique material or set includeRecipes to false");
    }

    private static boolean vanillaCopperArmorExists(Workspace workspace) {
        String probeKey = "Items.COPPER_CHESTPLATE";
        String mappedId = new NameMapper(workspace, "blocksitems").getMapping(probeKey, 1);
        if (mappedId == null || mappedId.isBlank())
            return false;
        String normalizedId = mappedId.toLowerCase(Locale.ROOT);
        return "copper_chestplate".equals(normalizedId.substring(normalizedId.indexOf(':') + 1));
    }

    private record Preflight(String displayName, String material, TabEntry creativeTab, String textureTemplate,
            Color color, String colorHex, boolean lockSaturationBrightness, String textureBase, int maxDamage,
            int enchantability, double toughness, double knockbackResistance, int damageValueHelmet,
            int damageValueBody, int damageValueLeggings, int damageValueBoots, String rarity, Sound equipSound,
            boolean immuneToFire) {
    }

    private record PieceSelection(boolean helmet, boolean body, boolean leggings, boolean boots) {
        PieceSelection(CreateArmorSetTool.Args input) {
            this(input.enableHelmet == null || input.enableHelmet,
                    input.enableBody == null || input.enableBody,
                    input.enableLeggings == null || input.enableLeggings,
                    input.enableBoots == null || input.enableBoots);
            if (!helmet && !body && !leggings && !boots)
                throw new IllegalArgumentException("At least one armor piece must be enabled");
        }

        List<String> enabledNames() {
            List<String> result = new ArrayList<>();
            if (helmet) result.add("helmet");
            if (body) result.add("body");
            if (leggings) result.add("leggings");
            if (boots) result.add("boots");
            return result;
        }
    }

    private record RecipeSpec(String piece, String elementName, int[] slots) {
        String outputReference(String armorElementName) {
            return "CUSTOM:" + armorElementName + "." + piece;
        }
    }

    private static List<RecipeSpec> prepareRecipeSpecs(MCreator mcreator, String canonicalSetName,
            PieceSelection pieces, boolean includeRecipes) {
        if (!includeRecipes)
            return List.of();
        List<RecipeSpec> specs = new ArrayList<>();
        if (pieces.helmet())
            specs.add(new RecipeSpec("helmet", prepareUniqueElement(mcreator,
                    canonicalSetName + "ArmorHelmetRecipe", ModElementType.RECIPE, "setName"), new int[] { 0, 1, 2, 3, 5 }));
        if (pieces.body())
            specs.add(new RecipeSpec("body", prepareUniqueElement(mcreator,
                    canonicalSetName + "ArmorChestplateRecipe", ModElementType.RECIPE, "setName"), new int[] { 0, 2, 3, 4, 5, 6, 7, 8 }));
        if (pieces.leggings())
            specs.add(new RecipeSpec("legs", prepareUniqueElement(mcreator,
                    canonicalSetName + "ArmorLeggingsRecipe", ModElementType.RECIPE, "setName"), new int[] { 0, 1, 2, 3, 5, 6, 8 }));
        if (pieces.boots())
            specs.add(new RecipeSpec("boots", prepareUniqueElement(mcreator,
                    canonicalSetName + "ArmorBootsRecipe", ModElementType.RECIPE, "setName"), new int[] { 3, 5, 6, 8 }));
        return specs;
    }

    private static Armor buildArmor(Workspace workspace, ModElement modElement, Preflight preflight,
            PieceSelection pieces) {
        Armor armor = new Armor(modElement);
        armor.enableHelmet = pieces.helmet();
        armor.enableBody = pieces.body();
        armor.enableLeggings = pieces.leggings();
        armor.enableBoots = pieces.boots();
        armor.textureHelmet = new TextureHolder(workspace, preflight.textureBase() + "_helmet");
        armor.textureBody = new TextureHolder(workspace, preflight.textureBase() + "_chestplate");
        armor.textureLeggings = new TextureHolder(workspace, preflight.textureBase() + "_leggings");
        armor.textureBoots = new TextureHolder(workspace, preflight.textureBase() + "_boots");
        armor.onHelmetTick = new Procedure(null);
        armor.onBodyTick = new Procedure(null);
        armor.onLeggingsTick = new Procedure(null);
        armor.onBootsTick = new Procedure(null);
        armor.creativeTabs = new ArrayList<>(List.of(preflight.creativeTab()));
        armor.armorTextureFile = preflight.textureBase();
        armor.helmetName = preflight.displayName() + " Helmet";
        armor.bodyName = preflight.displayName() + " Chestplate";
        armor.leggingsName = preflight.displayName() + " Leggings";
        armor.bootsName = preflight.displayName() + " Boots";
        armor.helmetSpecialInformation = new StringListProcedure(null, List.of());
        armor.bodySpecialInformation = new StringListProcedure(null, List.of());
        armor.leggingsSpecialInformation = new StringListProcedure(null, List.of());
        armor.bootsSpecialInformation = new StringListProcedure(null, List.of());
        armor.helmetModelName = "Default";
        armor.bodyModelName = "Default";
        armor.leggingsModelName = "Default";
        armor.bootsModelName = "Default";
        armor.helmetModelTexture = "From armor";
        armor.bodyModelTexture = "From armor";
        armor.leggingsModelTexture = "From armor";
        armor.bootsModelTexture = "From armor";
        armor.helmetItemRenderType = 0;
        armor.bodyItemRenderType = 0;
        armor.leggingsItemRenderType = 0;
        armor.bootsItemRenderType = 0;
        armor.helmetItemCustomModelName = "Normal";
        armor.bodyItemCustomModelName = "Normal";
        armor.leggingsItemCustomModelName = "Normal";
        armor.bootsItemCustomModelName = "Normal";
        armor.helmetGlowCondition = new LogicProcedure(null, false);
        armor.bodyGlowCondition = new LogicProcedure(null, false);
        armor.leggingsGlowCondition = new LogicProcedure(null, false);
        armor.bootsGlowCondition = new LogicProcedure(null, false);
        armor.helmetPiglinNeutral = new LogicProcedure(null, false);
        armor.bodyPiglinNeutral = new LogicProcedure(null, false);
        armor.leggingsPiglinNeutral = new LogicProcedure(null, false);
        armor.bootsPiglinNeutral = new LogicProcedure(null, false);
        armor.helmetImmuneToFire = preflight.immuneToFire();
        armor.bodyImmuneToFire = preflight.immuneToFire();
        armor.leggingsImmuneToFire = preflight.immuneToFire();
        armor.bootsImmuneToFire = preflight.immuneToFire();
        armor.maxDamage = preflight.maxDamage();
        armor.damageValueHelmet = preflight.damageValueHelmet();
        armor.damageValueBody = preflight.damageValueBody();
        armor.damageValueLeggings = preflight.damageValueLeggings();
        armor.damageValueBoots = preflight.damageValueBoots();
        armor.enchantability = preflight.enchantability();
        armor.toughness = preflight.toughness();
        armor.knockbackResistance = preflight.knockbackResistance();
        armor.equipSound = preflight.equipSound();
        armor.repairItems = new ArrayList<>(List.of(new MItemBlock(workspace, preflight.material())));
        armor.rarity = preflight.rarity();
        armor.attributeModifiers = new ArrayList<>();
        return armor;
    }

    private static Recipe buildRecipe(Workspace workspace, ModElement modElement, String material, RecipeSpec spec,
            String armorElementName) {
        Recipe recipe = new Recipe(modElement);
        recipe.recipeType = "Crafting";
        recipe.recipeShapeless = false;
        recipe.craftingBookCategory = "EQUIPMENT";
        recipe.recipeRetstackSize = 1;
        recipe.recipeSlots = new MItemBlock[9];
        for (int i = 0; i < 9; i++)
            recipe.recipeSlots[i] = new MItemBlock(workspace, "");
        for (int slot : spec.slots())
            recipe.recipeSlots[slot] = new MItemBlock(workspace, material);
        recipe.recipeReturnStack = new MItemBlock(workspace, spec.outputReference(armorElementName));
        recipe.unlockingItems = new ArrayList<>(List.of(new MItemBlock(workspace, material)));
        return recipe;
    }

    private static List<GeneratorFile> previewGeneratedOutputs(MCreator mcreator,
            net.mcreator.element.GeneratableElement element, String description) {
        List<GeneratorFile> files = BridgeElementCreation.dryRunGeneratedOutputs(mcreator, element, description);
        if (files.isEmpty())
            throw new IllegalArgumentException("The active generator emits no output for " + description);
        BridgeElementCreation.rejectExistingGeneratedOutputs(mcreator.getWorkspace(), files, description);
        return files;
    }

    private static String prepareUniqueElement(MCreator mcreator, String inputName, ModElementType<?> type, String field) {
        String elementName = BridgeElementCreation.prepareNewElement(mcreator, inputName, type);
        if (mcreator.getWorkspace().getModElementByName(elementName) != null)
            throw new IllegalArgumentException(field + " resolves to an existing mod element: " + elementName);
        return elementName;
    }

    private static void validateDistinctNames(String armorElementName, List<RecipeSpec> specs) {
        Set<String> names = new HashSet<>();
        if (!names.add(armorElementName.toLowerCase(Locale.ROOT)))
            throw new IllegalArgumentException("Armor set derived element names must be distinct");
        for (RecipeSpec spec : specs) {
            if (!names.add(spec.elementName().toLowerCase(Locale.ROOT)))
                throw new IllegalArgumentException("Armor set derived element names must be distinct; duplicate: "
                        + spec.elementName());
        }
    }

    private static void validateTextureTargetsAvailable(Workspace workspace, String textureBase) {
        for (File file : textureFiles(workspace, textureBase)) {
            if (file.exists())
                throw new IllegalArgumentException("Armor texture output already exists and would be overwritten: "
                        + displayWorkspacePath(workspace, file));
        }
    }

    private static List<File> textureFiles(Workspace workspace, String textureBase) {
        List<File> files = new ArrayList<>();
        for (File file : workspace.getFolderManager().getArmorTextureFilesForName(textureBase))
            files.add(file);
        files.add(workspace.getFolderManager().getTextureFile(textureBase + "_helmet", TextureType.ITEM));
        files.add(workspace.getFolderManager().getTextureFile(textureBase + "_chestplate", TextureType.ITEM));
        files.add(workspace.getFolderManager().getTextureFile(textureBase + "_leggings", TextureType.ITEM));
        files.add(workspace.getFolderManager().getTextureFile(textureBase + "_boots", TextureType.ITEM));
        return files;
    }

    private static void deleteTextureFiles(List<File> textureFiles, Exception cause) {
        for (File file : textureFiles)
            deleteRollbackArtifact(file, cause);
    }

    private static void deleteRollbackArtifact(File file, Exception cause) {
        try {
            Files.deleteIfExists(file.toPath());
            File parent = file.getParentFile();
            if (parent != null && parent.isDirectory()) {
                File[] children = parent.listFiles();
                if (children != null && children.length == 0)
                    Files.deleteIfExists(parent.toPath());
            }
        } catch (IOException rollbackFailure) {
            cause.addSuppressed(rollbackFailure);
        }
    }

    private static TagElement repairTagElement(Workspace workspace, ModElement armorModElement) {
        return TagElement.fromString("ITEMS:" + workspace.getWorkspaceSettings().getModID() + ":"
                + armorModElement.getRegistryName() + "_repair_items");
    }

    private static File repairTagFile(Workspace workspace, ModElement armorModElement) {
        return new File(workspace.getWorkspaceFolder(), "src/main/resources/data/"
                + workspace.getWorkspaceSettings().getModID() + "/tags/item/"
                + armorModElement.getRegistryName() + "_repair_items.json");
    }

    private static void validateArmorItemRegistrationCollisions(Workspace workspace, String armorElementName,
            PieceSelection pieces) {
        String modid = workspace.getWorkspaceSettings().getModID();
        String armorRegistry = new ModElement(workspace, armorElementName, ModElementType.ARMOR).getRegistryName();
        Set<String> targetIds = new HashSet<>();
        if (pieces.helmet()) targetIds.add(modid + ":" + armorRegistry + "_helmet");
        if (pieces.body()) targetIds.add(modid + ":" + armorRegistry + "_chestplate");
        if (pieces.leggings()) targetIds.add(modid + ":" + armorRegistry + "_leggings");
        if (pieces.boots()) targetIds.add(modid + ":" + armorRegistry + "_boots");
        for (ModElement element : workspace.getModElements()) {
            for (String targetId : targetIds) {
                if ("code".equals(element.getTypeString()) && targetId.equals(modid + ":" + element.getRegistryName()))
                    throw new IllegalArgumentException("Armor piece registry id " + targetId
                            + " conflicts with custom Java element " + element.getName()
                            + "; custom Java may register item registry entries opaquely");
            }
            for (MCItem mcItem : element.getMCItems()) {
                if (!"item".equals(mcItem.getType()) && !"block".equals(mcItem.getType()))
                    continue;
                String itemId = runtimeItemIdentifier(workspace, mcItem.getName());
                if (itemId != null && targetIds.contains(itemId))
                    throw new IllegalArgumentException("Armor piece registry id " + itemId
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
                if ("body".equals(suffix))
                    suffix = "chestplate";
                else if ("legs".equals(suffix))
                    suffix = "leggings";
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

    private static List<String> pieceItemIds(Workspace workspace, ModElement armorElement, PieceSelection pieces) {
        List<String> ids = new ArrayList<>();
        String base = workspace.getWorkspaceSettings().getModID() + ":" + armorElement.getRegistryName();
        if (pieces.helmet()) ids.add(base + "_helmet");
        if (pieces.body()) ids.add(base + "_chestplate");
        if (pieces.leggings()) ids.add(base + "_leggings");
        if (pieces.boots()) ids.add(base + "_boots");
        return ids;
    }

    private static List<String> giveCommands(Workspace workspace, ModElement armorElement, PieceSelection pieces) {
        List<String> commands = new ArrayList<>();
        for (String id : pieceItemIds(workspace, armorElement, pieces))
            commands.add("give @p " + id);
        return commands;
    }

    private static TabEntry creativeTab(Workspace workspace, @Nullable String input) {
        String raw = input == null || input.isBlank() ? "COMBAT" : input.trim();
        for (DataListEntry entry : ElementUtil.loadAllTabs(workspace)) {
            if (entry.getName().equalsIgnoreCase(raw))
                return new TabEntry(workspace, entry.getName());
        }
        throw new IllegalArgumentException("creativeTab reference not found or unsupported in the active generator: " + raw);
    }

    private static String textureTemplate(@Nullable String input) {
        String raw = input == null || input.isBlank() ? "Standard" : input.trim();
        String[] templates = ArmorMakerTexturesCache.getTemplateNames();
        if (templates != null) {
            for (String template : templates) {
                if (template.equalsIgnoreCase(raw))
                    return template;
            }
        }
        for (String fallback : List.of("Standard", "Chainmail", "Leather")) {
            if (fallback.equalsIgnoreCase(raw))
                return fallback;
        }
        throw new IllegalArgumentException("textureTemplate must be one of Standard, Chainmail, or Leather; got: " + input);
    }

    private static Color parseColor(String input) {
        if (!HEX_COLOR.matcher(input).matches())
            throw new IllegalArgumentException("color must be a hex RGB color in #RRGGBB form: " + input);
        return Color.decode(input.startsWith("#") ? input : "#" + input);
    }

    private static String normalizeHexColor(String input) {
        parseColor(input);
        return (input.startsWith("#") ? input : "#" + input).toUpperCase(Locale.ROOT);
    }

    private static Sound equipSound(Workspace workspace, @Nullable String input) {
        if (input != null && input.isEmpty())
            return new Sound(workspace, "");
        if (input != null && input.isBlank())
            throw new IllegalArgumentException("equipSound must be a sound reference or an explicit empty string for no sound");
        return new Sound(workspace, normalizeSoundReference(workspace,
                input == null ? "item.armor.equip_generic" : input, "equipSound"));
    }

    private static String normalizeSoundReference(Workspace workspace, String rawInput, String field) {
        String raw = rawInput.trim();
        List<DataListEntry> entries = ElementUtil.loadAllSounds(workspace);
        if (raw.startsWith("CUSTOM:")) {
            String custom = raw.substring("CUSTOM:".length());
            for (DataListEntry entry : entries) {
                if (entry.getName().equalsIgnoreCase("CUSTOM:" + custom))
                    return entry.getName();
            }
            throw new IllegalArgumentException(field + " references missing custom sound: " + rawInput);
        }
        String candidate = raw;
        int separator = candidate.indexOf(':');
        if (separator >= 0) {
            String namespace = candidate.substring(0, separator);
            String path = candidate.substring(separator + 1);
            if ("custom".equalsIgnoreCase(namespace) || namespace.equalsIgnoreCase(workspace.getWorkspaceSettings().getModID())) {
                for (DataListEntry entry : entries) {
                    if (entry.getName().equalsIgnoreCase("CUSTOM:" + path))
                        return entry.getName();
                }
                throw new IllegalArgumentException(field + " references missing custom sound: " + rawInput);
            }
            if (!"minecraft".equalsIgnoreCase(namespace))
                throw new IllegalArgumentException(field + " does not support external sound references: " + rawInput);
            candidate = path;
        }
        for (DataListEntry entry : entries) {
            if (!entry.getName().startsWith("CUSTOM:") && entry.getName().equalsIgnoreCase(candidate))
                return entry.getName();
        }
        throw new IllegalArgumentException(field + " sound reference not found or unsupported in the active generator: "
                + rawInput);
    }

    private static String validateChoice(String field, @Nullable String input, String defaultValue, Set<String> choices) {
        String value = input == null || input.isBlank() ? defaultValue : input.trim().toUpperCase(Locale.ROOT);
        if (!choices.contains(value))
            throw new IllegalArgumentException(field + " must be one of " + choices + "; got: " + input);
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
            throw new IllegalArgumentException(field + " must be a finite number between " + min + " and " + max);
        return value;
    }

    private static void verifyGeneratedOutputs(List<GeneratorFile> previewFiles, String description) throws IOException {
        for (GeneratorFile file : previewFiles) {
            File target = file.getFile();
            if (!target.isFile())
                throw new IllegalStateException(description + " generated-output verification failed; missing: "
                        + target.getAbsolutePath());
            String actual = Files.readString(target.toPath());
            if (!generatedContentsEqual(file, actual))
                throw new IllegalStateException(description + " generated-output verification failed; generated content differs from canonical generation preview: "
                        + target.getAbsolutePath() + " (" + mismatchDetail(file, actual) + ")");
        }
    }

    private static String mismatchDetail(GeneratorFile file, String actual) {
        String expected = file.contents();
        if (file.writer() == GeneratorFile.Writer.JAVA) {
            List<String> expectedTokens = javaTokenStream(stripOrganizedImports(expected));
            List<String> actualTokens = javaTokenStream(stripOrganizedImports(actual));
            int limit = Math.min(expectedTokens.size(), actualTokens.size());
            for (int i = 0; i < limit; i++) {
                if (!expectedTokens.get(i).equals(actualTokens.get(i)))
                    return "first Java token difference at " + i + ": expected '" + expectedTokens.get(i)
                            + "' but was '" + actualTokens.get(i) + "'";
            }
            return "Java token count expected " + expectedTokens.size() + " but was " + actualTokens.size();
        }
        return "expected length " + expected.length() + ", actual length " + actual.length();
    }

    private static boolean generatedContentsEqual(GeneratorFile file, String actual) {
        String expected = file.contents();
        if (expected.equals(actual))
            return true;
        if (file.writer() == GeneratorFile.Writer.JAVA)
            return javaTokenStream(stripOrganizedImports(expected)).equals(javaTokenStream(stripOrganizedImports(actual)));
        try {
            return JsonParser.parseString(expected).equals(JsonParser.parseString(actual));
        } catch (Exception e) {
            return false;
        }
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

    private static List<String> workspaceRelativePaths(Workspace workspace, List<GeneratorFile> files) {
        List<String> paths = new ArrayList<>();
        for (GeneratorFile file : files)
            paths.add(displayWorkspacePath(workspace, file.getFile()));
        return paths;
    }

    private static List<String> workspaceRelativeFilePaths(Workspace workspace, List<File> files) {
        List<String> paths = new ArrayList<>();
        for (File file : files)
            paths.add(displayWorkspacePath(workspace, file));
        return paths;
    }

    private static String displayWorkspacePath(Workspace workspace, File file) {
        try {
            return workspace.getFolderManager().getWorkspaceFolder().toPath().relativize(file.toPath()).toString();
        } catch (Exception e) {
            return file.getAbsolutePath();
        }
    }
}
