package net.mcreator.MCreatorMCP.bridge;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.mcreator.element.ModElementType;
import net.mcreator.element.parts.MItemBlock;
import net.mcreator.element.parts.TabEntry;
import net.mcreator.element.parts.TextureHolder;
import net.mcreator.element.parts.procedure.LogicProcedure;
import net.mcreator.element.parts.procedure.Procedure;
import net.mcreator.element.parts.procedure.StringListProcedure;
import net.mcreator.element.types.Recipe;
import net.mcreator.element.types.Tool;
import net.mcreator.generator.GeneratorFile;
import net.mcreator.generator.TagsUtils;
import net.mcreator.generator.mapping.NameMapper;
import net.mcreator.java.JavaConventions;
import net.mcreator.minecraft.DataListEntry;
import net.mcreator.minecraft.ElementUtil;
import net.mcreator.minecraft.MCItem;
import net.mcreator.minecraft.RegistryNameFixer;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.tools.utils.ModElementNameValidation;
import net.mcreator.ui.validation.validators.JavaMemberNameValidator;
import net.mcreator.ui.workspace.resources.TextureType;
import net.mcreator.util.StringUtils;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.elements.ModElement;
import net.mcreator.workspace.elements.TagElement;

import javax.annotation.Nullable;
import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Atomic canonical tool/weapon-set orchestration exposed through MCreator's built-in MCP.
 */
final class BridgeToolSet {

    private static final String DEFAULT_COLOR = "#6A5ACD";
    private static final Set<String> RARITIES = Set.of("COMMON", "UNCOMMON", "RARE", "EPIC");
    private static final Set<String> HARVEST_TIERS = Set.of("WOOD", "STONE", "IRON", "DIAMOND", "GOLD", "NETHERITE");
    private static final Pattern HEX_COLOR = Pattern.compile("#?[0-9a-fA-F]{6}");
    private static final Pattern RESOURCE_ID = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");

    private BridgeToolSet() {
    }

