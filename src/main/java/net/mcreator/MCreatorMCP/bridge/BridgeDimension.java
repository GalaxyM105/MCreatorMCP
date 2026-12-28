package net.mcreator.MCreatorMCP.bridge;

import com.google.gson.JsonParser;
import net.mcreator.element.ModElementType;
import net.mcreator.element.parts.BiomeEntry;
import net.mcreator.element.parts.MItemBlock;
import net.mcreator.element.parts.ParticleEntry;
import net.mcreator.element.parts.Sound;
import net.mcreator.element.parts.TabEntry;
import net.mcreator.element.parts.TextureHolder;
import net.mcreator.element.types.Dimension;
import net.mcreator.element.types.interfaces.IMCItemProvider;
import net.mcreator.generator.GeneratorFile;
import net.mcreator.generator.mapping.NameMapper;
import net.mcreator.minecraft.DataListEntry;
import net.mcreator.minecraft.DataListLoader;
import net.mcreator.minecraft.ElementUtil;
import net.mcreator.minecraft.MCItem;
import net.mcreator.ui.MCreator;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.elements.ModElement;
import net.mcreator.ui.workspace.resources.TextureType;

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

/**
 * Canonical schema-driven dimension creation helper exposed through MCreator's built-in MCP.
 */
final class BridgeDimension {

    private static final Set<String> SKY_TYPES = Set.of("NORMAL", "NONE", "END");
    private static final Set<String> DEFAULT_EFFECTS = Set.of("overworld", "the_nether", "the_end");
    private static final Set<String> IGNITER_RARITIES = Set.of("COMMON", "UNCOMMON", "RARE", "EPIC");

    private BridgeDimension() {
    }

    static Map<String, Object> createDimension(MCreator mcreator, CreateDimensionTool.Args input) throws Exception {
        return createDimension(mcreator, input, new ArrayList<>());
    }

