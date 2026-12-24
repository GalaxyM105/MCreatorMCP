package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.element.ModElementType;
import net.mcreator.element.parts.MItemBlock;
import net.mcreator.element.types.Recipe;
import net.mcreator.generator.GeneratorFile;
import net.mcreator.generator.mapping.NameMapper;
import net.mcreator.minecraft.DataListEntry;
import net.mcreator.minecraft.DataListLoader;
import net.mcreator.minecraft.ElementUtil;
import net.mcreator.minecraft.RegistryNameFixer;
import net.mcreator.minecraft.TagType;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.component.util.ThreadUtil;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.elements.ModElement;
import net.mcreator.workspace.elements.TagElement;

import javax.annotation.Nullable;
import java.io.File;
import java.lang.module.ModuleDescriptor;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Canonical atomic recipe-chain orchestration exposed through MCreator's built-in MCP.
 */
final class BridgeRecipeChain {

    private static final Set<String> RECIPE_TYPES = Set.of("Crafting", "Smelting", "Blasting", "Smoking",
            "Stone cutting", "Campfire cooking", "Smithing", "Brewing");
    private static final Set<String> COOKING_TYPES = Set.of("Smelting", "Blasting", "Smoking", "Campfire cooking");
    private static final Set<String> CRAFTING_CATEGORIES = Set.of("MISC", "BUILDING", "REDSTONE", "EQUIPMENT");
    private static final Set<String> COOKING_CATEGORIES = Set.of("MISC", "FOOD", "BLOCKS");

    private BridgeRecipeChain() {
    }

    static Map<String, Object> createRecipeChain(MCreator mcreator, String recipeName,
            List<CreateRecipeChainTool.RecipeStep> recipeSteps) throws Exception {
        return createRecipeChain(mcreator, recipeName, recipeSteps, new ArrayList<>());
    }

