package net.mcreator.MCreatorMCP.bridge;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.mcreator.element.ModElementType;
import net.mcreator.element.parts.GenerationStep;
import net.mcreator.element.types.Feature;
import net.mcreator.generator.GeneratorFile;
import net.mcreator.ui.MCreator;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.elements.ModElement;

import javax.annotation.Nullable;
import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Canonical schema-driven underwater magma feature creation helper exposed through MCreator's built-in MCP.
 * Validates generator support, radius/search-range/probability ranges, generation step, biome restrictions, and the
 * vanilla count/in-square/height-range(uniform above-bottom 0 to absolute 256)/surface-relative-threshold
 * (OCEAN_FLOOR_WG, unbounded below, at most -2)/biome underwater magma placement chain. Magma blocks are hardcoded by
 * the canonical feature type. The vanilla codec default for the threshold filter minimum is Integer.MIN_VALUE, so the
 * canonical chain emits that exact bound.
 */
final class BridgeUnderwaterMagmaFeature {

    private BridgeUnderwaterMagmaFeature() {
    }

    static Map<String, Object> createUnderwaterMagmaFeature(MCreator mcreator, CreateUnderwaterMagmaFeatureTool.Args input)
            throws Exception {
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.FEATURE))
            throw new IllegalArgumentException("The active generator does not support feature elements");

        String elementName = BridgeElementCreation.prepareNewElement(mcreator, input.elementName, ModElementType.FEATURE);
        ModElement modElement = new ModElement(workspace, elementName, ModElementType.FEATURE);
        Feature feature = new Feature(modElement);

        int radius = validateInt("radius", input.radius, 1, 0, 64);
        int searchRange = validateInt("searchRange", input.searchRange, 5, 0, 512);
        double probability = validateChance("probability", input.probability, 0.5);
        int count = validateInt("countPerChunk", input.countPerChunk, 48, 1, 128);
        String generationStep = BridgeBlockFeature.normalizeGenerationStep(workspace,
                input.generationStep == null || input.generationStep.isBlank() ? "UNDERGROUND_ORES" : input.generationStep);

        feature.generationStep = new GenerationStep(workspace, generationStep);
        feature.restrictionBiomes = BridgeDimension.parseBiomes(workspace, input.restrictionBiomes, "restrictionBiomes", false);
        feature.skipPlacement = false;
        feature.generateCondition = null;
        feature.featurexml = magmaXml(radius, searchRange, probability, count);

        List<GeneratorFile> previewFiles = dryRunFeatureGeneration(mcreator, feature);
        validateMagmaOutputs(modElement, previewFiles, radius, searchRange, probability, count);
        BridgeBlockFeature.validateGeneratedFeatureOutputs(mcreator, workspace, previewFiles);

        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("radius", radius);
        extra.put("searchRange", searchRange);
        extra.put("probability", probability);
        extra.put("countPerChunk", count);
        extra.put("generationStep", generationStep);
        extra.put("restrictionBiomeCount", feature.restrictionBiomes.size());
        extra.put("generatedOutputs", BridgeBlockFeature.workspaceRelativePaths(workspace, previewFiles));

        Map<String, Object> result = BridgeElementCreation.storeNewElement(mcreator, modElement, feature, extra,
                new ArrayList<>());
        try {
            BridgeBlockFeature.verifyGeneratedOutputs(previewFiles);
            return result;
        } catch (Exception e) {
            BridgeElementLifecycle.removeNewElementAndRestoreBase(mcreator, modElement, e);
            throw e;
        }
    }

    private static String magmaXml(int radius, int searchRange, double probability, int count) {
        StringBuilder xml = new StringBuilder();
        xml.append("<xml xmlns=\"https://developers.google.com/blockly/xml\">");
        xml.append("<block type=\"feature_container\" deletable=\"false\" x=\"40\" y=\"40\">");
        xml.append("<value name=\"feature\"><block type=\"feature_underwater_magma\">");
        xml.append("<field name=\"radius\">").append(radius).append("</field>");
        xml.append("<field name=\"search_range\">").append(searchRange).append("</field>");
        xml.append("<field name=\"probability\">").append(fmtChance(probability)).append("</field>");
        xml.append("</block></value>");
        // Vanilla underwater magma placement: count/in-square/height-range(uniform above-bottom 0 to absolute 256)/
        // surface-relative-threshold(OCEAN_FLOOR_WG, unbounded below, at most -2)/biome. The vanilla codec default
        // for the threshold minimum is Integer.MIN_VALUE, emitted here exactly.
        xml.append("<next><block type=\"placement_count\">");
        xml.append("<value name=\"count\"><block type=\"int_provider_constant\"><field name=\"value\">")
                .append(count).append("</field></block></value>");
        xml.append("<next><block type=\"placement_in_square\">");
        xml.append("<next><block type=\"placement_height_range\">");
        xml.append("<value name=\"height\"><block type=\"height_provider_uniform\">");
        xml.append("<value name=\"min\"><block type=\"vertical_anchor_above_bottom\"><field name=\"value\">0</field></block></value>");
        xml.append("<value name=\"max\"><block type=\"vertical_anchor_absolute\"><field name=\"value\">256</field></block></value>");
        xml.append("</block></value>");
        xml.append("<next><block type=\"placement_surface_relative_threshold\">");
        xml.append("<field name=\"heightmap\">OCEAN_FLOOR_WG</field>");
        xml.append("<field name=\"min\">-2147483648</field>");
        xml.append("<field name=\"max\">-2</field>");
        xml.append("<next><block type=\"placement_biome_filter\"></block></next>");
        xml.append("</block></next></block></next></block></next></block></next>");
        xml.append("</block></xml>");
        return xml.toString();
    }

    private static List<GeneratorFile> dryRunFeatureGeneration(MCreator mcreator, Feature feature) {
        try {
            List<GeneratorFile> files = mcreator.getGenerator().generateElement(feature, true, false);
            if (files.isEmpty())
                throw new IllegalArgumentException("The active generator emits no output for feature elements");
            return files;
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalArgumentException("Underwater magma feature failed canonical generation preflight: " + e.getMessage(), e);
        }
    }

    private static void validateMagmaOutputs(ModElement modElement, List<GeneratorFile> previewFiles,
            int radius, int searchRange, double probability, int count) {
        boolean configured = false;
        boolean placed = false;
        boolean completePlacement = false;
        boolean biomeAttachment = false;
        JsonObject magmaConfig = null;
        String placedDebug = null;
        for (GeneratorFile file : previewFiles) {
            String path = file.getFile().getPath().replace(File.separatorChar, '/');
            String contents = file.contents();
            // Marker directories are anchored on /worldgen/ so an exotic modid literally named
            // configured_feature or placed_feature cannot misclassify one generated file as the other:
            // every generator emits these outputs beneath data/<modid>/worldgen/, and neither a modid
            // nor a registry name can introduce a slash, so /worldgen/ only ever matches the real directory.
            if ((modElement.getRegistryName() + ".json").equals(file.getFile().getName())
                    && (path.contains("/worldgen/configured_feature/") || path.contains("/worldgen/feature/"))) {
                configured = true;
                try {
                    magmaConfig = JsonParser.parseString(contents).getAsJsonObject();
                } catch (Exception ignored) {
                    magmaConfig = null;
                }
            }
            if ((modElement.getRegistryName() + ".json").equals(file.getFile().getName()) && path.contains("/worldgen/placed_feature/")) {
                placed = true;
                completePlacement = validPlacedFeature(contents, count, workspaceFeatureId(modElement));
                placedDebug = contents;
            }
            // Configured/placed feature files always carry the exact registry name; biome attachment
            // outputs never do, so excluding the exact name keeps exotic namespaces such as a modid
            // literally named biome_modifier from misclassifying the placed feature as a biome attachment.
            if ((path.contains("/biome_modifier/") || path.contains("/worldgen/biome/"))
                    && !(modElement.getRegistryName() + ".json").equals(file.getFile().getName())
                    && BridgeBlockFeature.referencesGeneratedFeature(contents, modElement.getRegistryName()))
                biomeAttachment = true;
        }
        if (!configured || !placed || !completePlacement)
            throw new IllegalArgumentException("The active generator does not emit complete canonical underwater magma "
                    + "configured-feature, height-range/threshold placed-feature, and biome-filter output (configured="
                    + configured + ", placed=" + placed + ", completePlacement=" + completePlacement + "): "
                    + abbreviate(placedDebug));
        if (!validMagmaConfig(magmaConfig, radius, searchRange, probability))
            throw new IllegalArgumentException("The active generator does not emit valid canonical underwater magma configuration output: "
                    + abbreviate(magmaConfig == null ? null : magmaConfig.toString()));
        if (!biomeAttachment)
            throw new IllegalArgumentException("The active generator does not attach feature elements to biomes; "
                    + "created underwater magma feature would never generate naturally. Use a Java mod generator with biome-modifier output");
    }

    private static String workspaceFeatureId(ModElement modElement) {
        return modElement.getWorkspace().getWorkspaceSettings().getModID() + ":" + modElement.getRegistryName();
    }

    private static boolean validPlacedFeature(String contents, int count, String expectedFeature) {
        try {
            JsonObject placed = JsonParser.parseString(contents).getAsJsonObject();
            if (!expectedFeature.equals(stringOrNull(placed.get("feature")))
                    || !placed.has("placement") || !placed.get("placement").isJsonArray())
                return false;
            List<String> types = new ArrayList<>();
            boolean countOk = false;
            boolean heightRangeOk = false;
            boolean thresholdOk = false;
            for (JsonElement element : placed.getAsJsonArray("placement")) {
                if (!element.isJsonObject())
                    return false;
                JsonObject object = element.getAsJsonObject();
                String type = typeOf(object);
                types.add(type);
                if ("minecraft:count".equals(type)) {
                    JsonElement cv = object.get("count");
                    if (cv != null && cv.isJsonPrimitive() && cv.getAsJsonPrimitive().isNumber()
                            && cv.getAsInt() == count)
                        countOk = true;
                    if (cv != null && cv.isJsonObject() && cv.getAsJsonObject().has("value")
                            && cv.getAsJsonObject().get("value").getAsInt() == count)
                        countOk = true;
                }
                if ("minecraft:height_range".equals(type) && object.has("height"))
                    heightRangeOk = validVanillaHeightRange(object.get("height"));
                if ("minecraft:surface_relative_threshold_filter".equals(type))
                    thresholdOk = "OCEAN_FLOOR_WG".equals(stringOrNull(object.get("heightmap")))
                            && intEquals(object.get("max_inclusive"), -2)
                            && object.has("min_inclusive") && object.get("min_inclusive").getAsInt() <= -1024;
            }
            List<String> expected = List.of("minecraft:count", "minecraft:in_square", "minecraft:height_range",
                    "minecraft:surface_relative_threshold_filter", "minecraft:biome");
            return expected.equals(types) && countOk && heightRangeOk && thresholdOk;
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean validVanillaHeightRange(@Nullable JsonElement height) {
        if (height == null || !height.isJsonObject())
            return false;
        JsonObject object = height.getAsJsonObject();
        String type = stringOrNull(object.get("type"));
        if (type == null || !type.endsWith("uniform"))
            return false;
        JsonElement min = object.get("min_inclusive");
        JsonElement max = object.get("max_inclusive");
        return validAnchor(min, "above_bottom", 0) && validAnchor(max, "absolute", 256);
    }

    private static boolean validAnchor(@Nullable JsonElement anchor, String key, int value) {
        if (anchor == null || !anchor.isJsonObject())
            return false;
        JsonElement v = anchor.getAsJsonObject().get(key);
        return v != null && v.isJsonPrimitive() && v.getAsJsonPrimitive().isNumber() && v.getAsInt() == value;
    }

    private static boolean validMagmaConfig(@Nullable JsonObject generatedConfig, int radius, int searchRange, double probability) {
        if (generatedConfig == null || !generatedConfig.has("type"))
            return false;
        if (!"minecraft:underwater_magma".equals(generatedConfig.get("type").getAsString()))
            return false;
        JsonObject config = generatedConfig.has("config") && generatedConfig.get("config").isJsonObject()
                ? generatedConfig.getAsJsonObject("config") : generatedConfig;
        return intEquals(config.get("placement_radius_around_floor"), radius)
                && intEquals(config.get("floor_search_range"), searchRange)
                && doubleEquals(config.get("placement_probability_per_valid_position"), probability);
    }

    private static boolean intEquals(@Nullable JsonElement element, int expected) {
        return element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isNumber()
                && element.getAsInt() == expected;
    }

    private static boolean doubleEquals(@Nullable JsonElement element, double expected) {
        return element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isNumber()
                && Math.abs(element.getAsDouble() - expected) < 1.0e-4;
    }

    private static double validateChance(String field, @Nullable Double value, double defaultValue) {
        double result = value == null ? defaultValue : value;
        if (result < 0.0 || result > 1.0)
            throw new IllegalArgumentException(field + " must be between 0.0 and 1.0");
        return result;
    }

    @Nullable private static String stringOrNull(@Nullable JsonElement element) {
        return element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()
                ? element.getAsString() : null;
    }

    @Nullable private static String typeOf(@Nullable JsonObject object) {
        if (object == null || !object.has("type") || !object.get("type").isJsonPrimitive())
            return null;
        String type = object.get("type").getAsString();
        return type.startsWith("minecraft:") ? type : "minecraft:" + type;
    }

    private static String abbreviate(@Nullable String output) {
        if (output == null)
            return "<unparseable>";
        String compact = output.replaceAll("\s+", " ").trim();
        return compact.length() <= 1000 ? compact : compact.substring(0, 1000) + "...";
    }

    private static int validateInt(String field, @Nullable Integer value, int defaultValue, int min, int max) {
        int result = value == null ? defaultValue : value;
        if (result < min || result > max)
            throw new IllegalArgumentException(field + " must be between " + min + " and " + max);
        return result;
    }

    // Blockly normalizes integral numeric field values (0.0 -> 0) when the workspace XML round-trips,
    // so integral probability fields must render without a trailing fraction for byte-identical generation output.
    private static String fmtChance(double value) {
        if (value == Math.floor(value) && !Double.isInfinite(value))
            return Long.toString((long) value);
        return Double.toString(value);
    }
}
