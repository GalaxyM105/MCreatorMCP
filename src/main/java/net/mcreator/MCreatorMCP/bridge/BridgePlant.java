package net.mcreator.MCreatorMCP.bridge;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import net.mcreator.element.BaseType;
import net.mcreator.element.ModElementType;
import net.mcreator.element.parts.AIPathNodeType;
import net.mcreator.element.parts.BiomeEntry;
import net.mcreator.element.parts.EffectEntry;
import net.mcreator.element.parts.GrowapableSpawnType;
import net.mcreator.element.parts.MItemBlock;
import net.mcreator.element.parts.MapColor;
import net.mcreator.element.parts.Sound;
import net.mcreator.element.parts.StepSound;
import net.mcreator.element.parts.TabEntry;
import net.mcreator.element.parts.TextureHolder;
import net.mcreator.element.parts.procedure.Procedure;
import net.mcreator.element.parts.procedure.StringListProcedure;
import net.mcreator.element.types.Plant;
import net.mcreator.generator.GeneratorFile;
import net.mcreator.generator.mapping.NameMapper;
import net.mcreator.minecraft.DataListEntry;
import net.mcreator.minecraft.DataListLoader;
import net.mcreator.minecraft.ElementUtil;
import net.mcreator.minecraft.MCItem;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.workspace.resources.TextureType;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.elements.ModElement;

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
import java.util.regex.Pattern;

final class BridgePlant {

    private static final Set<String> PLANT_TYPES = Set.of("normal", "double", "growapable");
    private static final Set<String> MODEL_SHAPES = Set.of("cross", "crop");
    private static final Set<String> TINT_TYPES = Set.of("No tint", "Grass", "Foliage", "Dry foliage",
            "Birch foliage", "Spruce foliage", "Default foliage", "Water", "Sky", "Fog", "Water fog");
    private static final Set<String> RARITIES = Set.of("COMMON", "UNCOMMON", "RARE", "EPIC");
    private static final Set<String> OFFSET_TYPES = Set.of("XZ", "XYZ", "NONE");
    private static final Set<String> GENERATION_TYPES = Set.of("Flower", "Grass");
    private static final Pattern RESOURCE_ID = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");

    private BridgePlant() {
    }

