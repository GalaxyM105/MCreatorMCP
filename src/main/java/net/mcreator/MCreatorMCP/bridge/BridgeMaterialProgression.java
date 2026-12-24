package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.element.ModElementType;
import net.mcreator.element.types.Recipe;
import net.mcreator.generator.TagsUtils;
import net.mcreator.minecraft.RegistryNameFixer;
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

/**
 * Atomic ore-to-equipment progression composed from the canonical ore-material, armor-set, and tool-set bridges.
 */
final class BridgeMaterialProgression {

    private BridgeMaterialProgression() {
    }

    static Map<String, Object> createMaterialProgression(MCreator mcreator, CreateMaterialProgressionTool.Args input)
            throws Exception {
        if (input == null)
            throw new IllegalArgumentException("Input must not be null");
        Workspace workspace = mcreator.getWorkspace();
        boolean createArmor = input.createArmor == null || input.createArmor;
        boolean createTools = input.createTools == null || input.createTools;
        if (!createArmor && !createTools)
            throw new IllegalArgumentException("At least one of createArmor or createTools must be true; use mcpext_create_ore_material for ore-only materials");
        if (createArmor)
            requireCovered(mcreator, ModElementType.ARMOR, "armor");
        if (createTools)
            requireCovered(mcreator, ModElementType.TOOL, "tool");
        boolean includeEquipmentRecipes = input.includeEquipmentRecipes == null || input.includeEquipmentRecipes;
        validateIgnoredEquipmentInputs(input, createArmor, createTools);
        if (createArmor && input.enableHelmet != null && !input.enableHelmet
                && input.enableBody != null && !input.enableBody
                && input.enableLeggings != null && !input.enableLeggings
                && input.enableBoots != null && !input.enableBoots)
            throw new IllegalArgumentException("At least one armor piece must be enabled when createArmor=true");
        if (createTools && input.enableSword != null && !input.enableSword
                && input.enablePickaxe != null && !input.enablePickaxe
                && input.enableAxe != null && !input.enableAxe
                && input.enableShovel != null && !input.enableShovel
                && input.enableHoe != null && !input.enableHoe)
            throw new IllegalArgumentException("At least one tool type must be enabled when createTools=true");

        String materialName = BridgeOreMaterial.normalizeMaterialBaseName(requireText(input.materialName, "materialName"));
        CreateOreMaterialTool.Args oreArgs = oreArgs(input);
        ProgressionPlan plan = preflight(mcreator, materialName, input, oreArgs, createArmor, createTools,
                includeEquipmentRecipes);
        BridgeTagSnapshot tagSnapshot = BridgeTagSnapshot.capture(workspace, plan.repairTags());
        List<ManagedFile> managedFiles = new ArrayList<>();

        List<BridgeElementCreation.CreatedElement> createdElements = new ArrayList<>();
        Map<String, Object> oreResult = null;
        Map<String, Object> armorResult = null;
        Map<String, Object> toolResult = null;
        try {
            oreResult = BridgeOreMaterial.createOreMaterial(mcreator, oreArgs, createdElements);
            String processedReference = "CUSTOM:" + oreResult.get("processedItemElementName");

            if (createArmor) {
                CreateArmorSetTool.Args armorArgs = new CreateArmorSetTool.Args();
                armorArgs.setName = materialName;
                armorArgs.material = processedReference;
                armorArgs.displayName = input.armorDisplayName;
                armorArgs.creativeTab = input.armorCreativeTab;
                armorArgs.textureTemplate = input.armorTextureTemplate;
                armorArgs.color = input.equipmentColor;
                armorArgs.rarity = input.materialRarity;
                armorArgs.includeRecipes = includeEquipmentRecipes;
                armorArgs.enableHelmet = input.enableHelmet;
                armorArgs.enableBody = input.enableBody;
                armorArgs.enableLeggings = input.enableLeggings;
                armorArgs.enableBoots = input.enableBoots;
                armorArgs.maxDamage = input.armorMaxDamage;
                armorArgs.enchantability = input.armorEnchantability;
                armorArgs.toughness = input.armorToughness;
                armorArgs.knockbackResistance = input.armorKnockbackResistance;
                armorArgs.immuneToFire = input.armorImmuneToFire;
                armorResult = BridgeArmorSet.createArmorSet(mcreator, armorArgs, createdElements);
                markWrittenArtifacts(plan.armorArtifactFiles(), managedFiles);
            }

            if (createTools) {
                CreateToolSetTool.Args toolArgs = new CreateToolSetTool.Args();
                toolArgs.setName = materialName;
                toolArgs.material = processedReference;
                toolArgs.displayName = input.toolDisplayName;
                toolArgs.creativeTab = input.toolCreativeTab;
                toolArgs.color = input.equipmentColor;
                toolArgs.rarity = input.materialRarity;
                toolArgs.includeRecipes = includeEquipmentRecipes;
                toolArgs.enableSword = input.enableSword;
                toolArgs.enablePickaxe = input.enablePickaxe;
                toolArgs.enableAxe = input.enableAxe;
                toolArgs.enableShovel = input.enableShovel;
                toolArgs.enableHoe = input.enableHoe;
                toolArgs.usageCount = input.toolUsageCount;
                toolArgs.efficiency = input.toolEfficiency;
                toolArgs.enchantability = input.toolEnchantability;
                toolArgs.blockDropsTier = input.toolBlockDropsTier;
                toolArgs.immuneToFire = input.toolImmuneToFire;
                toolResult = BridgeToolSet.createToolSet(mcreator, toolArgs, createdElements);
                markWrittenArtifacts(plan.toolArtifactFiles(), managedFiles);
            }

            verifyProgression(workspace, materialName, processedReference, plan, createArmor, createTools,
                    includeEquipmentRecipes);

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("created", true);
            result.put("atomicRollback", true);
            result.put("materialName", materialName);
            result.put("processedMaterialReference", processedReference);
            result.put("createArmor", createArmor);
            result.put("createTools", createTools);
            result.put("includeEquipmentRecipes", includeEquipmentRecipes);
            result.put("compositionVerified", true);
            result.put("oreMaterial", oreResult);
            if (armorResult != null)
                result.put("armorSet", armorResult);
            if (toolResult != null)
                result.put("toolSet", toolResult);
            return result;
        } catch (Exception e) {
            Set<String> rollbackOwners = new HashSet<>();
            for (BridgeElementCreation.CreatedElement createdElement : createdElements)
                rollbackOwners.add(createdElement.modElement().getName());
            rollbackOwners.addAll(plan.elementNames());
            BridgeBossEncounter.rollbackCreatedElements(mcreator, createdElements, e);
            try {
                tagSnapshot.restore(workspace, rollbackOwners);
                for (ManagedFile file : managedFiles)
                    file.restore();
            } catch (Exception rollbackFailure) {
                e.addSuppressed(rollbackFailure);
            }
            throw new IllegalStateException("Material progression creation failed; composed rollback completed: "
                    + e.getMessage(), e);
        }
    }

