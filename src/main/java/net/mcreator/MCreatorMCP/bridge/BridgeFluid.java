package net.mcreator.MCreatorMCP.bridge;

import com.google.gson.JsonParser;
import net.mcreator.blockly.data.Dependency;
import net.mcreator.element.ModElementType;
import net.mcreator.element.parts.MapColor;
import net.mcreator.element.parts.ParticleEntry;
import net.mcreator.element.parts.Sound;
import net.mcreator.element.parts.TabEntry;
import net.mcreator.element.parts.TextureHolder;
import net.mcreator.element.parts.procedure.NumberProcedure;
import net.mcreator.element.parts.procedure.Procedure;
import net.mcreator.element.parts.procedure.StringListProcedure;
import net.mcreator.element.types.Fluid;
import net.mcreator.generator.GeneratorFile;
import net.mcreator.generator.mapping.NameMapper;
import net.mcreator.minecraft.DataListEntry;
import net.mcreator.minecraft.DataListLoader;
import net.mcreator.minecraft.ElementUtil;
import net.mcreator.minecraft.MCItem;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.workspace.resources.TextureType;
import net.mcreator.util.StringUtils;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.elements.ModElement;

import javax.annotation.Nullable;
import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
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
 * Atomic canonical custom-fluid creation exposed through MCreator's built-in MCP.
 */
final class BridgeFluid {

    private static final Pattern HEX_COLOR = Pattern.compile("#?[0-9a-fA-F]{6}");
    private static final Pattern RESOURCE_ID = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");
    private static final Set<String> FLUID_TYPES = Set.of("WATER", "LAVA");
    private static final Set<String> RARITIES = Set.of("COMMON", "UNCOMMON", "RARE", "EPIC");
    private static final Map<String, String> TINT_TYPES = Map.ofEntries(
            Map.entry("no tint", "No tint"), Map.entry("grass", "Grass"), Map.entry("foliage", "Foliage"),
            Map.entry("dry foliage", "Dry foliage"), Map.entry("birch foliage", "Birch foliage"),
            Map.entry("spruce foliage", "Spruce foliage"), Map.entry("default foliage", "Default foliage"),
            Map.entry("water", "Water"), Map.entry("sky", "Sky"), Map.entry("fog", "Fog"),
            Map.entry("water fog", "Water fog"));

    private BridgeFluid() {
    }

