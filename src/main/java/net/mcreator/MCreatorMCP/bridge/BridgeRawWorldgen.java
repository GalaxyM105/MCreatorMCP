package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.element.ModElementType;
import net.mcreator.element.parts.BiomeEntry;
import net.mcreator.ui.MCreator;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.elements.ModElement;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Atomic orchestration of canonical raw-JSON worldgen feature injection: vanilla
 * worldgen feature types the generator does not template (monster rooms, fossils,
 * ice spikes) placed into biomes through a mod-namespace placed feature with
 * controlled count/rarity/height plus a NeoForge biome modifier attachment.
 * No mod element is created; the placed feature references the vanilla configured
 * feature directly, exactly as vanilla placed features do across files.
 */
final class BridgeRawWorldgen {

    private BridgeRawWorldgen() {
    }

    /** Per-type canonical vanilla placement defaults, verified against 26.3 server datapack data. */
    private static class TypeDefaults {
        final String vanillaFeature;
        final String generationStep;
        final Integer count;
        final Integer rarity;

        final boolean heightmap;

        TypeDefaults(String vanillaFeature, String generationStep, Integer count, Integer rarity) {
            this(vanillaFeature, generationStep, count, rarity, false);
        }

        TypeDefaults(String vanillaFeature, String generationStep, Integer count, Integer rarity, boolean heightmap) {
            this.vanillaFeature = vanillaFeature;
            this.generationStep = generationStep;
            this.count = count;
            this.rarity = rarity;
            this.heightmap = heightmap;
        }
    }

    private static final Map<String, TypeDefaults> SUPPORTED_TYPES = new LinkedHashMap<>();
    static {
        // monster_room: vanilla count 10 uniform 0..below_top 0, underground structures step
        SUPPORTED_TYPES.put("monster_room", new TypeDefaults("minecraft:monster_room", "underground_structures", 10, null));
        // fossil_upper: rarity 64 uniform 0..below_top 0; fossil_lower: rarity 64 below_top -24..absolute 0 approximated by uniform chain
        SUPPORTED_TYPES.put("fossil_coal", new TypeDefaults("minecraft:fossil_coal", "underground_structures", null, 64));
        SUPPORTED_TYPES.put("fossil_diamonds", new TypeDefaults("minecraft:fossil_diamonds", "underground_structures", null, 64));
        // ice_spike: vanilla count 3 on the motion-blocking heightmap, surface structures step
        SUPPORTED_TYPES.put("ice_spike", new TypeDefaults("minecraft:ice_spike", "surface_structures", 3, null, true));
    }