    private record ProgressionPlan(List<String> elementNames, List<TagElement> repairTags, List<File> artifactFiles,
            List<File> armorArtifactFiles, List<File> toolArtifactFiles, List<String> armorRecipeNames,
            List<String> armorOutputs, List<String> toolElementNames, List<String> toolRecipeNames) {
    }

    private static ProgressionPlan preflight(MCreator mcreator, String materialName,
            CreateMaterialProgressionTool.Args input, CreateOreMaterialTool.Args oreArgs, boolean createArmor,
            boolean createTools, boolean includeRecipes) {
        Workspace workspace = mcreator.getWorkspace();
        List<String> allNames = new ArrayList<>();
        List<String> oreNames = preflightOreNames(mcreator, oreArgs);
        allNames.addAll(oreNames);

        boolean helmet = input.enableHelmet == null || input.enableHelmet;
        boolean body = input.enableBody == null || input.enableBody;
        boolean leggings = input.enableLeggings == null || input.enableLeggings;
        boolean boots = input.enableBoots == null || input.enableBoots;
        boolean sword = input.enableSword == null || input.enableSword;
        boolean pickaxe = input.enablePickaxe == null || input.enablePickaxe;
        boolean axe = input.enableAxe == null || input.enableAxe;
        boolean shovel = input.enableShovel == null || input.enableShovel;
        boolean hoe = input.enableHoe == null || input.enableHoe;

        List<String> armorRecipeNames = new ArrayList<>();
        List<String> armorOutputs = new ArrayList<>();
        List<String> toolElementNames = new ArrayList<>();
        List<String> toolRecipeNames = new ArrayList<>();
        List<TagElement> repairTags = new ArrayList<>();
        List<File> artifactFiles = new ArrayList<>();
        List<File> armorArtifactFiles = new ArrayList<>();
        List<File> toolArtifactFiles = new ArrayList<>();
        String textureBase = RegistryNameFixer.fromCamelCase(materialName);
        if (textureBase == null || textureBase.isBlank())
            throw new IllegalArgumentException("materialName does not produce valid equipment texture names");

        if (createArmor) {
            String armorElementName = uniqueElement(mcreator, materialName + "Armor", ModElementType.ARMOR, "createArmor");
            allNames.add(armorElementName);
            if (includeRecipes) {
                if (helmet) {
                    armorRecipeNames.add(uniqueElement(mcreator, materialName + "ArmorHelmetRecipe", ModElementType.RECIPE, "createArmor"));
                    armorOutputs.add("CUSTOM:" + armorElementName + ".helmet");
                }
                if (body) {
                    armorRecipeNames.add(uniqueElement(mcreator, materialName + "ArmorChestplateRecipe", ModElementType.RECIPE, "createArmor"));
                    armorOutputs.add("CUSTOM:" + armorElementName + ".body");
                }
                if (leggings) {
                    armorRecipeNames.add(uniqueElement(mcreator, materialName + "ArmorLeggingsRecipe", ModElementType.RECIPE, "createArmor"));
                    armorOutputs.add("CUSTOM:" + armorElementName + ".legs");
                }
                if (boots) {
                    armorRecipeNames.add(uniqueElement(mcreator, materialName + "ArmorBootsRecipe", ModElementType.RECIPE, "createArmor"));
                    armorOutputs.add("CUSTOM:" + armorElementName + ".boots");
                }
                allNames.addAll(armorRecipeNames);
            }
            for (File file : workspace.getFolderManager().getArmorTextureFilesForName(textureBase))
                addOwnedArtifactFile(workspace, artifactFiles, armorArtifactFiles, file, "Armor texture output");
            for (String suffix : List.of("_helmet", "_chestplate", "_leggings", "_boots"))
                addOwnedArtifactFile(workspace, artifactFiles, armorArtifactFiles,
                        workspace.getFolderManager().getTextureFile(textureBase + suffix, TextureType.ITEM),
                        "Armor texture output");
            ModElement armorElement = new ModElement(workspace, armorElementName, ModElementType.ARMOR);
            TagElement armorRepairTag = TagElement.fromString("ITEMS:" + workspace.getWorkspaceSettings().getModID()
                    + ":" + armorElement.getRegistryName() + "_repair_items");
            repairTags.add(armorRepairTag);
            validateNewTagTarget(workspace, armorRepairTag);
            File armorRepairFile = new File(workspace.getWorkspaceFolder(), "src/main/resources/data/"
                    + workspace.getWorkspaceSettings().getModID() + "/tags/item/"
                    + armorElement.getRegistryName() + "_repair_items.json");
            addOwnedArtifactFile(workspace, artifactFiles, armorArtifactFiles, armorRepairFile,
                    "Armor repair-tag output");
        }

        if (createTools) {
            Map<String, Boolean> enabled = new LinkedHashMap<>();
            enabled.put("Sword", sword);
            enabled.put("Pickaxe", pickaxe);
            enabled.put("Axe", axe);
            enabled.put("Shovel", shovel);
            enabled.put("Hoe", hoe);
            Map<String, String> textureSuffixes = Map.of("Sword", "sword", "Pickaxe", "pickaxe", "Axe", "axe",
                    "Shovel", "shovel", "Hoe", "hoe");
            for (Map.Entry<String, Boolean> entry : enabled.entrySet()) {
                if (!entry.getValue())
                    continue;
                String kind = entry.getKey();
                String toolElementName = uniqueElement(mcreator, materialName + kind, ModElementType.TOOL, "createTools");
                toolElementNames.add(toolElementName);
                allNames.add(toolElementName);
                if (includeRecipes) {
                    String recipeName = uniqueElement(mcreator, materialName + kind + "Recipe", ModElementType.RECIPE,
                            "createTools");
                    toolRecipeNames.add(recipeName);
                    allNames.add(recipeName);
                }
                addOwnedArtifactFile(workspace, artifactFiles, toolArtifactFiles,
                        workspace.getFolderManager().getTextureFile(textureBase + "_" + textureSuffixes.get(kind),
                                TextureType.ITEM), "Tool texture output");
                ModElement toolElement = new ModElement(workspace, toolElementName, ModElementType.TOOL);
                TagElement repairTag = TagElement.fromString("ITEMS:" + workspace.getWorkspaceSettings().getModID()
                        + ":" + toolElement.getRegistryName() + "_repair_items");
                TagElement modNamespaceRepairTag = TagElement.fromString("ITEMS:mod:" + toolElement.getRegistryName()
                        + "_repair_items");
                repairTags.add(repairTag);
                repairTags.add(modNamespaceRepairTag);
                validateNewTagTarget(workspace, repairTag);
                validateNewTagTarget(workspace, modNamespaceRepairTag);
                File repairFile = TagsUtils.getTagFileFor(workspace, repairTag);
                if (repairFile != null)
                    addOwnedArtifactFile(workspace, artifactFiles, toolArtifactFiles, repairFile,
                            "Tool repair-tag output");
            }
        }

        Set<String> distinct = new HashSet<>();
        for (String name : allNames) {
            if (!distinct.add(name.toLowerCase(Locale.ROOT)))
                throw new IllegalArgumentException("Material progression derived element names must be distinct; duplicate: " + name);
        }
        return new ProgressionPlan(List.copyOf(allNames), List.copyOf(repairTags), List.copyOf(artifactFiles),
                List.copyOf(armorArtifactFiles), List.copyOf(toolArtifactFiles), List.copyOf(armorRecipeNames),
                List.copyOf(armorOutputs), List.copyOf(toolElementNames), List.copyOf(toolRecipeNames));
    }

