package net.mcreator.MCreatorMCP.bridge;

import com.google.gson.JsonParser;
import net.mcreator.element.ModElementType;
import net.mcreator.element.parts.EntityEntry;
import net.mcreator.element.parts.MItemBlock;
import net.mcreator.element.parts.MobSpawnType;
import net.mcreator.element.parts.ParticleEntry;
import net.mcreator.element.parts.Sound;
import net.mcreator.element.types.Biome;
import net.mcreator.generator.GeneratorFile;
import net.mcreator.generator.GeneratorFlavor;
import net.mcreator.minecraft.DataListEntry;
import net.mcreator.minecraft.DataListLoader;
import net.mcreator.minecraft.ElementUtil;
import net.mcreator.minecraft.RegistryNameFixer;
import net.mcreator.ui.MCreator;
import net.mcreator.util.StringUtils;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.elements.ModElement;

import javax.annotation.Nullable;
import java.awt.Color;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Canonical schema-driven biome creation helper exposed through MCreator's built-in MCP.
 */
final class BridgeBiome {

    private static final Set<String> VILLAGE_TYPES = Set.of("none", "desert", "plains", "savanna", "snowy", "taiga");
    private static final Set<String> OCEAN_RUIN_TYPES = Set.of("NONE", "COLD", "WARM");
    private static final Set<String> RUINED_PORTAL_TYPES = Set.of("NONE", "STANDARD", "DESERT", "JUNGLE", "SWAMP",
            "MOUNTAIN", "OCEAN", "NETHER");
    private static final Set<String> VANILLA_TREE_TYPES = Set.of("Default", "Big trees", "Birch trees",
            "Savanna trees", "Mega pine trees", "Mega spruce trees");
    private static final Set<String> SPAWN_TYPES = Set.of("monster", "creature", "ambient", "axolotls",
            "undergroundWaterCreature", "waterCreature", "waterAmbient", "misc");

    private BridgeBiome() {
    }

    static Map<String, Object> createBiome(MCreator mcreator, CreateBiomeTool.Args input) throws Exception {
        return createBiome(mcreator, input, new ArrayList<>());
    }

