package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.element.ModElementType;
import net.mcreator.generator.GeneratorFlavor;
import net.mcreator.element.parts.BiomeEntry;
import net.mcreator.element.parts.TextureHolder;
import net.mcreator.element.types.Biome;
import net.mcreator.element.types.Dimension;
import net.mcreator.element.types.Feature;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.workspace.resources.TextureType;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.elements.ModElement;

import javax.annotation.Nullable;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Atomic composition of a custom biome, portal-enabled dimension, and biome-restricted decorative feature.
 */
final class BridgeDimensionRealm {

    private BridgeDimensionRealm() {
    }

    static Map<String, Object> createDimensionRealm(MCreator mcreator, CreateDimensionRealmTool.Args input)
            throws Exception {
        if (input == null)
            throw new IllegalArgumentException("Input must not be null");
        Workspace workspace = mcreator.getWorkspace();
        requireCovered(mcreator, ModElementType.BIOME, "biome");
        requireCovered(mcreator, ModElementType.DIMENSION, "dimension");
        if (mcreator.getGeneratorConfiguration().getGeneratorFlavor().getBaseLanguage() != GeneratorFlavor.BaseLanguage.JAVA)
            throw new IllegalArgumentException("mcpext_create_dimension_realm requires a Java mod generator because "
                    + "the composed realm includes a custom portal and igniter");
        boolean includeFeature = input.includeFeature == null || input.includeFeature;
        if (includeFeature)
            requireCovered(mcreator, ModElementType.FEATURE, "feature");
        String worldGenType = normalizeWorldGenType(input.worldGenType);
        validateInputConsistency(mcreator, input, includeFeature);
        if (includeFeature)
            validateFeatureApplicability(workspace, input, worldGenType);

        String realmName = BridgeOreMaterial.normalizeMaterialBaseName(requireText(input.realmName, "realmName"));
        Names names = Names.resolve(mcreator, realmName, input, includeFeature);
        validateTexture(workspace, input.portalTexture, TextureType.BLOCK, "portalTexture");
        validateTexture(workspace, input.igniterTexture, TextureType.ITEM, "igniterTexture");

        CreateBiomeTool.Args biomeArgs = new CreateBiomeTool.Args();
        biomeArgs.elementName = names.biomeName();
        biomeArgs.displayName = input.biomeDisplayName;
        biomeArgs.groundBlock = input.groundBlock;
        biomeArgs.undergroundBlock = input.undergroundBlock;
        biomeArgs.underwaterBlock = input.underwaterBlock;
        biomeArgs.skyColor = input.skyColor;
        biomeArgs.fogColor = input.fogColor;
        biomeArgs.grassColor = input.grassColor;
        biomeArgs.foliageColor = input.foliageColor;
        biomeArgs.waterColor = input.waterColor;
        biomeArgs.waterFogColor = input.waterFogColor;
        biomeArgs.rainingPossibility = input.rainingPossibility;
        biomeArgs.temperature = input.temperature;
        biomeArgs.spawnBiome = Boolean.TRUE.equals(input.spawnBiomeInOverworld);
        biomeArgs.spawnInCaves = Boolean.TRUE.equals(input.spawnBiomeInCaves);
        biomeArgs.spawnBiomeNether = Boolean.TRUE.equals(input.spawnBiomeInNether);
        biomeArgs.treesPerChunk = input.treesPerChunk == null ? 0 : input.treesPerChunk;
        biomeArgs.defaultFeatures = input.defaultFeatures;
        biomeArgs.spawnParticles = inferredSpawnParticles(input);
        biomeArgs.particle = input.particle;
        biomeArgs.particlesProbability = input.particlesProbability;

        CreateBlockFeatureTool.Args featureArgs = null;
        if (includeFeature) {
            featureArgs = new CreateBlockFeatureTool.Args();
            featureArgs.elementName = names.featureName();
            featureArgs.featureType = input.featureType == null || input.featureType.isBlank()
                    ? "block_column" : input.featureType;
            featureArgs.block = input.featureBlock == null || input.featureBlock.isBlank()
                    ? "minecraft:glowstone" : input.featureBlock;
            featureArgs.countPerChunk = input.featureCountPerChunk == null ? 16 : input.featureCountPerChunk;
            featureArgs.minY = input.featureMinY == null ? 64 : input.featureMinY;
            featureArgs.maxY = input.featureMaxY == null ? 96 : input.featureMaxY;
            featureArgs.heightDistribution = input.featureHeightDistribution;
            featureArgs.generationStep = input.featureGenerationStep == null || input.featureGenerationStep.isBlank()
                    ? "VEGETAL_DECORATION" : input.featureGenerationStep;
            featureArgs.restrictionBiomes = List.of("CUSTOM:" + names.biomeName());
            featureArgs.scheduleTick = input.featureScheduleTick;
            featureArgs.columnHeight = input.featureColumnHeight;
            featureArgs.direction = input.featureDirection;
            featureArgs.prioritizeTip = input.featurePrioritizeTip;
        }

        boolean customEffects = input.useCustomEffects == null || input.useCustomEffects;
        CreateDimensionTool.Args dimensionArgs = new CreateDimensionTool.Args();
        dimensionArgs.elementName = names.dimensionName();
        dimensionArgs.worldGenType = worldGenType;
        dimensionArgs.mainFillerBlock = input.mainFillerBlock == null || input.mainFillerBlock.isBlank()
                ? "minecraft:end_stone" : input.mainFillerBlock;
        dimensionArgs.fluidBlock = input.fluidBlock;
        dimensionArgs.biomes = List.of("CUSTOM:" + names.biomeName());
        Integer seaLevel = input.seaLevel;
        if (seaLevel == null && "Void gen".equals(worldGenType))
            seaLevel = -1024;
        dimensionArgs.seaLevel = seaLevel;
        dimensionArgs.useCustomEffects = customEffects;
        dimensionArgs.defaultEffects = input.defaultEffects;
        dimensionArgs.hasClouds = input.hasClouds;
        dimensionArgs.cloudHeight = input.cloudHeight;
        dimensionArgs.skyType = input.skyType;
        dimensionArgs.airColor = customEffects
                ? (input.airColor == null || input.airColor.isBlank() ? "#1d0b33" : input.airColor) : null;
        dimensionArgs.sunHeightAffectsFog = input.sunHeightAffectsFog;
        dimensionArgs.hasFog = input.hasFog;
        dimensionArgs.canRespawnHere = input.canRespawnHere;
        dimensionArgs.ambientLight = input.ambientLight;
        dimensionArgs.doesWaterVaporize = input.doesWaterVaporize;
        dimensionArgs.hasFixedTime = input.hasFixedTime;
        dimensionArgs.fixedTimeValue = input.fixedTimeValue;
        dimensionArgs.coordinateScale = input.coordinateScale;
        dimensionArgs.bedWorks = input.bedWorks;
        dimensionArgs.hasSkyLight = input.hasSkyLight == null ? true : input.hasSkyLight;
        dimensionArgs.enablePortal = true;
        dimensionArgs.enableIgniter = true;
        dimensionArgs.portalFrame = input.portalFrame;
        dimensionArgs.igniterName = input.igniterName;
        dimensionArgs.igniterRarity = input.igniterRarity == null || input.igniterRarity.isBlank()
                ? "RARE" : input.igniterRarity;
        dimensionArgs.portalLuminance = input.portalLuminance;
        dimensionArgs.portalParticle = input.portalParticle;
        dimensionArgs.portalSound = input.portalSound;
        dimensionArgs.portalTexture = input.portalTexture;
        dimensionArgs.igniterTexture = input.igniterTexture;

        List<BridgeElementCreation.CreatedElement> createdElements = new ArrayList<>();
        Map<String, Object> biomeResult;
        Map<String, Object> featureResult = null;
        Map<String, Object> dimensionResult;
        try {
            biomeResult = BridgeBiome.createBiome(mcreator, biomeArgs, createdElements);
            if (includeFeature)
                featureResult = BridgeBlockFeature.createBlockFeature(mcreator, featureArgs, createdElements);
            dimensionResult = BridgeDimension.createDimension(mcreator, dimensionArgs, createdElements);
            verifyRealm(workspace, names, includeFeature);

            String modid = workspace.getWorkspaceSettings().getModID();
            ModElement biomeElement = workspace.getModElementByName(names.biomeName());
            ModElement dimensionElement = workspace.getModElementByName(names.dimensionName());
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("created", true);
            result.put("atomicRollback", true);
            result.put("realmName", realmName);
            result.put("biomeElementName", names.biomeName());
            result.put("biomeId", modid + ":" + biomeElement.getRegistryName());
            result.put("dimensionElementName", names.dimensionName());
            result.put("dimensionId", modid + ":" + dimensionElement.getRegistryName());
            result.put("featureElementName", includeFeature ? names.featureName() : null);
            if (includeFeature) {
                ModElement featureElement = workspace.getModElementByName(names.featureName());
                result.put("featureId", modid + ":" + featureElement.getRegistryName());
            }
            result.put("includeFeature", includeFeature);
            result.put("portalEnabled", true);
            result.put("igniterEnabled", true);
            result.put("compositionVerified", true);
            result.put("biome", biomeResult);
            if (featureResult != null)
                result.put("feature", featureResult);
            result.put("dimension", dimensionResult);
            return result;
        } catch (Exception e) {
            BridgeBossEncounter.rollbackCreatedElements(mcreator, createdElements, e);
            throw new IllegalStateException("Dimension realm creation failed; composed rollback completed: "
                    + e.getMessage(), e);
        }
    }