    static Map<String, Object> createFluid(MCreator mcreator, CreateFluidTool.Args input) throws Exception {
        if (input == null)
            throw new IllegalArgumentException("Input must not be null");
        Workspace workspace = mcreator.getWorkspace();
        if (workspace == null)
            throw new IllegalStateException("No workspace is currently open");
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.FLUID))
            throw new IllegalArgumentException("Custom fluids require a generator that supports fluid elements");

        String elementName = BridgeElementCreation.prepareNewElement(mcreator, input.elementName, ModElementType.FLUID);
        ModElement modElement = new ModElement(workspace, elementName, ModElementType.FLUID);
        Preflight preflight = preflight(workspace, input, elementName);
        validateRegistryCollisions(workspace, modElement, preflight.generateBucket());
        TexturePlan textures = prepareTextures(workspace, input, modElement, preflight);
        validateTextureTargetsAvailable(workspace, textures);

        Fluid fluid = buildFluid(workspace, modElement, preflight, textures);
        List<File> ownedTextureFiles = textures.ownedFiles();
        List<BridgeElementCreation.CreatedElement> createdElements = new ArrayList<>();
        try {
            writeTextureFiles(textures, preflight.fluidType(), preflight.color());
            List<GeneratorFile> preview = previewGeneratedOutputs(mcreator, fluid, elementName);
            validateExpectedOutputs(mcreator, workspace, modElement, preflight.generateBucket(), preview);

            Map<String, Object> extra = new LinkedHashMap<>();
            extra.put("fluidType", preflight.fluidType());
            extra.put("displayName", fluid.name);
            extra.put("generatedBucket", preflight.generateBucket());
            if (preflight.generateBucket())
                extra.put("bucketDisplayName", fluid.bucketName);
            extra.put("textures", textures.resultMap());
            extra.put("textureFiles", workspaceRelativeFilePaths(workspace, ownedTextureFiles));
            extra.put("physics", physicsMap(preflight));
            extra.put("visuals", visualsMap(preflight));
            extra.put("generatedOutputs", workspaceRelativePaths(workspace, preview));

            Map<String, Object> stored = BridgeElementCreation.storeNewElement(mcreator, modElement, fluid, extra,
                    createdElements);
            BridgeElementCreation.CreatedElement created = BridgeElementCreation.findCreatedElement(createdElements,
                    modElement);
            try {
                verifyGeneratedOutputs(preview, "Custom fluid");
            } catch (Exception e) {
                BridgeElementLifecycle.removeNewElementAndRestoreBase(mcreator, modElement, e,
                        () -> BridgeElementCreation.restoreCreatedElementLocalizations(workspace,
                                created == null ? List.of() : List.of(created)));
                throw e;
            }

            Map<String, Object> result = new LinkedHashMap<>(stored);
            result.put("atomicRollback", true);
            result.put("fluidId", fluidId(workspace, modElement));
            result.put("flowingFluidId", flowingFluidId(workspace, modElement));
            result.put("blockId", blockId(workspace, modElement));
            if (preflight.generateBucket())
                result.put("bucketItemId", bucketItemId(workspace, modElement));
            result.put("setblockCommand", "setblock ~ ~ ~ " + blockId(workspace, modElement));
            if (preflight.generateBucket())
                result.put("giveBucketCommand", "give @p " + bucketItemId(workspace, modElement));
            result.put("fishingTargetHint", fluidId(workspace, modElement));
            return result;
        } catch (Exception e) {
            int rolledBack = BridgeBossEncounter.rollbackCreatedElements(mcreator, createdElements, e);
            deleteTextureFiles(ownedTextureFiles, e);
            throw new IllegalStateException("Custom fluid creation failed; rolled back " + rolledBack
                    + " created element(s): " + e.getMessage(), e);
        }
    }

    private static Preflight preflight(Workspace workspace, CreateFluidTool.Args input, String elementName) {
        String displayName = input.displayName == null || input.displayName.isBlank()
                ? StringUtils.machineToReadableName(elementName) : input.displayName.trim();
        validateDisplayName("displayName", displayName);
        String fluidType = validateChoice("fluidType", input.fluidType, "WATER", FLUID_TYPES);
        String defaultColor = "LAVA".equals(fluidType) ? "#D45A12" : "#3F76E4";
        Color color = parseColor(input.color == null || input.color.isBlank() ? defaultColor : input.color, "color");
        String bucketDisplayName = input.bucketDisplayName == null || input.bucketDisplayName.isBlank()
                ? displayName + " Bucket" : input.bucketDisplayName.trim();
        validateDisplayName("bucketDisplayName", bucketDisplayName);
        boolean generateBucket = input.generateBucket == null || input.generateBucket;
        if (!generateBucket && (input.creativeTab != null || input.bucketTexture != null || input.specialInformation != null
                || input.bucketDisplayName != null))
            throw new IllegalArgumentException("creativeTab/bucketTexture/specialInformation/bucketDisplayName require generateBucket=true");

        String tintType = tintType(input.tintType);
        boolean hasFog = input.hasFog != null && input.hasFog;
        Color fogColor = parseColor(input.fogColor == null || input.fogColor.isBlank()
                ? colorHex(color) : input.fogColor, "fogColor");
        double fogStart = validateDouble("fogStartDistance", input.fogStartDistance, 0.0, -1024, 1024);
        double fogEnd = validateDouble("fogEndDistance", input.fogEndDistance, 48.0, -1024, 1024);
        if (input.fogStartProcedure != null && input.fogStartDistance != null)
            throw new IllegalArgumentException("fogStartDistance cannot be combined with fogStartProcedure");
        if (input.fogEndProcedure != null && input.fogEndDistance != null)
            throw new IllegalArgumentException("fogEndDistance cannot be combined with fogEndProcedure");
        if (!hasFog && (input.fogColor != null || input.fogStartDistance != null || input.fogEndDistance != null
                || input.fogStartProcedure != null || input.fogEndProcedure != null))
            throw new IllegalArgumentException("fog color/distances/procedures require hasFog=true");
        NumberProcedure fogStartProcedure = numberProcedure(workspace, input.fogStartProcedure, "fogStartProcedure", fogStart);
        NumberProcedure fogEndProcedure = numberProcedure(workspace, input.fogEndProcedure, "fogEndProcedure", fogEnd);

        boolean spawnParticles = input.spawnParticles != null && input.spawnParticles;
        String particleKey = null;
        if (spawnParticles) {
            String defaultParticle = "LAVA".equals(fluidType) ? "DRIP_LAVA" : "DRIP_WATER";
            particleKey = BridgeBiome.normalizeMappableReference(workspace,
                    input.dripParticle == null || input.dripParticle.isBlank() ? defaultParticle : input.dripParticle,
                    "dripParticle", ElementUtil.loadAllParticles(workspace), "particles", 1, "particle");
        } else if (input.dripParticle != null && !input.dripParticle.isBlank()) {
            throw new IllegalArgumentException("dripParticle requires spawnParticles=true");
        }

        String emptySoundKey = null;
        if (input.emptySound != null && !input.emptySound.isBlank())
            emptySoundKey = BridgeBiome.normalizeMappableReference(workspace, input.emptySound, "emptySound",
                    ElementUtil.loadAllSounds(workspace), "sounds", 0, "sound");
        String rarity = validateChoice("rarity", input.rarity, "COMMON", RARITIES);
        List<String> specialInformation = validateSpecialInformation(input.specialInformation);
        TabEntry creativeTab = generateBucket ? creativeTab(workspace, input.creativeTab) : null;
        String mapColor = mapColor(input.mapColor);

        Hooks hooks = new Hooks(
                procedure(workspace, input.onBlockAdded, "onBlockAdded", "none",
                        "x:number/y:number/z:number/world:world/blockstate:blockstate"),
                procedure(workspace, input.onNeighbourChanges, "onNeighbourChanges", "none",
                        "x:number/y:number/z:number/world:world/blockstate:blockstate"),
                procedure(workspace, input.onTickUpdate, "onTickUpdate", "none",
                        "x:number/y:number/z:number/world:world/blockstate:blockstate"),
                procedure(workspace, input.onEntityCollides, "onEntityCollides", "none",
                        "x:number/y:number/z:number/world:world/entity:entity/blockstate:blockstate"),
                procedure(workspace, input.onRandomUpdateEvent, "onRandomUpdateEvent", "none",
                        "x:number/y:number/z:number/world:world/entity:entity/blockstate:blockstate"),
                procedure(workspace, input.onDestroyedByExplosion, "onDestroyedByExplosion", "none",
                        "x:number/y:number/z:number/world:world"),
                procedure(workspace, input.flowCondition, "flowCondition", "logic",
                        "x:number/y:number/z:number/world:world/direction:direction/blockstate:blockstate/intostate:blockstate"),
                procedure(workspace, input.beforeReplacingBlock, "beforeReplacingBlock", "none",
                        "x:number/y:number/z:number/world:world/blockstate:blockstate"));

        return new Preflight(displayName, bucketDisplayName, fluidType, color, generateBucket, tintType, hasFog,
                fogColor, fogStartProcedure, fogEndProcedure,
                input.canMultiply != null && input.canMultiply,
                validateInt("flowRate", input.flowRate, 5, 1, 100000),
                validateInt("levelDecrease", input.levelDecrease, 1, 1, 8),
                validateInt("slopeFindDistance", input.slopeFindDistance, 4, 1, 16),
                validateDouble("flowStrength", input.flowStrength, 1.0, -25, 25),
                spawnParticles, particleKey,
                validateInt("luminosity", input.luminosity, 0, 0, 100),
                validateInt("density", input.density, 1000, -100000, 100000),
                validateInt("viscosity", input.viscosity, 1000, 0, 100000),
                validateInt("temperature", input.temperature, 300, 0, 100000),
                validateDouble("resistance", input.resistance, 100.0, 0, Integer.MAX_VALUE),
                validateInt("luminance", input.luminance, 0, 0, 15),
                validateInt("lightOpacity", input.lightOpacity, 1, 0, 15),
                input.emissiveRendering != null && input.emissiveRendering,
                validateInt("tickRate", input.tickRate, 10, 0, 9999999),
                input.ignitedByLava != null && input.ignitedByLava,
                validateInt("flammability", input.flammability, 0, 0, 1024),
                validateInt("fireSpreadSpeed", input.fireSpreadSpeed, 0, 0, 1024),
                mapColor, emptySoundKey, rarity, specialInformation, creativeTab, hooks);
    }

    private static Fluid buildFluid(Workspace workspace, ModElement modElement, Preflight preflight,
            TexturePlan textures) {
        Fluid fluid = new Fluid(modElement);
        fluid.name = preflight.displayName();
        fluid.bucketName = preflight.bucketDisplayName();
        fluid.textureStill = new TextureHolder(workspace, textures.stillTexture());
        fluid.textureFlowing = new TextureHolder(workspace, textures.flowingTexture());
        fluid.textureRenderOverlay = textures.renderOverlayTexture() == null ? null
                : new TextureHolder(workspace, textures.renderOverlayTexture());
        fluid.hasFog = preflight.hasFog();
        fluid.fogColor = preflight.fogColor();
        fluid.fogStartDistance = preflight.fogStartProcedure();
        fluid.fogEndDistance = preflight.fogEndProcedure();
        fluid.tintType = preflight.tintType();
        fluid.canMultiply = preflight.canMultiply();
        fluid.flowRate = preflight.flowRate();
        fluid.levelDecrease = preflight.levelDecrease();
        fluid.slopeFindDistance = preflight.slopeFindDistance();
        fluid.spawnParticles = preflight.spawnParticles();
        fluid.dripParticle = preflight.particleKey() == null ? null : new ParticleEntry(workspace, preflight.particleKey());
        fluid.flowStrength = preflight.flowStrength();
        fluid.luminosity = preflight.luminosity();
        fluid.density = preflight.density();
        fluid.viscosity = preflight.viscosity();
        fluid.temperature = preflight.temperature();
        fluid.type = preflight.fluidType();
        fluid.generateBucket = preflight.generateBucket();
        fluid.textureBucket = !preflight.generateBucket() || textures.bucketTexture() == null ? null
                : new TextureHolder(workspace, textures.bucketTexture());
        fluid.creativeTabs = preflight.creativeTab() == null ? new ArrayList<>()
                : new ArrayList<>(List.of(preflight.creativeTab()));
        fluid.emptySound = preflight.emptySoundKey() == null ? null : new Sound(workspace, preflight.emptySoundKey());
        fluid.rarity = preflight.rarity();
        fluid.specialInformation = new StringListProcedure(null, preflight.specialInformation());
        fluid.resistance = preflight.resistance();
        fluid.luminance = preflight.luminance();
        fluid.lightOpacity = preflight.lightOpacity();
        fluid.emissiveRendering = preflight.emissiveRendering();
        fluid.tickRate = preflight.tickRate();
        fluid.ignitedByLava = preflight.ignitedByLava();
        fluid.flammability = preflight.flammability();
        fluid.fireSpreadSpeed = preflight.fireSpreadSpeed();
        fluid.colorOnMap = new MapColor(workspace, preflight.mapColor());
        Hooks hooks = preflight.hooks();
        fluid.onBlockAdded = hooks.onBlockAdded();
        fluid.onNeighbourChanges = hooks.onNeighbourChanges();
        fluid.onTickUpdate = hooks.onTickUpdate();
        fluid.onEntityCollides = hooks.onEntityCollides();
        fluid.onRandomUpdateEvent = hooks.onRandomUpdateEvent();
        fluid.onDestroyedByExplosion = hooks.onDestroyedByExplosion();
        fluid.flowCondition = hooks.flowCondition();
        fluid.beforeReplacingBlock = hooks.beforeReplacingBlock();
        return fluid;
    }

    private static TexturePlan prepareTextures(Workspace workspace, CreateFluidTool.Args input, ModElement modElement,
            Preflight preflight) throws IOException {
        String registry = modElement.getRegistryName();
        String still = textureNameOrGenerated(workspace, input.stillTexture, registry + "_still", TextureType.BLOCK,
                "stillTexture");
        String flowing = textureNameOrGenerated(workspace, input.flowingTexture, registry + "_flowing", TextureType.BLOCK,
                "flowingTexture");
        String bucket = null;
        if (preflight.generateBucket())
            bucket = textureNameOrGenerated(workspace, input.bucketTexture, registry + "_bucket", TextureType.ITEM,
                    "bucketTexture");
        String overlay = null;
        if (input.renderOverlayTexture != null && !input.renderOverlayTexture.isBlank())
            overlay = existingTexture(workspace, input.renderOverlayTexture, TextureType.OTHER, "renderOverlayTexture");
        return new TexturePlan(still, flowing, bucket, overlay,
                input.stillTexture == null || input.stillTexture.isBlank(),
                input.flowingTexture == null || input.flowingTexture.isBlank(),
                preflight.generateBucket() && (input.bucketTexture == null || input.bucketTexture.isBlank()),
                workspace);
    }

    private static String textureNameOrGenerated(Workspace workspace, @Nullable String input, String generated,
            TextureType type, String field) throws IOException {
        if (input == null || input.isBlank())
            return generated;
        return existingTexture(workspace, input, type, field);
    }

    private static String existingTexture(Workspace workspace, String input, TextureType type, String field)
            throws IOException {
        String value = normalizeTextureName(input, field);
        TextureHolder holder = new TextureHolder(workspace, value);
        if (!holder.toFile(type).isFile())
            throw new IllegalArgumentException(field + " texture does not exist in workspace " + type.getID()
                    + " textures: " + input);
        return value;
    }

    private static String normalizeTextureName(String input, String field) {
        String value = input.trim();
        if (value.endsWith(".png"))
            value = value.substring(0, value.length() - 4);
        if (value.isEmpty() || value.contains("/") || value.contains("\\") || value.contains(":"))
            throw new IllegalArgumentException(field + " must be a simple workspace texture name without .png: " + input);
        return value;
    }

    private static void validateTextureTargetsAvailable(Workspace workspace, TexturePlan textures) {
        for (File file : textures.ownedFiles()) {
            if (!workspace.getFolderManager().isFileInWorkspace(file))
                throw new IllegalArgumentException("Refusing to write texture outside the workspace: " + file.getAbsolutePath());
            if (file.exists())
                throw new IllegalArgumentException("Generated fluid texture target already exists: "
                        + displayWorkspacePath(workspace, file));
        }
    }

    private static void writeTextureFiles(TexturePlan textures, String fluidType, Color color) throws IOException {
        if (textures.generateStill()) {
            writeFluidTexture(textures.stillFile(), false, fluidType, color);
            writeMcmeta(textures.stillMcmetaFile());
        }
        if (textures.generateFlowing()) {
            writeFluidTexture(textures.flowingFile(), true, fluidType, color);
            writeMcmeta(textures.flowingMcmetaFile());
        }
        if (textures.generateBucketTexture())
            writeBucketTexture(textures.bucketFile(), color);
    }

    private static void writeFluidTexture(File file, boolean flowing, String fluidType, Color color) throws IOException {
        Files.createDirectories(file.getParentFile().toPath());
        BufferedImage image = new BufferedImage(16, 32, BufferedImage.TYPE_INT_ARGB);
        Color bright = lighten(color, "LAVA".equals(fluidType) ? 0.48 : 0.34);
        Color dark = darken(color, "LAVA".equals(fluidType) ? 0.20 : 0.32);
        for (int frame = 0; frame < 2; frame++) {
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    int wave = flowing ? (x + y * 2 + frame * 3) % 8 : (x + y + frame * 2) % 7;
                    Color pixel = wave < 2 ? bright : wave > 4 ? dark : color;
                    int alpha = "LAVA".equals(fluidType) ? 255 : 218;
                    image.setRGB(x, frame * 16 + y, new Color(pixel.getRed(), pixel.getGreen(), pixel.getBlue(), alpha).getRGB());
                }
            }
        }
        if (!ImageIO.write(image, "png", file))
            throw new IOException("No PNG writer available for " + file.getAbsolutePath());
    }

    private static void writeMcmeta(File file) throws IOException {
        Files.writeString(file.toPath(), "{\"animation\":{\"frametime\":3,\"interpolate\":true}}\n", StandardCharsets.UTF_8);
    }

    private static void writeBucketTexture(File file, Color liquid) throws IOException {
        Files.createDirectories(file.getParentFile().toPath());
        BufferedImage image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        Color metal = new Color(112, 112, 112);
        Color metalLight = new Color(190, 190, 190);
        Color metalDark = new Color(60, 60, 60);
        for (int y = 3; y <= 12; y++) {
            int inset = Math.max(0, (y - 4) / 3);
            for (int x = 3 + inset; x <= 12 - inset; x++) {
                Color pixel = y <= 5 ? metalLight : y >= 11 ? metalDark : metal;
                if (y >= 5 && y <= 9 && x >= 5 && x <= 10)
                    pixel = liquid;
                image.setRGB(x, y, pixel.getRGB());
            }
        }
        for (int x = 4; x <= 11; x++)
            image.setRGB(x, 3, metalLight.getRGB());
        if (!ImageIO.write(image, "png", file))
            throw new IOException("No PNG writer available for " + file.getAbsolutePath());
    }

    private static void validateRegistryCollisions(Workspace workspace, ModElement modElement, boolean generateBucket) {
        String modid = workspace.getWorkspaceSettings().getModID();
        String registryName = modElement.getRegistryName();
        String sourceId = modid + ":" + registryName;
        String flowingId = modid + ":flowing_" + registryName;
        String bucketId = modid + ":" + registryName + "_bucket";
        Set<String> targetFluidIds = Set.of(sourceId, flowingId);
        Set<String> targetBlockIds = Set.of(sourceId);
        Set<String> targetItemIds = generateBucket ? Set.of(bucketId) : Set.of();
        Set<String> allTargetIds = new HashSet<>(targetFluidIds);
        allTargetIds.addAll(targetBlockIds);
        allTargetIds.addAll(targetItemIds);
        for (ModElement element : workspace.getModElements()) {
            if (element.getType() == ModElementType.FLUID) {
                String existingSourceId = modid + ":" + element.getRegistryName();
                String existingFlowingId = modid + ":flowing_" + element.getRegistryName();
                if (targetFluidIds.contains(existingSourceId) || targetFluidIds.contains(existingFlowingId))
                    throw new IllegalArgumentException("Fluid registry id " + sourceId + " or " + flowingId
                            + " conflicts with existing fluid element " + element.getName());
            }
            if ("code".equals(element.getTypeString())
                    && allTargetIds.contains(modid + ":" + element.getRegistryName()))
                throw new IllegalArgumentException("Fluid registry id " + modid + ":" + element.getRegistryName()
                        + " conflicts with custom Java element " + element.getName()
                        + "; custom Java may register fluid/block/item entries opaquely");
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
                default -> allTargetIds.contains(itemId);
                };
                if (conflicts)
                    throw new IllegalArgumentException("Fluid registry id " + itemId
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

    private static List<GeneratorFile> previewGeneratedOutputs(MCreator mcreator, Fluid fluid, String description) {
        List<GeneratorFile> files = BridgeElementCreation.dryRunGeneratedOutputs(mcreator, fluid, description);
        if (files.isEmpty())
            throw new IllegalArgumentException("The active generator emits no output for custom fluid " + description);
        BridgeElementCreation.rejectExistingGeneratedOutputs(mcreator.getWorkspace(), files, "custom fluid");
        return files;
    }

    private static void validateExpectedOutputs(MCreator mcreator, Workspace workspace, ModElement modElement,
            boolean generateBucket, List<GeneratorFile> preview) {
        String name = modElement.getName();
        String registry = modElement.getRegistryName();
        boolean fluidJava = false;
        boolean blockJava = false;
        boolean typeJava = false;
        boolean bucketJava = false;
        boolean blockstateJson = false;
        boolean blockModelJson = false;
        boolean bucketItemDefinition = false;
        boolean bucketItemModel = false;
        for (GeneratorFile file : preview) {
            String fileName = file.getFile().getName();
            String path = file.getFile().getPath().replace(File.separatorChar, '/');
            if ((name + "Fluid.java").equals(fileName))
                fluidJava = true;
            if ((name + "Block.java").equals(fileName))
                blockJava = true;
            if ((name + "FluidType.java").equals(fileName))
                typeJava = true;
            if ((name + "Item.java").equals(fileName))
                bucketJava = true;
            if ((registry + ".json").equals(fileName) && path.contains("blockstates"))
                blockstateJson = true;
            if ((registry + ".json").equals(fileName) && path.contains("models/block"))
                blockModelJson = true;
            if ((registry + "_bucket.json").equals(fileName) && path.contains("/items/"))
                bucketItemDefinition = true;
            if ((registry + "_bucket.json").equals(fileName) && path.contains("models/item"))
                bucketItemModel = true;
        }
        if (!fluidJava || !blockJava || !typeJava || !blockstateJson || !blockModelJson)
            throw new IllegalArgumentException("The active generator does not emit expected fluid Java, blockstate, and block-model outputs");
        if (generateBucket && !bucketJava)
            throw new IllegalArgumentException("The active generator does not emit the expected fluid bucket Java output");
        boolean modernGenerator = "neoforge-26.3".equals(workspace.getWorkspaceSettings().getCurrentGenerator());
        if (generateBucket && modernGenerator && (!bucketItemDefinition || !bucketItemModel))
            throw new IllegalArgumentException("The active generator does not emit expected fluid bucket item-definition/model outputs");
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

    private static NumberProcedure numberProcedure(Workspace workspace, @Nullable String raw, String field,
            double fixedValue) {
        if (raw == null || raw.isBlank())
            return new NumberProcedure(null, fixedValue);
        String name = validateProcedure(workspace, raw, field, "number",
                "world:world/entity:entity/nearDistance:number/farDistance:number/renderDistance:number");
        return new NumberProcedure(name, fixedValue);
    }

    private static Procedure procedure(Workspace workspace, @Nullable String raw, String field, String expectedReturnType,
            String providedDependencies) {
        String name = validateProcedure(workspace, raw, field, expectedReturnType, providedDependencies);
        return name == null ? new Procedure(null) : new Procedure(name);
    }

    private static @Nullable String validateProcedure(Workspace workspace, @Nullable String raw, String field,
            String expectedReturnType, String providedDependencies) {
        if (raw == null || raw.isBlank())
            return null;
        String name = stripCustomPrefix(raw.trim());
        ModElement procedureElement = workspace.getModElementByName(name);
        if (procedureElement == null)
            throw new IllegalArgumentException(field + " references missing procedure element: " + name);
        if (procedureElement.getType() != ModElementType.PROCEDURE)
            throw new IllegalArgumentException(field + " does not reference a procedure element: " + name);
        Procedure procedure = new Procedure(name);
        String returnType = procedure.getReturnValueType(workspace);
        if (!expectedReturnType.equals(returnType))
            throw new IllegalArgumentException(field + " must reference a " + expectedReturnType
                    + "-returning procedure element: " + name);
        Set<Dependency> provided = new HashSet<>(List.of(Dependency.fromString(providedDependencies)));
        List<String> missing = new ArrayList<>();
        for (Dependency dependency : procedure.getDependencies(workspace)) {
            if (!provided.contains(dependency))
                missing.add(dependency.name());
        }
        if (!missing.isEmpty())
            throw new IllegalArgumentException(field + " procedure " + name + " requires unavailable dependencies: "
                    + String.join(", ", missing));
        return name;
    }

    private static String stripCustomPrefix(String value) {
        return value.startsWith(NameMapper.MCREATOR_PREFIX) ? value.substring(NameMapper.MCREATOR_PREFIX.length()) : value;
    }

    private static TabEntry creativeTab(Workspace workspace, @Nullable String input) {
        String raw = input == null || input.isBlank() ? "TOOLS" : input.trim();
        for (DataListEntry entry : ElementUtil.loadAllTabs(workspace)) {
            if (entry.getName().equalsIgnoreCase(raw))
                return new TabEntry(workspace, entry.getName());
        }
        throw new IllegalArgumentException("creativeTab reference not found or unsupported in the active generator: " + raw);
    }

    private static String mapColor(@Nullable String input) {
        if (input == null || input.isBlank())
            return "DEFAULT";
        String raw = input.trim();
        for (DataListEntry entry : DataListLoader.loadDataList("mapcolors")) {
            if (entry.getName().equalsIgnoreCase(raw))
                return entry.getName();
        }
        throw new IllegalArgumentException("mapColor reference not found or unsupported in the active generator: " + input);
    }

    private static String tintType(@Nullable String input) {
        if (input == null || input.isBlank())
            return "No tint";
        String normalized = TINT_TYPES.get(input.trim().toLowerCase(Locale.ROOT));
        if (normalized == null)
            throw new IllegalArgumentException("tintType must be one of: " + String.join(", ", TINT_TYPES.values()));
        return normalized;
    }

    private static List<String> validateSpecialInformation(@Nullable List<String> input) {
        if (input == null)
            return List.of();
        if (input.size() > 20)
            throw new IllegalArgumentException("specialInformation supports at most 20 lines");
        List<String> lines = new ArrayList<>();
        for (int i = 0; i < input.size(); i++) {
            String line = input.get(i);
            if (line == null || line.isBlank())
                throw new IllegalArgumentException("specialInformation[" + (i + 1) + "] must not be blank");
            if (line.length() > 256)
                throw new IllegalArgumentException("specialInformation[" + (i + 1) + "] must be at most 256 characters");
            lines.add(line.trim());
        }
        return lines;
    }

    private static void validateDisplayName(String field, String value) {
        if (value.isEmpty() || value.length() > 256)
            throw new IllegalArgumentException(field + " must be between 1 and 256 characters");
    }

    private static Color parseColor(String raw, String field) {
        String value = raw.trim();
        if (!HEX_COLOR.matcher(value).matches())
            throw new IllegalArgumentException(field + " must use #RRGGBB hexadecimal syntax");
        return new Color(Integer.parseInt(value.substring(value.startsWith("#") ? 1 : 0), 16));
    }

    private static String colorHex(Color color) {
        return String.format("#%02X%02X%02X", color.getRed(), color.getGreen(), color.getBlue());
    }

    private static String validateChoice(String field, @Nullable String input, String defaultValue, Set<String> choices) {
        String value = input == null || input.isBlank() ? defaultValue : input.trim().toUpperCase(Locale.ROOT);
        if (!choices.contains(value))
            throw new IllegalArgumentException(field + " must be one of " + choices + ": " + input);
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

    private static Color lighten(Color color, double amount) {
        return new Color((int) (color.getRed() + (255 - color.getRed()) * amount),
                (int) (color.getGreen() + (255 - color.getGreen()) * amount),
                (int) (color.getBlue() + (255 - color.getBlue()) * amount));
    }

    private static Color darken(Color color, double amount) {
        return new Color((int) (color.getRed() * (1 - amount)), (int) (color.getGreen() * (1 - amount)),
                (int) (color.getBlue() * (1 - amount)));
    }

    private static void deleteTextureFiles(List<File> files, Exception cause) {
        for (File file : files) {
            try {
                Files.deleteIfExists(file.toPath());
            } catch (IOException deleteFailure) {
                cause.addSuppressed(deleteFailure);
            }
        }
    }

    private static Map<String, Object> physicsMap(Preflight preflight) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("canMultiply", preflight.canMultiply());
        map.put("flowRate", preflight.flowRate());
        map.put("levelDecrease", preflight.levelDecrease());
        map.put("slopeFindDistance", preflight.slopeFindDistance());
        map.put("flowStrength", preflight.flowStrength());
        map.put("density", preflight.density());
        map.put("viscosity", preflight.viscosity());
        map.put("temperature", preflight.temperature());
        map.put("resistance", preflight.resistance());
        return map;
    }

    private static Map<String, Object> visualsMap(Preflight preflight) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("tintType", preflight.tintType());
        map.put("hasFog", preflight.hasFog());
        map.put("spawnParticles", preflight.spawnParticles());
        if (preflight.particleKey() != null)
            map.put("dripParticle", preflight.particleKey());
        map.put("luminosity", preflight.luminosity());
        map.put("luminance", preflight.luminance());
        map.put("lightOpacity", preflight.lightOpacity());
        map.put("emissiveRendering", preflight.emissiveRendering());
        return map;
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

    private static String fluidId(Workspace workspace, ModElement element) {
        return workspace.getWorkspaceSettings().getModID() + ":" + element.getRegistryName();
    }

    private static String flowingFluidId(Workspace workspace, ModElement element) {
        return workspace.getWorkspaceSettings().getModID() + ":flowing_" + element.getRegistryName();
    }

    private static String blockId(Workspace workspace, ModElement element) {
        return fluidId(workspace, element);
    }

    private static String bucketItemId(Workspace workspace, ModElement element) {
        return workspace.getWorkspaceSettings().getModID() + ":" + element.getRegistryName() + "_bucket";
    }

    private record Preflight(String displayName, String bucketDisplayName, String fluidType, Color color,
            boolean generateBucket, String tintType, boolean hasFog, Color fogColor,
            NumberProcedure fogStartProcedure, NumberProcedure fogEndProcedure, boolean canMultiply, int flowRate,
            int levelDecrease, int slopeFindDistance, double flowStrength, boolean spawnParticles,
            @Nullable String particleKey, int luminosity, int density, int viscosity, int temperature,
            double resistance, int luminance, int lightOpacity, boolean emissiveRendering, int tickRate,
            boolean ignitedByLava, int flammability, int fireSpreadSpeed, String mapColor,
            @Nullable String emptySoundKey, String rarity, List<String> specialInformation,
            @Nullable TabEntry creativeTab, Hooks hooks) {
    }

    private record Hooks(Procedure onBlockAdded, Procedure onNeighbourChanges, Procedure onTickUpdate,
            Procedure onEntityCollides, Procedure onRandomUpdateEvent, Procedure onDestroyedByExplosion,
            Procedure flowCondition, Procedure beforeReplacingBlock) {
    }

    private record TexturePlan(String stillTexture, String flowingTexture, @Nullable String bucketTexture,
            @Nullable String renderOverlayTexture, boolean generateStill, boolean generateFlowing,
            boolean generateBucketTexture, Workspace workspace) {

        File stillFile() {
            return workspace.getFolderManager().getTextureFile(stillTexture, TextureType.BLOCK);
        }

        File flowingFile() {
            return workspace.getFolderManager().getTextureFile(flowingTexture, TextureType.BLOCK);
        }

        @Nullable File bucketFile() {
            return bucketTexture == null ? null : workspace.getFolderManager().getTextureFile(bucketTexture, TextureType.ITEM);
        }

        File stillMcmetaFile() {
            return new File(stillFile().getParentFile(), stillFile().getName() + ".mcmeta");
        }

        File flowingMcmetaFile() {
            return new File(flowingFile().getParentFile(), flowingFile().getName() + ".mcmeta");
        }

        List<File> ownedFiles() {
            List<File> files = new ArrayList<>();
            if (generateStill) {
                files.add(stillFile());
                files.add(stillMcmetaFile());
            }
            if (generateFlowing) {
                files.add(flowingFile());
                files.add(flowingMcmetaFile());
            }
            if (generateBucketTexture && bucketFile() != null)
                files.add(bucketFile());
            return files;
        }

        Map<String, Object> resultMap() {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("still", stillTexture);
            map.put("flowing", flowingTexture);
            if (bucketTexture != null)
                map.put("bucket", bucketTexture);
            if (renderOverlayTexture != null)
                map.put("renderOverlay", renderOverlayTexture);
            map.put("generatedStill", generateStill);
            map.put("generatedFlowing", generateFlowing);
            map.put("generatedBucketTexture", generateBucketTexture);
            return map;
        }
    }
}