    private static List<String> preflightOreNames(MCreator mcreator, CreateOreMaterialTool.Args input) {
        String materialName = BridgeOreMaterial.normalizeMaterialBaseName(requireText(input.materialName, "materialName"));
        List<String> names = new ArrayList<>();
        names.add(uniqueElement(mcreator, defaulted(input.oreElementName, materialName + "Ore"), ModElementType.BLOCK,
                "oreElementName"));
        names.add(uniqueElement(mcreator, defaulted(input.rawItemElementName, "Raw" + materialName), ModElementType.ITEM,
                "rawItemElementName"));
        names.add(uniqueElement(mcreator, defaulted(input.processedItemElementName, materialName + "Ingot"), ModElementType.ITEM,
                "processedItemElementName"));
        names.add(uniqueElement(mcreator, defaulted(input.lootTableElementName, materialName + "OreLoot"), ModElementType.LOOTTABLE,
                "lootTableElementName"));
        names.add(uniqueElement(mcreator, defaulted(input.featureElementName, materialName + "OreFeature"), ModElementType.FEATURE,
                "featureElementName"));
        if (input.createSmeltingRecipe == null || input.createSmeltingRecipe)
            names.add(uniqueElement(mcreator, defaulted(input.smeltingRecipeElementName, materialName + "Smelting"),
                    ModElementType.RECIPE, "smeltingRecipeElementName"));
        if (input.createBlastingRecipe == null || input.createBlastingRecipe)
            names.add(uniqueElement(mcreator, defaulted(input.blastingRecipeElementName, materialName + "Blasting"),
                    ModElementType.RECIPE, "blastingRecipeElementName"));
        return names;
    }

