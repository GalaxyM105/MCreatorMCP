package net.mcreator.MCreatorMCP.bridge;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.mcreator.blockly.data.Dependency;
import net.mcreator.element.ModElementType;
import net.mcreator.element.parts.MItemBlock;
import net.mcreator.element.parts.procedure.NumberProcedure;
import net.mcreator.element.parts.procedure.Procedure;
import net.mcreator.element.types.ItemExtension;
import net.mcreator.generator.GeneratorFile;
import net.mcreator.generator.GeneratorUtils;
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
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class BridgeItemExtension {

    private static final String FUEL_DEPENDENCIES = "itemstack:itemstack";
    private static final String DISPENSE_CONDITION_DEPENDENCIES = "x:number/y:number/z:number/world:world/itemstack:itemstack/direction:direction";
    private static final String DISPENSE_RESULT_DEPENDENCIES = "x:number/y:number/z:number/world:world/itemstack:itemstack/direction:direction/success:logic";

    // The active data list exposes the wheat crop as an item-form block, but its BlockItem is wheat seeds.
    // Other differently named crop/wall variants are marked block_without_item and rejected during normalization.
    private static final Map<String, String> VANILLA_BLOCK_ITEM_RUNTIME_ID_OVERRIDES = Map.of(
            "WHEAT", "wheat_seeds");

    private BridgeItemExtension() {
    }

    static Map<String, Object> createItemExtension(MCreator mcreator, CreateItemExtensionTool.Args input)
            throws Exception {
        if (input == null)
            throw new IllegalArgumentException("Input must not be null");
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.ITEMEXTENSION))
            throw new IllegalArgumentException("The active generator does not support item extension elements");

        String elementName = BridgeElementCreation.prepareNewElement(mcreator, input.elementName,
                ModElementType.ITEMEXTENSION);
        Preflight preflight = preflight(mcreator, workspace, input);
        rejectSharedRegistrationCollisions(mcreator, preflight);

        ModElement modElement = new ModElement(workspace, elementName, ModElementType.ITEMEXTENSION);
        ItemExtension itemExtension = buildItemExtension(workspace, modElement, preflight);
        List<GeneratorFile> preview = BridgeElementCreation.dryRunGeneratedOutputs(mcreator, itemExtension,
                "item extension");
        BridgeElementCreation.rejectExistingGeneratedOutputs(workspace, preview, "item extension");

        List<GeneratedOutputSnapshot> outputSnapshots = snapshotGeneratedOutputs(workspace, preview, preflight);
        List<BridgeElementCreation.CreatedElement> createdElements = new ArrayList<>();
        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("item", preflight.item());
        extra.put("enableFuel", preflight.enableFuel());
        extra.put("fuelBurnTime", preflight.fuelBurnTime());
        extra.put("usesFuelPowerProcedure", preflight.fuelPowerProcedure() != null);
        extra.put("compostLayerChance", preflight.compostLayerChance());
        extra.put("hasDispenseBehavior", preflight.hasDispenseBehavior());
        extra.put("generatedOutputs", workspaceRelativePaths(workspace, preview));
        try {
            Map<String, Object> creationResult = BridgeElementCreation.storeNewElement(mcreator, modElement,
                    itemExtension, extra, createdElements);
            verifyGeneratedOutputs(preview);
            verifySharedOutputs(mcreator, modElement, itemExtension);

            Map<String, Object> result = new LinkedHashMap<>(creationResult);
            result.put("atomicRollback", true);
            result.put("registryName", modElement.getRegistryName());
            return result;
        } catch (Exception e) {
            int rolledBack = BridgeBossEncounter.rollbackCreatedElements(mcreator, createdElements, e);
            restoreGeneratedOutputs(outputSnapshots, e);
            throw new IllegalStateException("Item extension creation failed; rolled back " + rolledBack
                    + " created element(s): " + e.getMessage(), e);
        }
    }

    private record GeneratedOutputSnapshot(File file, boolean existed, @Nullable byte[] contents) {
    }

    private record Preflight(String item, boolean enableFuel, int fuelBurnTime,
            @Nullable Procedure fuelPowerProcedure, @Nullable Procedure fuelSuccessCondition,
            double compostLayerChance, boolean hasDispenseBehavior,
            @Nullable Procedure dispenseSuccessCondition, @Nullable Procedure dispenseResultItemstack) {
    }

    private static Preflight preflight(MCreator mcreator, Workspace workspace, CreateItemExtensionTool.Args input) {
        String item = itemReference(workspace, input.item, "item");
        rejectBlankOptional(input.fuelPowerProcedure, "fuelPowerProcedure");
        rejectBlankOptional(input.fuelSuccessCondition, "fuelSuccessCondition");
        rejectBlankOptional(input.dispenseSuccessCondition, "dispenseSuccessCondition");
        rejectBlankOptional(input.dispenseResultItemstack, "dispenseResultItemstack");

        boolean fuelSettings = input.fuelBurnTime != null || input.fuelPowerProcedure != null
                || input.fuelSuccessCondition != null;
        boolean enableFuel = input.enableFuel != null ? input.enableFuel : fuelSettings;
        if (!enableFuel && fuelSettings)
            throw new IllegalArgumentException("fuel settings are ignored when enableFuel=false");
        int fuelBurnTime = validateInt("fuelBurnTime", input.fuelBurnTime, 1600, 1, Integer.MAX_VALUE);
        if (input.fuelPowerProcedure != null && input.fuelBurnTime != null)
            throw new IllegalArgumentException("fuelBurnTime cannot be combined with fuelPowerProcedure; the procedure controls the burn time");
        Procedure fuelPowerProcedure = null;
        Procedure fuelSuccessCondition = null;
        if (enableFuel) {
            if (input.fuelPowerProcedure != null && !input.fuelPowerProcedure.isBlank())
                fuelPowerProcedure = existingProcedure(mcreator, workspace, input.fuelPowerProcedure, "fuelPowerProcedure",
                        Set.of("number"), FUEL_DEPENDENCIES);
            if (input.fuelSuccessCondition != null && !input.fuelSuccessCondition.isBlank())
                fuelSuccessCondition = existingProcedure(mcreator, workspace, input.fuelSuccessCondition, "fuelSuccessCondition",
                        Set.of("logic"), FUEL_DEPENDENCIES);
        }

        double compostLayerChance = validateDouble("compostLayerChance", input.compostLayerChance, 0.0, 0.0, 1.0);

        boolean dispenserSettings = input.dispenseSuccessCondition != null || input.dispenseResultItemstack != null;
        boolean hasDispenseBehavior = input.hasDispenseBehavior != null ? input.hasDispenseBehavior : dispenserSettings;
        if (!hasDispenseBehavior && dispenserSettings)
            throw new IllegalArgumentException("dispenser procedure settings are ignored when hasDispenseBehavior=false");
        if (hasDispenseBehavior)
            rejectGeneratedBoatDispenserTarget(workspace, item);
        Procedure dispenseSuccessCondition = null;
        Procedure dispenseResultItemstack = null;
        if (hasDispenseBehavior) {
            if (input.dispenseSuccessCondition != null && !input.dispenseSuccessCondition.isBlank())
                dispenseSuccessCondition = existingProcedure(mcreator, workspace, input.dispenseSuccessCondition,
                        "dispenseSuccessCondition", Set.of("logic"), DISPENSE_CONDITION_DEPENDENCIES);
            if (input.dispenseResultItemstack != null && !input.dispenseResultItemstack.isBlank())
                dispenseResultItemstack = existingProcedure(mcreator, workspace, input.dispenseResultItemstack,
                        "dispenseResultItemstack", Set.of("itemstack", "none"), DISPENSE_RESULT_DEPENDENCIES);
        }

        if (!enableFuel && compostLayerChance <= 0 && !hasDispenseBehavior)
            throw new IllegalArgumentException("item extension must enable fuel behavior, composting, or dispenser behavior");
        rejectOverlappingExtensions(workspace, item, enableFuel, compostLayerChance, hasDispenseBehavior);

        return new Preflight(item, enableFuel, fuelBurnTime, fuelPowerProcedure, fuelSuccessCondition,
                compostLayerChance, hasDispenseBehavior, dispenseSuccessCondition, dispenseResultItemstack);
    }

    private static List<GeneratedOutputSnapshot> snapshotGeneratedOutputs(Workspace workspace,
            List<GeneratorFile> preview, Preflight preflight) throws IOException {
        List<File> files = new ArrayList<>();
        for (GeneratorFile file : preview)
            files.add(file.getFile());
        if (preflight.enableFuel())
            files.add(initFile(workspace, "Fuels"));
        if (preflight.compostLayerChance() > 0) {
            if (usesModernComponents(workspace)) {
                files.add(initFile(workspace, "Compostables"));
            } else {
                File resourceRoot = GeneratorUtils.getResourceRoot(workspace, workspace.getGeneratorConfiguration());
                if (resourceRoot != null)
                    files.add(new File(resourceRoot, "data/neoforge/data_maps/item/compostables.json"));
            }
        }
        if (preflight.hasDispenseBehavior())
            files.add(initFile(workspace, "DispenseBehaviors"));

        Set<File> unique = new HashSet<>(files);
        List<GeneratedOutputSnapshot> snapshots = new ArrayList<>();
        for (File file : unique) {
            snapshots.add(new GeneratedOutputSnapshot(file, file.isFile(),
                    file.isFile() ? Files.readAllBytes(file.toPath()) : null));
        }
        return snapshots;
    }

    private static void restoreGeneratedOutputs(List<GeneratedOutputSnapshot> snapshots, Exception cause) {
        for (int i = snapshots.size() - 1; i >= 0; i--) {
            GeneratedOutputSnapshot snapshot = snapshots.get(i);
            try {
                if (!snapshot.existed()) {
                    Files.deleteIfExists(snapshot.file().toPath());
                } else {
                    File parent = snapshot.file().getParentFile();
                    if (parent != null)
                        Files.createDirectories(parent.toPath());
                    Files.write(snapshot.file().toPath(), snapshot.contents());
                }
            } catch (Exception rollbackFailure) {
                cause.addSuppressed(rollbackFailure);
            }
        }
    }

    private static ItemExtension buildItemExtension(Workspace workspace, ModElement modElement, Preflight preflight) {
        ItemExtension extension = new ItemExtension(modElement);
        extension.item = new MItemBlock(workspace, preflight.item());
        extension.enableFuel = preflight.enableFuel();
        extension.fuelPower = preflight.fuelPowerProcedure() == null
                ? new NumberProcedure(null, preflight.fuelBurnTime())
                : new NumberProcedure(preflight.fuelPowerProcedure().getName(), preflight.fuelBurnTime());
        extension.fuelSuccessCondition = preflight.fuelSuccessCondition() == null ? new Procedure(null)
                : preflight.fuelSuccessCondition();
        extension.compostLayerChance = preflight.compostLayerChance();
        extension.hasDispenseBehavior = preflight.hasDispenseBehavior();
        extension.dispenseSuccessCondition = preflight.dispenseSuccessCondition() == null ? new Procedure(null)
                : preflight.dispenseSuccessCondition();
        extension.dispenseResultItemstack = preflight.dispenseResultItemstack() == null ? new Procedure(null)
                : preflight.dispenseResultItemstack();
        return extension;
    }

    private static String itemReference(Workspace workspace, @Nullable String input, String field) {
        if (input == null || input.isBlank())
            throw new IllegalArgumentException(field + " must not be empty");
        String raw = input.trim();
        if ("air".equalsIgnoreCase(raw) || "empty".equalsIgnoreCase(raw))
            throw new IllegalArgumentException(field + " must reference a concrete item or item-form block, not air");
        String normalized = BridgeGuiCreation.normalizeItemBlockReference(workspace, raw, field);
        if (normalized.isBlank())
            throw new IllegalArgumentException(field + " must reference a concrete item or item-form block, not air");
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


    private static void rejectBlankOptional(@Nullable String value, String field) {
        if (value != null && value.isBlank())
            throw new IllegalArgumentException(field + " must not be blank when provided");
    }

    private static void rejectOverlappingExtensions(Workspace workspace, String item, boolean enableFuel,
            double compostLayerChance, boolean hasDispenseBehavior) {
        MItemBlock itemBlock = new MItemBlock(workspace, item);
        String runtimeItemId = runtimeItemId(workspace, itemBlock);
        boolean modernCompostComponents = usesModernComponents(workspace);
        String compostItemId = modernCompostComponents ? runtimeItemId : generatedRegistryItemId(workspace, itemBlock);
        for (ModElement element : workspace.getModElementsByType(ModElementType.ITEMEXTENSION)) {
            if (!(element.getGeneratableElement() instanceof ItemExtension existing) || existing.item == null)
                continue;
            String existingRuntimeItemId = runtimeItemId(workspace, existing.item);
            String existingCompostItemId = modernCompostComponents ? existingRuntimeItemId
                    : generatedRegistryItemId(workspace, existing.item);
            List<String> overlaps = new ArrayList<>();
            if (enableFuel && existing.enableFuel && runtimeItemId.equals(existingRuntimeItemId))
                overlaps.add("fuel");
            if (compostLayerChance > 0 && existing.compostLayerChance > 0
                    && compostItemId.equals(existingCompostItemId))
                overlaps.add("composting");
            if (hasDispenseBehavior && existing.hasDispenseBehavior
                    && runtimeItemId.equals(existingRuntimeItemId))
                overlaps.add("dispenser behavior");
            if (!overlaps.isEmpty())
                throw new IllegalArgumentException("item already has an item extension defining " + String.join(", ", overlaps)
                        + ": " + element.getName());
        }
    }

    private static void rejectGeneratedBoatDispenserTarget(Workspace workspace, String item) {
        if (!item.startsWith("CUSTOM:"))
            return;
        String reference = item.substring("CUSTOM:".length());
        int suffixSeparator = reference.indexOf('.');
        String elementName = suffixSeparator >= 0 ? reference.substring(0, suffixSeparator) : reference;
        ModElement element = workspace.getModElementByName(elementName);
        if (element != null && element.getType() == ModElementType.SPECIALENTITY)
            throw new IllegalArgumentException("item cannot use custom dispenser behavior because it is a generated boat/raft item; "
                    + "the generator registers the built-in boat dispenser behavior after item-extension behavior: "
                    + element.getName());
    }

    private static Procedure existingProcedure(MCreator mcreator, Workspace workspace, String raw, String field,
            Set<String> returnTypes, String providedDependencies) {
        String name = raw.trim();
        if (name.startsWith("CUSTOM:"))
            name = name.substring("CUSTOM:".length());
        ModElement procedureElement = workspace.getModElementByName(name);
        if (procedureElement == null)
            throw new IllegalArgumentException(field + " references missing procedure element: " + name);
        if (procedureElement.getType() != ModElementType.PROCEDURE)
            throw new IllegalArgumentException(field + " does not reference a procedure element: " + name);
        BridgeProcedureAutomation.ProcedureAnalysis analysis = BridgeProcedureAutomation.analyzeExistingProcedure(workspace,
                procedureElement);
        if (!returnTypes.contains(analysis.returnType()))
            throw new IllegalArgumentException(field + " must reference a procedure returning "
                    + String.join(" or ", returnTypes) + ", but " + name + " returns " + analysis.returnType());
        Set<Dependency> provided = new HashSet<>(List.of(Dependency.fromString(providedDependencies)));
        List<String> missing = new ArrayList<>();
        for (String dependencyDescription : analysis.dependencies()) {
            int separator = dependencyDescription.indexOf(':');
            Dependency dependency = separator >= 0
                    ? new Dependency(dependencyDescription.substring(0, separator), dependencyDescription.substring(separator + 1))
                    : new Dependency(dependencyDescription, "");
            if (!provided.contains(dependency))
                missing.add(dependency.name());
        }
        if (!missing.isEmpty())
            throw new IllegalArgumentException(field + " procedure requires unavailable item-extension dependencies: "
                    + String.join(", ", missing));
        validateProcedureGeneratedOutputs(mcreator, procedureElement, field);
        return new Procedure(name);
    }


    private static void validateProcedureGeneratedOutputs(MCreator mcreator, ModElement procedureElement, String field) {
        if (!(procedureElement.getGeneratableElement() instanceof net.mcreator.element.types.Procedure procedure))
            throw new IllegalArgumentException(field + " references a procedure without readable generatable data: "
                    + procedureElement.getName());
        List<GeneratorFile> files = BridgeElementCreation.dryRunGeneratedOutputs(mcreator, procedure,
                "item extension dependency procedure");
        if (files.isEmpty())
            throw new IllegalArgumentException(field + " references a procedure that emits no generated output in the active generator: "
                    + procedureElement.getName() + "; regenerate code before using it as a dependency");
        List<String> missingOutputs = new ArrayList<>();
        for (GeneratorFile file : files) {
            if (!file.getFile().isFile())
                missingOutputs.add(displayWorkspacePath(mcreator.getWorkspace(), file.getFile()));
        }
        if (!missingOutputs.isEmpty())
            throw new IllegalArgumentException(field + " references a procedure whose generated output is missing: "
                    + procedureElement.getName() + " (" + String.join(", ", missingOutputs)
                    + "); regenerate code before using it as a dependency");
    }

    private static void rejectSharedRegistrationCollisions(MCreator mcreator, Preflight preflight) {
        Workspace workspace = mcreator.getWorkspace();
        if (preflight.enableFuel() && !hasExistingFuelExtension(workspace)
                && initFile(workspace, "Fuels").isFile())
            throw new IllegalArgumentException("Shared generated fuel registration already exists without a workspace fuel item extension: "
                    + displayWorkspacePath(workspace, initFile(workspace, "Fuels")));
        if (preflight.compostLayerChance() > 0 && !hasExistingCompostExtension(workspace)
                && compostOutputExists(workspace))
            throw new IllegalArgumentException("Shared generated compost registration already exists without a workspace compostable item extension");
        if (preflight.hasDispenseBehavior() && !hasExistingDispenseBehavior(workspace)
                && initFile(workspace, "DispenseBehaviors").isFile())
            throw new IllegalArgumentException("Shared generated dispenser registration already exists without a workspace dispenser behavior: "
                    + displayWorkspacePath(workspace, initFile(workspace, "DispenseBehaviors")));
    }

    private static boolean hasExistingFuelExtension(Workspace workspace) {
        for (ModElement element : workspace.getModElementsByType(ModElementType.ITEMEXTENSION)) {
            if (element.getGeneratableElement() instanceof ItemExtension extension && extension.enableFuel)
                return true;
        }
        return false;
    }

    private static boolean hasExistingCompostExtension(Workspace workspace) {
        for (ModElement element : workspace.getModElementsByType(ModElementType.ITEMEXTENSION)) {
            if (element.getGeneratableElement() instanceof ItemExtension extension && extension.compostLayerChance > 0)
                return true;
        }
        return false;
    }

    private static boolean hasExistingDispenseBehavior(Workspace workspace) {
        for (ModElement element : workspace.getModElementsByType(ModElementType.ITEMEXTENSION)) {
            if (element.getGeneratableElement() instanceof ItemExtension extension && extension.hasDispenseBehavior)
                return true;
        }
        return !workspace.getModElementsByType(ModElementType.SPECIALENTITY).isEmpty();
    }

    private static boolean compostOutputExists(Workspace workspace) {
        if (usesModernComponents(workspace))
            return initFile(workspace, "Compostables").isFile();
        File resourceRoot = GeneratorUtils.getResourceRoot(workspace, workspace.getGeneratorConfiguration());
        return resourceRoot != null && new File(resourceRoot, "data/neoforge/data_maps/item/compostables.json").isFile();
    }

    private static void verifyGeneratedOutputs(List<GeneratorFile> previewFiles) throws IOException {
        for (GeneratorFile file : previewFiles) {
            File target = file.getFile();
            if (!target.isFile())
                throw new IllegalStateException("Item extension generated-output verification failed; missing: "
                        + target.getAbsolutePath());
            String actual = Files.readString(target.toPath());
            String expected = file.contents();
            if (!expected.equals(actual) && !jsonEqual(expected, actual))
                throw new IllegalStateException("Item extension generated-output verification failed; generated content differs from canonical generation preview: "
                        + target.getAbsolutePath());
        }
    }

    private static boolean jsonEqual(String expected, String actual) {
        try {
            return JsonParser.parseString(expected).equals(JsonParser.parseString(actual));
        } catch (Exception e) {
            return false;
        }
    }

    private static void verifySharedOutputs(MCreator mcreator, ModElement modElement, ItemExtension extension)
            throws IOException {
        Workspace workspace = mcreator.getWorkspace();
        String registryName = modElement.getRegistryName();
        if (extension.enableFuel) {
            String fuels = readInitFile(workspace, "Fuels");
            if (usesModernComponents(workspace)) {
                if (!fuels.contains("DataComponents.COOKING_FUEL") || !fuels.contains("fuel/" + registryName))
                    throw new IllegalStateException("Item extension generated-output verification failed; shared fuel registration does not reference the created provider");
                verifyFuelProvider(workspace, modElement, extension);
            } else if (!fuels.contains("FurnaceFuelBurnTimeEvent")) {
                throw new IllegalStateException("Item extension generated-output verification failed; missing legacy furnace fuel hook");
            }
        }
        if (extension.compostLayerChance > 0) {
            if (usesModernComponents(workspace)) {
                String compostables = readInitFile(workspace, "Compostables");
                if (!compostables.contains("DataComponents.COMPOSTABLE") || !compostables.contains("compostable/" + registryName))
                    throw new IllegalStateException("Item extension generated-output verification failed; shared compost registration does not reference the created provider");
                verifyCompostProvider(workspace, modElement, extension.compostLayerChance);
            } else {
                verifyLegacyCompostDataMap(workspace, extension);
            }
        }
        if (extension.hasDispenseBehavior) {
            String dispenser = readInitFile(workspace, "DispenseBehaviors");
            if (!dispenser.contains("DispenserBlock.registerBehavior"))
                throw new IllegalStateException("Item extension generated-output verification failed; missing dispenser behavior registration");
        }
    }

    private static void verifyFuelProvider(Workspace workspace, ModElement modElement, ItemExtension extension)
            throws IOException {
        File file = providerFile(workspace, "fuel", modElement.getRegistryName());
        JsonObject json = readJsonObject(file, "fuel provider");
        if (!json.has("left"))
            throw new IllegalStateException("Item extension generated-output verification failed; fuel provider lacks a burn-time expression");
        boolean proceduralProvider = Procedure.hasProcedure(extension.fuelPower, workspace)
                || Procedure.hasProcedure(extension.fuelSuccessCondition, workspace);
        if (proceduralProvider) {
            JsonElement left = json.get("left");
            if (!left.isJsonObject() || !left.getAsJsonObject().has("item_extension")
                    || !modElement.getRegistryName().equals(left.getAsJsonObject().get("item_extension").getAsString()))
                throw new IllegalStateException("Item extension generated-output verification failed; procedural fuel provider does not reference the created element");
        } else {
            double actual = json.get("left").getAsDouble();
            if (Math.abs(actual - extension.fuelPower.getFixedValue()) > 0.0001)
                throw new IllegalStateException("Item extension generated-output verification failed; fixed fuel burn time does not match the canonical definition");
        }
    }

    private static void verifyCompostProvider(Workspace workspace, ModElement modElement, double chance)
            throws IOException {
        File file = providerFile(workspace, "compostable", modElement.getRegistryName());
        String content = Files.readString(file.toPath()).trim();
        if (chance == 1.0) {
            if (!"1".equals(content))
                throw new IllegalStateException("Item extension generated-output verification failed; certain compost provider is not canonical literal 1");
            return;
        }
        JsonObject json = readJsonObject(file, "compost provider");
        if (!json.has("type") || !"minecraft:number_dispatcher".equals(json.get("type").getAsString()))
            throw new IllegalStateException("Item extension generated-output verification failed; compost provider is not a number dispatcher");
        int expectedWeight = (int) Math.round(chance * 10000);
        if (!content.contains("\"weight\": " + expectedWeight) && !content.contains("\"weight\":" + expectedWeight))
            throw new IllegalStateException("Item extension generated-output verification failed; compost provider chance does not match the canonical definition");
    }

    private static void verifyLegacyCompostDataMap(Workspace workspace, ItemExtension extension) throws IOException {
        File resourceRoot = GeneratorUtils.getResourceRoot(workspace, workspace.getGeneratorConfiguration());
        if (resourceRoot == null)
            throw new IllegalStateException("Item extension generated-output verification failed; the active generator has no resource root");
        File file = new File(resourceRoot, "data/neoforge/data_maps/item/compostables.json");
        JsonObject json = readJsonObject(file, "legacy compostables data map");
        if (!json.has("values") || !json.get("values").isJsonObject())
            throw new IllegalStateException("Item extension generated-output verification failed; legacy compostables data map lacks values");
        String itemId = generatedRegistryItemId(workspace, extension.item);
        JsonObject values = json.getAsJsonObject("values");
        if (!values.has(itemId) || !values.get(itemId).isJsonObject())
            throw new IllegalStateException("Item extension generated-output verification failed; legacy compostables data map does not contain "
                    + itemId);
        JsonElement chanceElement = values.getAsJsonObject(itemId).get("chance");
        if (chanceElement == null || !chanceElement.isJsonPrimitive() || !chanceElement.getAsJsonPrimitive().isNumber()
                || Math.abs(chanceElement.getAsDouble() - extension.compostLayerChance) > 0.0000001)
            throw new IllegalStateException("Item extension generated-output verification failed; legacy compost chance does not match the canonical definition");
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

    private static String runtimeItemId(Workspace workspace, MItemBlock item) {
        String unmapped = item.getUnmappedValue();
        if (unmapped.startsWith("Blocks.")) {
            String itemOverride = VANILLA_BLOCK_ITEM_RUNTIME_ID_OVERRIDES.get(unmapped.substring("Blocks.".length()));
            if (itemOverride != null)
                return "minecraft:" + itemOverride;
        }
        return generatedRegistryItemId(workspace, item);
    }

    private static File providerFile(Workspace workspace, String type, String registryName) {
        File resourceRoot = GeneratorUtils.getResourceRoot(workspace, workspace.getGeneratorConfiguration());
        if (resourceRoot == null)
            throw new IllegalStateException("Item extension generated-output verification failed; the active generator has no resource root");
        return new File(resourceRoot, "data/" + workspace.getWorkspaceSettings().getModID()
                + "/context_int_provider/" + type + "/" + registryName + ".json");
    }

    private static JsonObject readJsonObject(File file, String label) throws IOException {
        if (!file.isFile())
            throw new IllegalStateException("Item extension generated-output verification failed; missing " + label + ": "
                    + file.getAbsolutePath());
        try {
            return JsonParser.parseString(Files.readString(file.toPath())).getAsJsonObject();
        } catch (Exception e) {
            throw new IllegalStateException("Item extension generated-output verification failed; " + label + " is invalid JSON", e);
        }
    }

    private static String readInitFile(Workspace workspace, String suffix) throws IOException {
        File file = initFile(workspace, suffix);
        if (!file.isFile())
            throw new IllegalStateException("Item extension generated-output verification failed; missing shared registration file: "
                    + displayWorkspacePath(workspace, file));
        return Files.readString(file.toPath()).replaceAll("\\s+", " ");
    }

    private static File initFile(Workspace workspace, String suffix) {
        File sourceRoot = GeneratorUtils.getSourceRoot(workspace, workspace.getGeneratorConfiguration());
        if (sourceRoot == null)
            throw new IllegalStateException("The active generator has no source root");
        String packagePath = workspace.getWorkspaceSettings().getModElementsPackage().replace('.', File.separatorChar);
        return new File(sourceRoot, packagePath + File.separator + "init" + File.separator
                + workspace.getWorkspaceSettings().getJavaModName() + suffix + ".java");
    }

    private static boolean usesModernComponents(Workspace workspace) {
        return ModuleDescriptor.Version.parse(workspace.getGeneratorConfiguration().getGeneratorMinecraftVersion())
                .compareTo(ModuleDescriptor.Version.parse("26.3")) >= 0;
    }


    private static int validateInt(String field, @Nullable Integer value, int fallback, int min, int max) {
        int result = value == null ? fallback : value;
        if (result < min || result > max)
            throw new IllegalArgumentException(field + " must be between " + min + " and " + max);
        return result;
    }

    private static double validateDouble(String field, @Nullable Double value, double fallback, double min, double max) {
        double result = value == null ? fallback : value;
        if (Double.isNaN(result) || Double.isInfinite(result) || result < min || result > max)
            throw new IllegalArgumentException(field + " must be between " + min + " and " + max);
        return result;
    }

    private static List<String> workspaceRelativePaths(Workspace workspace, List<GeneratorFile> files) {
        List<String> paths = new ArrayList<>();
        for (GeneratorFile file : files)
            paths.add(displayWorkspacePath(workspace, file.getFile()));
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
