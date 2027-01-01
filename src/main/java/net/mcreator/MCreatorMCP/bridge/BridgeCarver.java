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
 * Atomic orchestration of canonical carver injection: caves and canyons carved
 * through terrain. Writes a mod-namespace configured carver following the exact
 * vanilla 26.3 config shape (verified against extracted server datapack data)
 * plus a NeoForge add_carvers biome modifier attachment. No mod element is
 * created; the configuration fields are canonical vanilla carver codec fields.
 */
final class BridgeCarver {

    private BridgeCarver() {
    }

    /** Per-type canonical vanilla carving defaults, verified against 26.3 server datapack data. */
    private static class TypeDefaults {
        final double probability;
        final String minY;
        final String maxY;

        TypeDefaults(double probability, String minY, String maxY) {
            this.probability = probability;
            this.minY = minY;
            this.maxY = maxY;
        }
    }

    private static final Map<String, TypeDefaults> SUPPORTED_TYPES = new LinkedHashMap<>();
    static {
        // cave: vanilla probability 0.15, y uniform above_bottom 8 .. absolute 180
        SUPPORTED_TYPES.put("cave", new TypeDefaults(0.15, "above_bottom_8", "absolute_180"));
        // canyon: vanilla probability 0.01, y uniform absolute 10 .. absolute 67
        SUPPORTED_TYPES.put("canyon", new TypeDefaults(0.01, "absolute_10", "absolute_67"));
    }