    private static void validateIgnoredEquipmentInputs(CreateMaterialProgressionTool.Args input, boolean createArmor,
            boolean createTools) {
        if (!createArmor) {
            rejectIgnored(input.enableHelmet, "enableHelmet", "createArmor");
            rejectIgnored(input.enableBody, "enableBody", "createArmor");
            rejectIgnored(input.enableLeggings, "enableLeggings", "createArmor");
            rejectIgnored(input.enableBoots, "enableBoots", "createArmor");
            rejectIgnored(input.armorDisplayName, "armorDisplayName", "createArmor");
            rejectIgnored(input.armorTextureTemplate, "armorTextureTemplate", "createArmor");
            rejectIgnored(input.armorCreativeTab, "armorCreativeTab", "createArmor");
            rejectIgnored(input.armorMaxDamage, "armorMaxDamage", "createArmor");
            rejectIgnored(input.armorEnchantability, "armorEnchantability", "createArmor");
            rejectIgnored(input.armorToughness, "armorToughness", "createArmor");
            rejectIgnored(input.armorKnockbackResistance, "armorKnockbackResistance", "createArmor");
            rejectIgnored(input.armorImmuneToFire, "armorImmuneToFire", "createArmor");
        }
        if (!createTools) {
            rejectIgnored(input.enableSword, "enableSword", "createTools");
            rejectIgnored(input.enablePickaxe, "enablePickaxe", "createTools");
            rejectIgnored(input.enableAxe, "enableAxe", "createTools");
            rejectIgnored(input.enableShovel, "enableShovel", "createTools");
            rejectIgnored(input.enableHoe, "enableHoe", "createTools");
            rejectIgnored(input.toolDisplayName, "toolDisplayName", "createTools");
            rejectIgnored(input.toolCreativeTab, "toolCreativeTab", "createTools");
            rejectIgnored(input.toolUsageCount, "toolUsageCount", "createTools");
            rejectIgnored(input.toolEfficiency, "toolEfficiency", "createTools");
            rejectIgnored(input.toolEnchantability, "toolEnchantability", "createTools");
            rejectIgnored(input.toolBlockDropsTier, "toolBlockDropsTier", "createTools");
            rejectIgnored(input.toolImmuneToFire, "toolImmuneToFire", "createTools");
        }
    }

