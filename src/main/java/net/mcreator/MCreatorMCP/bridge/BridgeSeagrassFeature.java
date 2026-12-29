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
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Canonical schema-driven seagrass feature creation helper exposed through MCreator's built-in MCP.
 * Validates generator support, tall-seagrass probability range, generation step, biome restrictions, and the vanilla
 * in-square/count/offset/heightmap(OCEAN_FLOOR)/water-predicate/biome seagrass placement chain. Seagrass blocks are
 * hardcoded by the canonical feature type. Modern generators emit weighted_random_selector output while legacy
 * pre-26.x generators emit the seagrass feature type with a plain probability; both exact shapes are accepted.
 * MCreator expresses the horizontal offset with a uniform int provider (its canonical approximation of vanilla's
 * same-ranged trapezoid provider, which the int-provider schema does not include).
 */
final class BridgeSeagrassFeature {

    private BridgeSeagrassFeature() {
    }

    static Map<String, Object> createSeagrassFeature(MCreator mcreator, CreateSeagrassFeatureTool.Args input)
            throws Exception {
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.FEATURE))
            throw new IllegalArgumentException("The active generator does not support feature elements");

        String elementName = BridgeElementCreation.prepareNewElement(mcreator, input.elementName, ModElementType.FEATURE);
        ModElement modElement = new ModElement(workspace, elementName, ModElementType.FEATURE);
        Feature feature = new Feature(modElement);

        double probability = validateChance("probability", input.probability, 0.4);
        int count = validateInt("countPerChunk", input.countPerChunk, 48, 1, 128);
        String generationStep = BridgeBlockFeature.normalizeGenerationStep(workspace,
                input.generationStep == null || input.generationStep.isBlank() ? "VEGETAL_DECORATION" : input.generationStep);

        feature.generationStep = new GenerationStep(workspace, generationStep);
        feature.restrictionBiomes = BridgeDimension.parseBiomes(workspace, input.restrictionBiomes, "restrictionBiomes", false);
        feature.skipPlacement = false;
        feature.generateCondition = null;
        feature.featurexml = seagrassXml(probability, count);

        List<GeneratorFile> previewFiles = dryRunFeatureGeneration(mcreator, feature);
        validateSeagrassOutputs(modElement, previewFiles, probability, count);
        BridgeBlockFeature.validateGeneratedFeatureOutputs(mcreator, workspace, previewFiles);

        Map<String, Object> extra = new LinkedHashMap<>();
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

    private static String seagrassXml(double probability, int count) {
        StringBuilder xml = new StringBuilder();
        xml.append("<xml xmlns=\"https://developers.google.com/blockly/xml\">");
        xml.append("<block type=\"feature_container\" deletable=\"false\" x=\"40\" y=\"40\">");
        xml.append("<value name=\"feature\"><block type=\"feature_seagrass\">");
        xml.append("<field name=\"probability\">").append(fmtChance(probability)).append("</field>");
        xml.append("</block></value>");
        // Vanilla seagrass placement: in_square/count/offset/heightmap(OCEAN_FLOOR)/water-predicate/biome.
        // MCreator's int provider schema has no trapezoid provider, so the horizontal offset uses the canonical
        // uniform provider over the same +-7 range vanilla's trapezoid covers, with a constant zero vertical offset.
        xml.append("<next><block type=\"placement_in_square\">");
        xml.append("<next><block type=\"placement_count\">");
        xml.append("<value name=\"count\"><block type=\"int_provider_constant\"><field name=\"value\">")
                .append(count).append("</field></block></value>");
        xml.append("<next><block type=\"placement_offset\">");
        xml.append("<value name=\"xz\"><block type=\"int_provider_uniform\"><field name=\"min\">-7</field><field name=\"max\">7</field></block></value>");
        xml.append("<value name=\"y\"><block type=\"int_provider_constant\"><field name=\"value\">0</field></block></value>");
        xml.append("<next><block type=\"placement_heightmap\"><field name=\"heightmap\">OCEAN_FLOOR</field>");
        xml.append("<next><block type=\"placement_block_predicate_filter\">");
        xml.append("<value name=\"condition\"><block type=\"block_predicate_matching_blocks\">");
        xml.append("<field name=\"x\">0</field><field name=\"y\">0</field><field name=\"z\">0</field>");
        xml.append("<value name=\"blockSet\"><block type=\"block_holderset_list\"><mutation inputs=\"1\"/>");
        xml.append("<field name=\"block0\">Blocks.WATER</field>");
        xml.append("</block></value>");
        xml.append("</block></value>");
        xml.append("<next><block type=\"placement_biome_filter\"></block></next>");
        xml.append("</block></next></block></next></block></next></block></next></block></next>");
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
            throw new IllegalArgumentException("Seagrass feature failed canonical generation preflight: " + e.getMessage(), e);
        }
    }

    private static void validateSeagrassOutputs(ModElement modElement, List<GeneratorFile> previewFiles,
            double probability, int count) {
        boolean configured = false;
        boolean placed = false;
        boolean completePlacement = false;
        boolean biomeAttachment = false;
        JsonObject seagrassConfig = null;
        for (GeneratorFile file : previewFiles) {
            String path = file.getFile().getPath().replace(File.separatorChar, '/');
            String contents = file.contents();
            if ((modElement.getRegistryName() + ".json").equals(file.getFile().getName())
                    && (path.contains("/configured_feature/") || path.contains("/worldgen/feature/"))) {
                configured = true;
                try {
                    seagrassConfig = JsonParser.parseString(contents).getAsJsonObject();
                } catch (Exception ignored) {
                    seagrassConfig = null;
                }
            }
            if ((modElement.getRegistryName() + ".json").equals(file.getFile().getName()) && path.contains("/placed_feature/")) {
                placed = true;
                completePlacement = validPlacedFeature(contents, count, workspaceFeatureId(modElement));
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
            throw new IllegalArgumentException("The active generator does not emit complete canonical seagrass "
                    + "configured-feature, offset/heightmap placed-feature, and biome-filter output (configured="
                    + configured + ", placed=" + placed + ", completePlacement=" + completePlacement + ")");
        if (!validSeagrassConfig(seagrassConfig, probability))
            throw new IllegalArgumentException("The active generator does not emit valid canonical seagrass configuration output: "
                    + abbreviate(seagrassConfig == null ? null : seagrassConfig.toString()));
        if (!biomeAttachment)
            throw new IllegalArgumentException("The active generator does not attach feature elements to biomes; "
                    + "created seagrass feature would never generate naturally. Use a Java mod generator with biome-modifier output");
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
            boolean offsetOk = false;
            boolean heightmapOk = false;
            boolean waterPredicateOk = false;
            for (JsonElement element : placed.getAsJsonArray("placement")) {
                if (!element.isJsonObject())
                    return false;
                JsonObject object = element.getAsJsonObject();
                String type = typeOf(object);
                types.add(type);
                if ("minecraft:count".equals(type)) {
                    if (object.has("count") && object.get("count").isJsonObject()
                            && object.getAsJsonObject("count").has("value")
                            && object.getAsJsonObject("count").get("value").getAsInt() == count)
                        countOk = true;
                    if (object.has("count") && object.get("count").isJsonPrimitive()
                            && object.get("count").getAsInt() == count)
                        countOk = true;
                }
                if ("minecraft:offset".equals(type))
                    offsetOk = validUniformRange(object.get("x"), -7, 7)
                            && validUniformRange(object.get("z"), -7, 7)
                            && validConstantZero(object.get("y"));
                // Legacy pre-26.x generators serialize the same modifier as random_offset with a single
                // horizontal spread provider applied to both axes.
                if ("minecraft:random_offset".equals(type))
                    offsetOk = validUniformRange(object.get("xz_spread"), -7, 7)
                            && validConstantZero(object.get("y_spread"));
                if ("minecraft:heightmap".equals(type)
                        && "OCEAN_FLOOR".equals(stringOrNull(object.get("heightmap"))))
                    heightmapOk = true;
                if ("minecraft:block_predicate_filter".equals(type) && object.has("predicate"))
                    waterPredicateOk = object.get("predicate").toString().contains("matching_blocks")
                            && object.get("predicate").toString().contains("water");
            }
            if (types.size() != 6
                    || !"minecraft:in_square".equals(types.get(0))
                    || !"minecraft:count".equals(types.get(1))
                    || !("minecraft:offset".equals(types.get(2)) || "minecraft:random_offset".equals(types.get(2)))
                    || !"minecraft:heightmap".equals(types.get(3))
                    || !"minecraft:block_predicate_filter".equals(types.get(4))
                    || !"minecraft:biome".equals(types.get(5)))
                return false;
            return countOk && offsetOk && heightmapOk && waterPredicateOk;
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean validSeagrassConfig(@Nullable JsonObject generatedConfig, double probability) {
        if (generatedConfig == null || !generatedConfig.has("type"))
            return false;
        String type = generatedConfig.get("type").getAsString();
        JsonObject config = generatedConfig.has("config") && generatedConfig.get("config").isJsonObject()
                ? generatedConfig.getAsJsonObject("config") : generatedConfig;
        if ("minecraft:seagrass".equals(type)) {
            // Legacy pre-26.x shape: plain probability object.
            return doubleEquals(config.get("probability"), probability);
        }
        if (!"minecraft:weighted_random_selector".equals(type))
            return false;
        // Modern shape: two weighted entries, tall seagrass first with the nested water-above predicate.
        if (!config.has("features") || !config.get("features").isJsonArray())
            return false;
        var features = config.getAsJsonArray("features");
        if (features.size() != 2)
            return false;
        // Freemarker computes probability*100 in decimal arithmetic and rounds half-up
        // (0.145 -> 14.5 -> 15); naive double math yields 14.499999999999998 -> 14, so the
        // validator must reproduce the exact decimal rounding the template performs.
        int tallWeight = BigDecimal.valueOf(probability).multiply(BigDecimal.valueOf(100))
                .setScale(0, RoundingMode.HALF_UP).intValue();
        int shortWeight = 100 - tallWeight;
        JsonObject tall = features.get(0).isJsonObject() ? features.get(0).getAsJsonObject() : null;
        JsonObject shortEntry = features.get(1).isJsonObject() ? features.get(1).getAsJsonObject() : null;
        if (tall == null || shortEntry == null)
            return false;
        if (!intEquals(tall.get("weight"), tallWeight) || !intEquals(shortEntry.get("weight"), shortWeight))
            return false;
        JsonObject tallData = tall.getAsJsonObject("data");
        JsonObject shortData = shortEntry.getAsJsonObject("data");
        if (tallData == null || shortData == null)
            return false;
        JsonObject tallFeature = tallData.getAsJsonObject("feature");
        JsonObject shortFeature = shortData.getAsJsonObject("feature");
        if (tallFeature == null || shortFeature == null)
            return false;
        if (!"minecraft:simple_block".equals(stringOrNull(tallFeature.get("type")))
                || !"minecraft:simple_block".equals(stringOrNull(shortFeature.get("type"))))
            return false;
        if (!tallFeature.toString().contains("tall_seagrass") || !shortFeature.toString().contains("seagrass"))
            return false;
        if (shortFeature.toString().contains("tall_seagrass"))
            return false;
        // Tall seagrass carries the nested water-above placement predicate; the short entry has none.
        if (!tallData.has("placement") || !tallData.toString().contains("matching_blocks")
                || !tallData.toString().contains("water"))
            return false;
        return shortData.has("placement") && shortData.get("placement").isJsonArray()
                && shortData.getAsJsonArray("placement").size() == 0;
    }

    private static boolean validUniformRange(@Nullable JsonElement range, int min, int max) {
        if (range == null)
            return false;
        if (range.isJsonPrimitive() && range.getAsJsonPrimitive().isNumber())
            return min == max && range.getAsInt() == min;
        if (range.isJsonObject()) {
            JsonObject object = range.getAsJsonObject();
            String type = stringOrNull(object.get("type"));
            if (type == null || !type.endsWith("uniform"))
                return false;
            return intEquals(object.get("min_inclusive"), min) && intEquals(object.get("max_inclusive"), max);
        }
        return false;
    }

    private static boolean validConstantZero(@Nullable JsonElement provider) {
        if (provider == null)
            return false;
        if (provider.isJsonPrimitive() && provider.getAsJsonPrimitive().isNumber())
            return provider.getAsInt() == 0;
        if (provider.isJsonObject()) {
            JsonObject object = provider.getAsJsonObject();
            return intEquals(object.get("value"), 0);
        }
        return false;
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