    private record Names(String dimensionName, String biomeName, @Nullable String featureName) {
        static Names resolve(MCreator mcreator, String realmName, CreateDimensionRealmTool.Args input,
                boolean includeFeature) {
            String dimensionName = uniqueElement(mcreator, defaulted(input.dimensionName, realmName),
                    ModElementType.DIMENSION, "dimensionName");
            String biomeName = uniqueElement(mcreator, defaulted(input.biomeName, realmName + "Biome"),
                    ModElementType.BIOME, "biomeName");
            String featureName = includeFeature ? uniqueElement(mcreator, defaulted(input.featureName, realmName + "Feature"),
                    ModElementType.FEATURE, "featureName") : null;
            Set<String> distinct = new HashSet<>();
            for (String name : featureName == null ? List.of(dimensionName, biomeName)
                    : List.of(dimensionName, biomeName, featureName)) {
                if (!distinct.add(name.toLowerCase(Locale.ROOT)))
                    throw new IllegalArgumentException("Dimension realm element names must be distinct; duplicate: " + name);
            }
            return new Names(dimensionName, biomeName, featureName);
        }
    }

    private static void validateInputConsistency(MCreator mcreator, CreateDimensionRealmTool.Args input,
            boolean includeFeature) {
        if (!includeFeature) {
            rejectIgnored(input.featureName, "featureName", "includeFeature");
            rejectIgnored(input.featureType, "featureType", "includeFeature");
            rejectIgnored(input.featureBlock, "featureBlock", "includeFeature");
            rejectIgnored(input.featureCountPerChunk, "featureCountPerChunk", "includeFeature");
            rejectIgnored(input.featureMinY, "featureMinY", "includeFeature");
            rejectIgnored(input.featureMaxY, "featureMaxY", "includeFeature");
            rejectIgnored(input.featureHeightDistribution, "featureHeightDistribution", "includeFeature");
            rejectIgnored(input.featureGenerationStep, "featureGenerationStep", "includeFeature");
            rejectIgnored(input.featureScheduleTick, "featureScheduleTick", "includeFeature");
            rejectIgnored(input.featureColumnHeight, "featureColumnHeight", "includeFeature");
            rejectIgnored(input.featureDirection, "featureDirection", "includeFeature");
            rejectIgnored(input.featurePrioritizeTip, "featurePrioritizeTip", "includeFeature");
        }
        boolean customEffects = input.useCustomEffects == null || input.useCustomEffects;
        if (customEffects) {
            if (input.defaultEffects != null)
                throw new IllegalArgumentException("defaultEffects is ignored when useCustomEffects=true");
        } else {
            rejectIgnored(input.hasClouds, "hasClouds", "useCustomEffects");
            rejectIgnored(input.cloudHeight, "cloudHeight", "useCustomEffects");
            rejectIgnored(input.skyType, "skyType", "useCustomEffects");
            rejectIgnored(input.airColor, "airColor", "useCustomEffects");
            rejectIgnored(input.sunHeightAffectsFog, "sunHeightAffectsFog", "useCustomEffects");
            rejectIgnored(input.hasFog, "hasFog", "useCustomEffects");
        }
        if (!Boolean.TRUE.equals(input.hasFixedTime) && input.fixedTimeValue != null)
            throw new IllegalArgumentException("fixedTimeValue requires hasFixedTime=true");
        if (Boolean.TRUE.equals(input.hasFixedTime) && usesTimelineDimensionEffects(mcreator)) {
            if (customEffects) {
                String skyType = normalizeSkyType(input.skyType);
                if (!"NORMAL".equals(skyType))
                    throw new IllegalArgumentException("hasFixedTime cannot be honored when useCustomEffects=true and skyType is "
                            + skyType + " on Minecraft 26.3+ generators; use skyType NORMAL or omit hasFixedTime");
            } else {
                String defaultEffects = normalizeDefaultEffects(input.defaultEffects);
                if (!"overworld".equals(defaultEffects))
                    throw new IllegalArgumentException("hasFixedTime cannot be honored when defaultEffects is " + defaultEffects
                            + " on Minecraft 26.3+ generators because the built-in effects define their own fixed timeline; "
                            + "use defaultEffects=overworld or compatible custom effects");
            }
        }
        boolean spawnParticles = inferredSpawnParticles(input);
        if (!spawnParticles && input.particlesProbability != null)
            throw new IllegalArgumentException("particlesProbability requires spawnParticles=true or particle");
        if (Boolean.FALSE.equals(input.spawnParticles) && input.particle != null && !input.particle.isBlank())
            throw new IllegalArgumentException("particle requires spawnParticles=true");
    }