    private static void rejectIgnored(@Nullable Object value, String field, String ownerField) {
        if (value != null)
            throw new IllegalArgumentException(field + " is ignored when " + ownerField + "=false");
    }

    private static void verifyProgression(Workspace workspace, String materialName, String processedReference,
            ProgressionPlan plan, boolean createArmor, boolean createTools, boolean includeRecipes) {
        String processedElementName = processedReference.substring("CUSTOM:".length());
        ModElement processedElement = workspace.getModElementByName(processedElementName);
        if (processedElement == null || processedElement.getType() != ModElementType.ITEM)
            throw new IllegalStateException("Material progression verification failed; processed ore material item is missing");
        if (createArmor) {
            ModElement armor = workspace.getModElementByName(materialName + "Armor");
            if (armor == null || armor.getType() != ModElementType.ARMOR)
                throw new IllegalStateException("Material progression verification failed; canonical armor element is missing");
            if (includeRecipes) {
                for (int i = 0; i < plan.armorRecipeNames().size(); i++)
                    verifyCraftingRecipe(workspace, plan.armorRecipeNames().get(i), processedReference,
                            plan.armorOutputs().get(i), "armor");
            }
        }
        if (createTools) {
            for (String toolElementName : plan.toolElementNames()) {
                ModElement tool = workspace.getModElementByName(toolElementName);
                if (tool == null || tool.getType() != ModElementType.TOOL)
                    throw new IllegalStateException("Material progression verification failed; canonical tool element is missing: "
                            + toolElementName);
            }
            if (includeRecipes) {
                for (int i = 0; i < plan.toolRecipeNames().size(); i++)
                    verifyCraftingRecipe(workspace, plan.toolRecipeNames().get(i), processedReference,
                            "CUSTOM:" + plan.toolElementNames().get(i), "tool");
            }
        }
    }

    private static void verifyCraftingRecipe(Workspace workspace, String elementName, String material, String output,
            String label) {
        ModElement element = workspace.getModElementByName(elementName);
        if (element == null || element.getType() != ModElementType.RECIPE
                || !(element.getGeneratableElement() instanceof Recipe recipe))
            throw new IllegalStateException("Material progression verification failed; missing canonical " + label
                    + " recipe " + elementName);
        if (!"Crafting".equals(recipe.recipeType) || recipe.recipeShapeless
                || !output.equalsIgnoreCase(recipe.recipeReturnStack.getUnmappedValue()))
            throw new IllegalStateException("Material progression verification failed; canonical " + label
                    + " recipe output does not match the requested equipment: " + elementName);
        boolean usesProcessedMaterial = false;
        if (recipe.recipeSlots != null) {
            for (net.mcreator.element.parts.MItemBlock slot : recipe.recipeSlots) {
                if (slot != null && material.equalsIgnoreCase(slot.getUnmappedValue()))
                    usesProcessedMaterial = true;
            }
        }
        if (!usesProcessedMaterial)
            throw new IllegalStateException("Material progression verification failed; canonical " + label
                    + " recipe does not use the processed ore material: " + elementName);
    }

