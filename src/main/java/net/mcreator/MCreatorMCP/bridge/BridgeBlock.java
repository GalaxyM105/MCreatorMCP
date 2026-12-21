package net.mcreator.MCreatorMCP.bridge;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import net.mcreator.element.ModElementType;
import net.mcreator.element.parts.AIPathNodeType;
import net.mcreator.element.parts.MItemBlock;
import net.mcreator.element.parts.MapColor;
import net.mcreator.element.parts.NoteBlockInstrument;
import net.mcreator.element.parts.Sound;
import net.mcreator.element.parts.StepSound;
import net.mcreator.element.parts.TabEntry;
import net.mcreator.element.parts.TextureHolder;
import net.mcreator.element.parts.procedure.NumberProcedure;
import net.mcreator.element.parts.procedure.Procedure;
import net.mcreator.element.parts.procedure.StringListProcedure;
import net.mcreator.element.types.Block;
import net.mcreator.element.types.interfaces.IBlockWithBoundingBox;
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

final class BridgeBlock {

    private static final Set<String> RARITIES = Set.of("COMMON", "UNCOMMON", "RARE", "EPIC");
    private static final Set<String> BLOCK_BASES = Set.of("Stairs", "Slab", "Fence", "Wall", "Pane");
    private static final Set<String> DESTROY_TOOLS = Set.of("Not specified", "pickaxe", "axe", "shovel", "hoe");
    private static final Set<String> TOOL_TIERS = Set.of("NONE", "STONE", "IRON", "DIAMOND");
    private static final Set<String> TRANSPARENCY_TYPES = Set.of("SOLID", "CUTOUT", "CUTOUT_MIPPED", "TRANSLUCENT");
    private static final Set<String> PUSH_REACTIONS = Set.of("NORMAL", "DESTROY", "BLOCK", "PUSH_ONLY", "IGNORE");
    private static final Pattern RESOURCE_ID = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");

    private BridgeBlock() {
    }