    static Map<String, Object> createCarver(MCreator mcreator, CreateCarverTool.Args input) throws Exception {
        if (input == null)
            throw new IllegalArgumentException("Input must not be null");
        Workspace workspace = mcreator.getWorkspace();
        if (workspace == null)
            throw new IllegalStateException("No workspace is currently open");
        String generator = workspace.getWorkspaceSettings().getCurrentGenerator();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.FEATURE)
                || generator == null || !generator.startsWith("neoforge"))
            throw new IllegalArgumentException(
                    "Carver injection requires a NeoForge generator: biome attachment uses NeoForge biome modifiers, "
                    + "which do not exist on datapack or bedrock generators, so the injection would silently never generate (got "
                    + generator + ")");

        String typeKey = input.carverType == null ? null : input.carverType.trim().toLowerCase(java.util.Locale.ENGLISH);
        TypeDefaults defaults = SUPPORTED_TYPES.get(typeKey);
        if (defaults == null)
            throw new IllegalArgumentException("carverType must be one of " + String.join(", ", SUPPORTED_TYPES.keySet())
                    + "; got " + input.carverType);

        validateInputs(input);

        String fileName = normalizeFileName(input.name);
        String modid = workspace.getWorkspaceSettings().getModID();
        File resourcesRoot = new File(workspace.getFolderManager().getWorkspaceFolder(),
                "src" + File.separator + "main" + File.separator + "resources");
        boolean legacyShape = generator != null && generator.matches("neoforge-1\\..*");
        File carverFile = new File(resourcesRoot, "data" + File.separator + modid + File.separator + "worldgen"
                + File.separator + (legacyShape ? "configured_carver" : "carver") + File.separator + fileName + ".json");
        File modifierFile = new File(resourcesRoot, "data" + File.separator + modid + File.separator + "neoforge"
                + File.separator + "biome_modifier" + File.separator + fileName + "_carver_biome_modifier.json");
        for (File f : new File[] { carverFile, modifierFile })
            if (f.exists())
                throw new IllegalArgumentException("Generated output collision: " + f.getAbsolutePath() + " already exists");

        List<BiomeEntry> biomeEntries = input.biomes == null || input.biomes.isEmpty() ? null
                : BridgeDimension.parseBiomes(workspace, input.biomes, "biomes", false);

        List<File> written = new ArrayList<>();
        try {
            String carverJson = legacyShape ? buildLegacyCarverJson(typeKey, input, defaults)
                    : buildCarverJson(typeKey, input, defaults);
            String modifierJson = buildBiomeModifierJson(workspace, modid, fileName, biomeEntries);
            written.add(carverFile);
            writeFile(carverFile, carverJson);
            written.add(modifierFile);
            writeFile(modifierFile, modifierJson);

            verifyOutputs(modid, fileName, typeKey, input, defaults, carverFile, modifierFile);

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("created", true);
            result.put("atomicRollback", true);
            result.put("name", fileName);
            result.put("carverType", typeKey);
            result.put("carverId", modid + ":" + fileName);
            result.put("probability", input.probability != null ? input.probability : defaults.probability);
            result.put("biomeRestriction", input.biomes == null || input.biomes.isEmpty() ? "any" : input.biomes);
            result.put("carverPath", carverFile.getAbsolutePath());
            result.put("biomeModifierPath", modifierFile.getAbsolutePath());
            result.put("outputsVerified", true);
            return result;
        } catch (Exception e) {
            int removed = 0;
            for (File f : written)
                if (f.exists() && f.delete())
                    removed++;
            throw new IllegalStateException("Carver injection failed; rolled back " + removed
                    + " written file(s): " + e.getMessage(), e);
        }
    }

    private static void validateInputs(CreateCarverTool.Args input) {
        if (input.probability != null && (input.probability <= 0.0 || input.probability > 1.0))
            throw new IllegalArgumentException("probability must be in (0, 1]; got " + input.probability);
        if (input.minY != null && input.maxY != null && input.minY > input.maxY)
            throw new IllegalArgumentException("minY must be less than or equal to maxY");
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

    private static double probabilityOf(CreateCarverTool.Args input, TypeDefaults defaults) {
        return input.probability != null ? input.probability : defaults.probability;
    }

    private static String minYJson(CreateCarverTool.Args input, TypeDefaults defaults) {
        if (input.minY != null)
            return "{\n        \"absolute\": " + input.minY + "\n      }";
        if ("above_bottom_8".equals(defaults.minY))
            return "{\n        \"above_bottom\": 8\n      }";
        return "{\n        \"absolute\": 10\n      }";
    }

    private static String maxYJson(CreateCarverTool.Args input, TypeDefaults defaults) {
        if (input.maxY != null)
            return "{\n        \"absolute\": " + input.maxY + "\n      }";
        if ("absolute_180".equals(defaults.maxY))
            return "{\n        \"absolute\": 180\n      }";
        return "{\n        \"absolute\": 67\n      }";
    }

    private static String buildCarverJson(String typeKey, CreateCarverTool.Args input, TypeDefaults defaults) {
        String probability = trimDouble(probabilityOf(input, defaults));
        String yRange = "  \"y\": {\n    \"type\": \"minecraft:uniform\",\n    \"max_inclusive\": " + maxYJson(input, defaults)
                + ",\n    \"min_inclusive\": " + minYJson(input, defaults) + "\n  }\n";
        if ("canyon".equals(typeKey)) {
            // exact vanilla canyon shape, verified against 26.3 datapack data
            return "{\n  \"type\": \"minecraft:canyon\",\n  \"probability\": " + probability + ",\n"
                    + "  \"shape\": {\n"
                    + "    \"distance_factor\": {\n      \"type\": \"minecraft:uniform\",\n      \"max_exclusive\": 1.0,\n      \"min_inclusive\": 0.75\n    },\n"
                    + "    \"horizontal_radius_factor\": {\n      \"type\": \"minecraft:uniform\",\n      \"max_exclusive\": 1.0,\n      \"min_inclusive\": 0.75\n    },\n"
                    + "    \"thickness\": {\n      \"type\": \"minecraft:trapezoid\",\n      \"max\": 6.0,\n      \"min\": 0.0,\n      \"plateau\": 2.0\n    },\n"
                    + "    \"vertical_radius_center_factor\": 0.0,\n    \"vertical_radius_default_factor\": 1.0,\n    \"width_smoothness\": 3,\n    \"y_scale\": 3.0\n"
                    + "  },\n"
                    + "  \"vertical_rotation\": {\n    \"type\": \"minecraft:uniform\",\n    \"max_exclusive\": 0.125,\n    \"min_inclusive\": -0.125\n  },\n"
                    + yRange + "}\n";
        }
        // exact vanilla cave shape, verified against 26.3 datapack data
        return "{\n  \"type\": \"minecraft:cave\",\n"
                + "  \"count\": {\n    \"type\": \"minecraft:very_biased_to_bottom\",\n    \"max_inclusive\": 14,\n    \"min_inclusive\": 0\n  },\n"
                + "  \"floor_level\": {\n    \"type\": \"minecraft:uniform\",\n    \"max_exclusive\": -0.4,\n    \"min_inclusive\": -1.0\n  },\n"
                + "  \"horizontal_radius_multiplier\": {\n    \"type\": \"minecraft:uniform\",\n    \"max_exclusive\": 1.4,\n    \"min_inclusive\": 0.7\n  },\n"
                + "  \"probability\": " + probability + ",\n"
                + "  \"room_vertical_radius_multiplier\": {\n    \"type\": \"minecraft:uniform\",\n    \"max_exclusive\": 0.9,\n    \"min_inclusive\": 0.1\n  },\n"
                + "  \"thickness\": {\n    \"type\": \"minecraft:trapezoid\",\n    \"max\": 3.0,\n    \"min\": 0.0,\n    \"plateau\": 1.0\n  },\n"
                + "  \"vertical_radius_multiplier\": {\n    \"type\": \"minecraft:uniform\",\n    \"max_exclusive\": 1.3,\n    \"min_inclusive\": 0.8\n  },\n"
                + "  \"weird_thickness_bias\": true,\n"
                + yRange + "}\n";
    }

    private static String trimDouble(double value) {
        if (value == Math.floor(value) && !Double.isInfinite(value))
            return String.valueOf((long) value);
        return String.valueOf(value);
    }

    /** Legacy NeoForge 1.21.1 shape: config-wrapped, with lava_level/replaceable/yScale fields the older codec requires. */
    private static String buildLegacyCarverJson(String typeKey, CreateCarverTool.Args input, TypeDefaults defaults) {
        String probability = trimDouble(probabilityOf(input, defaults));
        int maxY = input.maxY != null ? input.maxY : "canyon".equals(typeKey) ? 67 : 180;
        // vanilla legacy caves start eight blocks above the dimension floor (above_bottom 8,
        // y -56 in the overworld), not at absolute y 8; explicit inputs are always absolute
        String minInclusive = input.minY != null ? "{\"absolute\": " + input.minY + "}"
                : "canyon".equals(typeKey) ? "{\"absolute\": 10}" : "{\"above_bottom\": 8}";
        String yRange = "    \"y\": {\n      \"type\": \"minecraft:uniform\",\n      \"max_inclusive\": {\"absolute\": " + maxY
                + "},\n      \"min_inclusive\": " + minInclusive + "\n    },\n";
        String config;
        if ("canyon".equals(typeKey)) {
            config = "    \"lava_level\": {\"above_bottom\": 8},\n"
                    + "    \"probability\": " + probability + ",\n"
                    + "    \"replaceable\": \"#minecraft:overworld_carver_replaceables\",\n"
                    + "    \"shape\": {\n"
                    + "      \"distance_factor\": {\"type\": \"minecraft:uniform\",\"max_exclusive\": 1.0,\"min_inclusive\": 0.75},\n"
                    + "      \"horizontal_radius_factor\": {\"type\": \"minecraft:uniform\",\"max_exclusive\": 1.0,\"min_inclusive\": 0.75},\n"
                    + "      \"thickness\": {\"type\": \"minecraft:trapezoid\",\"max\": 6.0,\"min\": 0.0,\"plateau\": 2.0},\n"
                    + "      \"vertical_radius_center_factor\": 0.0,\"vertical_radius_default_factor\": 1.0,\"width_smoothness\": 3\n"
                    + "    },\n"
                    + "    \"vertical_rotation\": {\"type\": \"minecraft:uniform\",\"max_exclusive\": 0.125,\"min_inclusive\": -0.125},\n"
                    + yRange
                    + "    \"yScale\": 3.0\n";
        } else {
            config = "    \"count\": {\"type\": \"minecraft:very_biased_to_bottom\",\"max_inclusive\": 14,\"min_inclusive\": 0},\n"
                    + "    \"floor_level\": {\"type\": \"minecraft:uniform\",\"max_exclusive\": -0.4,\"min_inclusive\": -1.0},\n"
                    + "    \"horizontal_radius_multiplier\": {\"type\": \"minecraft:uniform\",\"max_exclusive\": 1.4,\"min_inclusive\": 0.7},\n"
                    + "    \"lava_level\": {\"above_bottom\": 8},\n"
                    + "    \"probability\": " + probability + ",\n"
                    + "    \"replaceable\": \"#minecraft:overworld_carver_replaceables\",\n"
                    + "    \"vertical_radius_multiplier\": {\"type\": \"minecraft:uniform\",\"max_exclusive\": 1.3,\"min_inclusive\": 0.8},\n"
                    + "    \"thickness\": {\"type\": \"minecraft:trapezoid\",\"max\": 3.0,\"min\": 0.0,\"plateau\": 1.0},\n"
                    + "    \"room_vertical_radius_multiplier\": {\"type\": \"minecraft:uniform\",\"max_exclusive\": 0.9,\"min_inclusive\": 0.1},\n"
                    + "    \"weird_thickness_bias\": true,\n"
                    + yRange
                    + "    \"yScale\": {\"type\": \"minecraft:uniform\",\"max_exclusive\": 0.9,\"min_inclusive\": 0.1}\n";
        }
        return "{\n  \"type\": \"minecraft:" + typeKey + "\",\n  \"config\": {\n" + config + "  }\n}\n";
    }

    private static String buildBiomeModifierJson(Workspace workspace, String modid, String fileName,
            List<BiomeEntry> biomeEntries) {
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
        return "{\n  \"type\": \"neoforge:add_carvers\",\n  \"biomes\": " + biomesJson + ",\n  \"carvers\": \"" + modid
                + ":" + fileName + "\",\n  \"step\": \"air\"\n}\n";
    }

    private static void writeFile(File file, String contents) throws Exception {
        File parent = file.getParentFile();
        if (!parent.isDirectory() && !parent.mkdirs())
            throw new IllegalStateException("Could not create directory " + parent.getAbsolutePath());
        Files.writeString(file.toPath(), contents);
    }

    private static void verifyOutputs(String modid, String fileName, String typeKey, CreateCarverTool.Args input,
            TypeDefaults defaults, File carverFile, File modifierFile) throws Exception {
        List<String> mismatches = new ArrayList<>();
        if (!carverFile.isFile()) {
            mismatches.add("carver file missing after write");
        } else {
            String contents = Files.readString(carverFile.toPath());
            if (!contents.contains("\"type\": \"minecraft:" + typeKey + "\""))
                mismatches.add("carver missing canonical type minecraft:" + typeKey);
            if (!contents.contains("\"probability\": " + trimDouble(probabilityOf(input, defaults))))
                mismatches.add("carver missing probability " + trimDouble(probabilityOf(input, defaults)));
            if (!contents.contains("\"minecraft:uniform\""))
                mismatches.add("carver missing uniform height provider");
        }
        if (!modifierFile.isFile()) {
            mismatches.add("biome modifier file missing after write");
        } else {
            String contents = Files.readString(modifierFile.toPath());
            if (!contents.contains("\"neoforge:add_carvers\""))
                mismatches.add("biome modifier missing neoforge:add_carvers type");
            if (!contents.contains("\"carvers\": \"" + modid + ":" + fileName + "\""))
                mismatches.add("biome modifier missing carver reference " + modid + ":" + fileName);
            if (!contents.contains("\"step\": \"air\""))
                mismatches.add("biome modifier missing air carving step");
        }
        if (!mismatches.isEmpty())
            throw new IllegalStateException("Carver output verification failed: " + String.join("; ", mismatches));
    }
}