    static Map<String, Object> createBiome(MCreator mcreator, CreateBiomeTool.Args input,
            List<BridgeElementCreation.CreatedElement> createdElements) throws Exception {
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.BIOME))
            throw new IllegalArgumentException("The active generator does not support biome elements");

        String elementName = BridgeElementCreation.prepareNewElement(mcreator, input.elementName, ModElementType.BIOME);
        ModElement modElement = new ModElement(workspace, elementName, ModElementType.BIOME);
        Biome biome = new Biome(modElement);

        biome.name = input.displayName == null || input.displayName.isBlank()
                ? StringUtils.machineToReadableName(elementName) : input.displayName.trim();
        biome.groundBlock = requiredBlock(workspace, input.groundBlock, "Blocks.GRASS", "groundBlock");
        biome.undergroundBlock = requiredBlock(workspace, input.undergroundBlock, "Blocks.DIRT#0", "undergroundBlock");
        biome.underwaterBlock = optionalBlock(workspace, input.underwaterBlock, "underwaterBlock");

        biome.airColor = parseColorOrNull(input.skyColor, "skyColor");
        biome.fogColor = parseColorOrNull(input.fogColor, "fogColor");
        biome.grassColor = parseColorOrNull(input.grassColor, "grassColor");
        biome.foliageColor = parseColorOrNull(input.foliageColor, "foliageColor");
        biome.dryFoliageColor = parseColorOrNull(input.dryFoliageColor, "dryFoliageColor");
        biome.waterColor = parseColorOrNull(input.waterColor, "waterColor");
        biome.waterFogColor = parseColorOrNull(input.waterFogColor, "waterFogColor");

        biome.rainingPossibility = validateDouble("rainingPossibility", input.rainingPossibility, 0.5, 0.0, 1.0);
        biome.temperature = validateDouble("temperature", input.temperature, 0.5, -1.0, 2.0);
        boolean standaloneDatapack = workspace.getGeneratorConfiguration().getGeneratorFlavor() == GeneratorFlavor.DATAPACK;
        if (standaloneDatapack && (Boolean.TRUE.equals(input.spawnBiome) || Boolean.TRUE.equals(input.spawnInCaves)
                || Boolean.TRUE.equals(input.spawnBiomeNether)))
            throw new IllegalArgumentException("spawnBiome/spawnInCaves/spawnBiomeNether cannot be true in standalone "
                    + "datapack generators because biome elements are not injected into vanilla dimensions; omit them or "
                    + "set them false and reference the biome from a dimension");
        biome.spawnBiome = !standaloneDatapack && (input.spawnBiome == null || input.spawnBiome);
        biome.spawnInCaves = !standaloneDatapack && Boolean.TRUE.equals(input.spawnInCaves);
        biome.spawnBiomeNether = !standaloneDatapack && Boolean.TRUE.equals(input.spawnBiomeNether);
        biome.genTemperature = climatePoint(input.genTemperature, biome.genTemperature, -2.0, 2.0, "genTemperature");
        biome.genHumidity = climatePoint(input.genHumidity, biome.genHumidity, -2.0, 2.0, "genHumidity");
        biome.genContinentalness = climatePoint(input.genContinentalness, biome.genContinentalness, -2.0, 2.0,
                "genContinentalness");
        biome.genErosion = climatePoint(input.genErosion, biome.genErosion, -2.0, 2.0, "genErosion");
        biome.genWeirdness = climatePoint(input.genWeirdness, biome.genWeirdness, -2.0, 2.0, "genWeirdness");
        biome.genDepth = climatePoint(input.genDepth, biome.genDepth, 0.0, 1.5, "genDepth");

        configureTrees(workspace, biome, input);
        if (input.defaultFeatures != null)
            biome.defaultFeatures = parseDefaultFeatures(workspace, input.defaultFeatures);

        biome.ambientSound = optionalSound(workspace, input.ambientSound, "ambientSound");
        biome.moodSound = optionalSound(workspace, input.moodSound, "moodSound");
        biome.moodSoundDelay = validateInt("moodSoundDelay", input.moodSoundDelay, 6000, 1, 30000);
        biome.additionsSound = optionalSound(workspace, input.additionsSound, "additionsSound");
        biome.music = optionalSound(workspace, input.music, "music");
        configureParticles(workspace, biome, input);

        applyStructureSpawns(biome, input.structures);
        biome.spawnEntries = parseSpawnEntries(workspace, input.spawnEntries);

        List<GeneratorFile> previewFiles = dryRunBiomeGeneration(mcreator, biome);
        validateCustomTreeDecoratorSupport(modElement, biome, previewFiles);
        validateGeneratedBiomeOutputs(mcreator, workspace, previewFiles);

        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("displayName", biome.name);
        extra.put("spawnBiome", biome.spawnBiome);
        extra.put("spawnInCaves", biome.spawnInCaves);
        extra.put("spawnBiomeNether", biome.spawnBiomeNether);
        extra.put("treesPerChunk", biome.treesPerChunk);
        extra.put("defaultFeatureCount", biome.defaultFeatures.size());
        extra.put("spawnEntryCount", biome.spawnEntries.size());
        extra.put("generatedOutputs", workspaceRelativePaths(workspace, previewFiles));
        Map<String, Object> result = BridgeElementCreation.storeNewElement(mcreator, modElement, biome, extra, createdElements);
        try {
            verifyGeneratedOutputs(previewFiles);
            return result;
        } catch (Exception e) {
            BridgeElementLifecycle.removeNewElementAndRestoreBase(mcreator, modElement, e);
            throw e;
        }
    }

    private static void configureTrees(Workspace workspace, Biome biome, CreateBiomeTool.Args input) {
        biome.treesPerChunk = validateInt("treesPerChunk", input.treesPerChunk, 1, 0, 64);
        String treeType = input.treeType == null || input.treeType.isBlank() ? "vanilla" : input.treeType.trim();
        boolean custom;
        if ("vanilla".equalsIgnoreCase(treeType))
            custom = false;
        else if ("custom".equalsIgnoreCase(treeType))
            custom = true;
        else
            throw new IllegalArgumentException("treeType must be vanilla or custom");
        biome.treeType = custom ? biome.TREES_CUSTOM : biome.TREES_VANILLA;
        biome.vanillaTreeType = validateChoice("vanillaTreeType", input.vanillaTreeType, "Default", VANILLA_TREE_TYPES,
                false);
        biome.minHeight = validateInt("minHeight", input.minHeight, 7, 0, 32);

        boolean hasCustomTreeInputs = input.treeStem != null || input.treeBranch != null || input.treeVines != null
                || input.treeFruits != null;
        if (!custom && hasCustomTreeInputs)
            throw new IllegalArgumentException("treeStem/treeBranch/treeVines/treeFruits require treeType=custom");
        if (custom && biome.treesPerChunk == 0)
            throw new IllegalArgumentException("treeType=custom requires treesPerChunk greater than 0");
        if (custom) {
            biome.treeStem = requiredBlock(workspace, input.treeStem, null, "treeStem");
            biome.treeBranch = requiredBlock(workspace, input.treeBranch, null, "treeBranch");
            biome.treeVines = optionalBlock(workspace, input.treeVines, "treeVines");
            biome.treeFruits = optionalBlock(workspace, input.treeFruits, "treeFruits");
        }
    }

    private static void configureParticles(Workspace workspace, Biome biome, CreateBiomeTool.Args input) {
        biome.spawnParticles = Boolean.TRUE.equals(input.spawnParticles);
        biome.particlesProbability = validateDouble("particlesProbability", input.particlesProbability, 0.5, 0.0, 100.0);
        if (!biome.spawnParticles) {
            if (input.particle != null && !input.particle.isBlank())
                throw new IllegalArgumentException("particle requires spawnParticles=true");
            return;
        }
        String normalized = normalizeMappableReference(workspace, input.particle, "particle",
                ElementUtil.loadAllParticles(workspace), "particles", 1, "particle");
        biome.particleToSpawn = new ParticleEntry(workspace, normalized);
    }

    private static void applyStructureSpawns(Biome biome, @Nullable CreateBiomeTool.StructureSpawnsSpec spec) {
        if (spec == null)
            return;
        if (spec.spawnStronghold != null)
            biome.spawnStronghold = spec.spawnStronghold;
        if (spec.spawnMineshaft != null)
            biome.spawnMineshaft = spec.spawnMineshaft;
        if (spec.spawnMineshaftMesa != null)
            biome.spawnMineshaftMesa = spec.spawnMineshaftMesa;
        if (spec.spawnPillagerOutpost != null)
            biome.spawnPillagerOutpost = spec.spawnPillagerOutpost;
        if (spec.villageType != null)
            biome.villageType = validateChoice("structures.villageType", spec.villageType, "none", VILLAGE_TYPES, true);
        if (spec.spawnWoodlandMansion != null)
            biome.spawnWoodlandMansion = spec.spawnWoodlandMansion;
        if (spec.spawnJungleTemple != null)
            biome.spawnJungleTemple = spec.spawnJungleTemple;
        if (spec.spawnDesertPyramid != null)
            biome.spawnDesertPyramid = spec.spawnDesertPyramid;
        if (spec.spawnSwampHut != null)
            biome.spawnSwampHut = spec.spawnSwampHut;
        if (spec.spawnIgloo != null)
            biome.spawnIgloo = spec.spawnIgloo;
        if (spec.spawnOceanMonument != null)
            biome.spawnOceanMonument = spec.spawnOceanMonument;
        if (spec.spawnShipwreck != null)
            biome.spawnShipwreck = spec.spawnShipwreck;
        if (spec.spawnShipwreckBeached != null)
            biome.spawnShipwreckBeached = spec.spawnShipwreckBeached;
        if (spec.spawnBuriedTreasure != null)
            biome.spawnBuriedTreasure = spec.spawnBuriedTreasure;
        if (spec.oceanRuinType != null)
            biome.oceanRuinType = validateChoice("structures.oceanRuinType", spec.oceanRuinType, "NONE",
                    OCEAN_RUIN_TYPES, false);
        if (spec.spawnNetherBridge != null)
            biome.spawnNetherBridge = spec.spawnNetherBridge;
        if (spec.spawnNetherFossil != null)
            biome.spawnNetherFossil = spec.spawnNetherFossil;
        if (spec.spawnBastionRemnant != null)
            biome.spawnBastionRemnant = spec.spawnBastionRemnant;
        if (spec.spawnEndCity != null)
            biome.spawnEndCity = spec.spawnEndCity;
        if (spec.spawnRuinedPortal != null)
            biome.spawnRuinedPortal = validateChoice("structures.spawnRuinedPortal", spec.spawnRuinedPortal, "NONE",
                    RUINED_PORTAL_TYPES, false);
    }

    private static List<Biome.SpawnEntry> parseSpawnEntries(Workspace workspace,
            @Nullable List<CreateBiomeTool.SpawnEntrySpec> specs) {
        List<Biome.SpawnEntry> result = new ArrayList<>();
        if (specs == null)
            return result;
        Set<String> unique = new HashSet<>();
        for (int i = 0; i < specs.size(); i++) {
            CreateBiomeTool.SpawnEntrySpec spec = specs.get(i);
            if (spec == null)
                throw new IllegalArgumentException("spawnEntries[" + i + "] must not be null");
            String field = "spawnEntries[" + i + "]";
            String entity = normalizeMappableReference(workspace, spec.entity, field + ".entity",
                    ElementUtil.loadAllSpawnableEntities(workspace), "entities", 2, "entity");
            String spawnType = validateChoice(field + ".spawnType", spec.spawnType, null, SPAWN_TYPES, true);
            int weight = validateInt(field + ".weight", spec.weight, 20, 1, 1000);
            int minGroup = validateInt(field + ".minGroup", spec.minGroup, 4, 1, 128);
            int maxGroup = validateInt(field + ".maxGroup", spec.maxGroup, 4, 1, 128);
            if (minGroup > maxGroup)
                throw new IllegalArgumentException(field + ".minGroup must be less than or equal to maxGroup");
            if (!unique.add(entity + "|" + spawnType))
                throw new IllegalArgumentException(field + " duplicates the same entity and spawn category: " + entity);

            Biome.SpawnEntry entry = new Biome.SpawnEntry();
            entry.entity = new EntityEntry(workspace, entity);
            entry.spawnType = new MobSpawnType(workspace, spawnType);
            entry.weight = weight;
            entry.minGroup = minGroup;
            entry.maxGroup = maxGroup;
            result.add(entry);
        }
        return result;
    }

    private static List<String> parseDefaultFeatures(Workspace workspace, List<String> rawFeatures) {
        List<DataListEntry> entries = new ArrayList<>(DataListLoader.loadDataList("defaultfeatures"));
        List<String> result = new ArrayList<>();
        Set<String> unique = new LinkedHashSet<>();
        for (int i = 0; i < rawFeatures.size(); i++) {
            String raw = rawFeatures.get(i);
            String field = "defaultFeatures[" + i + "]";
            if (raw == null || raw.isBlank())
                throw new IllegalArgumentException(field + " must not be empty");
            String match = null;
            for (DataListEntry entry : entries) {
                if (entry.getName().equals(raw.trim()) && entry.isSupportedInWorkspace(workspace))
                    match = entry.getName();
            }
            if (match == null) {
                for (DataListEntry entry : entries) {
                    if (entry.getName().equalsIgnoreCase(raw.trim()) && entry.isSupportedInWorkspace(workspace))
                        match = entry.getName();
                }
            }
            if (match == null)
                throw new IllegalArgumentException(field + " default feature is not supported by the active generator: " + raw);
            if (!unique.add(match))
                throw new IllegalArgumentException("defaultFeatures contains duplicate feature: " + match);
            result.add(match);
        }
        return result;
    }

    private static MItemBlock requiredBlock(Workspace workspace, @Nullable String input, @Nullable String defaultValue,
            String field) {
        String value = input == null || input.isBlank() ? defaultValue : input;
        if (value == null)
            throw new IllegalArgumentException(field + " must reference a block");
        MItemBlock block = blockReference(workspace, value, field);
        if (block == null)
            throw new IllegalArgumentException(field + " must reference a block");
        return block;
    }

    private static @Nullable MItemBlock optionalBlock(Workspace workspace, @Nullable String input, String field) {
        if (input == null || input.isBlank())
            return null;
        return blockReference(workspace, input, field);
    }

    private static @Nullable MItemBlock blockReference(Workspace workspace, String input, String field) {
        String normalized = BridgeGuiCreation.normalizeItemBlockReference(workspace, input, field, true);
        if (normalized.isBlank())
            throw new IllegalArgumentException(field + " must not reference air");
        if (normalized.startsWith("TAG:"))
            throw new IllegalArgumentException(field + " must reference a concrete block, not a tag");
        if (normalized.startsWith("CUSTOM:")) {
            String name = normalized.substring("CUSTOM:".length());
            ModElement element = workspace.getModElementByName(name);
            if (element != null) {
                try {
                    if (element.getBaseTypesProvided().contains(net.mcreator.element.BaseType.BLOCK))
                        return new MItemBlock(workspace, normalized);
                } catch (Exception ignored) {
                }
            }
            throw new IllegalArgumentException(field + " must reference a block-providing custom element: " + input);
        }
        if (!normalized.startsWith("Blocks."))
            throw new IllegalArgumentException(field + " must reference a block, not an item: " + input);
        String registryName = mappedBlockRegistryName(workspace, normalized);
        if (registryName == null || registryName.isBlank())
            throw new IllegalArgumentException(field + " must reference a block supported by the active generator: "
                    + input + " (" + normalized + ")");
        if (registryName.startsWith("#"))
            throw new IllegalArgumentException(field + " must reference a concrete block, not wildcard/tag-mapped block: "
                    + input + " (" + normalized + ")");
        return new MItemBlock(workspace, normalized);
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

    private static @Nullable Sound optionalSound(Workspace workspace, @Nullable String input, String field) {
        if (input == null || input.isBlank())
            return null;
        String normalized = normalizeMappableReference(workspace, input, field, ElementUtil.loadAllSounds(workspace),
                "sounds", 0, "sound");
        return new Sound(workspace, normalized);
    }

    static String normalizeMappableReference(Workspace workspace, @Nullable String rawInput, String field,
            List<DataListEntry> entries, String mappingSource, int registryIndex, String noun) {
        if (rawInput == null || rawInput.isBlank())
            throw new IllegalArgumentException(field + " must not be empty");
        String raw = rawInput.trim();
        if (raw.startsWith("CUSTOM:")) {
            String custom = raw.substring("CUSTOM:".length());
            String customReference = findCustomReference(entries, custom);
            if (customReference != null)
                return customReference;
            throw new IllegalArgumentException(field + " references missing custom " + noun + ": " + rawInput);
        }

        String candidate = raw;
        int separator = candidate.indexOf(':');
        if (separator >= 0) {
            String namespace = candidate.substring(0, separator);
            String path = candidate.substring(separator + 1);
            if ("custom".equalsIgnoreCase(namespace) || namespace.equalsIgnoreCase(workspace.getWorkspaceSettings().getModID())) {
                String customReference = findCustomReference(entries, path);
                if (customReference != null)
                    return customReference;
                throw new IllegalArgumentException(field + " references missing custom " + noun + ": " + rawInput);
            }
            if (!"minecraft".equalsIgnoreCase(namespace))
                throw new IllegalArgumentException(field + " does not support external " + noun + " references: " + rawInput);
            candidate = path;
        }

        for (DataListEntry entry : entries) {
            if (!entry.getName().startsWith("CUSTOM:") && entry.getName().equalsIgnoreCase(candidate))
                return entry.getName();
        }
        String reverse = reverseMappedDataListKey(workspace, entries, mappingSource, registryIndex, candidate);
        if (reverse != null)
            return reverse;
        for (DataListEntry entry : entries) {
            if (entry.getName().startsWith("CUSTOM:"))
                continue;
            String readable = entry.getReadableName() == null ? ""
                    : entry.getReadableName().toLowerCase(Locale.ROOT).replace(' ', '_');
            if (!readable.isEmpty() && candidate.equalsIgnoreCase(readable))
                return entry.getName();
        }
        throw new IllegalArgumentException(field + " " + noun + " reference not found or unsupported in the active generator: "
                + rawInput);
    }

    private static @Nullable String findCustomReference(List<DataListEntry> entries, String reference) {
        for (DataListEntry entry : entries) {
            if (entry.getName().equalsIgnoreCase("CUSTOM:" + reference))
                return entry.getName();
        }
        for (DataListEntry entry : entries) {
            if (!entry.getName().startsWith("CUSTOM:"))
                continue;
            if (entry instanceof DataListEntry.Custom custom
                    && entry.getName().equals("CUSTOM:" + custom.getModElement().getName())
                    && custom.getModElement().getRegistryName().equalsIgnoreCase(reference))
                return entry.getName();
            String elementName = entry.getName().substring("CUSTOM:".length());
            if (RegistryNameFixer.fromCamelCase(elementName).equalsIgnoreCase(reference))
                return entry.getName();
        }
        return null;
    }

    private static @Nullable String reverseMappedDataListKey(Workspace workspace, List<DataListEntry> entries,
            String mappingSource, int registryIndex, String path) {
        Map<?, ?> mapping = workspace.getGenerator().getMappings().getMapping(mappingSource);
        if (mapping == null)
            return null;
        Set<String> validKeys = new HashSet<>();
        for (DataListEntry entry : entries)
            validKeys.add(entry.getName());
        for (Map.Entry<?,?> mapEntry : mapping.entrySet()) {
            if (!(mapEntry.getKey() instanceof String key) || !validKeys.contains(key))
                continue;
            Object value = mapEntry.getValue();
            String mapped = null;
            if (value instanceof List<?> values && values.size() > registryIndex && values.get(registryIndex) instanceof String listValue)
                mapped = listValue;
            else if (registryIndex == 0 && value instanceof String stringValue)
                mapped = stringValue;
            if (mapped != null && (path.equalsIgnoreCase(mapped) || ("minecraft:" + path).equalsIgnoreCase(mapped)))
                return key;
        }
        return null;
    }

    private static Biome.ClimatePoint climatePoint(@Nullable CreateBiomeTool.ClimatePointSpec spec,
            Biome.ClimatePoint defaultValue, double minAllowed, double maxAllowed, String field) {
        if (spec == null)
            return defaultValue;
        if (spec.min == null || spec.max == null)
            throw new IllegalArgumentException(field + " requires both min and max");
        double min = validateDouble(field + ".min", spec.min, defaultValue.min, minAllowed, maxAllowed);
        double max = validateDouble(field + ".max", spec.max, defaultValue.max, minAllowed, maxAllowed);
        if (min > max)
            throw new IllegalArgumentException(field + ".min must be less than or equal to max");
        return new Biome.ClimatePoint(min, max);
    }

    private static List<GeneratorFile> dryRunBiomeGeneration(MCreator mcreator, Biome biome) {
        try {
            List<GeneratorFile> files = mcreator.getGenerator().generateElement(biome, true, false);
            if (files.isEmpty())
                throw new IllegalArgumentException("The active generator emits no output for biome elements");
            return files;
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalArgumentException("Biome failed canonical generation preflight: " + e.getMessage(), e);
        }
    }

    private static void validateCustomTreeDecoratorSupport(ModElement modElement, Biome biome,
            List<GeneratorFile> previewFiles) {
        if (!biome.hasFruits() && !biome.hasVines())
            return;
        Set<String> fileNames = new HashSet<>();
        for (GeneratorFile file : previewFiles)
            fileNames.add(file.getFile().getName());
        if (biome.hasFruits() && !fileNames.contains(modElement.getName() + "FruitDecorator.java"))
            throw new IllegalArgumentException("treeFruits requires a generator that emits and registers custom tree "
                    + "decorator types; the active generator output would reference an unregistered decorator");
        if (biome.hasVines() && (!fileNames.contains(modElement.getName() + "TrunkDecorator.java")
                || !fileNames.contains(modElement.getName() + "LeaveDecorator.java")))
            throw new IllegalArgumentException("treeVines requires a generator that emits and registers custom tree "
                    + "decorator types; the active generator output would reference unregistered decorators");
    }

    private static void validateGeneratedBiomeOutputs(MCreator mcreator, Workspace workspace,
            List<GeneratorFile> previewFiles) {
        Set<String> newKeys = generatedFileKeys(previewFiles);
        for (ModElement existing : workspace.getModElementsByType(ModElementType.BIOME)) {
            if (!(existing.getGeneratableElement() instanceof Biome existingBiome))
                continue;
            Set<String> existingKeys = new HashSet<>();
            for (File associatedFile : existing.getAssociatedFiles())
                existingKeys.add(generatedFileKey(associatedFile));
            try {
                existingKeys.addAll(generatedFileKeys(mcreator.getGenerator().generateElement(existingBiome, true, false)));
            } catch (Exception ignored) {
                // Broken pre-existing biomes are handled by workspace validation; exact output collisions are still preflighted.
            }
            for (String candidateKey : newKeys) {
                if (existingKeys.contains(candidateKey))
                    throw new IllegalArgumentException("Generated biome output collides with existing biome element "
                            + existing.getName() + ": " + displayWorkspacePath(workspace, candidateKey));
            }
        }
        for (GeneratorFile file : previewFiles) {
            File target = file.getFile();
            if (target.exists())
                throw new IllegalArgumentException("Generated biome output already exists and would be overwritten: "
                        + displayWorkspacePath(workspace, generatedFileKey(target)));
        }
    }

    private static void verifyGeneratedOutputs(List<GeneratorFile> previewFiles) throws IOException {
        for (GeneratorFile file : previewFiles) {
            File target = file.getFile();
            if (!target.isFile())
                throw new IllegalStateException("Generated biome output was not written: " + target.getAbsolutePath());
            String actual = Files.readString(target.toPath());
            if (!generatedContentsEqual(file, actual))
                throw new IllegalStateException("Generated biome output differs from canonical generation preview: "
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

    private static Color opaqueBiomeColor(int bits) {
        return new Color(bits & 0xffffff);
    }

    private static Color parseColorOrNull(@Nullable String raw, String field) {
        if (raw == null || raw.isBlank())
            return null;
        String value = raw.trim();
        try {
            if (value.startsWith("#")) {
                if (value.length() == 7)
                    return opaqueBiomeColor(Integer.parseInt(value.substring(1), 16));
                if (value.length() == 9)
                    return opaqueBiomeColor((int) Long.parseLong(value.substring(1), 16));
            } else if (value.startsWith("0x")) {
                String hex = value.substring(2);
                return hex.length() <= 6 ? opaqueBiomeColor(Integer.parseInt(hex, 16))
                        : opaqueBiomeColor((int) Long.parseLong(hex, 16));
            } else {
                return opaqueBiomeColor(Integer.parseInt(value));
            }
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid " + field + ": " + raw);
        }
        throw new IllegalArgumentException("Invalid " + field + ": " + raw);
    }
}