    static Map<String, Object> createPlant(MCreator mcreator, CreatePlantTool.Args input) throws Exception {
        if (input == null)
            throw new IllegalArgumentException("Input must not be null");
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.PLANT))
            throw new IllegalArgumentException("The active generator does not support plant elements");

        String elementName = BridgeElementCreation.prepareNewElement(mcreator, input.elementName, ModElementType.PLANT);
        Preflight preflight = preflight(mcreator, input);
        validateRegistrationCollisions(workspace, elementName, preflight.hasBlockItem(), preflight.generateFeature());

        ModElement modElement = new ModElement(workspace, elementName, ModElementType.PLANT);
        Plant plant = buildPlant(workspace, modElement, preflight);
        List<GeneratorFile> preview = previewGeneratedOutputs(mcreator, plant, "basic plant");
        validateExpectedOutputs(modElement, preview, plant);

        List<BridgeElementCreation.CreatedElement> createdElements = new ArrayList<>();
        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("displayName", plant.name);
        extra.put("texture", preflight.texture().getRawTextureName());
        extra.put("plantType", plant.plantType);
        extra.put("creativeTab", preflight.creativeTab().getUnmappedValue());
        extra.put("generateFeature", plant.generateFeature);
        extra.put("generatedOutputs", workspaceRelativePaths(workspace, preview));
        Map<String, Object> creationResult;
        try {
            creationResult = BridgeElementCreation.storeNewElement(mcreator, modElement, plant, extra, createdElements);
            verifyGeneratedOutputs(preview, "Basic plant", workspace.getWorkspaceSettings().getModID(), modElement.getRegistryName());
        } catch (Exception e) {
            int rolledBack = BridgeBossEncounter.rollbackCreatedElements(mcreator, createdElements, e);
            throw new IllegalStateException("Basic plant creation failed; rolled back " + rolledBack
                    + " created element(s): " + e.getMessage(), e);
        }

        String registryName = modElement.getRegistryName();
        String plantId = workspace.getWorkspaceSettings().getModID() + ":" + registryName;
        Map<String, Object> result = new LinkedHashMap<>();
        result.putAll(creationResult);
        result.put("atomicRollback", true);
        result.put("plantId", plantId);
        result.put("plantItemId", !plant.hasBlockItem ? null : plantId);
        result.put("featureId", !plant.generateFeature ? null : plantId);
        List<String> setBlockCommands = new ArrayList<>();
        if ("double".equals(plant.plantType)) {
            setBlockCommands.add("setblock ~ ~ ~ " + plantId + "[half=lower]");
            setBlockCommands.add("setblock ~ ~1 ~ " + plantId + "[half=upper]");
        } else {
            setBlockCommands.add("setblock ~ ~ ~ " + plantId);
        }
        result.put("setBlockCommands", setBlockCommands);
        result.put("setBlockCommand", setBlockCommands.size() == 1 ? setBlockCommands.getFirst() : null);
        result.put("giveCommand", !plant.hasBlockItem ? null : "give @p " + plantId);
        return result;
    }

    private record Preflight(String displayName, TextureHolder texture, @Nullable TextureHolder textureBottom,
            @Nullable TextureHolder itemTexture, TextureHolder particleTexture, String plantType, String modelShape,
            String tintType, boolean isItemTinted, String suspiciousStewEffect, int suspiciousStewDuration,
            int growapableMaxHeight, TabEntry creativeTab, List<String> specialInformation, String rarity,
            boolean hasBlockItem, int maxStackSize, boolean immuneToFire, double hardness, double resistance,
            int luminance, boolean unbreakable, boolean forceTicking, boolean emissiveRendering, boolean isSolid,
            boolean isWaterloggable, boolean isReplaceable, boolean ignitedByLava, int flammability,
            int fireSpreadSpeed, double jumpFactor, double speedFactor, String placementType,
            List<MItemBlock> canBePlacedOn, String soundOnStep, String mapColor, String aiPathNodeType,
            String offsetType, String customDrop, int dropAmount, int xpAmountMin, int xpAmountMax,
            boolean useLootTableForDrops, boolean generateFeature, List<BiomeEntry> restrictionBiomes,
            String generationType, int frequencyOnChunks, int patchSize, boolean generateAtAnyHeight) {
    }

    private static Preflight preflight(MCreator mcreator, CreatePlantTool.Args input) {
        Workspace workspace = mcreator.getWorkspace();
        if (input.texture == null || input.texture.isBlank())
            throw new IllegalArgumentException("texture is required and must name an existing workspace block texture without .png");
        TextureHolder texture = requiredTexture(workspace, input.texture, "texture");
        String plantType = validateChoiceCaseInsensitive("plantType", input.plantType, "normal", PLANT_TYPES);
        String modelShape = validateChoiceCaseInsensitive("modelShape", input.modelShape, "cross", MODEL_SHAPES);
        if ("double".equals(plantType)) {
            if ("crop".equals(modelShape))
                throw new IllegalArgumentException("modelShape=crop is not supported for double plants; double plants use the cross model");
        }
        TextureHolder textureBottom = null;
        if ("double".equals(plantType)) {
            textureBottom = input.textureBottom == null || input.textureBottom.isBlank() ? texture
                    : requiredTexture(workspace, input.textureBottom, "textureBottom");
        } else if (input.textureBottom != null && !input.textureBottom.isBlank()) {
            throw new IllegalArgumentException("textureBottom is ignored unless plantType=double");
        }
        TextureHolder itemTexture = input.itemTexture == null || input.itemTexture.isBlank() ? null
                : requiredTexture(workspace, input.itemTexture, "itemTexture", TextureType.ITEM);
        TextureHolder particleTexture = input.particleTexture == null || input.particleTexture.isBlank() ? texture
                : requiredTexture(workspace, input.particleTexture, "particleTexture");
        String tintType = validateChoiceCaseInsensitive("tintType", input.tintType, "No tint", TINT_TYPES);
        boolean isItemTinted = input.isItemTinted != null && input.isItemTinted;
        if (isItemTinted && "No tint".equals(tintType))
            throw new IllegalArgumentException("isItemTinted is ignored when tintType is No tint");
        if ("crop".equals(modelShape) && !"No tint".equals(tintType) && !isItemTinted)
            throw new IllegalArgumentException("tintType is ignored for crop-shaped plants unless isItemTinted=true because the built-in crop block model has no tintable faces");

        String suspiciousStewEffect = "SPEED";
        int suspiciousStewDuration = validateInt("suspiciousStewDuration", input.suspiciousStewDuration, 100, 0, 100000);
        if ("normal".equals(plantType)) {
            suspiciousStewEffect = potionEffect(workspace, input.suspiciousStewEffect);
        } else if (input.suspiciousStewEffect != null || input.suspiciousStewDuration != null) {
            throw new IllegalArgumentException("suspiciousStewEffect/suspiciousStewDuration are ignored unless plantType=normal");
        }
        int growapableMaxHeight = validateInt("growapableMaxHeight", input.growapableMaxHeight, 3, 1, 14);
        if (!"growapable".equals(plantType) && input.growapableMaxHeight != null)
            throw new IllegalArgumentException("growapableMaxHeight is ignored unless plantType=growapable");
        boolean forceTicking = input.forceTicking != null && input.forceTicking;
        if (forceTicking && "growapable".equals(plantType))
            throw new IllegalArgumentException("forceTicking is redundant for growapable plants because they already random-tick");

        boolean hasBlockItem = input.hasBlockItem == null || input.hasBlockItem;
        int maxStackSize = validateInt("maxStackSize", input.maxStackSize, 64, 1, 99);
        if (!hasBlockItem && (input.maxStackSize != null || input.itemTexture != null || input.creativeTab != null
                || input.specialInformation != null || input.rarity != null || input.immuneToFire != null || input.isItemTinted != null))
            throw new IllegalArgumentException("maxStackSize/itemTexture/creativeTab/specialInformation/rarity/immuneToFire/isItemTinted require hasBlockItem=true");

        int xpMin = validateInt("xpAmountMin", input.xpAmountMin, 0, 0, 1024);
        int xpMax = validateInt("xpAmountMax", input.xpAmountMax, 0, 0, 1024);
        if (xpMin > xpMax)
            throw new IllegalArgumentException("xpAmountMin must be less than or equal to xpAmountMax");
        boolean useLootTableForDrops = input.useLootTableForDrops != null && input.useLootTableForDrops;
        if (useLootTableForDrops && input.customDrop != null && !input.customDrop.isBlank())
            throw new IllegalArgumentException("customDrop cannot be supplied when useLootTableForDrops=true");
        if (useLootTableForDrops && input.dropAmount != null)
            throw new IllegalArgumentException("dropAmount cannot be supplied when useLootTableForDrops=true");
        String customDrop = validateCustomDropReference(workspace, input.customDrop);
        int dropAmount = validateInt("dropAmount", input.dropAmount, 1, 0, 200);
        if (dropAmount == 0 && !customDrop.isEmpty())
            throw new IllegalArgumentException("customDrop is ignored when dropAmount=0 because the plant has no default drop pool");

        boolean unbreakable = input.unbreakable != null && input.unbreakable;
        if (unbreakable && input.hardness != null && input.hardness != 0.0)
            throw new IllegalArgumentException("hardness must be omitted or zero when unbreakable=true");
        if (unbreakable && input.resistance != null && input.resistance != 0.0)
            throw new IllegalArgumentException("resistance must be omitted or zero when unbreakable=true");
        double hardness = validateDouble("hardness", input.hardness, 0.0, -1.0, 64000.0);
        double resistance = validateDouble("resistance", input.resistance, 0.0, 0.0, Integer.MAX_VALUE);

        String placementType = plantType(workspace, input.placementType);
        List<MItemBlock> canBePlacedOn = placedOnBlocks(workspace, input.canBePlacedOn);
        if (!canBePlacedOn.isEmpty() && input.placementType != null)
            throw new IllegalArgumentException("placementType is ignored when canBePlacedOn is supplied");

        boolean generateFeature = input.generateFeature != null && input.generateFeature;
        if (!generateFeature) {
            if (input.restrictionBiomes != null && !input.restrictionBiomes.isEmpty())
                throw new IllegalArgumentException("restrictionBiomes is ignored unless generateFeature=true");
            if (input.generationType != null || input.frequencyOnChunks != null || input.patchSize != null)
                throw new IllegalArgumentException("generationType/frequencyOnChunks/patchSize are ignored unless generateFeature=true");
            if (input.generateAtAnyHeight != null && input.generateAtAnyHeight)
                throw new IllegalArgumentException("generateAtAnyHeight is ignored unless generateFeature=true");
        } else if ("growapable".equals(plantType) && input.generationType != null) {
            throw new IllegalArgumentException("generationType is ignored for growapable plants because canonical generation always uses the growapable column placement profile");
        }

        String displayName = displayName(input.displayName, input.elementName);
        validateDisplayName(displayName);
        return new Preflight(displayName, texture, textureBottom, itemTexture, particleTexture, plantType, modelShape,
                tintType, isItemTinted, suspiciousStewEffect, suspiciousStewDuration, growapableMaxHeight,
                creativeTab(workspace, input.creativeTab), validateSpecialInformation(input.specialInformation),
                validateChoice("rarity", input.rarity, "COMMON", RARITIES), hasBlockItem, maxStackSize,
                input.immuneToFire != null && input.immuneToFire, hardness, resistance,
                validateInt("luminance", input.luminance, 0, 0, 15), unbreakable, forceTicking,
                input.emissiveRendering != null && input.emissiveRendering,
                input.isSolid != null && input.isSolid,
                input.isWaterloggable != null && input.isWaterloggable,
                input.isReplaceable != null && input.isReplaceable,
                input.ignitedByLava != null && input.ignitedByLava,
                validateInt("flammability", input.flammability, 100, 0, 1024),
                validateInt("fireSpreadSpeed", input.fireSpreadSpeed, 60, 0, 1024),
                validateDouble("jumpFactor", input.jumpFactor, 1.0, -1000.0, 1000.0),
                validateDouble("speedFactor", input.speedFactor, 1.0, -1000.0, 1000.0), placementType, canBePlacedOn,
                dataListKey(workspace, "stepsounds", input.soundOnStep, "PLANT", "soundOnStep"),
                dataListKey(workspace, "mapcolors", input.mapColor, "DEFAULT", "mapColor"),
                pathNodeType(workspace, input.aiPathNodeType),
                validateChoiceCaseInsensitive("offsetType", input.offsetType, "growapable".equals(plantType) ? "NONE" : "XZ", OFFSET_TYPES), customDrop,
                dropAmount, xpMin, xpMax, useLootTableForDrops,
                generateFeature,
                BridgeDimension.parseBiomes(workspace, input.restrictionBiomes, "restrictionBiomes", false),
                validateChoiceCaseInsensitive("generationType", input.generationType, "Flower", GENERATION_TYPES),
                validateInt("frequencyOnChunks", input.frequencyOnChunks, 5, 0, 40),
                validateInt("patchSize", input.patchSize, 64, 1, 1024),
                input.generateAtAnyHeight != null && input.generateAtAnyHeight);
    }

    private static Plant buildPlant(Workspace workspace, ModElement modElement, Preflight preflight) {
        Plant plant = new Plant(modElement);
        plant.texture = preflight.texture();
        plant.textureBottom = preflight.textureBottom();
        plant.itemTexture = preflight.itemTexture() == null ? new TextureHolder(workspace, "") : preflight.itemTexture();
        plant.particleTexture = preflight.particleTexture();
        plant.tintType = preflight.tintType();
        plant.isItemTinted = preflight.isItemTinted();
        plant.plantType = preflight.plantType();
        if ("normal".equals(plant.plantType)) {
            plant.suspiciousStewEffect = new EffectEntry(workspace, preflight.suspiciousStewEffect());
            plant.suspiciousStewDuration = preflight.suspiciousStewDuration();
        }
        plant.growapableMaxHeight = preflight.growapableMaxHeight();
        plant.growapableSpawnType = new GrowapableSpawnType(workspace, preflight.placementType());
        plant.customBoundingBox = false;
        plant.disableOffset = false;
        plant.boundingBoxes = new ArrayList<>();
        plant.name = preflight.displayName();
        plant.specialInformation = new StringListProcedure(null, preflight.specialInformation());
        plant.creativeTabs = new ArrayList<>(List.of(preflight.creativeTab()));
        plant.hardness = preflight.hardness();
        plant.resistance = preflight.resistance();
        plant.luminance = preflight.luminance();
        plant.unbreakable = preflight.unbreakable();
        plant.isSolid = preflight.isSolid();
        plant.isWaterloggable = preflight.isWaterloggable();
        plant.hasBlockItem = preflight.hasBlockItem();
        plant.maxStackSize = preflight.maxStackSize();
        plant.rarity = preflight.rarity();
        plant.immuneToFire = preflight.immuneToFire();
        plant.soundOnStep = new StepSound(workspace, preflight.soundOnStep());
        plant.isCustomSoundType = false;
        plant.breakSound = new Sound(workspace, "");
        plant.stepSound = new Sound(workspace, "");
        plant.placeSound = new Sound(workspace, "");
        plant.hitSound = new Sound(workspace, "");
        plant.fallSound = new Sound(workspace, "");
        plant.useLootTableForDrops = preflight.useLootTableForDrops();
        plant.customDrop = new MItemBlock(workspace, preflight.customDrop());
        plant.dropAmount = preflight.dropAmount();
        plant.xpAmountMin = preflight.xpAmountMin();
        plant.xpAmountMax = preflight.xpAmountMax();
        plant.forceTicking = preflight.forceTicking();
        plant.emissiveRendering = preflight.emissiveRendering();
        plant.hasTileEntity = false;
        plant.isReplaceable = preflight.isReplaceable();
        plant.colorOnMap = new MapColor(workspace, preflight.mapColor());
        plant.creativePickItem = new MItemBlock(workspace, "");
        plant.offsetType = preflight.offsetType();
        plant.aiPathNodeType = new AIPathNodeType(workspace, preflight.aiPathNodeType());
        plant.strippingResult = new MItemBlock(workspace, "");
        plant.ignitedByLava = preflight.ignitedByLava();
        plant.flammability = preflight.flammability();
        plant.fireSpreadSpeed = preflight.fireSpreadSpeed();
        plant.jumpFactor = preflight.jumpFactor();
        plant.speedFactor = preflight.speedFactor();
        plant.canBePlacedOn = new ArrayList<>(preflight.canBePlacedOn());
        plant.placingCondition = new Procedure(null);
        plant.isBonemealable = false;
        plant.isBonemealTargetCondition = new Procedure(null);
        plant.bonemealSuccessCondition = new Procedure(null);
        plant.onBonemealSuccess = new Procedure(null);
        plant.generateFeature = preflight.generateFeature();
        plant.restrictionBiomes = new ArrayList<>(preflight.restrictionBiomes());
        plant.generationType = preflight.generationType();
        plant.frequencyOnChunks = preflight.frequencyOnChunks();
        plant.patchSize = preflight.patchSize();
        plant.generateAtAnyHeight = preflight.generateAtAnyHeight();
        plant.onBlockAdded = new Procedure(null);
        plant.onNeighbourBlockChanges = new Procedure(null);
        plant.onTickUpdate = new Procedure(null);
        plant.onRandomUpdateEvent = new Procedure(null);
        plant.onDestroyedByPlayer = new Procedure(null);
        plant.onDestroyedByExplosion = new Procedure(null);
        plant.onStartToDestroy = new Procedure(null);
        plant.onEntityCollides = new Procedure(null);
        plant.onBlockPlacedBy = new Procedure(null);
        plant.onRightClicked = new Procedure(null);
        plant.onEntityWalksOn = new Procedure(null);
        plant.onHitByProjectile = new Procedure(null);
        plant.onEntityFallsOn = new Procedure(null);
        if ("double".equals(plant.plantType)) {
            plant.renderType = "No tint".equals(plant.tintType) ? 12 : 120;
            plant.customModelName = "Cross model";
        } else if ("crop".equals(preflight.modelShape())) {
            plant.renderType = 13;
            plant.customModelName = "Crop model";
        } else {
            plant.renderType = "No tint".equals(plant.tintType) ? 12 : 120;
            plant.customModelName = "Cross model";
        }
        return plant;
    }

    private static void validateRegistrationCollisions(Workspace workspace, String elementName, boolean hasBlockItem,
            boolean generateFeature) {
        String modid = workspace.getWorkspaceSettings().getModID();
        String targetId = modid + ":" + new ModElement(workspace, elementName, ModElementType.PLANT).getRegistryName();
        Set<String> targetBlockIds = Set.of(targetId);
        Set<String> targetItemIds = hasBlockItem ? Set.of(targetId) : Set.of();
        for (ModElement element : workspace.getModElements()) {
            if ("code".equals(element.getTypeString()) && targetId.equals(modid + ":" + element.getRegistryName()))
                throw new IllegalArgumentException("Plant registry id " + targetId
                        + " conflicts with custom Java element " + element.getName()
                        + "; custom Java may register item/block/feature registry entries opaquely");
            if (generateFeature && element.getBaseTypesProvided().contains(BaseType.CONFIGUREDFEATURE)
                    && targetId.equals(modid + ":" + element.getRegistryName()))
                throw new IllegalArgumentException("Plant world-generation feature id " + targetId
                        + " conflicts with existing configured-feature-providing element " + element.getName());
            for (MCItem mcItem : element.getMCItems()) {
                String type = mcItem.getType() == null ? "" : mcItem.getType().toLowerCase(Locale.ROOT);
                if (!type.contains("item") && !type.contains("block"))
                    continue;
                String itemId = runtimeItemIdentifier(workspace, mcItem.getName());
                if (itemId == null)
                    continue;
                boolean conflicts = switch (type) {
                case "block_without_item" -> targetBlockIds.contains(itemId);
                case "item" -> targetItemIds.contains(itemId);
                case "block" -> targetBlockIds.contains(itemId) || targetItemIds.contains(itemId);
                default -> targetBlockIds.contains(itemId) || targetItemIds.contains(itemId);
                };
                if (conflicts)
                    throw new IllegalArgumentException("Plant registry id " + itemId
                            + " conflicts with existing item/block-providing element " + element.getName());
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

    private static List<GeneratorFile> previewGeneratedOutputs(MCreator mcreator, Plant plant, String description) {
        List<GeneratorFile> files = BridgeElementCreation.dryRunGeneratedOutputs(mcreator, plant, description);
        if (files.isEmpty())
            throw new IllegalArgumentException("The active generator emits no output for " + description);
        BridgeElementCreation.rejectExistingGeneratedOutputs(mcreator.getWorkspace(), files, description);
        return files;
    }

    private static void validateExpectedOutputs(ModElement modElement, List<GeneratorFile> preview, Plant plant) {
        boolean javaOutput = false;
        boolean blockstateOutput = false;
        boolean blockModelOutput = false;
        boolean itemOutput = !plant.hasBlockItem;
        boolean lootOutput = plant.useLootTableForDrops;
        boolean featureOutput = !plant.generateFeature;
        boolean placedFeatureOutput = !plant.generateFeature;
        boolean biomeModifierOutput = !plant.generateFeature;
        for (GeneratorFile file : preview) {
            String path = file.getFile().getPath().replace(File.separatorChar, '/');
            String name = file.getFile().getName();
            if ((modElement.getName() + "Block.java").equals(name))
                javaOutput = true;
            if ((modElement.getRegistryName() + ".json").equals(name) && path.contains("blockstates"))
                blockstateOutput = true;
            if (name.endsWith(".json") && path.contains("models/block"))
                blockModelOutput = true;
            if (name.endsWith(".json") && (path.contains("models/item") || path.contains("/items/")))
                itemOutput = true;
            if (name.endsWith(".json") && path.contains("loot_table"))
                lootOutput = true;
            if (name.endsWith(".json") && (path.contains("worldgen/feature/") || path.contains("worldgen/configured_feature/")))
                featureOutput = true;
            if (name.endsWith(".json") && path.contains("worldgen/placed_feature/"))
                placedFeatureOutput = true;
            if (name.endsWith(".json") && path.contains("biome_modifier/"))
                biomeModifierOutput = true;
        }
        if (!javaOutput || !blockstateOutput || !blockModelOutput || !itemOutput || !lootOutput || !featureOutput
                || !placedFeatureOutput || !biomeModifierOutput)
            throw new IllegalArgumentException("The active generator does not emit expected plant Java, blockstate, model, item, loot, and complete world-generation outputs");
    }

    private static void verifyGeneratedOutputs(List<GeneratorFile> previewFiles, String description, String modid,
            String registryName) throws IOException {
        for (GeneratorFile file : previewFiles) {
            File target = file.getFile();
            if (!target.isFile())
                throw new IllegalStateException(description + " generated-output verification failed; missing: "
                        + target.getAbsolutePath());
            String actual = Files.readString(target.toPath());
            if (!generatedContentsEqual(file, actual, modid, registryName))
                throw new IllegalStateException(description + " generated-output verification failed; generated content differs from canonical generation preview: "
                        + target.getAbsolutePath() + jsonDifferenceDescription(file.contents().replace(modid + ":deleted_mod_element", modid + ":" + registryName), actual));
        }
    }

    private static boolean generatedContentsEqual(GeneratorFile file, String actual, String modid, String registryName) {
        String expected = file.contents().replace(modid + ":deleted_mod_element", modid + ":" + registryName);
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

    private static String jsonDifferenceDescription(String expected, String actual) {
        try {
            return "; first JSON difference: " + jsonDifference("$", normalizedJson(JsonParser.parseString(expected)),
                    normalizedJson(JsonParser.parseString(actual)));
        } catch (Exception e) {
            return "";
        }
    }

    private static String jsonDifference(String path, JsonElement expected, JsonElement actual) {
        if (expected == null || actual == null || expected.isJsonNull() != actual.isJsonNull())
            return path + " expected " + expected + " actual " + actual;
        if (expected.isJsonNull() && actual.isJsonNull())
            return "none";
        if (expected.isJsonObject() && actual.isJsonObject()) {
            java.util.Set<String> names = new java.util.TreeSet<>();
            for (Map.Entry<String, JsonElement> entry : expected.getAsJsonObject().entrySet())
                names.add(entry.getKey());
            for (Map.Entry<String, JsonElement> entry : actual.getAsJsonObject().entrySet())
                names.add(entry.getKey());
            for (String name : names) {
                JsonElement left = expected.getAsJsonObject().get(name);
                JsonElement right = actual.getAsJsonObject().get(name);
                if (left == null || right == null)
                    return path + "." + name + " expected " + left + " actual " + right;
                if (!left.equals(right))
                    return jsonDifference(path + "." + name, left, right);
            }
            return "none";
        }
        if (expected.isJsonArray() && actual.isJsonArray()) {
            if (expected.getAsJsonArray().size() != actual.getAsJsonArray().size())
                return path + " array size expected " + expected.getAsJsonArray().size() + " actual " + actual.getAsJsonArray().size();
            for (int i = 0; i < expected.getAsJsonArray().size(); i++) {
                if (!expected.getAsJsonArray().get(i).equals(actual.getAsJsonArray().get(i)))
                    return jsonDifference(path + "[" + i + "]", expected.getAsJsonArray().get(i), actual.getAsJsonArray().get(i));
            }
            return "none";
        }
        if (!expected.equals(actual))
            return path + " expected " + expected + " actual " + actual;
        return "type mismatch at " + path + " expected " + expected + " actual " + actual;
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

    private static TextureHolder requiredTexture(Workspace workspace, String input, String field) {
        return requiredTexture(workspace, input, field, TextureType.BLOCK);
    }

    private static TextureHolder requiredTexture(Workspace workspace, String input, String field, TextureType type) {
        String value = input.trim();
        if (value.endsWith(".png"))
            value = value.substring(0, value.length() - 4);
        if (value.isEmpty() || value.contains("/") || value.contains("\\") || value.contains(":"))
            throw new IllegalArgumentException(field + " must be a simple workspace texture name without .png: " + input);
        TextureHolder texture = new TextureHolder(workspace, value);
        try {
            if (!texture.toFile(type).isFile())
                throw new IllegalArgumentException(field + " texture does not exist in the workspace " + type.getID()
                        + " textures: " + input);
        } catch (IOException e) {
            throw new IllegalArgumentException(field + " texture could not be resolved: " + input, e);
        }
        return texture;
    }

    private static List<MItemBlock> placedOnBlocks(Workspace workspace, @Nullable List<String> input) {
        List<MItemBlock> result = new ArrayList<>();
        if (input == null)
            return result;
        Set<String> unique = new java.util.HashSet<>();
        for (int i = 0; i < input.size(); i++) {
            MItemBlock block = BridgeDimension.requiredBlock(workspace, input.get(i), null, "canBePlacedOn[" + i + "]");
            if (!unique.add(block.getUnmappedValue()))
                throw new IllegalArgumentException("canBePlacedOn contains duplicate block reference: " + block.getUnmappedValue());
            result.add(block);
        }
        return result;
    }

    private static String validateCustomDropReference(Workspace workspace, @Nullable String input) {
        if (input == null || input.isBlank())
            return "";
        String normalized = BridgeGuiCreation.normalizeItemBlockReference(workspace, input, "customDrop");
        if (normalized.isBlank() || normalized.equalsIgnoreCase("Blocks.AIR") || normalized.equalsIgnoreCase("Items.AIR")
                || normalized.equalsIgnoreCase("Blocks.VOID_AIR") || normalized.equalsIgnoreCase("Blocks.CAVE_AIR"))
            throw new IllegalArgumentException("customDrop must reference a concrete item or item-form block, not air; use dropAmount=0 for no drops");
        MItemBlock drop = new MItemBlock(workspace, normalized);
        if (drop.isTag())
            throw new IllegalArgumentException("customDrop must reference a concrete item or item-form block, not a tag");
        if (!normalized.startsWith("CUSTOM:")) {
            Map<String, DataListEntry> blocksitems = DataListLoader.loadDataMap("blocksitems");
            DataListEntry entry = blocksitems == null ? null : blocksitems.get(normalized);
            if (entry == null || !entry.isSupportedInWorkspace(workspace))
                throw new IllegalArgumentException("customDrop references an item/block unavailable in the active generator: "
                        + input + " (" + normalized + "); choose an item mapped by this generator");
        }
        return normalized;
    }

    private static TabEntry creativeTab(Workspace workspace, @Nullable String input) {
        String raw = input == null || input.isBlank() ? "DECORATIONS" : input.trim();
        for (DataListEntry entry : ElementUtil.loadAllTabs(workspace)) {
            if (entry.getName().equalsIgnoreCase(raw))
                return new TabEntry(workspace, entry.getName());
        }
        throw new IllegalArgumentException("creativeTab reference not found or unsupported in the active generator: " + raw);
    }

    private static String potionEffect(Workspace workspace, @Nullable String input) {
        String raw = input == null || input.isBlank() ? "SPEED" : input.trim();
        for (DataListEntry entry : ElementUtil.loadAllPotionEffects(workspace)) {
            if (entry.getName().equalsIgnoreCase(raw) && entry.isSupportedInWorkspace(workspace))
                return entry.getName();
        }
        throw new IllegalArgumentException("suspiciousStewEffect reference not found or unsupported in the active generator: " + raw);
    }

    private static String plantType(Workspace workspace, @Nullable String input) {
        String raw = input == null || input.isBlank() ? "Plains" : input.trim();
        for (DataListEntry entry : DataListLoader.loadDataList("planttypes")) {
            if (entry.getName().equalsIgnoreCase(raw) && entry.isSupportedInWorkspace(workspace))
                return entry.getName();
        }
        throw new IllegalArgumentException("placementType reference not found or unsupported in the active generator: " + raw);
    }

    private static String pathNodeType(Workspace workspace, @Nullable String input) {
        if (input == null || input.isBlank() || "DEFAULT".equalsIgnoreCase(input.trim()))
            return "DEFAULT";
        String raw = input.trim();
        for (DataListEntry entry : DataListLoader.loadDataList("pathnodetypes")) {
            if (entry.getName().equalsIgnoreCase(raw) && entry.isSupportedInWorkspace(workspace))
                return entry.getName();
        }
        throw new IllegalArgumentException("aiPathNodeType reference not found or unsupported in the active generator: " + input);
    }

    private static String dataListKey(Workspace workspace, String list, @Nullable String input, String defaultValue, String field) {
        if (input == null || input.isBlank())
            return defaultValue;
        String raw = input.trim();
        for (DataListEntry entry : DataListLoader.loadDataList(list)) {
            if (entry.getName().equalsIgnoreCase(raw) && entry.isSupportedInWorkspace(workspace))
                return entry.getName();
        }
        throw new IllegalArgumentException(field + " reference not found or unsupported in the active generator: " + input);
    }

    private static String displayName(@Nullable String input, @Nullable String elementName) {
        if (input != null && !input.isBlank())
            return input.trim();
        String base = elementName == null ? "Plant" : elementName.trim();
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
