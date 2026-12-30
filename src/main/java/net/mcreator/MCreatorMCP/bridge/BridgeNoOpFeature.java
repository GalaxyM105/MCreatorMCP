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
 * Canonical schema-driven no-op feature creation helper exposed through MCreator's built-in MCP.
 * Validates generator support, generation step, biome restrictions, and the canonical
 * count/in-square/heightmap(MOTION_BLOCKING)/biome surface-scatter placement chain. Output is the canonical
 * no_op feature, which carries an empty configuration and intentionally places nothing; vanilla ships no
 * configured/placed no-op exemplar in its 26.3 datapack, so biome-attached generation uses the canonical
 * surface-scatter chain shared with forest rock and block pile. The helper exists for canonical
 * feature-type completeness: no-op features are useful as datapack placement-test anchors and placeholders.
 */
final class BridgeNoOpFeature {

    private BridgeNoOpFeature() {
    }

    static Map<String, Object> createNoOpFeature(MCreator mcreator, CreateNoOpFeatureTool.Args input)
            throws Exception {
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.FEATURE))
            throw new IllegalArgumentException("The active generator does not support feature elements");

        String elementName = BridgeElementCreation.prepareNewElement(mcreator, input.elementName, ModElementType.FEATURE);
        ModElement modElement = new ModElement(workspace, elementName, ModElementType.FEATURE);
        Feature feature = new Feature(modElement);

        int count = validateInt("countPerChunk", input.countPerChunk, 1, 1, 16);
        String generationStep = BridgeBlockFeature.normalizeGenerationStep(workspace,
                input.generationStep == null || input.generationStep.isBlank() ? "VEGETAL_DECORATION" : input.generationStep);

        feature.generationStep = new GenerationStep(workspace, generationStep);
        feature.restrictionBiomes = BridgeDimension.parseBiomes(workspace, input.restrictionBiomes, "restrictionBiomes", false);
        feature.skipPlacement = false;
        feature.generateCondition = null;
        feature.featurexml = noOpXml(count);

        List<GeneratorFile> previewFiles = dryRunFeatureGeneration(mcreator, feature);
        validateNoOpOutputs(modElement, previewFiles, count);
        BridgeBlockFeature.validateGeneratedFeatureOutputs(mcreator, workspace, previewFiles);

        Map<String, Object> extra = new LinkedHashMap<>();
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

    private static String noOpXml(int count) {
        StringBuilder xml = new StringBuilder();
        xml.append("<xml xmlns=\"https://developers.google.com/blockly/xml\">");
        xml.append("<block type=\"feature_container\" deletable=\"false\" x=\"40\" y=\"40\">");
        xml.append("<value name=\"feature\"><block type=\"feature_no_op\">");
        xml.append("</block></value>");
        // Canonical surface-scatter placement: count/in_square/heightmap(MOTION_BLOCKING)/biome.
        xml.append("<next><block type=\"placement_count\">");
        xml.append("<value name=\"count\"><block type=\"int_provider_constant\"><field name=\"value\">")
                .append(count).append("</field></block></value>");
        xml.append("<next><block type=\"placement_in_square\">");
        xml.append("<next><block type=\"placement_heightmap\"><field name=\"heightmap\">MOTION_BLOCKING</field>");
        xml.append("<next><block type=\"placement_biome_filter\"></block></next>");
        xml.append("</block></next></block></next></block></next>");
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
            throw new IllegalArgumentException("No-op feature failed canonical generation preflight: " + e.getMessage(), e);
        }
    }

    private static void validateNoOpOutputs(ModElement modElement, List<GeneratorFile> previewFiles, int count) {
        boolean configured = false;
        boolean placed = false;
        boolean completePlacement = false;
        boolean biomeAttachment = false;
        JsonObject noOpConfig = null;
        for (GeneratorFile file : previewFiles) {
            String path = file.getFile().getPath().replace(File.separatorChar, '/');
            String contents = file.contents();
            if ((modElement.getRegistryName() + ".json").equals(file.getFile().getName())
                    && (path.contains("/worldgen/configured_feature/") || path.contains("/worldgen/feature/"))) {
                configured = true;
                try {
                    noOpConfig = JsonParser.parseString(contents).getAsJsonObject();
                } catch (Exception ignored) {
                    noOpConfig = null;
                }
            }
            if ((modElement.getRegistryName() + ".json").equals(file.getFile().getName()) && path.contains("/worldgen/placed_feature/")) {
                placed = true;
                completePlacement = validPlacedFeature(contents, count, workspaceFeatureId(modElement));
            }
            if ((path.contains("/biome_modifier/") || path.contains("/worldgen/biome/"))
                    && !(modElement.getRegistryName() + ".json").equals(file.getFile().getName())
                    && BridgeBlockFeature.referencesGeneratedFeature(contents, modElement.getRegistryName()))
                biomeAttachment = true;
        }
        if (!configured || !placed || !completePlacement)
            throw new IllegalArgumentException("The active generator does not emit complete canonical no-op "
                    + "configured-feature, heightmap placed-feature, and biome-filter output (configured="
                    + configured + ", placed=" + placed + ", completePlacement=" + completePlacement + ")");
        if (!validNoOpConfig(noOpConfig))
            throw new IllegalArgumentException("The active generator does not emit valid canonical no-op configuration output: "
                    + abbreviate(noOpConfig == null ? null : noOpConfig.toString()));
        if (!biomeAttachment)
            throw new IllegalArgumentException("The active generator does not attach feature elements to biomes; "
                    + "created no-op feature would never generate naturally. Use a Java mod generator with biome-modifier output");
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
                if ("minecraft:heightmap".equals(type)
                        && "MOTION_BLOCKING".equals(stringOrNull(object.get("heightmap"))))
                    heightmapOk = true;
            }
            List<String> expected = List.of("minecraft:count", "minecraft:in_square",
                    "minecraft:heightmap", "minecraft:biome");
            return expected.equals(types) && countOk && heightmapOk;
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean validNoOpConfig(@Nullable JsonObject generatedConfig) {
        if (generatedConfig == null || !generatedConfig.has("type"))
            return false;
        if (!"minecraft:no_op".equals(generatedConfig.get("type").getAsString()))
            return false;
        // No-op output carries no meaningful configuration: modern flat output is exactly {"type": ...}
        // and legacy config-wrapped output carries an empty {} config object.
        if (generatedConfig.has("config")) {
            if (!generatedConfig.get("config").isJsonObject())
                return false;
            return generatedConfig.getAsJsonObject("config").size() == 0;
        }
        return generatedConfig.size() == 1;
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
}