    static Map<String, Object> createDimension(MCreator mcreator, CreateDimensionTool.Args input,
            List<BridgeElementCreation.CreatedElement> createdElements) throws Exception {
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.DIMENSION))
            throw new IllegalArgumentException("The active generator does not support dimension elements");

        String elementName = BridgeElementCreation.prepareNewElement(mcreator, input.elementName, ModElementType.DIMENSION);
        ModElement modElement = new ModElement(workspace, elementName, ModElementType.DIMENSION);
        Dimension dimension = new Dimension(modElement);

        dimension.worldGenType = parseWorldGenType(input.worldGenType);
        dimension.mainFillerBlock = requiredBlock(workspace, input.mainFillerBlock, "Blocks.STONE#0", "mainFillerBlock");
        dimension.fluidBlock = requiredBlock(workspace, input.fluidBlock, "Blocks.WATER", "fluidBlock");
        dimension.biomesInDimension = parseBiomes(workspace, input.biomes, "biomes", true);
        dimension.biomesInDimensionCaves = parseBiomes(workspace, input.caveBiomes, "caveBiomes", false);

        dimension.seaLevel = validateInt("seaLevel", input.seaLevel, 63, -1024, 1024);
        dimension.generateOreVeins = input.generateOreVeins == null || input.generateOreVeins;
        dimension.generateAquifers = input.generateAquifers == null || input.generateAquifers;
        dimension.horizontalNoiseSize = validateNoiseSize("horizontalNoiseSize", input.horizontalNoiseSize, 1);
        dimension.verticalNoiseSize = validateNoiseSize("verticalNoiseSize", input.verticalNoiseSize, 2);

        dimension.useCustomEffects = Boolean.TRUE.equals(input.useCustomEffects);
        dimension.defaultEffects = parseDefaultEffects(input.defaultEffects);
        dimension.hasClouds = Boolean.TRUE.equals(input.hasClouds);
        dimension.cloudHeight = validateInt("cloudHeight", input.cloudHeight, 192, -2032, 2031);
        dimension.skyType = validateChoice("skyType", input.skyType, "NORMAL", SKY_TYPES, true);
        dimension.airColor = parseColorOrNull(input.airColor, "airColor");
        dimension.sunHeightAffectsFog = input.sunHeightAffectsFog == null || input.sunHeightAffectsFog;
        dimension.hasFog = Boolean.TRUE.equals(input.hasFog);

        dimension.canRespawnHere = Boolean.TRUE.equals(input.canRespawnHere);
        dimension.ambientLight = validateDouble("ambientLight", input.ambientLight, 0.0, 0.0, 1.0);
        dimension.doesWaterVaporize = Boolean.TRUE.equals(input.doesWaterVaporize);
        dimension.hasFixedTime = Boolean.TRUE.equals(input.hasFixedTime);
        dimension.fixedTimeValue = validateInt("fixedTimeValue", input.fixedTimeValue, 0, 0, 24000);
        dimension.coordinateScale = validateDouble("coordinateScale", input.coordinateScale, 1.0, 0.01, 1000.0);
        dimension.infiniburnTag = normalizeInfiniburnTag(input.infiniburnTag);

        dimension.bedWorks = Boolean.TRUE.equals(input.bedWorks);
        dimension.hasSkyLight = Boolean.TRUE.equals(input.hasSkyLight);
        dimension.imitateOverworldBehaviour = Boolean.TRUE.equals(input.imitateOverworldBehaviour);
        dimension.piglinSafe = Boolean.TRUE.equals(input.piglinSafe);
        dimension.hasRaids = Boolean.TRUE.equals(input.hasRaids);
        dimension.minMonsterSpawnLightLimit = validateInt("minMonsterSpawnLightLimit",
                input.minMonsterSpawnLightLimit, 0, 0, 15);
        dimension.maxMonsterSpawnLightLimit = validateInt("maxMonsterSpawnLightLimit",
                input.maxMonsterSpawnLightLimit, 7, 0, 15);
        if (dimension.minMonsterSpawnLightLimit > dimension.maxMonsterSpawnLightLimit)
            throw new IllegalArgumentException("minMonsterSpawnLightLimit must be less than or equal to maxMonsterSpawnLightLimit");
        dimension.monsterSpawnBlockLightLimit = validateInt("monsterSpawnBlockLightLimit",
                input.monsterSpawnBlockLightLimit, 0, 0, 15);

        configurePortal(mcreator, workspace, dimension, input);

        ensurePortalCodeModelAvailable(mcreator, dimension);
        List<GeneratorFile> previewFiles = dryRunDimensionGeneration(mcreator, dimension);
        validateNoUnresolvedMinecraftCode(previewFiles);
        validateCustomEffectsSupport(modElement, dimension, previewFiles);
        validateWorldgenOptionsSupported(dimension, previewFiles);
        validatePortalSupport(modElement, dimension, previewFiles);
        validateGeneratedDimensionOutputs(mcreator, workspace, previewFiles);

        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("worldGenType", dimension.worldGenType);
        extra.put("useCustomEffects", dimension.useCustomEffects);
        extra.put("biomeCount", dimension.biomesInDimension.size());
        extra.put("caveBiomeCount", dimension.biomesInDimensionCaves.size());
        extra.put("enablePortal", dimension.enablePortal);
        extra.put("enableIgniter", dimension.enableIgniter);
        if (dimension.enablePortal) {
            extra.put("portalFrame", dimension.portalFrame == null ? null : dimension.portalFrame.getUnmappedValue());
            extra.put("portalLuminance", dimension.portalLuminance);
        }
        if (dimension.hasIgniter())
            extra.put("igniterName", dimension.igniterName);
        extra.put("generatedOutputs", workspaceRelativePaths(workspace, previewFiles));

        Map<String, Object> result = BridgeElementCreation.storeNewElement(mcreator, modElement, dimension, extra, createdElements);
        try {
            verifyGeneratedOutputs(previewFiles);
            return result;
        } catch (Exception e) {
            BridgeElementLifecycle.removeNewElementAndRestoreBase(mcreator, modElement, e);
            throw e;
        }
    }

    private static void configurePortal(MCreator mcreator, Workspace workspace, Dimension dimension,
            CreateDimensionTool.Args input) {
        dimension.enablePortal = Boolean.TRUE.equals(input.enablePortal);
        if (dimension.enablePortal) {
            String baseLanguage = String.valueOf(mcreator.getGeneratorConfiguration().getGeneratorFlavor().getBaseLanguage());
            if (!"JAVA".equals(baseLanguage))
                throw new IllegalArgumentException("enablePortal requires a Java mod generator with portal support; "
                        + "the active generator base language is " + baseLanguage);
        }
        dimension.enableIgniter = input.enableIgniter == null ? dimension.enablePortal
                : dimension.enablePortal && input.enableIgniter;
        if (!dimension.enablePortal) {
            if (input.portalFrame != null || input.igniterName != null || input.igniterRarity != null
                    || input.portalLuminance != null || input.portalParticle != null || input.portalSound != null
                    || input.portalTexture != null || input.igniterTexture != null || Boolean.TRUE.equals(input.enableIgniter))
                throw new IllegalArgumentException("portalFrame/igniter/portal settings require enablePortal=true");
            return;
        }

        dimension.portalFrame = requiredBlock(workspace, input.portalFrame, "Blocks.OBSIDIAN", "portalFrame");
        dimension.portalLuminance = validateInt("portalLuminance", input.portalLuminance, 11, 0, 15);
        dimension.portalParticles = new ParticleEntry(workspace,
                normalizeMappedReference(workspace, input.portalParticle, "portal", "particles", ElementUtil.loadAllParticles(workspace),
                        "portalParticle"));
        dimension.portalSound = new Sound(workspace, normalizeMappedReference(workspace, input.portalSound,
                "block.portal.ambient", "sounds", ElementUtil.loadAllSounds(workspace), "portalSound"));
        dimension.portalTexture = requiredTexture(workspace, input.portalTexture, TextureType.BLOCK, "portalTexture");
        dimension.igniterRarity = validateChoice("igniterRarity", input.igniterRarity, "COMMON", IGNITER_RARITIES, true);

        if (dimension.enableIgniter) {
            String igniterName = input.igniterName == null || input.igniterName.isBlank()
                    ? dimension.getModElement().getName() : input.igniterName.trim();
            if (igniterName.length() > 256)
                throw new IllegalArgumentException("igniterName must be at most 256 characters");
            dimension.igniterName = igniterName;
            dimension.texture = requiredTexture(workspace, input.igniterTexture, TextureType.ITEM, "igniterTexture");
            dimension.creativeTabs = new ArrayList<>(List.of(new TabEntry(workspace, "TOOLS")));
        } else if (input.igniterName != null || input.igniterTexture != null || input.igniterRarity != null) {
            throw new IllegalArgumentException("igniterName/igniterTexture/igniterRarity require enableIgniter=true");
        }
    }

    private static String normalizeMappedReference(Workspace workspace, @Nullable String input,
            @Nullable String defaultValue, String mappingName, List<DataListEntry> entries, String field) {
        String raw = input == null || input.isBlank() ? defaultValue : input.trim();
        if (raw == null || raw.isBlank())
            throw new IllegalArgumentException(field + " must not be empty");
        if (raw.startsWith("CUSTOM:")) {
            for (DataListEntry entry : entries) {
                if (entry.getName().equalsIgnoreCase(raw))
                    return entry.getName();
            }
            throw new IllegalArgumentException(field + " references a missing custom element: " + raw);
        }
        String candidate = raw;
        int separator = candidate.indexOf(':');
        if (separator >= 0) {
            String namespace = candidate.substring(0, separator);
            if (!"minecraft".equalsIgnoreCase(namespace))
                throw new IllegalArgumentException(field + " does not support external references: " + raw);
            candidate = candidate.substring(separator + 1);
        }
        for (DataListEntry entry : entries) {
            if (entry.getName().equalsIgnoreCase(candidate) || entry.getName().equalsIgnoreCase(candidate.replace('-', '_')))
                return entry.getName();
        }
        Map<?, ?> mappings = workspace.getGenerator().getMappings().getMapping(mappingName);
        if (mappings != null) {
            for (DataListEntry entry : entries) {
                Object mapped = mappings.get(entry.getName());
                String modernId = null;
                if (mapped instanceof List<?> values && values.size() > 1 && values.get(1) instanceof String stringValue)
                    modernId = stringValue;
                else if (mapped instanceof String stringValue)
                    modernId = stringValue;
                if (modernId != null && (candidate.equalsIgnoreCase(modernId)
                        || ("minecraft:" + candidate).equalsIgnoreCase(modernId)))
                    return entry.getName();
            }
        }
        throw new IllegalArgumentException(field + " reference not found or unsupported in the active generator: " + raw);
    }

    private static TextureHolder requiredTexture(Workspace workspace, @Nullable String input, TextureType type,
            String field) {
        if (input == null || input.isBlank())
            throw new IllegalArgumentException(field + " is required and must name an existing workspace " + type.getID()
                    + " texture without .png");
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

    private static void ensurePortalCodeModelAvailable(MCreator mcreator, Dimension dimension) {
        if (!dimension.enablePortal)
            return;
        try {
            if (mcreator.getGenerator().getProjectJarManager() == null)
                mcreator.getGenerator().loadOrCreateGradleCaches();
        } catch (Exception e) {
            throw new IllegalArgumentException("enablePortal requires the workspace Gradle source cache needed for "
                    + "canonical portal code generation, but loading it failed: " + e.getMessage(), e);
        }
        if (mcreator.getGenerator().getProjectJarManager() == null)
            throw new IllegalArgumentException("enablePortal requires the workspace Gradle source cache needed for "
                    + "canonical portal code generation; run workspace setup or regenerate code once, then retry");
    }

    private static void validateNoUnresolvedMinecraftCode(List<GeneratorFile> previewFiles) {
        for (GeneratorFile file : previewFiles) {
            if (file.contents().contains("failed to load code"))
                throw new IllegalArgumentException("canonical generation could not resolve Minecraft source code for "
                        + file.getFile().getName() + "; run workspace setup or regenerate code once, then retry");
        }
    }

    private static void validatePortalSupport(ModElement modElement, Dimension dimension,
            List<GeneratorFile> previewFiles) {
        if (!dimension.enablePortal)
            return;
        boolean portalBlock = false;
        boolean teleporter = false;
        boolean portalShape = false;
        boolean blockstate = false;
        boolean ewModel = false;
        boolean nsModel = false;
        boolean igniterItem = false;
        boolean igniterModel = false;
        for (GeneratorFile file : previewFiles) {
            String name = file.getFile().getName();
            String path = file.getFile().getPath().replace(File.separatorChar, '/');
            if ((modElement.getName() + "PortalBlock.java").equals(name))
                portalBlock = true;
            else if ((modElement.getName() + "Teleporter.java").equals(name))
                teleporter = true;
            else if ((modElement.getName() + "PortalShape.java").equals(name))
                portalShape = true;
            else if ((modElement.getRegistryName() + "_portal.json").equals(name) && path.contains("blockstates"))
                blockstate = true;
            else if ((modElement.getRegistryName() + "_portal_ew.json").equals(name))
                ewModel = true;
            else if ((modElement.getRegistryName() + "_portal_ns.json").equals(name))
                nsModel = true;
            else if ((modElement.getName() + "Item.java").equals(name))
                igniterItem = true;
            else if ((modElement.getRegistryName() + ".json").equals(name) && path.contains("models/item"))
                igniterModel = true;
        }
        if (!portalBlock || !teleporter || !portalShape || !blockstate || !ewModel || !nsModel)
            throw new IllegalArgumentException("enablePortal requires a generator that emits complete Java portal block, "
                    + "teleporter, shape, blockstate, and portal-model output; the active generator does not");
        if (dimension.enableIgniter && (!igniterItem || !igniterModel))
            throw new IllegalArgumentException("enableIgniter requires a generator that emits complete portal igniter "
                    + "item Java and model output; the active generator does not");
    }

    private static String parseWorldGenType(@Nullable String input) {
        String value = input == null || input.isBlank() ? "normal" : input.trim();
        return switch (value.toLowerCase(Locale.ROOT).replace('-', '_').replace(' ', '_')) {
            case "normal", "normal_world_gen", "overworld" -> "Normal world gen";
            case "nether", "nether_like_gen", "the_nether" -> "Nether like gen";
            case "end", "end_like_gen", "the_end" -> "End like gen";
            case "void", "void_gen" -> "Void gen";
            default -> throw new IllegalArgumentException(
                    "worldGenType must be normal, nether, end, or void; got: " + input);
        };
    }

    private static String parseDefaultEffects(@Nullable String input) {
        String value = input == null || input.isBlank() ? "overworld" : input.trim();
        if ("nether".equalsIgnoreCase(value))
            value = "the_nether";
        if ("end".equalsIgnoreCase(value))
            value = "the_end";
        return validateChoice("defaultEffects", value, "overworld", DEFAULT_EFFECTS, false);
    }

    private static String normalizeInfiniburnTag(@Nullable String input) {
        String value = input == null || input.isBlank() ? "minecraft:infiniburn_overworld" : input.trim();
        if (value.startsWith("#"))
            throw new IllegalArgumentException("infiniburnTag must not include the leading '#'");
        if (!value.contains(":"))
            value = "minecraft:" + value;
        if (!value.matches("[a-z0-9_.-]+:[a-z0-9_./-]+"))
            throw new IllegalArgumentException("infiniburnTag must be a valid namespaced tag without '#': " + input);
        return value;
    }

    static List<BiomeEntry> parseBiomes(Workspace workspace, @Nullable List<String> rawBiomes,
            String field, boolean required) {
        if (rawBiomes == null || rawBiomes.isEmpty()) {
            if (required)
                throw new IllegalArgumentException(field + " must contain at least one biome");
            return new ArrayList<>();
        }
        List<BiomeEntry> result = new ArrayList<>();
        Set<String> unique = new HashSet<>();
        for (int i = 0; i < rawBiomes.size(); i++) {
            String normalized = normalizeBiomeReference(workspace, rawBiomes.get(i), field + "[" + i + "]");
            if (!unique.add(normalized))
                throw new IllegalArgumentException(field + " contains duplicate biome reference: " + normalized);
            result.add(new BiomeEntry(workspace, normalized));
        }
        return result;
    }

    private static String normalizeBiomeReference(Workspace workspace, @Nullable String rawInput, String field) {
        if (rawInput == null || rawInput.isBlank())
            throw new IllegalArgumentException(field + " must not be empty");
        String raw = rawInput.trim();
        if (raw.startsWith("#"))
            throw new IllegalArgumentException(field + " must reference individual biomes, not biome tags: " + raw);

        String candidate = raw;
        if (candidate.startsWith("CUSTOM:")) {
            String customName = candidate.substring("CUSTOM:".length());
            ModElement biome = findBiomeElement(workspace, customName);
            if (biome == null)
                throw new IllegalArgumentException(field + " references missing custom biome element: " + raw);
            return "CUSTOM:" + biome.getName();
        }
        boolean explicitVanillaNamespace = false;
        int separator = candidate.indexOf(':');
        if (separator >= 0) {
            String namespace = candidate.substring(0, separator);
            String path = candidate.substring(separator + 1);
            if ("custom".equalsIgnoreCase(namespace) || namespace.equalsIgnoreCase(workspace.getWorkspaceSettings().getModID())) {
                ModElement biome = findBiomeElement(workspace, path);
                if (biome == null)
                    throw new IllegalArgumentException(field + " references missing custom biome element: " + raw);
                return "CUSTOM:" + biome.getName();
            }
            if (!"minecraft".equalsIgnoreCase(namespace))
                throw new IllegalArgumentException(field + " does not support external biome references: " + raw);
            explicitVanillaNamespace = true;
            candidate = path;
        }

        if (!explicitVanillaNamespace) {
            ModElement customBiome = findBiomeElement(workspace, candidate);
            if (customBiome != null)
                return "CUSTOM:" + customBiome.getName();
        }
        for (DataListEntry entry : ElementUtil.loadAllBiomes(workspace)) {
            if (!entry.getName().startsWith("CUSTOM:") && entry.getName().equals(candidate)) {
                requireExplicitBiomeMapping(workspace, candidate, raw, field);
                return candidate;
            }
        }
        String reverseMapped = reverseMapVanillaBiome(workspace, candidate);
        if (reverseMapped != null)
            return reverseMapped;
        throw new IllegalArgumentException(field + " biome not found or unsupported in the active generator: " + raw);
    }

    // Vanilla biome names come from the generator-independent core datalist, but generation maps them
    // through the active generator's biome mapping, whose `_default` fallback silently rewrites unmapped
    // entries (for example pale_garden on Minecraft 1.21.1) to plains. When a biome mapping exists,
    // require an explicit non-empty entry so validation fails closed instead of certifying a silently
    // wrong biome restriction; generators without any biome mapping serialize names raw, so the
    // datalist-name check remains the only applicable validation there.
    private static void requireExplicitBiomeMapping(Workspace workspace, String candidate, String raw, String field) {
        Map<?, ?> biomeMappings = workspace.getGenerator().getMappings().getMapping("biomes");
        if (biomeMappings == null)
            return;
        Object mapped = biomeMappings.get(candidate);
        if (!(mapped instanceof String) || ((String) mapped).isBlank())
            throw new IllegalArgumentException(field + " biome is not supported by the active generator"
                    + " (it would fall back to the generator default biome during generation): " + raw);
    }

    private static @Nullable String reverseMapVanillaBiome(Workspace workspace, String candidate) {
        Map<?, ?> biomeMappings = workspace.getGenerator().getMappings().getMapping("biomes");
        if (biomeMappings == null)
            return null;
        for (DataListEntry entry : ElementUtil.loadAllBiomes(workspace)) {
            if (!entry.getName().startsWith("CUSTOM:") && candidate.equals(biomeMappings.get(entry.getName())))
                return entry.getName();
        }
        return null;
    }

    private static @Nullable ModElement findBiomeElement(Workspace workspace, String name) {
        for (ModElement element : workspace.getModElementsByType(ModElementType.BIOME)) {
            if (element.getName().equalsIgnoreCase(name) || element.getRegistryName().equalsIgnoreCase(name))
                return element;
        }
        return null;
    }

    static MItemBlock requiredBlock(Workspace workspace, @Nullable String input, @Nullable String defaultValue,
            String field) {
        String value = input == null || input.isBlank() ? defaultValue : input;
        if (value == null)
            throw new IllegalArgumentException(field + " must reference a block");
        MItemBlock block = blockReference(workspace, value, field);
        if (block == null)
            throw new IllegalArgumentException(field + " must reference a block");
        return block;
    }

    static MItemBlock requiredBlockOrAir(Workspace workspace, @Nullable String input, @Nullable String defaultValue,
            String field) {
        String value = input == null || input.isBlank() ? defaultValue : input;
        if (value == null)
            throw new IllegalArgumentException(field + " must reference a block");
        String normalized = normalizeBlockReference(workspace, value, field);
        if (normalized.isBlank() || "Blocks.AIR".equalsIgnoreCase(normalized))
            return new MItemBlock(workspace, "Blocks.AIR");
        MItemBlock block = blockReference(workspace, value, field);
        if (block == null)
            throw new IllegalArgumentException(field + " must reference a block");
        return block;
    }

    private static @Nullable MItemBlock blockReference(Workspace workspace, String input, String field) {
        String normalized = normalizeBlockReference(workspace, input, field);
        if (normalized.isBlank())
            throw new IllegalArgumentException(field + " must not reference air");
        if (normalized.startsWith("CUSTOM:"))
            return new MItemBlock(workspace, normalized);
        if (!normalized.startsWith("Blocks."))
            throw new IllegalArgumentException(field + " must reference a block, not an item: " + input);
        String registryName = mappedBlockRegistryName(workspace, normalized);
        if (registryName == null || registryName.isBlank())
            throw new IllegalArgumentException(field + " must reference a block supported by the active generator: "
                    + input + " (" + normalized + ")");
        String registryPath = registryName.toLowerCase(Locale.ROOT);
        if (registryPath.indexOf(':') >= 0)
            registryPath = registryPath.substring(registryPath.indexOf(':') + 1);
        if (Set.of("air", "cave_air", "void_air").contains(registryPath))
            throw new IllegalArgumentException(field + " must not reference air: " + input);
        if (registryName.startsWith("#"))
            throw new IllegalArgumentException(field + " must reference a concrete block, not wildcard/tag-mapped block: "
                    + input + " (" + normalized + ")");
        return new MItemBlock(workspace, normalized);
    }

    private static String normalizeBlockReference(Workspace workspace, String input, String field) {
        if (input == null || input.isBlank())
            throw new IllegalArgumentException(field + " must reference a block");
        String raw = input.trim();
        if (raw.startsWith("#") || raw.startsWith("TAG:"))
            throw new IllegalArgumentException(field + " must reference a concrete block, not a tag");
        if (raw.startsWith("EXTERNAL:"))
            throw new IllegalArgumentException(field + " does not support external block references: " + raw);
        Map<String, DataListEntry> blocksitems = DataListLoader.loadDataMap("blocksitems");
        if (raw.startsWith("CUSTOM:"))
            return canonicalCustomBlockReference(workspace, raw.substring("CUSTOM:".length()), field, raw);
        if (blocksitems != null && blocksitems.containsKey(raw)) {
            if (!raw.startsWith("Blocks."))
                throw new IllegalArgumentException(field + " must reference a block, not an item: " + input);
            return raw;
        }

        int namespaceSeparator = raw.indexOf(':');
        String namespace = namespaceSeparator >= 0 ? raw.substring(0, namespaceSeparator) : null;
        String nameOnly = namespaceSeparator >= 0 ? raw.substring(namespaceSeparator + 1) : raw;
        if ("custom".equalsIgnoreCase(namespace))
            return canonicalCustomBlockReference(workspace, nameOnly, field, raw);

        boolean workspaceReferenceAllowed = namespace == null
                || namespace.equalsIgnoreCase(workspace.getWorkspaceSettings().getModID());
        if (namespace != null && !workspaceReferenceAllowed && !"minecraft".equalsIgnoreCase(namespace))
            throw new IllegalArgumentException(field + " does not support external block references: " + raw);
        if (nameOnly.equalsIgnoreCase("air"))
            return "";

        if (workspaceReferenceAllowed) {
            ModElement modElement = findModElementAlias(workspace, nameOnly);
            if (modElement != null)
                return canonicalCustomBlockReference(workspace, modElement.getName(), field, raw);
            if (namespace != null)
                throw new IllegalArgumentException(field + " references missing custom element: " + raw);
        }
        boolean explicitVanillaNamespace = "minecraft".equalsIgnoreCase(namespace);

        String path = nameOnly;
        String upper = path.toUpperCase(Locale.ROOT).replace('.', '_');
        if (blocksitems != null) {
            NameMapper mapper = new NameMapper(workspace, "blocksitems");
            for (String key : blocksitems.keySet()) {
                if (!key.startsWith("Blocks."))
                    continue;
                String mappedId = mapper.getMapping(key, 1);
                if (mappedId != null && !mappedId.startsWith("#") && (path.equalsIgnoreCase(mappedId)
                        || ("minecraft:" + path).equalsIgnoreCase(mappedId)))
                    return key;
            }
            if (!explicitVanillaNamespace) {
                if (blocksitems.containsKey("Blocks." + upper))
                    return "Blocks." + upper;
                for (Map.Entry<String, DataListEntry> entry : blocksitems.entrySet()) {
                    String key = entry.getKey();
                    if (!key.startsWith("Blocks."))
                        continue;
                    DataListEntry dataListEntry = entry.getValue();
                    String readable = dataListEntry.getReadableName() == null ? ""
                            : dataListEntry.getReadableName().toLowerCase(Locale.ROOT).replace(' ', '_');
                    if (path.equalsIgnoreCase(dataListEntry.getName()) || path.equalsIgnoreCase(readable)
                            || path.equalsIgnoreCase(key.substring("Blocks.".length())))
                        return key;
                }
            }
        }
        try {
            String itemNormalized = BridgeGuiCreation.normalizeItemBlockReference(workspace, raw, field, true);
            if (itemNormalized.startsWith("Items."))
                throw new IllegalArgumentException(field + " must reference a block, not an item: " + raw);
        } catch (IllegalArgumentException e) {
            if (e.getMessage() != null && e.getMessage().contains("must reference a block, not an item"))
                throw e;
        }
        throw new IllegalArgumentException(field + " block reference not found: " + raw
                + "; use a Blocks.* datalist key, workspace block/fluid element name, or vanilla minecraft: block ID");
    }

    private static String canonicalCustomBlockReference(Workspace workspace, String elementName, String field,
            String raw) {
        String elementPart = elementName;
        String suffix = null;
        ModElement modElement = findModElementAlias(workspace, elementName);
        if (modElement == null) {
            int suffixSeparator = elementName.lastIndexOf('.');
            while (suffixSeparator >= 0 && modElement == null) {
                elementPart = elementName.substring(0, suffixSeparator);
                suffix = elementName.substring(suffixSeparator + 1);
                if (suffix.isEmpty())
                    throw new IllegalArgumentException(field + " has an empty custom block suffix: " + raw);
                modElement = findModElementAlias(workspace, elementPart);
                suffixSeparator = elementName.lastIndexOf('.', suffixSeparator - 1);
            }
        }
        if (modElement == null)
            throw new IllegalArgumentException(field + " references missing custom element: " + raw);
        if (modElement.getName().contains("."))
            throw new IllegalArgumentException(field + " does not support custom block elements with dotted names: "
                    + raw + "; MCreator's CUSTOM: reference mapping treats dots as block-variant separators");
        String wanted = "CUSTOM:" + modElement.getName() + (suffix == null ? "" : "." + suffix);
        boolean matchedWrongType = false;
        for (MCItem mcItem : providedMCItems(modElement)) {
            if (!wanted.equalsIgnoreCase(mcItem.getName()))
                continue;
            if ("block".equals(mcItem.getType()) || "block_without_item".equals(mcItem.getType()))
                return mcItem.getName();
            matchedWrongType = true;
        }
        if (matchedWrongType)
            throw new IllegalArgumentException(field + " custom reference has no block form: " + raw);
        if (suffix != null)
            throw new IllegalArgumentException(field + " references missing custom block suffix: " + raw);
        throw new IllegalArgumentException(field + " must reference a block-providing custom element: " + raw);
    }

    private static List<MCItem> providedMCItems(ModElement modElement) {
        if (modElement.getGeneratableElement() instanceof IMCItemProvider provider)
            return provider.providedMCItems();
        return modElement.getMCItems();
    }

    private static @Nullable ModElement findModElementAlias(Workspace workspace, String name) {
        ModElement modElement = workspace.getModElementByName(name);
        if (modElement == null)
            modElement = workspace.getModElementByName(toCamelCase(name));
        if (modElement == null) {
            for (ModElement candidate : workspace.getModElements()) {
                if (candidate.getRegistryName().equalsIgnoreCase(name)) {
                    modElement = candidate;
                    break;
                }
            }
        }
        return modElement;
    }

    private static String toCamelCase(String value) {
        if (value == null || value.isEmpty())
            return value;
        StringBuilder result = new StringBuilder();
        boolean capitalize = true;
        for (char c : value.toCharArray()) {
            if (c == '_' || c == ' ' || c == '-') {
                capitalize = true;
            } else {
                result.append(capitalize ? Character.toUpperCase(c) : Character.toLowerCase(c));
                capitalize = false;
            }
        }
        return result.toString();
    }

    private static int validateNoiseSize(String field, @Nullable Integer value, int defaultValue) {
        int result = value == null ? defaultValue : value;
        if (result != 1 && result != 2 && result != 4)
            throw new IllegalArgumentException(field + " must be one of 1, 2, or 4 to match MCreator dimension generation");
        return result;
    }

    private static @Nullable String mappedBlockRegistryName(Workspace workspace, String datalistKey) {
        Map<?, ?> mapping = workspace.getGenerator().getMappings().getMapping("blocksitems");
        if (mapping == null)
            return null;
        Object value = mapping.get(datalistKey);
        if (value instanceof List<?> values && values.size() > 1 && values.get(1) instanceof String listValue)
            return listValue;
        if (value instanceof String stringValue)
            return stringValue;
        return null;
    }

    private static List<GeneratorFile> dryRunDimensionGeneration(MCreator mcreator, Dimension dimension) {
        try {
            List<GeneratorFile> files = mcreator.getGenerator().generateElement(dimension, true, false);
            if (files.isEmpty())
                throw new IllegalArgumentException("The active generator emits no output for dimension elements");
            return files;
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalArgumentException("Dimension failed canonical generation preflight: " + e.getMessage(), e);
        }
    }

    private static void validateCustomEffectsSupport(ModElement modElement, Dimension dimension,
            List<GeneratorFile> previewFiles) {
        if (!dimension.useCustomEffects)
            return;
        boolean referencesCustomEffects = false;
        boolean emitsEffectsClass = false;
        String customEffectsId = dimension.getModElement().getWorkspace().getWorkspaceSettings().getModID() + ":"
                + modElement.getRegistryName();
        for (GeneratorFile file : previewFiles) {
            if ((modElement.getName() + "Dimension.java").equals(file.getFile().getName()))
                emitsEffectsClass = true;
            if (file.contents().contains("\"effects\"") && file.contents().contains(customEffectsId))
                referencesCustomEffects = true;
        }
        if (referencesCustomEffects && !emitsEffectsClass)
            throw new IllegalArgumentException("useCustomEffects requires a generator that emits and registers custom "
                    + "dimension effect Java output; the active generator output would reference unregistered effects");
    }


    private static void validateWorldgenOptionsSupported(Dimension dimension, List<GeneratorFile> previewFiles) {
        if (dimension.generateAquifers || !"Normal world gen".equals(dimension.worldGenType))
            return;
        for (GeneratorFile file : previewFiles) {
            if (file.contents().contains("\"aquifers_enabled\": true"))
                throw new IllegalArgumentException("generateAquifers=false is not supported by the active generator: "
                        + "its normal-world template always emits aquifers_enabled=true");
        }
    }

    private static void validateGeneratedDimensionOutputs(MCreator mcreator, Workspace workspace,
            List<GeneratorFile> previewFiles) {
        Set<String> newKeys = generatedFileKeys(previewFiles);
        for (ModElement existing : workspace.getModElementsByType(ModElementType.DIMENSION)) {
            if (!(existing.getGeneratableElement() instanceof Dimension existingDimension))
                continue;
            Set<String> existingKeys = new HashSet<>();
            for (File associatedFile : existing.getAssociatedFiles())
                existingKeys.add(generatedFileKey(associatedFile));
            try {
                existingKeys.addAll(generatedFileKeys(mcreator.getGenerator().generateElement(existingDimension, true, false)));
            } catch (Exception ignored) {
                // Broken pre-existing dimensions are handled by workspace validation; exact output collisions are still preflighted.
            }
            for (String candidateKey : newKeys) {
                if (existingKeys.contains(candidateKey))
                    throw new IllegalArgumentException("Generated dimension output collides with existing dimension element "
                            + existing.getName() + ": " + displayWorkspacePath(workspace, candidateKey));
            }
        }
        for (GeneratorFile file : previewFiles) {
            File target = file.getFile();
            if (target.exists())
                throw new IllegalArgumentException("Generated dimension output already exists and would be overwritten: "
                        + displayWorkspacePath(workspace, generatedFileKey(target)));
        }
    }

    private static void verifyGeneratedOutputs(List<GeneratorFile> previewFiles) throws IOException {
        for (GeneratorFile file : previewFiles) {
            File target = file.getFile();
            if (!target.isFile())
                throw new IllegalStateException("Generated dimension output was not written: " + target.getAbsolutePath());
            String actual = Files.readString(target.toPath());
            if (!generatedContentsEqual(file, actual))
                throw new IllegalStateException("Generated dimension output differs from canonical generation preview: "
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
            result.add(displayWorkspacePath(workspace, generatedFileKey(file.getFile())));
        return result;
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

    private static String validateChoice(String field, @Nullable String input, @Nullable String defaultValue,
            Set<String> valid, boolean caseInsensitive) {
        String value = input == null || input.isBlank() ? defaultValue : input.trim();
        if (value == null)
            throw new IllegalArgumentException(field + " must not be empty");
        if (valid.contains(value))
            return value;
        if (caseInsensitive) {
            for (String candidate : valid) {
                if (candidate.equalsIgnoreCase(value))
                    return candidate;
            }
        }
        throw new IllegalArgumentException(field + " must be one of " + valid + "; got: " + input);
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
        if (Double.isNaN(value) || Double.isInfinite(value) || value < min || value > max)
            throw new IllegalArgumentException(field + " must be a finite number between " + min + " and " + max);
        return value;
    }

    private static Color opaqueDimensionColor(int bits) {
        return new Color(bits & 0xffffff);
    }

    private static Color parseColorOrNull(@Nullable String raw, String field) {
        if (raw == null || raw.isBlank())
            return null;
        String value = raw.trim();
        try {
            if (value.startsWith("#")) {
                if (value.length() == 7)
                    return opaqueDimensionColor(Integer.parseInt(value.substring(1), 16));
                if (value.length() == 9)
                    return opaqueDimensionColor((int) Long.parseLong(value.substring(1), 16));
            } else if (value.startsWith("0x")) {
                String hex = value.substring(2);
                return hex.length() <= 6 ? opaqueDimensionColor(Integer.parseInt(hex, 16))
                        : opaqueDimensionColor((int) Long.parseLong(hex, 16));
            } else {
                return opaqueDimensionColor(Integer.parseInt(value));
            }
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid " + field + ": " + raw);
        }
        throw new IllegalArgumentException("Invalid " + field + ": " + raw);
    }
}