    private static boolean inferredSpawnParticles(CreateDimensionRealmTool.Args input) {
        if (input.spawnParticles != null)
            return input.spawnParticles;
        return input.particle != null && !input.particle.isBlank();
    }

    private static boolean usesTimelineDimensionEffects(MCreator mcreator) {
        String version = mcreator.getGeneratorConfiguration().getGeneratorMinecraftVersion();
        int separator = version.indexOf('.');
        try {
            int major = Integer.parseInt(separator < 0 ? version : version.substring(0, separator));
            return major >= 26;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private static String normalizeSkyType(@Nullable String input) {
        String value = input == null || input.isBlank() ? "NORMAL" : input.trim()
                .toUpperCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
        if (!Set.of("NORMAL", "NONE", "END").contains(value))
            throw new IllegalArgumentException("skyType must be one of NORMAL, NONE, END; got: " + input);
        return value;
    }

    private static String normalizeDefaultEffects(@Nullable String input) {
        String value = input == null || input.isBlank() ? "overworld" : input.trim().toLowerCase(Locale.ROOT);
        if ("nether".equals(value))
            value = "the_nether";
        if ("end".equals(value))
            value = "the_end";
        if (!Set.of("overworld", "the_nether", "the_end").contains(value))
            throw new IllegalArgumentException("defaultEffects must be one of overworld, the_nether, the_end; got: " + input);
        return value;
    }

    private static void validateFeatureApplicability(Workspace workspace, CreateDimensionRealmTool.Args input,
            String worldGenType) {
        String featureType = input.featureType == null || input.featureType.isBlank()
                ? "block_column" : input.featureType.trim().toLowerCase(Locale.ROOT);
        if (!Set.of("simple_block", "block_column").contains(featureType))
            throw new IllegalArgumentException("featureType must be one of simple_block, block_column; got: "
                    + input.featureType);
        if ("simple_block".equals(featureType)) {
            if (input.featureColumnHeight != null)
                throw new IllegalArgumentException("featureColumnHeight applies only when featureType is block_column");
            if (input.featureDirection != null)
                throw new IllegalArgumentException("featureDirection applies only when featureType is block_column");
            if (input.featurePrioritizeTip != null)
                throw new IllegalArgumentException("featurePrioritizeTip applies only when featureType is block_column");
        } else if (input.featureScheduleTick != null) {
            throw new IllegalArgumentException("featureScheduleTick applies only when featureType is simple_block");
        }
        validateRange("featureCountPerChunk", input.featureCountPerChunk, 1, 64);
        validateRange("featureMinY", input.featureMinY, -2032, 2031);
        validateRange("featureMaxY", input.featureMaxY, -2032, 2031);
        int minY = input.featureMinY == null ? 64 : input.featureMinY;
        int maxY = input.featureMaxY == null ? 96 : input.featureMaxY;
        if (minY > maxY)
            throw new IllegalArgumentException("featureMinY must be less than or equal to featureMaxY");
        boolean normalWorldGen = "Normal world gen".equals(worldGenType);
        int worldMinY = normalWorldGen ? -64 : 0;
        int worldMaxY = worldMinY + (normalWorldGen ? 384 : 256) - 1;
        if (maxY < worldMinY || minY > worldMaxY)
            throw new IllegalArgumentException("featureMinY/featureMaxY must overlap the " + worldGenType
                    + " build height range " + worldMinY + ".." + worldMaxY + "; got " + minY + ".." + maxY);
        if (input.featureHeightDistribution != null) {
            String distribution = input.featureHeightDistribution.trim().toLowerCase(Locale.ROOT);
            if (!Set.of("uniform", "triangular").contains(distribution))
                throw new IllegalArgumentException("featureHeightDistribution must be one of uniform, triangular; got: "
                        + input.featureHeightDistribution);
        }
        if ("block_column".equals(featureType)) {
            validateRange("featureColumnHeight", input.featureColumnHeight, 1, 64);
            if (input.featureDirection != null) {
                String direction = input.featureDirection.trim().toUpperCase(Locale.ROOT);
                if (!Set.of("DOWN", "UP", "NORTH", "SOUTH", "WEST", "EAST").contains(direction))
                    throw new IllegalArgumentException("featureDirection must be one of DOWN, UP, NORTH, SOUTH, WEST, EAST; got: "
                            + input.featureDirection);
                BridgeBlockFeature.validateDirectionSupport(workspace, direction);
            }
        }
        BridgeBlockFeature.normalizeGenerationStep(workspace,
                input.featureGenerationStep == null || input.featureGenerationStep.isBlank()
                        ? "VEGETAL_DECORATION" : input.featureGenerationStep,
                "featureGenerationStep");
    }

    private static void validateRange(String field, @Nullable Integer value, int min, int max) {
        if (value != null && (value < min || value > max))
            throw new IllegalArgumentException(field + " must be between " + min + " and " + max + "; got: " + value);
    }

    private static void rejectIgnored(@Nullable Object value, String field, String ownerField) {
        if (value != null)
            throw new IllegalArgumentException(field + " is ignored when " + ownerField + "=false");
    }

    private static void verifyRealm(Workspace workspace, Names names, boolean includeFeature) {
        ModElement biomeElement = workspace.getModElementByName(names.biomeName());
        if (biomeElement == null || biomeElement.getType() != ModElementType.BIOME
                || !(biomeElement.getGeneratableElement() instanceof Biome))
            throw new IllegalStateException("Dimension realm verification failed; canonical biome element is missing");
        String expectedBiome = "CUSTOM:" + names.biomeName();

        ModElement dimensionElement = workspace.getModElementByName(names.dimensionName());
        if (dimensionElement == null || dimensionElement.getType() != ModElementType.DIMENSION
                || !(dimensionElement.getGeneratableElement() instanceof Dimension dimension))
            throw new IllegalStateException("Dimension realm verification failed; canonical dimension element is missing");
        if (!dimension.enablePortal || !dimension.hasIgniter())
            throw new IllegalStateException("Dimension realm verification failed; portal or igniter generation is disabled");
        if (!containsBiome(dimension.biomesInDimension, expectedBiome))
            throw new IllegalStateException("Dimension realm verification failed; dimension does not use the composed biome");

        if (includeFeature) {
            ModElement featureElement = workspace.getModElementByName(names.featureName());
            if (featureElement == null || featureElement.getType() != ModElementType.FEATURE
                    || !(featureElement.getGeneratableElement() instanceof Feature feature))
                throw new IllegalStateException("Dimension realm verification failed; canonical feature element is missing");
            if (!containsBiome(feature.restrictionBiomes, expectedBiome))
                throw new IllegalStateException("Dimension realm verification failed; feature is not restricted to the composed biome");
        }
    }

    private static boolean containsBiome(List<BiomeEntry> entries, String expected) {
        for (BiomeEntry entry : entries) {
            if (entry != null && expected.equalsIgnoreCase(entry.getUnmappedValue()))
                return true;
        }
        return false;
    }

    private static void validateTexture(Workspace workspace, @Nullable String input, TextureType type, String field) {
        if (input == null || input.isBlank())
            throw new IllegalArgumentException(field + " is required and must name an existing workspace texture without .png");
        String value = input.trim();
        if (value.endsWith(".png"))
            value = value.substring(0, value.length() - 4);
        if (value.isEmpty() || value.contains("/") || value.contains("\\") || value.contains(":"))
            throw new IllegalArgumentException(field + " must be a simple workspace texture name without .png: " + input);
        try {
            if (!new TextureHolder(workspace, value).toFile(type).isFile())
                throw new IllegalArgumentException(field + " does not exist in the workspace "
                        + type.name().toLowerCase(Locale.ROOT) + " textures: " + input);
        } catch (IOException e) {
            throw new IllegalArgumentException(field + " could not be resolved: " + input, e);
        }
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

    private static String normalizeWorldGenType(@Nullable String input) {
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

    private static String defaulted(@Nullable String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    private static void requireCovered(MCreator mcreator, ModElementType<?> type, String label) {
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(type))
            throw new IllegalArgumentException("The active generator does not support " + label + " elements");
    }
}