    private static CreateOreMaterialTool.Args oreArgs(CreateMaterialProgressionTool.Args input) {
        CreateOreMaterialTool.Args args = new CreateOreMaterialTool.Args();
        args.materialName = input.materialName;
        args.oreTexture = input.oreTexture;
        args.rawItemTexture = input.rawItemTexture;
        args.processedItemTexture = input.processedItemTexture;
        args.oreElementName = input.oreElementName;
        args.rawItemElementName = input.rawItemElementName;
        args.processedItemElementName = input.processedItemElementName;
        args.lootTableElementName = input.lootTableElementName;
        args.featureElementName = input.featureElementName;
        args.smeltingRecipeElementName = input.smeltingRecipeElementName;
        args.blastingRecipeElementName = input.blastingRecipeElementName;
        args.oreDisplayName = input.oreDisplayName;
        args.rawItemDisplayName = input.rawItemDisplayName;
        args.processedItemDisplayName = input.processedItemDisplayName;
        args.materialRarity = input.materialRarity;
        args.oreCreativeTab = input.oreCreativeTab;
        args.oreHardness = input.oreHardness;
        args.oreResistance = input.oreResistance;
        args.vanillaToolTier = input.vanillaToolTier;
        args.requiresCorrectTool = input.requiresCorrectTool;
        args.oreXpAmountMin = input.oreXpAmountMin;
        args.oreXpAmountMax = input.oreXpAmountMax;
        args.rawDropCountMin = input.rawDropCountMin;
        args.rawDropCountMax = input.rawDropCountMax;
        args.affectedByFortune = input.affectedByFortune;
        args.explosionDecay = input.explosionDecay;
        args.silkTouchDropsOre = input.silkTouchDropsOre;
        args.targetTag = input.targetTag;
        args.veinSize = input.veinSize;
        args.discardChanceOnAirExposure = input.discardChanceOnAirExposure;
        args.countPerChunk = input.countPerChunk;
        args.minY = input.minY;
        args.maxY = input.maxY;
        args.heightDistribution = input.heightDistribution;
        args.restrictionBiomes = input.restrictionBiomes;
        args.createSmeltingRecipe = input.createSmeltingRecipe;
        args.createBlastingRecipe = input.createBlastingRecipe;
        args.smeltingXp = input.smeltingXp;
        args.blastingXp = input.blastingXp;
        args.smeltingCookingTime = input.smeltingCookingTime;
        args.blastingCookingTime = input.blastingCookingTime;
        return args;
    }

    private static void markWrittenArtifacts(List<File> files, List<ManagedFile> managedFiles) {
        for (File file : files) {
            if (file.isFile() && managedFiles.stream().noneMatch(managed -> managed.file().equals(file)))
                managedFiles.add(ManagedFile.ownedNew(file));
        }
    }

    private static void addOwnedArtifactFile(Workspace workspace, List<File> files, List<File> ownedFiles, File file,
            String description) {
        addArtifactFile(workspace, files, file, description);
        if (!ownedFiles.contains(file))
            ownedFiles.add(file);
    }

    private static void addArtifactFile(Workspace workspace, List<File> files, File file, String description) {
        if (file.exists())
            throw new IllegalArgumentException(description + " already exists and would be overwritten: "
                    + displayWorkspacePath(workspace, file));
        if (!files.contains(file))
            files.add(file);
    }

    private static void validateNewTagTarget(Workspace workspace, TagElement tag) {
        if (workspace.getTagElements().containsKey(tag))
            throw new IllegalArgumentException("Equipment repair tag already exists and would be modified: "
                    + tag.resourcePath());
    }

    private static String uniqueElement(MCreator mcreator, String value, ModElementType<?> type, String field) {
        if (value == null || value.isBlank())
            throw new IllegalArgumentException(field + " must not be empty");
        String name = BridgeElementCreation.prepareNewElement(mcreator, value.trim(), type);
        if (mcreator.getWorkspace().getModElementByName(name) != null)
            throw new IllegalArgumentException(field + " resolves to an existing mod element: " + name);
        return name;
    }

    private static String requireText(@Nullable String value, String field) {
        if (value == null || value.isBlank())
            throw new IllegalArgumentException(field + " must not be empty");
        return value.trim();
    }

    private static String defaulted(@Nullable String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    private static void requireCovered(MCreator mcreator, ModElementType<?> type, String label) {
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(type))
            throw new IllegalArgumentException("The active generator does not support " + label + " elements");
    }

    private static String displayWorkspacePath(Workspace workspace, File file) {
        try {
            return workspace.getFolderManager().getWorkspaceFolder().toPath().relativize(file.toPath()).toString();
        } catch (Exception e) {
            return file.getAbsolutePath();
        }
    }

    private record ManagedFile(File file) {
        static ManagedFile ownedNew(File file) {
            return new ManagedFile(file);
        }

        void restore() throws IOException {
            Files.deleteIfExists(file.toPath());
            File parent = file.getParentFile();
            if (parent != null && parent.isDirectory()) {
                File[] children = parent.listFiles();
                if (children != null && children.length == 0)
                    Files.deleteIfExists(parent.toPath());
            }
        }
    }
}