    static Map<String, Object> createRawWorldgenFeature(MCreator mcreator, CreateRawWorldgenFeatureTool.Args input)
            throws Exception {
        if (input == null)
            throw new IllegalArgumentException("Input must not be null");
        Workspace workspace = mcreator.getWorkspace();
        if (workspace == null)
            throw new IllegalStateException("No workspace is currently open");
        String generator = workspace.getWorkspaceSettings().getCurrentGenerator();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.FEATURE)
                || generator == null || !generator.startsWith("neoforge"))
            throw new IllegalArgumentException(
                    "Raw worldgen injection requires a NeoForge generator: biome attachment uses NeoForge biome modifiers, "
                    + "which do not exist on datapack or bedrock generators, so the injection would silently never generate (got "
                    + generator + ")");

        String typeKey = input.featureType == null ? null : input.featureType.trim().toLowerCase(java.util.Locale.ENGLISH);
        TypeDefaults defaults = SUPPORTED_TYPES.get(typeKey);
        if (defaults == null)
            throw new IllegalArgumentException("featureType must be one of " + String.join(", ", SUPPORTED_TYPES.keySet())
                    + "; got " + input.featureType);

        validateInputs(input);

        String fileName = normalizeFileName(input.name);
        String modid = workspace.getWorkspaceSettings().getModID();
        File resourcesRoot = new File(workspace.getFolderManager().getWorkspaceFolder(),
                "src" + File.separator + "main" + File.separator + "resources");
        File placedFile = new File(resourcesRoot, "data" + File.separator + modid + File.separator + "worldgen"
                + File.separator + "placed_feature" + File.separator + fileName + ".json");
        File modifierFile = new File(resourcesRoot, "data" + File.separator + modid + File.separator + "neoforge"
                + File.separator + "biome_modifier" + File.separator + fileName + "_biome_modifier.json");
        for (File f : new File[] { placedFile, modifierFile })
            if (f.exists())
                throw new IllegalArgumentException("Generated output collision: " + f.getAbsolutePath() + " already exists");

        List<BiomeEntry> biomeEntries = input.biomes == null || input.biomes.isEmpty() ? null
                : BridgeDimension.parseBiomes(workspace, input.biomes, "biomes", false);

        List<File> written = new ArrayList<>();
        try {
            String placedJson = buildPlacedFeatureJson(input, defaults);
            String modifierJson = buildBiomeModifierJson(mcreator, workspace, modid, fileName, defaults, biomeEntries);
            written.add(placedFile);
            writeFile(placedFile, placedJson);
            written.add(modifierFile);
            writeFile(modifierFile, modifierJson);

            verifyOutputs(modid, fileName, input, defaults, biomeEntries, placedFile, modifierFile);

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("created", true);
            result.put("atomicRollback", true);
            result.put("name", fileName);
            result.put("featureType", typeKey);
            result.put("vanillaFeature", defaults.vanillaFeature);
            result.put("placedFeatureId", modid + ":" + fileName);
            result.put("generationStep", defaults.generationStep);
            result.put("count", input.count != null ? input.count : defaults.count);
            result.put("rarity", input.rarity != null ? input.rarity : defaults.rarity);
            result.put("biomeRestriction", input.biomes == null || input.biomes.isEmpty() ? "any" : input.biomes);
            result.put("placedFeaturePath", placedFile.getAbsolutePath());
            result.put("biomeModifierPath", modifierFile.getAbsolutePath());
            result.put("outputsVerified", true);
            return result;
        } catch (Exception e) {
            int removed = 0;
            for (File f : written)
                if (f.exists() && f.delete())
                    removed++;
            throw new IllegalStateException("Raw worldgen injection failed; rolled back " + removed
                    + " written file(s): " + e.getMessage(), e);
        }
    }

    private static void validateInputs(CreateRawWorldgenFeatureTool.Args input) {
        if (input.count != null && input.rarity != null)
            throw new IllegalArgumentException("count and rarity are mutually exclusive placement controls");
        if (input.count != null && (input.count < 1 || input.count > 256))
            throw new IllegalArgumentException("count must be between 1 and 256 (inclusive); got " + input.count);
        if (input.rarity != null && input.rarity < 1)
            throw new IllegalArgumentException("rarity must be at least 1 (1 in N chunks); got " + input.rarity);
        if (input.minHeight != null && input.maxHeight != null && input.minHeight > input.maxHeight)
            throw new IllegalArgumentException("minHeight must be less than or equal to maxHeight");
    }

    private static String normalizeFileName(String raw) {
        if (raw == null || raw.isBlank())
            throw new IllegalArgumentException("name must not be empty");
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < raw.trim().length(); i++) {
            char c = raw.trim().charAt(i);
            if (Character.isUpperCase(c) && i > 0)
                result.append('_');
            result.append(Character.toLowerCase(c));
        }
        String normalized = result.toString().replaceAll("[^a-z0-9_]", "");
        if (normalized.isEmpty())
            throw new IllegalArgumentException("name must contain at least one letter or digit; got " + raw);
        return normalized;
    }

    private static Integer effectiveCount(CreateRawWorldgenFeatureTool.Args input, TypeDefaults defaults) {
        return input.count != null ? input.count : input.rarity != null ? null : defaults.count;
    }

    private static Integer effectiveRarity(CreateRawWorldgenFeatureTool.Args input, TypeDefaults defaults) {
        return input.rarity != null ? input.rarity : effectiveCount(input, defaults) == null ? defaults.rarity : null;
    }

    private static String buildPlacedFeatureJson(CreateRawWorldgenFeatureTool.Args input, TypeDefaults defaults) {
        StringBuilder placement = new StringBuilder();
        Integer count = effectiveCount(input, defaults);
        Integer rarity = effectiveRarity(input, defaults);
        if (count != null) {
            placement.append("    {\n      \"type\": \"minecraft:count\",\n      \"count\": ").append(count)
                    .append("\n    },\n");
        } else {
            placement.append("    {\n      \"type\": \"minecraft:rarity_filter\",\n      \"chance\": ").append(rarity)
                    .append("\n    },\n");
        }
        placement.append("    {\n      \"type\": \"minecraft:in_square\"\n    },\n");
        boolean useHeightRange = !defaults.heightmap || input.minHeight != null || input.maxHeight != null;
        if (useHeightRange) {
            int minY = input.minHeight != null ? input.minHeight : 0;
            placement.append("    {\n      \"type\": \"minecraft:height_range\",\n      \"height\": {\n")
                    .append("        \"type\": \"minecraft:uniform\",\n")
                    .append("        \"max_inclusive\": {\n");
            if (input.maxHeight != null) {
                placement.append("          \"absolute\": ").append(input.maxHeight).append('\n');
            } else {
                placement.append("          \"below_top\": 0\n");
            }
            placement.append("        },\n        \"min_inclusive\": {\n          \"absolute\": ").append(minY)
                    .append("\n        }\n      }\n    },\n");
        } else {
            placement.append("    {\n      \"type\": \"minecraft:heightmap\",\n      \"heightmap\": \"MOTION_BLOCKING\"\n    },\n");
        }
        placement.append("    {\n      \"type\": \"minecraft:biome\"\n    }\n");
        return "{\n  \"feature\": \"" + defaults.vanillaFeature + "\",\n  \"placement\": [\n" + placement + "  ]\n}\n";
    }

    private static String buildBiomeModifierJson(MCreator mcreator, Workspace workspace, String modid, String fileName,
            TypeDefaults defaults, List<BiomeEntry> biomeEntries) {
        String biomesJson;
        if (biomeEntries == null || biomeEntries.isEmpty()) {
            biomesJson = "{\n    \"type\": \"neoforge:any\"\n  }";
        } else {
            List<String> references = new ArrayList<>();
            for (BiomeEntry entry : biomeEntries) {
                String unmapped = entry.getUnmappedValue();
                if (unmapped != null && unmapped.startsWith("CUSTOM:")) {
                    String customName = unmapped.substring("CUSTOM:".length());
                    ModElement biomeElement = workspace.getModElementByName(customName);
                    if (biomeElement == null)
                        throw new IllegalStateException("Custom biome element missing: " + customName);
                    references.add(modid + ":" + biomeElement.getRegistryName());
                } else {
                    String path = entry.getMappedValue() != null ? entry.getMappedValue() : unmapped;
                    if (path == null)
                        continue;
                    int separator = path.indexOf(':');
                    if (separator >= 0)
                        path = path.substring(separator + 1);
                    references.add(path);
                }
            }
            if (references.size() == 1) {
                biomesJson = "\"" + references.get(0) + "\"";
            } else {
                StringBuilder array = new StringBuilder("[\n");
                for (int i = 0; i < references.size(); i++) {
                    array.append("    \"").append(references.get(i)).append("\"");
                    if (i < references.size() - 1)
                        array.append(',');
                    array.append('\n');
                }
                array.append("  ]");
                biomesJson = array.toString();
            }
        }
        return "{\n  \"type\": \"neoforge:add_features\",\n  \"biomes\": " + biomesJson + ",\n  \"features\": \"" + modid
                + ":" + fileName + "\",\n  \"step\": \"" + defaults.generationStep + "\"\n}\n";
    }

    private static void writeFile(File file, String contents) throws Exception {
        File parent = file.getParentFile();
        if (!parent.isDirectory() && !parent.mkdirs())
            throw new IllegalStateException("Could not create directory " + parent.getAbsolutePath());
        Files.writeString(file.toPath(), contents);
    }

    private static void verifyOutputs(String modid, String fileName, CreateRawWorldgenFeatureTool.Args input,
            TypeDefaults defaults, List<BiomeEntry> biomeEntries, File placedFile, File modifierFile) throws Exception {
        List<String> mismatches = new ArrayList<>();
        if (!placedFile.isFile()) {
            mismatches.add("placed feature file missing after write");
        } else {
            String contents = Files.readString(placedFile.toPath());
            if (!contents.contains("\"feature\": \"" + defaults.vanillaFeature + "\""))
                mismatches.add("placed feature missing vanilla feature reference " + defaults.vanillaFeature);
            Integer count = effectiveCount(input, defaults);
            Integer rarity = effectiveRarity(input, defaults);
            if (count != null && !contents.contains("\"count\": " + count))
                mismatches.add("placed feature missing count " + count);
            if (count == null && !contents.contains("\"chance\": " + rarity))
                mismatches.add("placed feature missing rarity chance " + rarity);
            if (!contents.contains("\"minecraft:biome\""))
                mismatches.add("placed feature missing biome placement anchor");
        }
        if (!modifierFile.isFile()) {
            mismatches.add("biome modifier file missing after write");
        } else {
            String contents = Files.readString(modifierFile.toPath());
            if (!contents.contains("\"neoforge:add_features\""))
                mismatches.add("biome modifier missing neoforge:add_features type");
            if (!contents.contains("\"features\": \"" + modid + ":" + fileName + "\""))
                mismatches.add("biome modifier missing placed feature reference " + modid + ":" + fileName);
            if (!contents.contains("\"step\": \"" + defaults.generationStep + "\""))
                mismatches.add("biome modifier missing generation step " + defaults.generationStep);
        }
        if (!mismatches.isEmpty())
            throw new IllegalStateException(
                    "Raw worldgen output verification failed: " + String.join("; ", mismatches));
    }
}