    static Map<String, Object> createBlock(MCreator mcreator, CreateBlockTool.Args input) throws Exception {
        if (input == null)
            throw new IllegalArgumentException("Input must not be null");
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.BLOCK))
            throw new IllegalArgumentException("The active generator does not support block elements");

        String elementName = BridgeElementCreation.prepareNewElement(mcreator, input.elementName, ModElementType.BLOCK);
        Preflight preflight = preflight(mcreator, input);
        validateRegistrationCollisions(workspace, elementName, preflight.hasBlockItem());

        ModElement modElement = new ModElement(workspace, elementName, ModElementType.BLOCK);
        Block block = buildBlock(workspace, modElement, preflight);
        List<GeneratorFile> preview = previewGeneratedOutputs(mcreator, block, "basic block");
        validateExpectedOutputs(modElement, preview);

        List<BridgeElementCreation.CreatedElement> createdElements = new ArrayList<>();
        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("displayName", block.name);
        extra.put("texture", preflight.texture().getRawTextureName());
        extra.put("blockBase", preflight.blockBase() == null ? "normal" : preflight.blockBase());
        extra.put("creativeTab", preflight.creativeTab().getUnmappedValue());
        extra.put("generatedOutputs", workspaceRelativePaths(workspace, preview));
        Map<String, Object> creationResult;
        try {
            creationResult = BridgeElementCreation.storeNewElement(mcreator, modElement, block, extra, createdElements);
            verifyGeneratedOutputs(preview, "Basic block", workspace.getWorkspaceSettings().getModID(), modElement.getRegistryName());
        } catch (Exception e) {
            int rolledBack = BridgeBossEncounter.rollbackCreatedElements(mcreator, createdElements, e);
            throw new IllegalStateException("Basic block creation failed; rolled back " + rolledBack
                    + " created element(s): " + e.getMessage(), e);
        }

        String registryName = modElement.getRegistryName();
        String blockId = workspace.getWorkspaceSettings().getModID() + ":" + registryName;
        Map<String, Object> result = new LinkedHashMap<>();
        result.putAll(creationResult);
        result.put("atomicRollback", true);
        result.put("blockId", blockId);
        result.put("blockItemId", !block.hasBlockItem ? null : blockId);
        result.put("setBlockCommand", "setblock ~ ~ ~ " + blockId);
        result.put("giveCommand", !block.hasBlockItem ? null : "give @p " + blockId);
        return result;
    }

    private record Preflight(String displayName, TextureHolder texture, TextureHolder textureTop,
            TextureHolder textureLeft, TextureHolder textureFront, TextureHolder textureRight,
            TextureHolder textureBack, TextureHolder particleTexture, @Nullable TextureHolder itemTexture,
            @Nullable String blockBase, TabEntry creativeTab, List<String> specialInformation, String rarity,
            double hardness, double resistance, boolean hasGravity, boolean isWaterloggable, boolean hasBlockItem,
            int maxStackSize, boolean immuneToFire, String destroyTool, String vanillaToolTier,
            boolean requiresCorrectTool, String customDrop, int dropAmount, int xpAmountMin, int xpAmountMax,
            boolean useLootTableForDrops, int luminance, int lightOpacity, boolean hasTransparency,
            String transparencyType, boolean connectedSides, boolean emissiveRendering, boolean displayFluidOverlay,
            boolean unbreakable, boolean isReplaceable, boolean isLadder, boolean isNotColidable,
            String soundOnStep, String mapColor, String noteBlockInstrument, double slipperiness,
            double speedFactor, double jumpFactor, String reactionToPushing, boolean ignitedByLava,
            int flammability, int fireSpreadSpeed, int tickRate, boolean tickRandomly, double enchantPowerBonus,
            boolean plantsGrowOn, boolean canRedstoneConnect) {
    }

    private static Preflight preflight(MCreator mcreator, CreateBlockTool.Args input) {
        Workspace workspace = mcreator.getWorkspace();
        if (input.texture == null || input.texture.isBlank())
            throw new IllegalArgumentException("texture is required and must name an existing workspace block texture without .png");
        TextureHolder texture = requiredTexture(workspace, input.texture, "texture");
        TextureHolder textureTop = optionalTexture(workspace, input.textureTop, "textureTop", texture);
        TextureHolder textureLeft = optionalTexture(workspace, input.textureLeft, "textureLeft", texture);
        TextureHolder textureFront = optionalTexture(workspace, input.textureFront, "textureFront", texture);
        TextureHolder textureRight = optionalTexture(workspace, input.textureRight, "textureRight", texture);
        TextureHolder textureBack = optionalTexture(workspace, input.textureBack, "textureBack", texture);
        TextureHolder particleTexture = optionalTexture(workspace, input.particleTexture, "particleTexture", texture);
        TextureHolder itemTexture = input.itemTexture == null || input.itemTexture.isBlank() ? null
                : requiredTexture(workspace, input.itemTexture, "itemTexture", TextureType.ITEM);

        int xpMin = validateInt("xpAmountMin", input.xpAmountMin, 0, 0, 1024);
        int xpMax = validateInt("xpAmountMax", input.xpAmountMax, 0, 0, 1024);
        if (xpMin > xpMax)
            throw new IllegalArgumentException("xpAmountMin must be less than or equal to xpAmountMax");
        boolean hasBlockItem = input.hasBlockItem == null || input.hasBlockItem;
        int maxStackSize = validateInt("maxStackSize", input.maxStackSize, 64, 1, 99);
        if (!hasBlockItem && (input.maxStackSize != null || input.itemTexture != null || input.creativeTab != null
                || input.specialInformation != null || input.rarity != null || input.immuneToFire != null))
            throw new IllegalArgumentException("maxStackSize/itemTexture/creativeTab/specialInformation/rarity/immuneToFire require hasBlockItem=true");
        String blockBase = validateChoice("blockBase", input.blockBase, null, BLOCK_BASES);
        boolean shapedBase = blockBase != null;
        if (shapedBase && input.hasGravity != null && input.hasGravity)
            throw new IllegalArgumentException("hasGravity is not supported for shaped block bases");
        if (shapedBase && input.isWaterloggable != null && input.isWaterloggable)
            throw new IllegalArgumentException("isWaterloggable is not supported for shaped block bases");
        if (shapedBase && input.connectedSides != null && input.connectedSides)
            throw new IllegalArgumentException("connectedSides is only supported for normal full-cube blocks");
        if (shapedBase)
            rejectShapedBaseIgnoredFaceTextures(blockBase, input);
        boolean useLootTableForDrops = input.useLootTableForDrops != null && input.useLootTableForDrops;
        if (useLootTableForDrops && input.customDrop != null && !input.customDrop.isBlank())
            throw new IllegalArgumentException("customDrop cannot be supplied when useLootTableForDrops=true");
        if (useLootTableForDrops && input.dropAmount != null)
            throw new IllegalArgumentException("dropAmount cannot be supplied when useLootTableForDrops=true");
        boolean unbreakable = input.unbreakable != null && input.unbreakable;
        if (unbreakable && input.hardness != null && input.hardness != 0.0)
            throw new IllegalArgumentException("hardness must be omitted or zero when unbreakable=true");
        if (unbreakable && input.resistance != null && input.resistance != 0.0)
            throw new IllegalArgumentException("resistance must be omitted or zero when unbreakable=true");
        double hardness = validateDouble("hardness", input.hardness, unbreakable ? 0.0 : 1.0, -1.0, 64000.0);
        double resistance = validateDouble("resistance", input.resistance, unbreakable ? 0.0 : 10.0, 0.0, Integer.MAX_VALUE);
        boolean hasTransparency = input.hasTransparency != null ? input.hasTransparency
                : "Fence".equals(blockBase) || "Wall".equals(blockBase);
        int lightOpacity = validateInt("lightOpacity", input.lightOpacity, hasTransparency ? 0 : 15, 0, 15);
        String transparencyType = validateChoiceCaseInsensitive("transparencyType", input.transparencyType,
                "Pane".equals(blockBase) ? "CUTOUT_MIPPED" : "SOLID", TRANSPARENCY_TYPES);
        String customDrop = validateCustomDropReference(workspace, input.customDrop);

        String displayName = displayName(input.displayName, input.elementName);
        validateDisplayName(displayName);
        return new Preflight(
                displayName, texture, textureTop, textureLeft, textureFront,
                textureRight, textureBack, particleTexture, itemTexture,
                blockBase,
                creativeTab(workspace, input.creativeTab), validateSpecialInformation(input.specialInformation),
                validateChoice("rarity", input.rarity, "COMMON", RARITIES),
                hardness,
                resistance,
                input.hasGravity != null && input.hasGravity,
                input.isWaterloggable != null && input.isWaterloggable,
                hasBlockItem, maxStackSize,
                input.immuneToFire != null && input.immuneToFire,
                validateChoiceCaseInsensitive("destroyTool", input.destroyTool, "Not specified", DESTROY_TOOLS),
                validateChoiceCaseInsensitive("vanillaToolTier", input.vanillaToolTier, "NONE", TOOL_TIERS),
                input.requiresCorrectTool != null && input.requiresCorrectTool,
                customDrop,
                validateInt("dropAmount", input.dropAmount, 1, 0, 99), xpMin, xpMax,
                useLootTableForDrops,
                validateInt("luminance", input.luminance, 0, 0, 15),
                lightOpacity,
                hasTransparency,
                transparencyType,
                input.connectedSides != null && input.connectedSides,
                input.emissiveRendering != null && input.emissiveRendering,
                input.displayFluidOverlay != null && input.displayFluidOverlay,
                unbreakable,
                input.isReplaceable != null && input.isReplaceable,
                input.isLadder != null && input.isLadder,
                input.isNotColidable != null && input.isNotColidable,
                dataListKey("stepsounds", input.soundOnStep, "STONE", "soundOnStep"),
                dataListKey("mapcolors", input.mapColor, "DEFAULT", "mapColor"),
                dataListKey("noteblockinstruments", input.noteBlockInstrument, "harp", "noteBlockInstrument"),
                validateDouble("slipperiness", input.slipperiness, 0.6, 0.01, 5.0),
                validateDouble("speedFactor", input.speedFactor, 1.0, -1000.0, 1000.0),
                validateDouble("jumpFactor", input.jumpFactor, 1.0, -1000.0, 1000.0),
                validateChoiceCaseInsensitive("reactionToPushing", input.reactionToPushing, "NORMAL", PUSH_REACTIONS),
                input.ignitedByLava != null && input.ignitedByLava,
                validateInt("flammability", input.flammability, 0, 0, 1024),
                validateInt("fireSpreadSpeed", input.fireSpreadSpeed, 0, 0, 1024),
                validateInt("tickRate", input.tickRate, 0, 0, 9999999),
                input.tickRandomly != null && input.tickRandomly,
                validateDouble("enchantPowerBonus", input.enchantPowerBonus, 0.0, 0.0, 1024.0),
                input.plantsGrowOn != null && input.plantsGrowOn,
                input.canRedstoneConnect != null && input.canRedstoneConnect);
    }

    private static Block buildBlock(Workspace workspace, ModElement modElement, Preflight preflight) {
        Block block = new Block(modElement);
        block.texture = preflight.texture();
        block.textureTop = preflight.textureTop();
        block.textureLeft = preflight.textureLeft();
        block.textureFront = preflight.textureFront();
        block.textureRight = preflight.textureRight();
        block.textureBack = preflight.textureBack();
        block.renderType = 10;
        block.customModelName = "Normal";
        block.rotationMode = 0;
        block.enablePitch = false;
        block.emissiveRendering = preflight.emissiveRendering();
        block.displayFluidOverlay = preflight.displayFluidOverlay();
        block.multipartModel = false;
        block.states = new ArrayList<>();
        block.animations = new ArrayList<>();
        block.itemTexture = preflight.itemTexture() == null ? new TextureHolder(workspace, "")
                : preflight.itemTexture();
        block.particleTexture = preflight.particleTexture();
        block.blockBase = preflight.blockBase();
        block.blockSetType = "OAK";
        block.leavesParticleChance = 0.0;
        block.tintType = "No tint";
        block.isItemTinted = false;
        block.hasTransparency = preflight.hasTransparency();
        block.connectedSides = preflight.connectedSides();
        block.transparencyType = preflight.transparencyType();
        block.disableOffset = false;
        IBlockWithBoundingBox.BoxEntry box = new IBlockWithBoundingBox.BoxEntry();
        box.mx = 0;
        box.my = 0;
        box.mz = 0;
        box.Mx = 16;
        box.My = 16;
        box.Mz = 16;
        block.boundingBoxes = new ArrayList<>(List.of(box));
        block.customProperties = new ArrayList<>();
        block.name = preflight.displayName();
        block.specialInformation = new StringListProcedure(null, preflight.specialInformation());
        block.hardness = preflight.hardness();
        block.resistance = preflight.resistance();
        block.hasGravity = preflight.hasGravity();
        block.isWaterloggable = preflight.isWaterloggable();
        block.hasBlockItem = preflight.hasBlockItem();
        block.maxStackSize = preflight.maxStackSize();
        block.rarity = preflight.rarity();
        block.immuneToFire = preflight.immuneToFire();
        block.creativeTabs = new ArrayList<>(List.of(preflight.creativeTab()));
        block.destroyTool = preflight.destroyTool();
        block.customDrop = new MItemBlock(workspace, preflight.customDrop());
        block.dropAmount = preflight.dropAmount();
        block.xpAmountMin = preflight.xpAmountMin();
        block.xpAmountMax = preflight.xpAmountMax();
        block.useLootTableForDrops = preflight.useLootTableForDrops();
        block.requiresCorrectTool = preflight.requiresCorrectTool();
        block.enchantPowerBonus = preflight.enchantPowerBonus();
        block.plantsGrowOn = preflight.plantsGrowOn();
        block.canRedstoneConnect = preflight.canRedstoneConnect();
        block.hasCustomOpacity = true;
        block.lightOpacity = preflight.lightOpacity();
        block.tickRate = preflight.tickRate();
        block.tickRandomly = preflight.tickRandomly();
        block.isReplaceable = preflight.isReplaceable();
        block.canProvidePower = false;
        block.forceRedstoneConductor = false;
        block.emittedRedstonePower = new NumberProcedure(null, 0.0);
        block.colorOnMap = new MapColor(workspace, preflight.mapColor());
        block.noteBlockInstrument = new NoteBlockInstrument(workspace, preflight.noteBlockInstrument());
        block.creativePickItem = new MItemBlock(workspace, "");
        block.offsetType = "NONE";
        block.aiPathNodeType = new AIPathNodeType(workspace, "DEFAULT");
        block.strippingResult = new MItemBlock(workspace, "");
        block.ignitedByLava = preflight.ignitedByLava();
        block.flammability = preflight.flammability();
        block.fireSpreadSpeed = preflight.fireSpreadSpeed();
        block.isLadder = preflight.isLadder();
        block.slipperiness = preflight.slipperiness();
        block.speedFactor = preflight.speedFactor();
        block.jumpFactor = preflight.jumpFactor();
        block.reactionToPushing = preflight.reactionToPushing();
        block.isNotColidable = preflight.isNotColidable();
        block.soundOnStep = new StepSound(workspace, preflight.soundOnStep());
        block.isCustomSoundType = false;
        block.breakSound = new Sound(workspace, "");
        block.fallSound = new Sound(workspace, "");
        block.hitSound = new Sound(workspace, "");
        block.placeSound = new Sound(workspace, "");
        block.stepSound = new Sound(workspace, "");
        block.luminance = new NumberProcedure(null, preflight.luminance());
        block.unbreakable = preflight.unbreakable();
        block.vanillaToolTier = preflight.vanillaToolTier();
        block.additionalHarvestCondition = new Procedure(null);
        block.placingCondition = new Procedure(null);
        block.isBonemealable = false;
        block.isBonemealTargetCondition = new Procedure(null);
        block.bonemealSuccessCondition = new Procedure(null);
        block.onBonemealSuccess = new Procedure(null);
        block.sensitiveToVibration = false;
        block.vibrationalEvents = new ArrayList<>();
        block.vibrationSensitivityRadius = new NumberProcedure(null, 0.0);
        block.canReceiveVibrationCondition = new Procedure(null);
        block.onReceivedVibration = new Procedure(null);
        block.hasInventory = false;
        block.guiBoundTo = "";
        block.openGUIOnRightClick = false;
        block.inventorySize = 9;
        block.inventoryStackSize = 99;
        block.inventoryDropWhenDestroyed = false;
        block.inventoryComparatorPower = false;
        block.inventoryOutSlotIDs = new ArrayList<>();
        block.inventoryInSlotIDs = new ArrayList<>();
        block.inventoryAutomationTakeCondition = new Procedure(null);
        block.inventoryAutomationPlaceCondition = new Procedure(null);
        block.hasEnergyStorage = false;
        block.energyInitial = 0;
        block.energyCapacity = 400000;
        block.energyMaxReceive = 200;
        block.energyMaxExtract = 200;
        block.isFluidTank = false;
        block.fluidCapacity = 8000;
        block.fluidRestrictions = new ArrayList<>();
        block.onRightClicked = new Procedure(null);
        block.onBlockAdded = new Procedure(null);
        block.onNeighbourBlockChanges = new Procedure(null);
        block.onTickUpdate = new Procedure(null);
        block.onRandomUpdateEvent = new Procedure(null);
        block.onDestroyedByPlayer = new Procedure(null);
        block.onDestroyedByExplosion = new Procedure(null);
        block.onStartToDestroy = new Procedure(null);
        block.onEntityCollides = new Procedure(null);
        block.onEntityWalksOn = new Procedure(null);
        block.onBlockPlayedBy = new Procedure(null);
        block.onRedstoneOn = new Procedure(null);
        block.onRedstoneOff = new Procedure(null);
        block.onHitByProjectile = new Procedure(null);
        block.onEntityFallsOn = new Procedure(null);
        block.generateFeature = false;
        block.restrictionBiomes = new ArrayList<>();
        block.blocksToReplace = new ArrayList<>();
        block.generationShape = "UNIFORM";
        block.frequencyPerChunks = 10;
        block.frequencyOnChunk = 16;
        block.minGenerateHeight = 0;
        block.maxGenerateHeight = 64;
        return block;
    }

    private static void validateRegistrationCollisions(Workspace workspace, String elementName, boolean hasBlockItem) {
        String modid = workspace.getWorkspaceSettings().getModID();
        String targetId = modid + ":" + new ModElement(workspace, elementName, ModElementType.BLOCK).getRegistryName();
        Set<String> targetBlockIds = Set.of(targetId);
        Set<String> targetItemIds = hasBlockItem ? Set.of(targetId) : Set.of();
        for (ModElement element : workspace.getModElements()) {
            if ("code".equals(element.getTypeString()) && targetId.equals(modid + ":" + element.getRegistryName()))
                throw new IllegalArgumentException("Block registry id " + targetId
                        + " conflicts with custom Java element " + element.getName()
                        + "; custom Java may register item/block registry entries opaquely");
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
                    throw new IllegalArgumentException("Block registry id " + itemId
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

    private static List<GeneratorFile> previewGeneratedOutputs(MCreator mcreator, Block block, String description) {
        List<GeneratorFile> files = BridgeElementCreation.dryRunGeneratedOutputs(mcreator, block, description);
        if (files.isEmpty())
            throw new IllegalArgumentException("The active generator emits no output for " + description);
        BridgeElementCreation.rejectExistingGeneratedOutputs(mcreator.getWorkspace(), files, description);
        return files;
    }

    private static void validateExpectedOutputs(ModElement modElement, List<GeneratorFile> preview) {
        boolean javaOutput = false;
        boolean blockstateOutput = false;
        boolean blockModelOutput = false;
        for (GeneratorFile file : preview) {
            String path = file.getFile().getPath().replace(File.separatorChar, '/');
            if ((modElement.getName() + "Block.java").equals(file.getFile().getName()))
                javaOutput = true;
            if ((modElement.getRegistryName() + ".json").equals(file.getFile().getName()) && path.contains("blockstates"))
                blockstateOutput = true;
            if (file.getFile().getName().endsWith(".json") && path.contains("models/block"))
                blockModelOutput = true;
        }
        if (!javaOutput || !blockstateOutput || !blockModelOutput)
            throw new IllegalArgumentException("The active generator does not emit expected block Java, blockstate, and block-model outputs");
    }

    private static void verifyGeneratedOutputs(List<GeneratorFile> previewFiles, String description, String modid, String registryName) throws IOException {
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

    private static TextureHolder optionalTexture(Workspace workspace, @Nullable String input, String field,
            TextureHolder fallback) {
        return input == null || input.isBlank() ? fallback : requiredTexture(workspace, input, field);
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

    private static void rejectShapedBaseIgnoredFaceTextures(String blockBase, CreateBlockTool.Args input) {
        if (supplied(input.textureLeft) || supplied(input.textureRight) || supplied(input.textureBack))
            throw new IllegalArgumentException("textureLeft/textureRight/textureBack are not supported for shaped block bases; "
                    + "Stairs/Slab use textureFront as the shared side texture, while Fence/Wall/Pane do not use distinct side-face textures");
        if (("Fence".equals(blockBase) || "Wall".equals(blockBase)) && (supplied(input.textureTop) || supplied(input.textureFront)))
            throw new IllegalArgumentException("textureTop/textureFront are not supported for Fence/Wall block bases; those models use only texture plus particleTexture");
        if ("Pane".equals(blockBase) && supplied(input.textureFront))
            throw new IllegalArgumentException("textureFront is not supported for Pane block bases; use texture for the pane and textureTop for the edge");
    }

    private static boolean supplied(@Nullable String input) {
        return input != null && !input.isBlank();
    }

    private static String validateCustomDropReference(Workspace workspace, @Nullable String input) {
        if (input == null || input.isBlank())
            return "";
        String raw = input.trim();
        String path = raw.substring(raw.indexOf(':') + 1);
        if ("air".equalsIgnoreCase(path) || "void_air".equalsIgnoreCase(path) || "cave_air".equalsIgnoreCase(path)
                || raw.equalsIgnoreCase("Blocks.AIR") || raw.equalsIgnoreCase("Blocks.VOID_AIR")
                || raw.equalsIgnoreCase("Blocks.CAVE_AIR"))
            throw new IllegalArgumentException("customDrop must reference a concrete item or item-form block, not air; use dropAmount=0 for no drops");
        String normalized = BridgeGuiCreation.normalizeItemBlockReference(workspace, input, "customDrop");
        if (normalized.isBlank())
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
        String raw = input == null || input.isBlank() ? "BUILDING_BLOCKS" : input.trim();
        for (DataListEntry entry : ElementUtil.loadAllTabs(workspace)) {
            if (entry.getName().equalsIgnoreCase(raw))
                return new TabEntry(workspace, entry.getName());
        }
        throw new IllegalArgumentException("creativeTab reference not found or unsupported in the active generator: " + raw);
    }

    private static String dataListKey(String list, @Nullable String input, String defaultValue, String field) {
        if (input == null || input.isBlank())
            return defaultValue;
        String raw = input.trim();
        for (DataListEntry entry : DataListLoader.loadDataList(list)) {
            if (entry.getName().equalsIgnoreCase(raw))
                return entry.getName();
        }
        throw new IllegalArgumentException(field + " reference not found or unsupported in the active generator: " + input);
    }

    private static String displayName(@Nullable String input, @Nullable String elementName) {
        if (input != null && !input.isBlank())
            return input.trim();
        String base = elementName == null ? "Block" : elementName.trim();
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