    static Map<String, Object> createRecipeChain(MCreator mcreator, String recipeName,
            List<CreateRecipeChainTool.RecipeStep> recipeSteps,
            List<BridgeElementCreation.CreatedElement> sharedCreatedElements) throws Exception {
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.RECIPE))
            throw new IllegalArgumentException("The active generator does not support recipe elements");
        if (recipeName == null || recipeName.isBlank())
            throw new IllegalArgumentException("recipeName must not be empty");
        if (recipeSteps == null || recipeSteps.isEmpty())
            throw new IllegalArgumentException("recipes must contain at least one recipe step");
        if (recipeSteps.size() > 64)
            throw new IllegalArgumentException("recipes must not contain more than 64 steps in one atomic chain");

        List<PreparedRecipe> preparedRecipes = new ArrayList<>();
        Set<String> batchElementNames = new HashSet<>();
        Set<String> batchResourceLocations = new HashSet<>();
        Set<String> batchGeneratedFileKeys = new HashSet<>();
        String previousOutput = null;
        for (int i = 0; i < recipeSteps.size(); i++) {
            CreateRecipeChainTool.RecipeStep step = recipeSteps.get(i);
            if (step == null)
                throw new IllegalArgumentException("recipes[" + i + "] must not be null");
            PreparedRecipe prepared = prepareRecipe(mcreator, recipeName.trim(), step, i, batchElementNames,
                    batchResourceLocations, batchGeneratedFileKeys);
            String expectedPreviousOutput = previousOutput;
            if (expectedPreviousOutput != null && prepared.inputReferences().stream()
                    .noneMatch(input -> input.equalsIgnoreCase(expectedPreviousOutput))) {
                throw new IllegalArgumentException("recipes[" + i + "] must use previous step output " + expectedPreviousOutput
                        + " in at least one input; recipe chains must be linked");
            }
            previousOutput = prepared.output();
            preparedRecipes.add(prepared);
        }

        List<ModElement> createdElements = new ArrayList<>();
        List<Map<String, Object>> createdRecipes = new ArrayList<>();
        for (int i = 0; i < preparedRecipes.size(); i++) {
            PreparedRecipe prepared = preparedRecipes.get(i);
            ModElement modElement = new ModElement(workspace, prepared.elementName(), ModElementType.RECIPE);
            try {
                Recipe recipe = buildRecipe(workspace, modElement, prepared);
                Map<String, Object> extra = new LinkedHashMap<>();
                extra.put("recipeType", prepared.recipeType());
                extra.put("resourceLocation", prepared.resourceLocation(workspace));
                extra.put("inputs", prepared.inputReferences());
                extra.put("output", prepared.output());
                extra.put("outputCount", prepared.outputCount());
                Map<String, Object> creation = BridgeElementCreation.storeNewElement(mcreator, modElement, recipe, extra,
                        sharedCreatedElements);
                createdElements.add(modElement);

                Map<String, Object> recipeResult = new LinkedHashMap<>();
                recipeResult.put("elementName", modElement.getName());
                recipeResult.put("recipeType", prepared.recipeType());
                recipeResult.put("resourceLocation", prepared.resourceLocation(workspace));
                recipeResult.put("inputs", prepared.inputReferences());
                recipeResult.put("output", prepared.output());
                recipeResult.put("outputCount", prepared.outputCount());
                recipeResult.put("validationResults", creation.get("validationResults"));
                if (creation.containsKey("jsonValidationNotes"))
                    recipeResult.put("jsonValidationNotes", creation.get("jsonValidationNotes"));
                createdRecipes.add(recipeResult);
            } catch (Exception e) {
                rollbackCreatedRecipes(mcreator, createdElements, e);
                throw new IllegalStateException("Recipe chain creation failed at step " + (i + 1) + " ("
                        + prepared.elementName() + "); rolled back " + createdElements.size()
                        + " previously created recipe(s): " + e.getMessage(), e);
            }
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("created", true);
        result.put("createdCount", createdRecipes.size());
        result.put("chainLinked", true);
        result.put("atomicRollback", true);
        result.put("createdRecipes", createdRecipes);
        return result;
    }

    private static PreparedRecipe prepareRecipe(MCreator mcreator, String recipeNamePrefix,
            CreateRecipeChainTool.RecipeStep step, int index, Set<String> batchElementNames,
            Set<String> batchResourceLocations, Set<String> batchGeneratedFileKeys) {
        Workspace workspace = mcreator.getWorkspace();
        String recipeType = normalizeRecipeType(step.recipeType);
        String defaultName = recipeNamePrefix + "Step" + (index + 1);
        String elementNameInput = step.elementName == null || step.elementName.isBlank() ? defaultName : step.elementName;
        String elementName = BridgeElementCreation.prepareNewElement(mcreator, elementNameInput, ModElementType.RECIPE);
        if (!batchElementNames.add(elementName.toLowerCase(Locale.ROOT)))
            throw new IllegalArgumentException("recipes[" + index + "] duplicates another chain element name: " + elementName);

        validateTypeSpecificFields(step, recipeType, index);
        String namespace = validateNamespace(step.namespace, recipeType, index);
        String registryName = validateRegistryName(step.registryName, elementName, recipeType, index);
        validateRecipeResourceAvailable(workspace, namespace, registryName, batchResourceLocations, index);

        boolean shapeless = step.shapeless != null && step.shapeless;
        int outputCount = validateOutputCount(step.outputCount, recipeType, index);
        String group = validateGroup(step.group, recipeType, index);
        String craftingCategory = validateCategory(step.craftingBookCategory, CRAFTING_CATEGORIES, "MISC",
                "craftingBookCategory", "Crafting".equals(recipeType), index);
        String cookingCategory = validateCategory(step.cookingBookCategory, COOKING_CATEGORIES, "MISC",
                "cookingBookCategory", COOKING_TYPES.contains(recipeType), index);
        double xpReward = validateXpReward(step.xpReward, recipeType, index);
        int cookingTime = validateCookingTime(workspace, step.cookingTime, recipeType, index);

        List<String> inputs = new ArrayList<>();
        String[] craftingSlots = null;
        String smithingTemplate = null;
        switch (recipeType) {
        case "Crafting" -> {
            craftingSlots = new String[9];
            java.util.Arrays.fill(craftingSlots, "");
            if (shapeless) {
                if (step.craftingGrid != null)
                    throw new IllegalArgumentException("recipes[" + index + "].craftingGrid is invalid for shapeless Crafting");
                List<String> rawInputs = requireInputs(step.inputs, index, 1, 9, "shapeless Crafting");
                for (int slot = 0; slot < rawInputs.size(); slot++) {
                    String normalized = normalizeInputReference(workspace, rawInputs.get(slot),
                            "recipes[" + index + "].inputs[" + slot + "]", false);
                    craftingSlots[slot] = normalized;
                    inputs.add(normalized);
                }
            } else {
                if (step.inputs != null)
                    throw new IllegalArgumentException(
                            "recipes[" + index + "].inputs is invalid for shaped Crafting; use craftingGrid");
                if (step.craftingGrid == null || step.craftingGrid.size() != 9)
                    throw new IllegalArgumentException(
                            "recipes[" + index + "].craftingGrid must contain exactly nine row-major slots for shaped Crafting");
                Set<String> uniqueInputs = new LinkedHashSet<>();
                for (int slot = 0; slot < 9; slot++) {
                    String raw = step.craftingGrid.get(slot);
                    if (raw == null || raw.isBlank())
                        continue;
                    String normalized = normalizeInputReference(workspace, raw,
                            "recipes[" + index + "].craftingGrid[" + slot + "]", false);
                    craftingSlots[slot] = normalized;
                    uniqueInputs.add(normalized);
                }
                if (uniqueInputs.isEmpty())
                    throw new IllegalArgumentException("recipes[" + index + "].craftingGrid must contain at least one ingredient");
                inputs.addAll(uniqueInputs);
            }
        }
        case "Smelting", "Blasting", "Smoking", "Stone cutting", "Campfire cooking" -> {
            List<String> rawInputs = requireInputs(step.inputs, index, 1, 1, recipeType);
            inputs.add(normalizeInputReference(workspace, rawInputs.get(0), "recipes[" + index + "].inputs[0]", false));
        }
        case "Smithing" -> {
            List<String> rawInputs = requireInputs(step.inputs, index, 2, 2, recipeType);
            inputs.add(normalizeInputReference(workspace, rawInputs.get(0), "recipes[" + index + "].inputs[0]", false));
            inputs.add(normalizeInputReference(workspace, rawInputs.get(1), "recipes[" + index + "].inputs[1]", false));
            if (step.smithingTemplate != null && !step.smithingTemplate.isBlank()) {
                smithingTemplate = normalizeInputReference(workspace, step.smithingTemplate,
                        "recipes[" + index + "].smithingTemplate", false);
                inputs.add(smithingTemplate);
            }
        }
        case "Brewing" -> {
            List<String> rawInputs = requireInputs(step.inputs, index, 2, 2, recipeType);
            inputs.add(normalizeInputReference(workspace, rawInputs.get(0), "recipes[" + index + "].inputs[0]", true));
            inputs.add(normalizeInputReference(workspace, rawInputs.get(1), "recipes[" + index + "].inputs[1]", false));
        }
        default -> throw new IllegalArgumentException("Unsupported recipeType: " + recipeType);
        }

        String output = normalizeOutputReference(workspace, step.output, "recipes[" + index + "].output",
                "Brewing".equals(recipeType));
        List<String> unlockingItems = validateUnlockingItems(workspace, step.unlockingItems, recipeType, inputs, index);
        PreparedRecipe prepared = new PreparedRecipe(elementName, recipeType, namespace, registryName, inputs,
                craftingSlots, output, outputCount, shapeless, smithingTemplate, group, craftingCategory,
                cookingCategory, xpReward, cookingTime, unlockingItems);
        GenerationPreview preview = previewRecipeGeneration(mcreator, workspace, prepared, index);
        validateGeneratedRecipeOutputs(mcreator, workspace, preview, batchGeneratedFileKeys, index);
        validateRequestedFieldsAffectGeneration(mcreator, workspace, prepared, step, preview, index);
        return prepared;
    }

    private static Recipe buildRecipe(Workspace workspace, ModElement modElement, PreparedRecipe prepared) {
        Recipe recipe = new Recipe(modElement);
        recipe.recipeType = prepared.recipeType();
        recipe.namespace = prepared.namespace();
        recipe.name = prepared.registryName();
        recipe.group = prepared.group();
        recipe.craftingBookCategory = prepared.craftingBookCategory();
        recipe.cookingBookCategory = prepared.cookingBookCategory();
        recipe.xpReward = prepared.xpReward();
        recipe.cookingTime = prepared.cookingTime();
        recipe.recipeRetstackSize = prepared.outputCount();
        recipe.unlockingItems = new ArrayList<>();
        for (String unlockingItem : prepared.unlockingItems())
            recipe.unlockingItems.add(new MItemBlock(workspace, unlockingItem));

        switch (prepared.recipeType()) {
        case "Crafting" -> {
            recipe.recipeShapeless = prepared.shapeless();
            recipe.recipeSlots = new MItemBlock[9];
            for (int i = 0; i < 9; i++)
                recipe.recipeSlots[i] = new MItemBlock(workspace, prepared.craftingSlots()[i]);
            recipe.recipeReturnStack = new MItemBlock(workspace, prepared.output());
        }
        case "Smelting" -> {
            recipe.smeltingInputStack = new MItemBlock(workspace, prepared.inputReferences().get(0));
            recipe.smeltingReturnStack = new MItemBlock(workspace, prepared.output());
        }
        case "Blasting" -> {
            recipe.blastingInputStack = new MItemBlock(workspace, prepared.inputReferences().get(0));
            recipe.blastingReturnStack = new MItemBlock(workspace, prepared.output());
        }
        case "Smoking" -> {
            recipe.smokingInputStack = new MItemBlock(workspace, prepared.inputReferences().get(0));
            recipe.smokingReturnStack = new MItemBlock(workspace, prepared.output());
        }
        case "Stone cutting" -> {
            recipe.stoneCuttingInputStack = new MItemBlock(workspace, prepared.inputReferences().get(0));
            recipe.stoneCuttingReturnStack = new MItemBlock(workspace, prepared.output());
        }
        case "Campfire cooking" -> {
            recipe.campfireCookingInputStack = new MItemBlock(workspace, prepared.inputReferences().get(0));
            recipe.campfireCookingReturnStack = new MItemBlock(workspace, prepared.output());
        }
        case "Smithing" -> {
            recipe.smithingInputStack = new MItemBlock(workspace, prepared.inputReferences().get(0));
            recipe.smithingInputAdditionStack = new MItemBlock(workspace, prepared.inputReferences().get(1));
            recipe.smithingInputTemplateStack = new MItemBlock(workspace,
                    prepared.smithingTemplate() == null ? "" : prepared.smithingTemplate());
            recipe.smithingReturnStack = new MItemBlock(workspace, prepared.output());
        }
        case "Brewing" -> {
            recipe.brewingInputStack = new MItemBlock(workspace, prepared.inputReferences().get(0));
            recipe.brewingIngredientStack = new MItemBlock(workspace, prepared.inputReferences().get(1));
            recipe.brewingReturnStack = new MItemBlock(workspace, prepared.output());
        }
        }
        return recipe;
    }

    private static GenerationPreview previewRecipeGeneration(MCreator mcreator, Workspace workspace,
            PreparedRecipe prepared, int index) {
        List<GeneratorFile> generatedFiles = dryRunRecipeGeneration(mcreator, workspace, prepared, index);
        if (generatedFiles.isEmpty())
            throw new IllegalArgumentException("recipes[" + index + "].recipeType " + prepared.recipeType()
                    + " is not emitted by the active generator; choose a supported recipe type or generator");
        return new GenerationPreview(generatedFileKeys(generatedFiles), generationFingerprint(generatedFiles));
    }

    private static List<GeneratorFile> dryRunRecipeGeneration(MCreator mcreator, Workspace workspace,
            PreparedRecipe prepared, int index) {
        ModElement previewElement = new ModElement(workspace, prepared.elementName(), ModElementType.RECIPE);
        Recipe recipe = buildRecipe(workspace, previewElement, prepared);
        try {
            return mcreator.getGenerator().generateElement(recipe, true, false);
        } catch (Exception e) {
            throw new IllegalArgumentException("recipes[" + index + "] failed canonical recipe generation preflight: "
                    + e.getMessage(), e);
        }
    }

    private static void validateGeneratedRecipeOutputs(MCreator mcreator, Workspace workspace,
            GenerationPreview preview, Set<String> batchGeneratedFileKeys, int index) {
        for (ModElement existing : workspace.getModElementsByType(ModElementType.RECIPE)) {
            if (!(existing.getGeneratableElement() instanceof Recipe existingRecipe))
                continue;
            Set<String> existingKeys = new HashSet<>();
            for (File associatedFile : existing.getAssociatedFiles())
                existingKeys.add(generatedFileKey(associatedFile));
            try {
                existingKeys.addAll(generatedFileKeys(mcreator.getGenerator().generateElement(existingRecipe, true, false)));
            } catch (Exception ignored) {
                // Broken pre-existing recipes are handled by workspace validation; exact resource collisions are still preflighted.
            }
            for (String candidateKey : preview.fileKeys()) {
                if (existingKeys.contains(candidateKey))
                    throw new IllegalArgumentException("recipes[" + index + "] generated recipe output collides with existing recipe element "
                            + existing.getName() + ": " + displayWorkspacePath(workspace, candidateKey));
            }
        }
        for (String candidateKey : preview.fileKeys()) {
            if (!batchGeneratedFileKeys.add(candidateKey))
                throw new IllegalArgumentException("recipes[" + index + "] duplicates a generated recipe output in this chain: "
                        + displayWorkspacePath(workspace, candidateKey));
            if (new File(candidateKey).exists())
                throw new IllegalArgumentException("recipes[" + index + "] generated recipe output already exists and would be overwritten: "
                        + displayWorkspacePath(workspace, candidateKey));
        }
    }

    private static void validateRequestedFieldsAffectGeneration(MCreator mcreator, Workspace workspace,
            PreparedRecipe prepared, CreateRecipeChainTool.RecipeStep step, GenerationPreview preview, int index) {
        if (step.xpReward != null && !generationChanges(mcreator, workspace, preview,
                withXpReward(prepared, alternateXpReward(prepared.xpReward())), index))
            throw new IllegalArgumentException("recipes[" + index + "].xpReward is ignored by the active generator for "
                    + prepared.recipeType() + "; omit it or use a generator that emits cooking XP");
        if (step.cookingTime != null && !generationChanges(mcreator, workspace, preview,
                withCookingTime(prepared, alternateCookingTime(prepared.cookingTime())), index))
            throw new IllegalArgumentException("recipes[" + index + "].cookingTime is ignored by the active generator for "
                    + prepared.recipeType() + "; omit it or use a generator that emits cooking time");
        if (step.craftingBookCategory != null && !generationChanges(mcreator, workspace, preview,
                withCraftingBookCategory(prepared,
                        "MISC".equals(prepared.craftingBookCategory()) ? "EQUIPMENT" : "MISC"), index))
            throw new IllegalArgumentException(
                    "recipes[" + index + "].craftingBookCategory is ignored by the active generator; omit it or use a generator that emits recipe-book categories");
        if (step.cookingBookCategory != null && !generationChanges(mcreator, workspace, preview,
                withCookingBookCategory(prepared,
                        "MISC".equals(prepared.cookingBookCategory()) ? "FOOD" : "MISC"), index))
            throw new IllegalArgumentException(
                    "recipes[" + index + "].cookingBookCategory is ignored by the active generator; omit it or use a generator that emits recipe-book categories");
    }

    private static boolean generationChanges(MCreator mcreator, Workspace workspace, GenerationPreview preview,
            PreparedRecipe variant, int index) {
        List<GeneratorFile> variantFiles = dryRunRecipeGeneration(mcreator, workspace, variant, index);
        return !preview.fingerprint().equals(generationFingerprint(variantFiles));
    }

    private static Set<String> generatedFileKeys(List<GeneratorFile> files) {
        Set<String> keys = new HashSet<>();
        for (GeneratorFile file : files)
            keys.add(generatedFileKey(file.getFile()));
        return keys;
    }

    private static String generatedFileKey(File file) {
        return file.toPath().toAbsolutePath().normalize().toString();
    }

    private static String displayWorkspacePath(Workspace workspace, String fileKey) {
        String workspaceRoot = workspace.getWorkspaceFolder().toPath().toAbsolutePath().normalize().toString();
        if (fileKey.startsWith(workspaceRoot + File.separator))
            return fileKey.substring(workspaceRoot.length() + 1);
        return fileKey;
    }

    private static String generationFingerprint(List<GeneratorFile> files) {
        List<GeneratorFile> sorted = new ArrayList<>(files);
        sorted.sort((a, b) -> generatedFileKey(a.getFile()).compareTo(generatedFileKey(b.getFile())));
        StringBuilder fingerprint = new StringBuilder();
        for (GeneratorFile file : sorted) {
            fingerprint.append(generatedFileKey(file.getFile())).append('\0')
                    .append(file.contents() == null ? "" : file.contents()).append('\1');
        }
        return fingerprint.toString();
    }

    private static double alternateXpReward(double current) {
        return current <= 255.75 ? current + 0.25 : current - 0.25;
    }

    private static int alternateCookingTime(int current) {
        return current <= 999993 ? current + 7 : current - 7;
    }

    private static PreparedRecipe withXpReward(PreparedRecipe prepared, double value) {
        return new PreparedRecipe(prepared.elementName(), prepared.recipeType(), prepared.namespace(),
                prepared.registryName(), prepared.inputReferences(), prepared.craftingSlots(), prepared.output(),
                prepared.outputCount(), prepared.shapeless(), prepared.smithingTemplate(), prepared.group(),
                prepared.craftingBookCategory(), prepared.cookingBookCategory(), value, prepared.cookingTime(),
                prepared.unlockingItems());
    }

    private static PreparedRecipe withCookingTime(PreparedRecipe prepared, int value) {
        return new PreparedRecipe(prepared.elementName(), prepared.recipeType(), prepared.namespace(),
                prepared.registryName(), prepared.inputReferences(), prepared.craftingSlots(), prepared.output(),
                prepared.outputCount(), prepared.shapeless(), prepared.smithingTemplate(), prepared.group(),
                prepared.craftingBookCategory(), prepared.cookingBookCategory(), prepared.xpReward(), value,
                prepared.unlockingItems());
    }

    private static PreparedRecipe withCraftingBookCategory(PreparedRecipe prepared, String value) {
        return new PreparedRecipe(prepared.elementName(), prepared.recipeType(), prepared.namespace(),
                prepared.registryName(), prepared.inputReferences(), prepared.craftingSlots(), prepared.output(),
                prepared.outputCount(), prepared.shapeless(), prepared.smithingTemplate(), prepared.group(), value,
                prepared.cookingBookCategory(), prepared.xpReward(), prepared.cookingTime(), prepared.unlockingItems());
    }

    private static PreparedRecipe withCookingBookCategory(PreparedRecipe prepared, String value) {
        return new PreparedRecipe(prepared.elementName(), prepared.recipeType(), prepared.namespace(),
                prepared.registryName(), prepared.inputReferences(), prepared.craftingSlots(), prepared.output(),
                prepared.outputCount(), prepared.shapeless(), prepared.smithingTemplate(), prepared.group(),
                prepared.craftingBookCategory(), value, prepared.xpReward(), prepared.cookingTime(),
                prepared.unlockingItems());
    }

    private static void rollbackCreatedRecipes(MCreator mcreator, List<ModElement> createdElements, Exception cause) {
        Workspace workspace = mcreator.getWorkspace();
        for (int i = createdElements.size() - 1; i >= 0; i--) {
            try {
                workspace.removeModElement(createdElements.get(i));
            } catch (Exception rollbackFailure) {
                cause.addSuppressed(rollbackFailure);
            }
        }
        try {
            mcreator.getGenerator().generateBase(true);
        } catch (Exception rollbackFailure) {
            cause.addSuppressed(rollbackFailure);
        }
        try {
            ThreadUtil.runOnSwingThreadAndWait(mcreator::reloadWorkspaceTabContents);
        } catch (Exception rollbackFailure) {
            cause.addSuppressed(rollbackFailure);
        }
    }

    static String normalizeRecipeType(@Nullable String raw) {
        if (raw == null || raw.isBlank())
            throw new IllegalArgumentException("recipeType must not be empty");
        String key = raw.trim().toLowerCase(Locale.ROOT).replace(" ", "").replace("_", "");
        String canonical = switch (key) {
        case "crafting", "craftingtable" -> "Crafting";
        case "smelting", "furnace" -> "Smelting";
        case "blasting", "blastfurnace" -> "Blasting";
        case "smoking", "smoker" -> "Smoking";
        case "stonecutting", "stonecutter" -> "Stone cutting";
        case "campfire", "campfirecooking" -> "Campfire cooking";
        case "smithing" -> "Smithing";
        case "brewing" -> "Brewing";
        default -> null;
        };
        if (canonical == null)
            throw new IllegalArgumentException("recipeType must be one of " + RECIPE_TYPES + ": " + raw);
        return canonical;
    }

    private static void validateTypeSpecificFields(CreateRecipeChainTool.RecipeStep step, String recipeType, int index) {
        boolean crafting = "Crafting".equals(recipeType);
        boolean cooking = COOKING_TYPES.contains(recipeType);
        boolean stoneCutting = "Stone cutting".equals(recipeType);
        boolean smithing = "Smithing".equals(recipeType);
        boolean brewing = "Brewing".equals(recipeType);
        if (!crafting && step.shapeless != null)
            throw new IllegalArgumentException("recipes[" + index + "].shapeless is only valid for Crafting");
        if (!crafting && step.craftingGrid != null)
            throw new IllegalArgumentException("recipes[" + index + "].craftingGrid is only valid for Crafting");
        if (!crafting && step.craftingBookCategory != null)
            throw new IllegalArgumentException("recipes[" + index + "].craftingBookCategory is only valid for Crafting");
        if (!cooking && step.cookingBookCategory != null)
            throw new IllegalArgumentException("recipes[" + index + "].cookingBookCategory is only valid for cooking recipes");
        if (!cooking && step.xpReward != null)
            throw new IllegalArgumentException("recipes[" + index + "].xpReward is only valid for cooking recipes");
        if (!cooking && step.cookingTime != null)
            throw new IllegalArgumentException("recipes[" + index + "].cookingTime is only valid for cooking recipes");
        if (!smithing && step.smithingTemplate != null)
            throw new IllegalArgumentException("recipes[" + index + "].smithingTemplate is only valid for Smithing");
        if (!(crafting || stoneCutting) && step.outputCount != null)
            throw new IllegalArgumentException(
                    "recipes[" + index + "].outputCount is only valid for Crafting and Stone cutting because other recipe generators ignore it");
        if (!(crafting || cooking) && step.group != null)
            throw new IllegalArgumentException("recipes[" + index + "].group is only valid for Crafting and cooking recipes");
        if (brewing && step.unlockingItems != null)
            throw new IllegalArgumentException("recipes[" + index + "].unlockingItems is invalid for Brewing because brewing recipes do not generate unlock advancements");
        if (brewing && step.namespace != null)
            throw new IllegalArgumentException("recipes[" + index + "].namespace is invalid for Brewing because MCreator's recipe editor uses the canonical default");
        if (brewing && step.registryName != null)
            throw new IllegalArgumentException("recipes[" + index + "].registryName is invalid for Brewing because MCreator's recipe editor uses the canonical default");
    }

    private static String validateNamespace(@Nullable String namespaceInput, String recipeType, int index) {
        if ("Brewing".equals(recipeType))
            return "mod";
        String namespace = namespaceInput == null ? "mod" : namespaceInput.trim();
        if (!namespace.matches("[a-z][a-z0-9_.-]{0,63}"))
            throw new IllegalArgumentException("recipes[" + index + "].namespace must be a lowercase resource namespace");
        return namespace;
    }

    private static String validateRegistryName(@Nullable String registryNameInput, String elementName,
            String recipeType, int index) {
        if ("Brewing".equals(recipeType))
            return RegistryNameFixer.fromCamelCase(elementName);
        String registryName = registryNameInput == null || registryNameInput.isBlank() ?
                RegistryNameFixer.fromCamelCase(elementName) : registryNameInput.trim();
        if (registryName.length() > 64 || !registryName.matches("[a-z][a-z0-9_/]*"))
            throw new IllegalArgumentException(
                    "recipes[" + index + "].registryName must start with a lowercase letter and contain only lowercase letters, digits, '_' or '/'");
        return registryName;
    }

    private static void validateRecipeResourceAvailable(Workspace workspace, String namespace, String registryName,
            Set<String> batchResourceLocations, int index) {
        String resolvedNamespace = "mod".equals(namespace) ? workspace.getWorkspaceSettings().getModID() : namespace;
        String key = (resolvedNamespace + ":" + registryName).toLowerCase(Locale.ROOT);
        for (ModElement existing : workspace.getModElementsByType(ModElementType.RECIPE)) {
            if (existing.getGeneratableElement() instanceof Recipe recipe) {
                String existingKey = (recipe.getNamespace() + ":" + recipe.getName()).toLowerCase(Locale.ROOT);
                if (existingKey.equals(key))
                    throw new IllegalArgumentException("recipes[" + index + "] recipe resource location already exists: " + key);
            }
        }
        if (!batchResourceLocations.add(key))
            throw new IllegalArgumentException("recipes[" + index + "] duplicates a recipe resource location in this chain: " + key);
    }

    private static int validateOutputCount(@Nullable Integer outputCount, String recipeType, int index) {
        if (outputCount == null)
            return 1;
        if (!("Crafting".equals(recipeType) || "Stone cutting".equals(recipeType)))
            throw new IllegalArgumentException("recipes[" + index + "].outputCount is invalid for " + recipeType);
        if (outputCount < 1 || outputCount > 99)
            throw new IllegalArgumentException("recipes[" + index + "].outputCount must be between 1 and 99");
        return outputCount;
    }

    private static String validateGroup(@Nullable String groupInput, String recipeType, int index) {
        if (groupInput == null)
            return "";
        if (!("Crafting".equals(recipeType) || COOKING_TYPES.contains(recipeType)))
            throw new IllegalArgumentException("recipes[" + index + "].group is invalid for " + recipeType);
        String group = groupInput.trim();
        if (group.isEmpty())
            return "";
        if (group.length() > 128 || !group.matches("[a-z][a-z0-9_]*"))
            throw new IllegalArgumentException(
                    "recipes[" + index + "].group must start with a lowercase letter and contain only lowercase letters, digits, or '_'");
        return group;
    }

    private static String validateCategory(@Nullable String categoryInput, Set<String> valid, String defaultValue,
            String field, boolean supported, int index) {
        if (categoryInput == null)
            return defaultValue;
        if (!supported)
            throw new IllegalArgumentException("recipes[" + index + "]." + field + " is invalid for this recipe type");
        String category = categoryInput.trim().toUpperCase(Locale.ROOT);
        if (!valid.contains(category))
            throw new IllegalArgumentException("recipes[" + index + "]." + field + " must be one of " + valid);
        return category;
    }

    private static double validateXpReward(@Nullable Double xpReward, String recipeType, int index) {
        if (!COOKING_TYPES.contains(recipeType)) {
            if (xpReward != null)
                throw new IllegalArgumentException("recipes[" + index + "].xpReward is invalid for " + recipeType);
            return 0;
        }
        double value = xpReward == null ? 1.0 : xpReward;
        if (!Double.isFinite(value) || value < 0 || value > 256)
            throw new IllegalArgumentException("recipes[" + index + "].xpReward must be a finite number between 0 and 256");
        return value;
    }

    private static int validateCookingTime(Workspace workspace, @Nullable Integer cookingTime, String recipeType,
            int index) {
        if (!COOKING_TYPES.contains(recipeType)) {
            if (cookingTime != null)
                throw new IllegalArgumentException("recipes[" + index + "].cookingTime is invalid for " + recipeType);
            return 200;
        }
        int value = cookingTime == null ? defaultCookingTime(workspace, recipeType) : cookingTime;
        if (value < 0 || value > 1000000)
            throw new IllegalArgumentException("recipes[" + index + "].cookingTime must be between 0 and 1000000");
        return value;
    }

    private static int defaultCookingTime(Workspace workspace, String recipeType) {
        if ("Campfire cooking".equals(recipeType))
            return 600;
        try {
            if ("Smelting".equals(recipeType) || ModuleDescriptor.Version.parse(
                    workspace.getGenerator().getGeneratorConfiguration().getGeneratorMinecraftVersion()).compareTo(
                    ModuleDescriptor.Version.parse("26.3")) >= 0)
                return 200;
        } catch (Exception ignored) {
        }
        return 100;
    }

    private static List<String> requireInputs(@Nullable List<String> inputs, int index, int min, int max, String recipeType) {
        if (inputs == null || inputs.size() < min || inputs.size() > max)
            throw new IllegalArgumentException("recipes[" + index + "].inputs must contain " + (min == max ? min : min + " to " + max)
                    + " reference(s) for " + recipeType);
        for (int i = 0; i < inputs.size(); i++) {
            if (inputs.get(i) == null || inputs.get(i).isBlank())
                throw new IllegalArgumentException("recipes[" + index + "].inputs[" + i + "] must not be empty");
        }
        return inputs;
    }

    private static List<String> validateUnlockingItems(Workspace workspace, @Nullable List<String> rawItems,
            String recipeType, List<String> inputs, int index) {
        if ("Brewing".equals(recipeType))
            return List.of();
        if (rawItems == null) {
            if (COOKING_TYPES.contains(recipeType) || "Stone cutting".equals(recipeType))
                return List.of(inputs.get(0));
            return List.of();
        }
        List<String> result = new ArrayList<>();
        for (int i = 0; i < rawItems.size(); i++) {
            if (rawItems.get(i) == null || rawItems.get(i).isBlank())
                throw new IllegalArgumentException("recipes[" + index + "].unlockingItems[" + i + "] must not be empty");
            result.add(normalizeInputReference(workspace, rawItems.get(i),
                    "recipes[" + index + "].unlockingItems[" + i + "]", false));
        }
        return List.copyOf(result);
    }

    private static String normalizeInputReference(Workspace workspace, @Nullable String raw, String field,
            boolean allowPotions) {
        if (raw == null || raw.isBlank())
            throw new IllegalArgumentException(field + " must not be empty");
        String trimmed = raw.trim();
        if (isTagReference(trimmed))
            return normalizeTagReference(workspace, trimmed, field);
        if (trimmed.startsWith("POTION:")) {
            if (!allowPotions)
                throw new IllegalArgumentException(field + " must reference an item/block/tag, not a potion: " + raw);
            return normalizePotionReference(workspace, trimmed, field);
        }
        try {
            String normalized = BridgeGuiCreation.normalizeItemBlockReference(workspace, trimmed, field);
            if (normalized.isBlank())
                throw new IllegalArgumentException(field + " must not reference air: " + raw);
            if (normalized.startsWith("TAG:"))
                return normalizeTagReference(workspace, normalized, field);
            validateWorkspaceSupportedItemReference(workspace, normalized, field, raw);
            return normalized;
        } catch (IllegalArgumentException itemFailure) {
            if (allowPotions) {
                try {
                    return normalizePotionReference(workspace, trimmed, field);
                } catch (IllegalArgumentException potionFailure) {
                    itemFailure.addSuppressed(potionFailure);
                }
            }
            throw itemFailure;
        }
    }

    private static void validateWorkspaceSupportedItemReference(Workspace workspace, String normalized, String field,
            String raw) {
        if (normalized.startsWith("CUSTOM:") || normalized.startsWith("POTION:"))
            return;
        Map<String, DataListEntry> blocksitems = DataListLoader.loadDataMap("blocksitems");
        DataListEntry entry = blocksitems == null ? null : blocksitems.get(normalized);
        if (entry != null && !entry.isSupportedInWorkspace(workspace))
            throw new IllegalArgumentException(field + " references an item/block unavailable in the active generator: "
                    + raw + " (" + normalized + "); choose an item mapped by this generator");
    }

    private static String normalizeOutputReference(Workspace workspace, @Nullable String raw, String field,
            boolean allowPotions) {
        String normalized = normalizeInputReference(workspace, raw, field, allowPotions);
        if (normalized.startsWith("TAG:"))
            throw new IllegalArgumentException(field + " must reference a concrete item or potion output, not a tag");
        return normalized;
    }

    private static boolean isTagReference(String raw) {
        return raw.startsWith("TAG:") || raw.startsWith("#");
    }

    private static String normalizeTagReference(Workspace workspace, String raw, String field) {
        String tag = raw.trim();
        if (tag.startsWith("TAG:"))
            tag = tag.substring(4);
        else if (tag.startsWith("#"))
            tag = tag.substring(1);
        if (!tag.contains(":"))
            tag = "minecraft:" + tag;
        if (!tag.matches("[a-z0-9_.-]+:[a-z0-9_./-]+"))
            throw new IllegalArgumentException(field + " invalid tag reference: " + raw
                    + "; use TAG:namespace:path with lowercase resource-location characters");

        String namespace = tag.substring(0, tag.indexOf(':'));
        String path = tag.substring(tag.indexOf(':') + 1);
        String modId = workspace.getWorkspaceSettings().getModID();
        if ("mod".equals(namespace) || modId.equals(namespace)) {
            TagElement itemTag = new TagElement(TagType.ITEMS, "mod:" + path);
            TagElement blockTag = new TagElement(TagType.BLOCKS, "mod:" + path);
            if (!workspace.getTagElements().containsKey(itemTag) && !workspace.getTagElements().containsKey(blockTag))
                throw new IllegalArgumentException(field + " references missing workspace item/block tag: " + raw);
            tag = "mod:" + path;
        }
        return "TAG:" + tag;
    }

    private static String normalizePotionReference(Workspace workspace, String raw, String field) {
        String candidate = raw.trim();
        if (candidate.startsWith("POTION:"))
            candidate = candidate.substring("POTION:".length());
        if (candidate.isBlank())
            throw new IllegalArgumentException(field + " potion reference must not be empty");
        List<DataListEntry> entries = ElementUtil.getAllEntriesFor(workspace, "potions");
        for (DataListEntry entry : entries) {
            String name = entry.getName();
            if (name.equalsIgnoreCase(candidate) || stripCustomPrefix(name).equalsIgnoreCase(stripCustomPrefix(candidate)))
                return "POTION:" + name;
        }
        String path = candidate.startsWith("minecraft:") ? candidate.substring("minecraft:".length()) : candidate;
        String reverse = reverseMappedDataListKey(workspace, entries, "potions", 1, path, true);
        if (reverse != null)
            return "POTION:" + reverse;
        throw new IllegalArgumentException(field + " potion reference not found: " + raw
                + "; use POTION:<potion>, a vanilla minecraft: potion ID, or a custom potion element");
    }

    private static String stripCustomPrefix(String value) {
        return value.startsWith(NameMapper.MCREATOR_PREFIX) ? value.substring(NameMapper.MCREATOR_PREFIX.length()) : value;
    }

    private static @Nullable String reverseMappedDataListKey(Workspace workspace, List<DataListEntry> entries,
            String mappingSource, int registryIndex, String path, boolean allowMinecraftNamespace) {
        Map<?, ?> mapping = workspace.getGenerator().getMappings().getMapping(mappingSource);
        if (mapping == null)
            return null;
        Set<String> validKeys = new HashSet<>();
        for (DataListEntry entry : entries)
            validKeys.add(entry.getName());
        for (Map.Entry<?, ?> entry : mapping.entrySet()) {
            if (!(entry.getKey() instanceof String key) || !validKeys.contains(key) || !(entry.getValue() instanceof List<?> values))
                continue;
            if (values.size() <= registryIndex || !(values.get(registryIndex) instanceof String mapped))
                continue;
            if (path.equalsIgnoreCase(mapped) || (allowMinecraftNamespace && ("minecraft:" + path).equalsIgnoreCase(mapped)))
                return key;
        }
        return null;
    }

    private record GenerationPreview(Set<String> fileKeys, String fingerprint) {
    }

    private record PreparedRecipe(String elementName, String recipeType, String namespace, String registryName,
            List<String> inputReferences, @Nullable String[] craftingSlots, String output, int outputCount,
            boolean shapeless, @Nullable String smithingTemplate, String group, String craftingBookCategory,
            String cookingBookCategory, double xpReward, int cookingTime, List<String> unlockingItems) {

        private String resourceLocation(Workspace workspace) {
            String resolvedNamespace = "mod".equals(namespace) ? workspace.getWorkspaceSettings().getModID() : namespace;
            return resolvedNamespace + ":" + registryName;
        }
    }
}
