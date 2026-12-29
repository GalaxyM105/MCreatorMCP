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
 * Canonical schema-driven bamboo feature creation helper exposed through MCreator's built-in MCP.
 * Validates generator support, podzol probability range, generation step, biome restrictions, and the vanilla
 * count/in-square/water-depth/heightmap/biome bamboo vegetation placement chain. Vanilla bamboo stalks and
 * podzol conversion blocks are hardcoded by the bamboo feature type, matching the canonical template.
 */
final class BridgeBambooFeature {

    private BridgeBambooFeature() {
    }

    static Map<String, Object> createBambooFeature(MCreator mcreator, CreateBambooFeatureTool.Args input)
            throws Exception {
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.FEATURE))
            throw new IllegalArgumentException("The active generator does not support feature elements");

        String elementName = BridgeElementCreation.prepareNewElement(mcreator, input.elementName, ModElementType.FEATURE);
        ModElement modElement = new ModElement(workspace, elementName, ModElementType.FEATURE);
        Feature feature = new Feature(modElement);

        double probability = validateChance("probability", input.probability, 0.2);
        int count = validateInt("countPerChunk", input.countPerChunk, 1, 1, 16);
        String generationStep = BridgeBlockFeature.normalizeGenerationStep(workspace,
                input.generationStep == null || input.generationStep.isBlank() ? "VEGETAL_DECORATION" : input.generationStep);

        feature.generationStep = new GenerationStep(workspace, generationStep);
        feature.restrictionBiomes = BridgeDimension.parseBiomes(workspace, input.restrictionBiomes, "restrictionBiomes", false);
        feature.skipPlacement = false;
        feature.generateCondition = null;
        feature.featurexml = bambooXml(probability, count);

        List<GeneratorFile> previewFiles = dryRunFeatureGeneration(mcreator, feature);
        validateBambooOutputs(modElement, previewFiles, workspace, probability, count);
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

    private static String bambooXml(double probability, int count) {
        StringBuilder xml = new StringBuilder();
        xml.append("<xml xmlns=\"https://developers.google.com/blockly/xml\">");
        xml.append("<block type=\"feature_container\" deletable=\"false\" x=\"40\" y=\"40\">");
        xml.append("<value name=\"feature\"><block type=\"feature_bamboo\">");
        xml.append("<field name=\"probability\">").append(fmtChance(probability)).append("</field>");
        xml.append("</block></value>");
        // Vanilla bamboo_vegetation placement: count/in_square/surface_water_depth_filter(0)/heightmap(OCEAN_FLOOR)/biome.
        xml.append("<next><block type=\"placement_count\">");
        xml.append("<value name=\"count\"><block type=\"int_provider_constant\"><field name=\"value\">")
                .append(count).append("</field></block></value>");
        xml.append("<next><block type=\"placement_in_square\">");
        xml.append("<next><block type=\"placement_surface_water_depth\"><field name=\"depth\">0</field>");
        xml.append("<next><block type=\"placement_heightmap\"><field name=\"heightmap\">OCEAN_FLOOR</field>");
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
            throw new IllegalArgumentException("Bamboo feature failed canonical generation preflight: " + e.getMessage(), e);
        }
    }

    private static void validateBambooOutputs(ModElement modElement, List<GeneratorFile> previewFiles,
            Workspace workspace, double probability, int count) {
        boolean configured = false;
        boolean placed = false;
        boolean completePlacement = false;
        boolean biomeAttachment = false;
        JsonObject bambooConfig = null;
        for (GeneratorFile file : previewFiles) {
            String path = file.getFile().getPath().replace(File.separatorChar, '/');
            String contents = file.contents();
            if ((modElement.getRegistryName() + ".json").equals(file.getFile().getName())
                    && (path.contains("/configured_feature/") || path.contains("/worldgen/feature/"))) {
                configured = true;
                try {
                    bambooConfig = JsonParser.parseString(contents).getAsJsonObject();
                } catch (Exception ignored) {
                    bambooConfig = null;
                }
            }
            if ((modElement.getRegistryName() + ".json").equals(file.getFile().getName()) && path.contains("/placed_feature/")) {
                placed = true;
                completePlacement = validPlacedFeature(contents, count, workspaceFeatureId(modElement));
            }
            if ((path.contains("/biome_modifier/") || path.contains("/worldgen/biome/"))
                    && BridgeBlockFeature.referencesGeneratedFeature(contents, modElement.getRegistryName()))
                biomeAttachment = true;
        }
        if (!configured || !placed || !completePlacement)
            throw new IllegalArgumentException("The active generator does not emit complete canonical bamboo "
                    + "configured-feature, water-depth/heightmap placed-feature, and biome-filter output (configured="
                    + configured + ", placed=" + placed + ", completePlacement=" + completePlacement + ")");
        if (!validBambooConfig(bambooConfig, probability))
            throw new IllegalArgumentException("The active generator does not emit valid canonical bamboo configuration output: "
                    + abbreviate(bambooConfig == null ? null : bambooConfig.toString()));
        if (!biomeAttachment)
            throw new IllegalArgumentException("The active generator does not attach feature elements to biomes; "
                    + "created bamboo feature would never generate naturally. Use a Java mod generator with biome-modifier output");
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
            boolean waterDepthOk = false;
            boolean heightmapOk = false;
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
                if ("minecraft:surface_water_depth_filter".equals(type)
                        && object.has("max_water_depth") && object.get("max_water_depth").getAsInt() == 0)
                    waterDepthOk = true;
                if ("minecraft:heightmap".equals(type)
                        && "OCEAN_FLOOR".equals(stringOrNull(object.get("heightmap"))))
                    heightmapOk = true;
            }
            List<String> expected = List.of("minecraft:count", "minecraft:in_square", "minecraft:surface_water_depth_filter",
                    "minecraft:heightmap", "minecraft:biome");
            return expected.equals(types) && countOk && waterDepthOk && heightmapOk;
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean validBambooConfig(@Nullable JsonObject generatedConfig, double probability) {
        if (generatedConfig == null || !generatedConfig.has("type")
                || !"minecraft:bamboo".equals(generatedConfig.get("type").getAsString()))
            return false;
        JsonObject config = generatedConfig.has("config") && generatedConfig.get("config").isJsonObject()
                ? generatedConfig.getAsJsonObject("config") : generatedConfig;
        return doubleEquals(config.get("probability"), probability);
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