    static Map<String, Object> createToolSet(MCreator mcreator, CreateToolSetTool.Args input) throws Exception {
        if (input == null)
            throw new IllegalArgumentException("Input must not be null");
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.TOOL))
            throw new IllegalArgumentException("Tool sets require a generator that supports tool elements");
        boolean includeRecipes = input.includeRecipes == null || input.includeRecipes;
        if (includeRecipes && !mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.RECIPE))
            throw new IllegalArgumentException("Tool-set recipes require a generator that supports recipe elements");
        if (input.setName == null || input.setName.isBlank())
            throw new IllegalArgumentException("setName must not be empty");
        if (input.material == null || input.material.isBlank())
            throw new IllegalArgumentException("material is required and must be a concrete item or item-form block reference");

        ToolSelection selection = new ToolSelection(input);
        String canonicalSetName = normalizeSetBaseName(input.setName.trim());
        List<ToolSpec> toolSpecs = prepareToolSpecs(mcreator, canonicalSetName, selection);
        List<RecipeSpec> recipeSpecs = prepareRecipeSpecs(mcreator, canonicalSetName, toolSpecs, includeRecipes);
        validateDistinctNames(toolSpecs, recipeSpecs);

        Preflight preflight = preflight(workspace, input, canonicalSetName, selection);
        validateToolItemRegistrationCollisions(workspace, toolSpecs);
        validateTextureTargetsAvailable(workspace, toolSpecs);
        List<RepairTagTarget> repairTagTargets = repairTagTargets(workspace, toolSpecs);
        validateRepairTagTargetsAvailable(repairTagTargets);
        String stick = BridgeGuiCreation.normalizeItemBlockReference(workspace, "minecraft:stick", "stick");
        validateRecipeInputCollisions(workspace, recipeSpecs, preflight.material(), stick);

        List<File> textureFiles = textureFiles(workspace, toolSpecs);
        List<BridgeElementCreation.CreatedElement> createdElements = new ArrayList<>();
        List<Map<String, Object>> toolResults = new ArrayList<>();
        List<Map<String, Object>> recipeResults = new ArrayList<>();
        List<ToolBuild> builds = new ArrayList<>();
        try {
            for (ToolSpec spec : toolSpecs)
                writeToolTexture(spec.textureFile(workspace), spec.kind(), preflight.color());

            for (ToolSpec spec : toolSpecs) {
                ModElement toolElement = new ModElement(workspace, spec.elementName(), ModElementType.TOOL);
                Tool tool = buildTool(workspace, toolElement, preflight, spec);
                List<GeneratorFile> preview = previewGeneratedOutputs(mcreator, tool, spec.kind().displayName() + " tool");
                validateExpectedToolOutputs(spec, toolElement, preview);
                builds.add(new ToolBuild(spec, toolElement, tool, preview));
            }

            for (ToolBuild build : builds) {
                Map<String, Object> toolExtra = new LinkedHashMap<>();
                toolExtra.put("toolType", build.spec().kind().mcreatorType());
                toolExtra.put("displayName", build.tool().name);
                toolExtra.put("texture", build.spec().textureName());
                toolExtra.put("creativeTab", preflight.creativeTab().getUnmappedValue());
                toolExtra.put("rarity", preflight.rarity());
                toolExtra.put("usageCount", preflight.usageCount());
                toolExtra.put("efficiency", preflight.efficiency());
                toolExtra.put("enchantability", preflight.enchantability());
                toolExtra.put("damageVsEntity", build.tool().damageVsEntity);
                toolExtra.put("attackSpeed", build.tool().attackSpeed);
                toolExtra.put("blockDropsTier", preflight.blockDropsTier());
                toolExtra.put("generatedOutputs", workspaceRelativePaths(workspace, build.preview()));
                Map<String, Object> toolResult = BridgeElementCreation.storeNewElement(mcreator, build.modElement(),
                        build.tool(), toolExtra, createdElements);
                BridgeElementCreation.CreatedElement toolCreated = BridgeElementCreation.findCreatedElement(createdElements,
                        build.modElement());
                try {
                    verifyGeneratedOutputs(build.preview(), "Tool set");
                } catch (Exception e) {
                    BridgeElementLifecycle.removeNewElementAndRestoreBase(mcreator, build.modElement(), e,
                            () -> BridgeElementCreation.restoreCreatedElementLocalizations(workspace,
                                    toolCreated == null ? List.of() : List.of(toolCreated)));
                    throw e;
                }
                toolResults.add(toolResult);
            }

            for (RecipeSpec spec : recipeSpecs) {
                ModElement recipeElement = new ModElement(workspace, spec.elementName(), ModElementType.RECIPE);
                Recipe recipe = buildRecipe(workspace, recipeElement, preflight.material(), stick, spec);
                List<GeneratorFile> recipePreview = previewGeneratedOutputs(mcreator, recipe, spec.elementName());
                Map<String, Object> recipeExtra = new LinkedHashMap<>();
                recipeExtra.put("tool", spec.toolSpec().kind().displayName());
                recipeExtra.put("recipeType", "Crafting");
                recipeExtra.put("output", "CUSTOM:" + spec.toolSpec().elementName());
                recipeExtra.put("generatedOutputs", workspaceRelativePaths(workspace, recipePreview));
                Map<String, Object> recipeResult = BridgeElementCreation.storeNewElement(mcreator, recipeElement,
                        recipe, recipeExtra, createdElements);
                BridgeElementCreation.CreatedElement recipeCreated = BridgeElementCreation.findCreatedElement(createdElements,
                        recipeElement);
                try {
                    verifyGeneratedOutputs(recipePreview, "Tool recipe");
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
            deleteTextureFiles(textureFiles, e);
            rollbackRepairTags(workspace, repairTagTargets, e);
            throw new IllegalStateException("Tool set creation failed; rolled back " + rolledBack
                    + " created element(s): " + e.getMessage(), e);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("created", true);
        result.put("atomicRollback", true);
        result.put("setName", canonicalSetName);
        result.put("textureFiles", workspaceRelativeFilePaths(workspace, textureFiles));
        result.put("enabledTools", selection.enabledNames());
        result.put("toolItemIds", toolItemIds(workspace, toolSpecs));
        result.put("giveCommands", giveCommands(workspace, toolSpecs));
        result.put("includeRecipes", includeRecipes);
        result.put("toolCount", toolResults.size());
        result.put("tools", toolResults);
        result.put("recipeCount", recipeResults.size());
        result.put("recipes", recipeResults);
        return result;
    }

    private enum ToolKind {
        SWORD("Sword", "sword", "Sword", 5.0, 1.6, new int[] { 1, 4 }, new int[] { 7 }),
        PICKAXE("Pickaxe", "pickaxe", "Pickaxe", 3.0, 1.2, new int[] { 0, 1, 2 }, new int[] { 4, 7 }),
        AXE("Axe", "axe", "Axe", 7.0, 0.9, new int[] { 0, 1, 3 }, new int[] { 4, 7 }),
        SHOVEL("Shovel", "shovel", "Spade", 3.5, 1.0, new int[] { 1 }, new int[] { 4, 7 }),
        HOE("Hoe", "hoe", "Hoe", 1.0, 2.0, new int[] { 0, 1 }, new int[] { 4, 7 });

        private final String displayName;
        private final String fileSuffix;
        private final String mcreatorType;
        private final double defaultDamage;
        private final double defaultAttackSpeed;
        private final int[] materialSlots;
        private final int[] stickSlots;

        ToolKind(String displayName, String fileSuffix, String mcreatorType, double defaultDamage,
                double defaultAttackSpeed, int[] materialSlots, int[] stickSlots) {
            this.displayName = displayName;
            this.fileSuffix = fileSuffix;
            this.mcreatorType = mcreatorType;
            this.defaultDamage = defaultDamage;
            this.defaultAttackSpeed = defaultAttackSpeed;
            this.materialSlots = materialSlots;
            this.stickSlots = stickSlots;
        }

        String displayName() {
            return displayName;
        }

        String fileSuffix() {
            return fileSuffix;
        }

        String mcreatorType() {
            return mcreatorType;
        }

        double defaultDamage() {
            return defaultDamage;
        }

        double defaultAttackSpeed() {
            return defaultAttackSpeed;
        }

        int[] materialSlots() {
            return materialSlots;
        }

        int[] stickSlots() {
            return stickSlots;
        }
    }

    private record ToolSelection(boolean sword, boolean pickaxe, boolean axe, boolean shovel, boolean hoe) {
        ToolSelection(CreateToolSetTool.Args input) {
            this(input.enableSword == null || input.enableSword,
                    input.enablePickaxe == null || input.enablePickaxe,
                    input.enableAxe == null || input.enableAxe,
                    input.enableShovel == null || input.enableShovel,
                    input.enableHoe == null || input.enableHoe);
            if (!sword && !pickaxe && !axe && !shovel && !hoe)
                throw new IllegalArgumentException("At least one tool type must be enabled");
        }

        List<ToolKind> kinds() {
            List<ToolKind> result = new ArrayList<>();
            if (sword) result.add(ToolKind.SWORD);
            if (pickaxe) result.add(ToolKind.PICKAXE);
            if (axe) result.add(ToolKind.AXE);
            if (shovel) result.add(ToolKind.SHOVEL);
            if (hoe) result.add(ToolKind.HOE);
            return result;
        }

        List<String> enabledNames() {
            List<String> result = new ArrayList<>();
            for (ToolKind kind : kinds())
                result.add(kind.fileSuffix());
            return result;
        }
    }

    private record ToolSpec(ToolKind kind, String elementName, String textureName) {
        File textureFile(Workspace workspace) {
            return workspace.getFolderManager().getTextureFile(textureName, TextureType.ITEM);
        }
    }

    private record RecipeSpec(ToolSpec toolSpec, String elementName) {
    }

    private record ToolBuild(ToolSpec spec, ModElement modElement, Tool tool, List<GeneratorFile> preview) {
    }

    private record RepairTagTarget(ModElement toolElement, TagElement tagElement, TagElement modNamespaceTagElement,
            @Nullable File tagFile, boolean existed) {
    }

    private record Preflight(String displayName, String material, TabEntry creativeTab, Color color, String colorHex,
            int usageCount, double efficiency, int enchantability, String blockDropsTier, String rarity,
            boolean immuneToFire, EnumMap<ToolKind, Double> damageValues, EnumMap<ToolKind, Double> attackSpeeds) {
    }

    private static List<ToolSpec> prepareToolSpecs(MCreator mcreator, String canonicalSetName, ToolSelection selection) {
        String textureBase = RegistryNameFixer.fromCamelCase(canonicalSetName);
        if (textureBase == null || textureBase.isBlank())
            throw new IllegalArgumentException("setName does not produce a valid tool texture registry base");
        List<ToolSpec> specs = new ArrayList<>();
        for (ToolKind kind : selection.kinds()) {
            String elementName = prepareUniqueElement(mcreator, canonicalSetName + kind.displayName(),
                    ModElementType.TOOL, "setName");
            specs.add(new ToolSpec(kind, elementName, textureBase + "_" + kind.fileSuffix()));
        }
        return specs;
    }

    private static List<RecipeSpec> prepareRecipeSpecs(MCreator mcreator, String canonicalSetName,
            List<ToolSpec> toolSpecs, boolean includeRecipes) {
        if (!includeRecipes)
            return List.of();
        List<RecipeSpec> specs = new ArrayList<>();
        for (ToolSpec toolSpec : toolSpecs) {
            String elementName = prepareUniqueElement(mcreator,
                    canonicalSetName + toolSpec.kind().displayName() + "Recipe", ModElementType.RECIPE, "setName");
            specs.add(new RecipeSpec(toolSpec, elementName));
        }
        return specs;
    }

    private static Preflight preflight(Workspace workspace, CreateToolSetTool.Args input, String canonicalSetName,
            ToolSelection selection) {
        String displayName = input.displayName == null || input.displayName.isBlank()
                ? StringUtils.machineToReadableName(canonicalSetName) : input.displayName.trim();
        if (displayName.isEmpty() || displayName.length() > 256)
            throw new IllegalArgumentException("displayName must be between 1 and 256 characters");
        String material = BridgeGuiCreation.normalizeItemBlockReference(workspace, input.material, "material");
        if (material.isEmpty() || material.startsWith("TAG:"))
            throw new IllegalArgumentException("material must be a concrete item or item-form block, not air or a tag");
        validateConcreteToolMaterial(workspace, material);
        validateVanillaRecipeCollision(workspace, material, input.includeRecipes == null || input.includeRecipes);
        TabEntry creativeTab = creativeTab(workspace, input.creativeTab);
        Color color = parseColor(input.color == null || input.color.isBlank() ? DEFAULT_COLOR : input.color.trim());
        String colorHex = input.color == null || input.color.isBlank() ? DEFAULT_COLOR.toUpperCase(Locale.ROOT)
                : normalizeHexColor(input.color.trim());
        int usageCount = validateInt("usageCount", input.usageCount, 450, 1, 128000);
        double efficiency = validateDouble("efficiency", input.efficiency, 6.0, 0, 1024);
        int enchantability = validateInt("enchantability", input.enchantability, 10, 1, 128000);
        String blockDropsTier = validateChoice("blockDropsTier", input.blockDropsTier, "IRON", HARVEST_TIERS);
        String rarity = validateChoice("rarity", input.rarity, "COMMON", RARITIES);
        EnumMap<ToolKind, Double> damages = new EnumMap<>(ToolKind.class);
        EnumMap<ToolKind, Double> speeds = new EnumMap<>(ToolKind.class);
        for (ToolKind kind : selection.kinds()) {
            damages.put(kind, validateDouble("damageVsEntity" + kind.displayName(), damageInput(kind, input),
                    kind.defaultDamage(), 1, 1024));
            speeds.put(kind, validateDouble("attackSpeed" + kind.displayName(), attackSpeedInput(kind, input),
                    kind.defaultAttackSpeed(), 0, 1024));
        }
        return new Preflight(displayName, material, creativeTab, color, colorHex, usageCount, efficiency, enchantability,
                blockDropsTier, rarity, input.immuneToFire != null && input.immuneToFire, damages, speeds);
    }

    private static @Nullable Double damageInput(ToolKind kind, CreateToolSetTool.Args input) {
        return switch (kind) {
            case SWORD -> input.damageVsEntitySword;
            case PICKAXE -> input.damageVsEntityPickaxe;
            case AXE -> input.damageVsEntityAxe;
            case SHOVEL -> input.damageVsEntityShovel;
            case HOE -> input.damageVsEntityHoe;
        };
    }

    private static @Nullable Double attackSpeedInput(ToolKind kind, CreateToolSetTool.Args input) {
        return switch (kind) {
            case SWORD -> input.attackSpeedSword;
            case PICKAXE -> input.attackSpeedPickaxe;
            case AXE -> input.attackSpeedAxe;
            case SHOVEL -> input.attackSpeedShovel;
            case HOE -> input.attackSpeedHoe;
        };
    }

    private static void validateConcreteToolMaterial(Workspace workspace, String material) {
        if (material.startsWith("CUSTOM:"))
            return;
        String mappedId = new NameMapper(workspace, "blocksitems").getMapping(material, 1);
        if (mappedId == null || mappedId.isBlank() || mappedId.startsWith("#") || "minecraft:air".equalsIgnoreCase(mappedId))
            throw new IllegalArgumentException("material must resolve to one concrete item or item-form block, not a grouped/tag-mapped datalist entry: "
                    + material);
    }

    private static void validateVanillaRecipeCollision(Workspace workspace, String material, boolean includeRecipes) {
        if (!includeRecipes || material.startsWith("CUSTOM:"))
            return;
        String mappedId = new NameMapper(workspace, "blocksitems").getMapping(material, 1);
        if (mappedId == null)
            return;
        String normalizedId = mappedId.toLowerCase(Locale.ROOT);
        String itemPath = normalizedId.substring(normalizedId.indexOf(':') + 1);
        boolean conflict = itemPath.endsWith("_planks")
                || Set.of("cobblestone", "blackstone", "cobbled_deepslate", "iron_ingot", "gold_ingot", "diamond").contains(itemPath)
                || ("copper_ingot".equals(itemPath) && vanillaCopperToolsExist(workspace));
        if (conflict)
            throw new IllegalArgumentException("material uses the same standard stick-based crafting patterns as vanilla tools and would shadow the existing recipe outputs: "
                    + normalizedId + "; choose a custom/unique material or set includeRecipes to false");
    }

    private static boolean vanillaCopperToolsExist(Workspace workspace) {
        String probeKey = "Items.COPPER_PICKAXE";
        String mappedId = new NameMapper(workspace, "blocksitems").getMapping(probeKey, 1);
        if (mappedId == null || mappedId.isBlank())
            return false;
        String normalizedId = mappedId.toLowerCase(Locale.ROOT);
        return "copper_pickaxe".equals(normalizedId.substring(normalizedId.indexOf(':') + 1));
    }

    private static Tool buildTool(Workspace workspace, ModElement modElement, Preflight preflight, ToolSpec spec) {
        Tool tool = new Tool(modElement);
        tool.toolType = spec.kind().mcreatorType();
        tool.renderType = 0;
        tool.blockingRenderType = 0;
        tool.texture = new TextureHolder(workspace, spec.textureName());
        tool.customModelName = "Normal";
        tool.blockingModelName = "Normal blocking";
        tool.guiTexture = new TextureHolder(workspace, "");
        tool.name = preflight.displayName() + " " + spec.kind().displayName();
        tool.rarity = preflight.rarity();
        tool.specialInformation = new StringListProcedure(null, List.of());
        tool.creativeTabs = new ArrayList<>(List.of(preflight.creativeTab()));
        tool.efficiency = preflight.efficiency();
        tool.attackSpeed = preflight.attackSpeeds().get(spec.kind());
        tool.enchantability = preflight.enchantability();
        tool.damageVsEntity = preflight.damageValues().get(spec.kind());
        tool.usageCount = preflight.usageCount();
        tool.glowCondition = new LogicProcedure(null, false);
        tool.repairItems = new ArrayList<>(List.of(new MItemBlock(workspace, preflight.material())));
        tool.immuneToFire = preflight.immuneToFire();
        tool.blockDropsTier = preflight.blockDropsTier();
        tool.additionalDropCondition = new Procedure(null);
        tool.blocksAffected = new ArrayList<>();
        tool.attributeModifiers = new ArrayList<>();
        tool.stayInGridWhenCrafting = false;
        tool.damageOnCrafting = false;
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

    private static Recipe buildRecipe(Workspace workspace, ModElement modElement, String material, String stick,
            RecipeSpec spec) {
        Recipe recipe = new Recipe(modElement);
        recipe.recipeType = "Crafting";
        recipe.recipeShapeless = false;
        recipe.craftingBookCategory = "EQUIPMENT";
        recipe.recipeRetstackSize = 1;
        recipe.recipeSlots = new MItemBlock[9];
        for (int i = 0; i < 9; i++)
            recipe.recipeSlots[i] = new MItemBlock(workspace, "");
        for (int slot : spec.toolSpec().kind().materialSlots())
            recipe.recipeSlots[slot] = new MItemBlock(workspace, material);
        for (int slot : spec.toolSpec().kind().stickSlots())
            recipe.recipeSlots[slot] = new MItemBlock(workspace, stick);
        recipe.recipeReturnStack = new MItemBlock(workspace, "CUSTOM:" + spec.toolSpec().elementName());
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

    private static void validateExpectedToolOutputs(ToolSpec spec, ModElement toolElement, List<GeneratorFile> preview) {
        boolean javaOutput = false;
        boolean modelOutput = false;
        for (GeneratorFile file : preview) {
            String name = file.getFile().getName();
            if ((spec.elementName() + "Item.java").equals(name))
                javaOutput = true;
            if ((toolElement.getRegistryName() + ".json").equals(name) && file.getFile().getPath().contains("models"))
                modelOutput = true;
        }
        if (!javaOutput || !modelOutput)
            throw new IllegalArgumentException("The active generator does not emit expected tool Java/item-model outputs");
    }

    private static String prepareUniqueElement(MCreator mcreator, String inputName, ModElementType<?> type, String field) {
        String elementName = BridgeElementCreation.prepareNewElement(mcreator, inputName, type);
        if (mcreator.getWorkspace().getModElementByName(elementName) != null)
            throw new IllegalArgumentException(field + " resolves to an existing mod element: " + elementName);
        return elementName;
    }

    private static String normalizeSetBaseName(String name) {
        String canonical = JavaConventions.convertToValidClassName(name);
        if (canonical == null || canonical.isEmpty())
            throw new IllegalArgumentException("Invalid mod element name");
        if (!JavaConventions.isValidJavaIdentifier(canonical))
            throw new IllegalArgumentException("Invalid mod element name: not a valid Java identifier");
        if (JavaConventions.isStringReservedJavaWord(canonical))
            throw new IllegalArgumentException("Invalid mod element name: contains reserved Java keyword");
        if (JavaMemberNameValidator.VANILLA_NAMES.contains(canonical))
            throw new IllegalArgumentException(
                    "Invalid mod element name: do not use vanilla names, this can cause build problems");
        if (JavaConventions.containsInvalidJavaNameCharacters(canonical))
            throw new IllegalArgumentException("Invalid mod element name: contains characters that are not allowed");
        if (!StringUtils.isUppercaseLetter(canonical.charAt(0)))
            throw new IllegalArgumentException(
                    "Invalid mod element name: must start with an uppercase letter (CamelCase)");
        return canonical;
    }

    private static void validateRecipeInputCollisions(Workspace workspace, List<RecipeSpec> recipeSpecs,
            String material, String stick) {
        if (recipeSpecs.isEmpty())
            return;
        List<RecipeCollisionCandidate> candidates = new ArrayList<>();
        for (RecipeSpec spec : recipeSpecs) {
            ModElement previewElement = new ModElement(workspace, spec.elementName(), ModElementType.RECIPE);
            Recipe candidate = buildRecipe(workspace, previewElement, material, stick, spec);
            ShapedRecipePattern pattern = shapedRecipePattern(candidate);
            if (pattern == null)
                throw new IllegalArgumentException("Tool recipe generation did not produce a shaped crafting recipe for "
                        + spec.elementName());
            for (RecipeCollisionCandidate prior : candidates) {
                if (shapedRecipesOverlap(pattern, prior.pattern()))
                    throw new IllegalArgumentException("Tool recipes " + prior.elementName() + " and "
                            + spec.elementName() + " would use overlapping shaped crafting inputs");
            }
            candidates.add(new RecipeCollisionCandidate(spec.elementName(), pattern));
        }
        for (ModElement existing : workspace.getModElementsByType(ModElementType.RECIPE)) {
            List<ShapedRecipePattern> existingPatterns = shapedRecipePatterns(workspace, existing);
            for (ShapedRecipePattern existingPattern : existingPatterns) {
                for (RecipeCollisionCandidate candidate : candidates) {
                    if (shapedRecipesOverlap(candidate.pattern(), existingPattern))
                        throw new IllegalArgumentException("Tool recipe " + candidate.elementName()
                                + " would use overlapping shaped crafting inputs with existing recipe element "
                                + existing.getName() + "; choose a different material or set includeRecipes to false");
                }
            }
        }
    }

    private record RecipeCollisionCandidate(String elementName, ShapedRecipePattern pattern) {
    }

    private record ShapedRecipePattern(int width, int height, String[][] ingredients, boolean[][] tagLike) {
    }

    private static List<ShapedRecipePattern> shapedRecipePatterns(Workspace workspace, ModElement element) {
        if (!(element.getGeneratableElement() instanceof Recipe recipe))
            return List.of();
        if (!element.isCodeLocked()) {
            ShapedRecipePattern pattern = shapedRecipePattern(recipe);
            return pattern == null ? List.of() : List.of(pattern);
        }
        return lockedGeneratedRecipePatterns(workspace, element, recipe);
    }

    private static @Nullable ShapedRecipePattern shapedRecipePattern(Recipe recipe) {
        if (!"Crafting".equals(recipe.recipeType) || recipe.recipeShapeless || recipe.recipeSlots == null
                || recipe.recipeSlots.length != 9)
            return null;
        String[][] ingredients = new String[3][3];
        boolean[][] tagLike = new boolean[3][3];
        for (int slot = 0; slot < 9; slot++) {
            MItemBlock ingredient = recipe.recipeSlots[slot];
            if (blankRecipeSlot(ingredient))
                continue;
            ingredients[slot / 3][slot % 3] = ingredientSignature(ingredient);
            tagLike[slot / 3][slot % 3] = ingredient.isTag();
        }
        return cropRecipePattern(ingredients, tagLike);
    }

    private static List<ShapedRecipePattern> lockedGeneratedRecipePatterns(Workspace workspace, ModElement element,
            Recipe recipe) {
        List<ShapedRecipePattern> patterns = new ArrayList<>();
        for (File recipeFile : generatedRecipeFiles(workspace, recipe)) {
            if (!recipeFile.isFile())
                continue;
            ShapedRecipePattern pattern = lockedGeneratedRecipePattern(element, recipeFile);
            if (pattern != null)
                patterns.add(pattern);
        }
        return patterns;
    }

    private static @Nullable ShapedRecipePattern lockedGeneratedRecipePattern(ModElement element, File recipeFile) {
        JsonObject root;
        try {
            root = JsonParser.parseString(Files.readString(recipeFile.toPath())).getAsJsonObject();
        } catch (Exception e) {
            throw new IllegalArgumentException("Existing code-locked recipe element " + element.getName()
                    + " has unreadable generated recipe JSON for collision validation: " + recipeFile.getPath(), e);
        }
        String type = root.has("type") && root.get("type").isJsonPrimitive() ? root.get("type").getAsString() : "";
        if (!"minecraft:crafting_shaped".equals(type) && !"crafting_shaped".equals(type))
            return null;
        if (!root.has("pattern") || !root.get("pattern").isJsonArray() || !root.has("key")
                || !root.get("key").isJsonObject())
            throw new IllegalArgumentException("Existing code-locked recipe element " + element.getName()
                    + " has malformed shaped recipe JSON for collision validation: " + recipeFile.getPath());
        JsonArray patternJson = root.getAsJsonArray("pattern");
        JsonObject keyJson = root.getAsJsonObject("key");
        if (patternJson.size() < 1 || patternJson.size() > 3)
            throw malformedLockedRecipe(element, recipeFile);
        List<String> rows = new ArrayList<>();
        int width = -1;
        for (JsonElement rowElement : patternJson) {
            if (!rowElement.isJsonPrimitive())
                throw malformedLockedRecipe(element, recipeFile);
            String row = rowElement.getAsString();
            if (row.length() > 3 || (width >= 0 && row.length() != width))
                throw malformedLockedRecipe(element, recipeFile);
            width = Math.max(width, row.length());
            rows.add(row);
        }
        if (width < 1)
            throw malformedLockedRecipe(element, recipeFile);
        String[][] ingredients = new String[3][3];
        boolean[][] tagLike = new boolean[3][3];
        for (int row = 0; row < rows.size(); row++) {
            String rowText = rows.get(row);
            for (int column = 0; column < rowText.length(); column++) {
                char key = rowText.charAt(column);
                if (key == ' ')
                    continue;
                String keyName = String.valueOf(key);
                if (!keyJson.has(keyName))
                    throw malformedLockedRecipe(element, recipeFile);
                IngredientToken token = jsonIngredientToken(keyJson.get(keyName));
                if (token == null)
                    throw malformedLockedRecipe(element, recipeFile);
                ingredients[row][column] = token.value();
                tagLike[row][column] = token.tagLike();
            }
        }
        return cropRecipePattern(ingredients, tagLike);
    }

    private static IllegalArgumentException malformedLockedRecipe(ModElement element, File recipeFile) {
        return new IllegalArgumentException("Existing code-locked recipe element " + element.getName()
                + " has malformed shaped recipe JSON for collision validation: " + recipeFile.getPath());
    }

    private static List<File> generatedRecipeFiles(Workspace workspace, Recipe recipe) {
        File dataFolder = new File(workspace.getFolderManager().getWorkspaceFolder(), "src/main/resources/data");
        File namespaceFolder = new File(dataFolder, recipe.getNamespace());
        String fileName = recipe.getName() + ".json";
        List<File> files = new ArrayList<>();
        File modernRecipeFolder = new File(namespaceFolder, "recipe");
        files.add(new File(modernRecipeFolder, fileName));
        File modernBrewingFolder = new File(modernRecipeFolder, "brewing");
        files.add(new File(modernBrewingFolder, fileName));
        files.add(new File(modernBrewingFolder, "splash_" + fileName));
        files.add(new File(modernBrewingFolder, "lingering_" + fileName));
        File legacyRecipeFolder = new File(namespaceFolder, "recipes");
        files.add(new File(legacyRecipeFolder, fileName));
        File legacyBrewingFolder = new File(legacyRecipeFolder, "brewing");
        files.add(new File(legacyBrewingFolder, fileName));
        files.add(new File(legacyBrewingFolder, "splash_" + fileName));
        files.add(new File(legacyBrewingFolder, "lingering_" + fileName));
        return files;
    }

    private record IngredientToken(String value, boolean tagLike) {
    }

    private static @Nullable IngredientToken jsonIngredientToken(JsonElement element) {
        if (element == null)
            return null;
        if (element.isJsonArray()) {
            JsonArray array = element.getAsJsonArray();
            if (array.isEmpty())
                return null;
            if (array.size() == 1)
                return jsonIngredientToken(array.get(0));
            return new IngredientToken("*", true);
        }
        if (element.isJsonPrimitive())
            return element.getAsJsonPrimitive().isString() ?
                    normalizeJsonIngredient(element.getAsString(), false) : null;
        if (!element.isJsonObject())
            return null;
        JsonObject object = element.getAsJsonObject();
        if (object.has("item")) {
            JsonElement item = object.get("item");
            return item.isJsonPrimitive() && item.getAsJsonPrimitive().isString() ?
                    normalizeJsonIngredient(item.getAsString(), false) : null;
        }
        if (object.has("tag")) {
            JsonElement tag = object.get("tag");
            return tag.isJsonPrimitive() && tag.getAsJsonPrimitive().isString() ?
                    normalizeJsonIngredient("#" + tag.getAsString(), true) : null;
        }
        return new IngredientToken("*", true);
    }

    private static @Nullable IngredientToken normalizeJsonIngredient(String value, boolean tagLike) {
        if (value == null || value.isBlank())
            return null;
        String normalized = value.trim();
        if (!tagLike && !normalized.contains(":"))
            normalized = "minecraft:" + normalized;
        return new IngredientToken(normalized, tagLike || normalized.startsWith("#"));
    }

    private static @Nullable ShapedRecipePattern cropRecipePattern(String[][] ingredients, boolean[][] tagLike) {
        int minRow = 3;
        int maxRow = -1;
        int minColumn = 3;
        int maxColumn = -1;
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 3; column++) {
                if (ingredients[row][column] == null)
                    continue;
                minRow = Math.min(minRow, row);
                maxRow = Math.max(maxRow, row);
                minColumn = Math.min(minColumn, column);
                maxColumn = Math.max(maxColumn, column);
            }
        }
        if (maxRow < 0)
            return null;
        int height = maxRow - minRow + 1;
        int width = maxColumn - minColumn + 1;
        String[][] cropped = new String[height][width];
        boolean[][] croppedTags = new boolean[height][width];
        for (int row = 0; row < height; row++) {
            for (int column = 0; column < width; column++) {
                cropped[row][column] = ingredients[minRow + row][minColumn + column];
                croppedTags[row][column] = tagLike[minRow + row][minColumn + column];
            }
        }
        return new ShapedRecipePattern(width, height, cropped, croppedTags);
    }

    private static boolean shapedRecipesOverlap(ShapedRecipePattern first, ShapedRecipePattern second) {
        return shapedRecipesOverlapOrientation(first, second) || shapedRecipesOverlapOrientation(first, mirrorRecipePattern(second));
    }

    private static ShapedRecipePattern mirrorRecipePattern(ShapedRecipePattern pattern) {
        String[][] mirrored = new String[pattern.height()][pattern.width()];
        boolean[][] mirroredTags = new boolean[pattern.height()][pattern.width()];
        for (int row = 0; row < pattern.height(); row++) {
            for (int column = 0; column < pattern.width(); column++) {
                mirrored[row][column] = pattern.ingredients()[row][pattern.width() - column - 1];
                mirroredTags[row][column] = pattern.tagLike()[row][pattern.width() - column - 1];
            }
        }
        return new ShapedRecipePattern(pattern.width(), pattern.height(), mirrored, mirroredTags);
    }

    private static boolean shapedRecipesOverlapOrientation(ShapedRecipePattern first, ShapedRecipePattern second) {
        if (first.width() != second.width() || first.height() != second.height())
            return false;
        for (int row = 0; row < first.height(); row++) {
            for (int column = 0; column < first.width(); column++) {
                String firstIngredient = first.ingredients()[row][column];
                String secondIngredient = second.ingredients()[row][column];
                if ((firstIngredient == null) != (secondIngredient == null))
                    return false;
                if (firstIngredient == null)
                    continue;
                if (!firstIngredient.equals(secondIngredient) && !first.tagLike()[row][column]
                        && !second.tagLike()[row][column])
                    return false;
            }
        }
        return true;
    }

    private static boolean blankRecipeSlot(@Nullable MItemBlock slot) {
        return slot == null || slot.isEmpty() || slot.isAir();
    }

    private static String ingredientSignature(MItemBlock ingredient) {
        String mapped = ingredient.getMappedValue(1);
        String signature = mapped == null || mapped.isBlank() ? ingredient.getUnmappedValue() : mapped;
        if (!signature.startsWith("#") && !signature.contains(":"))
            signature = "minecraft:" + signature;
        return signature;
    }

    private static void validateDistinctNames(List<ToolSpec> toolSpecs, List<RecipeSpec> recipeSpecs) {
        Set<String> names = new HashSet<>();
        for (ToolSpec spec : toolSpecs) {
            if (!names.add(spec.elementName().toLowerCase(Locale.ROOT)))
                throw new IllegalArgumentException("Tool set derived element names must be distinct; duplicate: "
                        + spec.elementName());
        }
        for (RecipeSpec spec : recipeSpecs) {
            if (!names.add(spec.elementName().toLowerCase(Locale.ROOT)))
                throw new IllegalArgumentException("Tool set derived element names must be distinct; duplicate: "
                        + spec.elementName());
        }
    }

    private static void validateTextureTargetsAvailable(Workspace workspace, List<ToolSpec> specs) {
        for (ToolSpec spec : specs) {
            File file = spec.textureFile(workspace);
            if (file.exists())
                throw new IllegalArgumentException("Tool texture output already exists and would be overwritten: "
                        + displayWorkspacePath(workspace, file));
        }
    }

    private static List<File> textureFiles(Workspace workspace, List<ToolSpec> specs) {
        List<File> files = new ArrayList<>();
        for (ToolSpec spec : specs)
            files.add(spec.textureFile(workspace));
        return files;
    }

    private static List<RepairTagTarget> repairTagTargets(Workspace workspace, List<ToolSpec> specs) {
        List<RepairTagTarget> result = new ArrayList<>();
        for (ToolSpec spec : specs) {
            ModElement toolElement = new ModElement(workspace, spec.elementName(), ModElementType.TOOL);
            TagElement tagElement = TagElement.fromString("ITEMS:" + workspace.getWorkspaceSettings().getModID() + ":"
                    + toolElement.getRegistryName() + "_repair_items");
            TagElement modNamespaceTagElement = TagElement.fromString("ITEMS:mod:" + toolElement.getRegistryName()
                    + "_repair_items");
            File tagFile = TagsUtils.getTagFileFor(workspace, tagElement);
            result.add(new RepairTagTarget(toolElement, tagElement, modNamespaceTagElement, tagFile,
                    workspace.getTagElements().containsKey(tagElement)
                            || workspace.getTagElements().containsKey(modNamespaceTagElement)));
        }
        return result;
    }

    private static void validateRepairTagTargetsAvailable(List<RepairTagTarget> targets) {
        for (RepairTagTarget target : targets) {
            if (target.existed())
                throw new IllegalArgumentException("Tool repair tag already exists and would be modified: "
                        + target.tagElement().resourcePath());
            if (target.tagFile() != null && target.tagFile().exists())
                throw new IllegalArgumentException("Tool repair-tag output already exists and would be overwritten: "
                        + target.tagFile().getPath());
        }
    }

    private static void rollbackRepairTags(Workspace workspace, List<RepairTagTarget> targets, Exception cause) {
        for (RepairTagTarget target : targets) {
            if (target.existed())
                continue;
            for (TagElement tagElement : List.of(target.tagElement(), target.modNamespaceTagElement())) {
                try {
                    List<?> tagEntries = workspace.getTagElements().get(tagElement);
                    if (tagEntries == null || tagEntries.isEmpty())
                        workspace.removeTagElement(tagElement);
                } catch (Exception rollbackFailure) {
                    cause.addSuppressed(rollbackFailure);
                }
            }
            if (target.tagFile() != null)
                deleteRollbackArtifact(target.tagFile(), cause);
        }
    }

    private static void validateToolItemRegistrationCollisions(Workspace workspace, List<ToolSpec> specs) {
        String modid = workspace.getWorkspaceSettings().getModID();
        Set<String> targetIds = new HashSet<>();
        for (ToolSpec spec : specs) {
            String registry = new ModElement(workspace, spec.elementName(), ModElementType.TOOL).getRegistryName();
            targetIds.add(modid + ":" + registry);
        }
        for (ModElement element : workspace.getModElements()) {
            for (String targetId : targetIds) {
                if ("code".equals(element.getTypeString()) && targetId.equals(modid + ":" + element.getRegistryName()))
                    throw new IllegalArgumentException("Tool registry id " + targetId
                            + " conflicts with custom Java element " + element.getName()
                            + "; custom Java may register item registry entries opaquely");
            }
            for (MCItem mcItem : element.getMCItems()) {
                if (!"item".equals(mcItem.getType()) && !"block".equals(mcItem.getType()))
                    continue;
                String itemId = runtimeItemIdentifier(workspace, mcItem.getName());
                if (itemId != null && targetIds.contains(itemId))
                    throw new IllegalArgumentException("Tool registry id " + itemId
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
            if (suffix != null)
                suffix = suffix.toLowerCase(Locale.ROOT).replace('.', '_');
            return modid + ":" + element.getRegistryName() + (suffix == null ? "" : "_" + suffix);
        }
        String mapped = new NameMapper(workspace, "blocksitems").getMapping(normalized, 1);
        if (mapped == null || mapped.isBlank() || mapped.startsWith("#"))
            return null;
        if (!mapped.contains(":"))
            mapped = "minecraft:" + mapped;
        return RESOURCE_ID.matcher(mapped).matches() ? mapped : null;
    }

    private static List<String> toolItemIds(Workspace workspace, List<ToolSpec> specs) {
        List<String> ids = new ArrayList<>();
        for (ToolSpec spec : specs) {
            String registry = new ModElement(workspace, spec.elementName(), ModElementType.TOOL).getRegistryName();
            ids.add(workspace.getWorkspaceSettings().getModID() + ":" + registry);
        }
        return ids;
    }

    private static List<String> giveCommands(Workspace workspace, List<ToolSpec> specs) {
        List<String> commands = new ArrayList<>();
        for (String id : toolItemIds(workspace, specs))
            commands.add("give @p " + id);
        return commands;
    }

    private static TabEntry creativeTab(Workspace workspace, @Nullable String input) {
        String raw = input == null || input.isBlank() ? "TOOLS" : input.trim();
        for (DataListEntry entry : ElementUtil.loadAllTabs(workspace)) {
            if (entry.getName().equalsIgnoreCase(raw))
                return new TabEntry(workspace, entry.getName());
        }
        throw new IllegalArgumentException("creativeTab reference not found or unsupported in the active generator: " + raw);
    }

    private static void writeToolTexture(File file, ToolKind kind, Color accent) throws IOException {
        Files.createDirectories(file.getParentFile().toPath());
        BufferedImage image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        Color handle = new Color(115, 72, 35);
        Color handleDark = new Color(73, 43, 20);
        Color base = accent;
        Color highlight = lighten(accent, 0.42);
        Color shadow = darken(accent, 0.35);
        switch (kind) {
            case SWORD -> {
                line(image, 4, 12, 12, 4, base, 2);
                line(image, 5, 11, 12, 4, highlight, 1);
                plot(image, 12, 3, highlight, 2);
                line(image, 3, 10, 6, 13, shadow, 1);
                line(image, 2, 14, 5, 11, handle, 2);
                plot(image, 2, 14, handleDark, 1);
            }
            case PICKAXE -> {
                line(image, 7, 3, 3, 7, base, 2);
                line(image, 7, 3, 13, 7, base, 2);
                line(image, 7, 3, 4, 6, highlight, 1);
                line(image, 7, 3, 12, 6, highlight, 1);
                line(image, 4, 12, 10, 5, handle, 2);
                line(image, 5, 12, 10, 6, handleDark, 1);
            }
            case AXE -> {
                line(image, 4, 12, 10, 5, handle, 2);
                line(image, 5, 12, 10, 6, handleDark, 1);
                fillRect(image, 9, 2, 5, 5, base);
                fillRect(image, 11, 3, 3, 4, highlight);
                plot(image, 13, 6, shadow, 2);
                fillRect(image, 8, 4, 2, 2, shadow);
            }
            case SHOVEL -> {
                line(image, 4, 12, 10, 5, handle, 2);
                line(image, 5, 12, 10, 6, handleDark, 1);
                fillRect(image, 9, 2, 4, 2, highlight);
                fillRect(image, 8, 4, 6, 3, base);
                fillRect(image, 10, 7, 3, 2, shadow);
            }
            case HOE -> {
                line(image, 4, 12, 10, 5, handle, 2);
                line(image, 5, 12, 10, 6, handleDark, 1);
                line(image, 8, 3, 13, 3, base, 2);
                line(image, 12, 3, 12, 8, base, 2);
                line(image, 9, 3, 12, 3, highlight, 1);
                plot(image, 12, 8, shadow, 1);
            }
        }
        if (!ImageIO.write(image, "png", file))
            throw new IOException("No PNG writer available for " + file.getAbsolutePath());
    }

    private static void line(BufferedImage image, int x0, int y0, int x1, int y1, Color color, int thickness) {
        int dx = Math.abs(x1 - x0);
        int dy = Math.abs(y1 - y0);
        int sx = x0 < x1 ? 1 : -1;
        int sy = y0 < y1 ? 1 : -1;
        int err = dx - dy;
        int x = x0;
        int y = y0;
        while (true) {
            plot(image, x, y, color, thickness);
            if (x == x1 && y == y1)
                break;
            int e2 = err * 2;
            if (e2 > -dy) {
                err -= dy;
                x += sx;
            }
            if (e2 < dx) {
                err += dx;
                y += sy;
            }
        }
    }

    private static void plot(BufferedImage image, int x, int y, Color color, int size) {
        for (int dx = 0; dx < size; dx++) {
            for (int dy = 0; dy < size; dy++) {
                int px = x + dx;
                int py = y + dy;
                if (px >= 0 && px < image.getWidth() && py >= 0 && py < image.getHeight())
                    image.setRGB(px, py, color.getRGB());
            }
        }
    }

    private static void fillRect(BufferedImage image, int x, int y, int width, int height, Color color) {
        for (int px = x; px < x + width; px++) {
            for (int py = y; py < y + height; py++) {
                if (px >= 0 && px < image.getWidth() && py >= 0 && py < image.getHeight())
                    image.setRGB(px, py, color.getRGB());
            }
        }
    }

    private static Color lighten(Color color, double amount) {
        return new Color((int) (color.getRed() + (255 - color.getRed()) * amount),
                (int) (color.getGreen() + (255 - color.getGreen()) * amount),
                (int) (color.getBlue() + (255 - color.getBlue()) * amount));
    }

    private static Color darken(Color color, double amount) {
        return new Color((int) (color.getRed() * (1 - amount)), (int) (color.getGreen() * (1 - amount)),
                (int) (color.getBlue() * (1 - amount)));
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

    private static Color parseColor(String input) {
        if (!HEX_COLOR.matcher(input).matches())
            throw new IllegalArgumentException("color must be a hex RGB color in #RRGGBB form: " + input);
        return Color.decode(input.startsWith("#") ? input : "#" + input);
    }

    private static String normalizeHexColor(String input) {
        parseColor(input);
        return (input.startsWith("#") ? input : "#" + input).toUpperCase(Locale.ROOT);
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
                        + target.getAbsolutePath());
        }
    }

    private static boolean generatedContentsEqual(GeneratorFile file, String actual) {
        String expected = file.contents();
        if (expected.equals(actual))
            return true;
        if (file.writer() == GeneratorFile.Writer.JAVA)
            return javaTokenStream(expected).equals(javaTokenStream(actual));
        try {
            return JsonParser.parseString(expected).equals(JsonParser.parseString(actual));
        } catch (Exception e) {
            return false;
        }
    }

    private static String javaTokenStream(String source) {
        String withoutImports = source.replaceAll("(?m)^\\s*import\\s+[^;]+;\\s*$", "");
        return withoutImports.replaceAll("\\s+", "");
    }

    private static List<String> workspaceRelativePaths(Workspace workspace, List<GeneratorFile> files) {
        List<String> result = new ArrayList<>();
        for (GeneratorFile file : files)
            result.add(displayWorkspacePath(workspace, file.getFile()));
        return result;
    }

    private static List<String> workspaceRelativeFilePaths(Workspace workspace, List<File> files) {
        List<String> result = new ArrayList<>();
        for (File file : files)
            result.add(displayWorkspacePath(workspace, file));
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
