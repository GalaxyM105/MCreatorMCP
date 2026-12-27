package net.mcreator.MCreatorMCP.bridge;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.mcreator.element.ModElementType;
import net.mcreator.element.parts.GenerationStep;
import net.mcreator.element.parts.MItemBlock;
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
 * Canonical schema-driven geode feature creation helper exposed through MCreator's built-in MCP.
 */
final class BridgeGeodeFeature {

    private static final List<String> DEFAULT_CRYSTALS = List.of("Blocks.SMALL_AMETHYST_BUD",
            "Blocks.MEDIUM_AMETHYST_BUD", "Blocks.LARGE_AMETHYST_BUD", "Blocks.AMETHYST_CLUSTER");

    private BridgeGeodeFeature() {
    }

    static Map<String, Object> createGeodeFeature(MCreator mcreator, CreateGeodeFeatureTool.Args input)
            throws Exception {
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.FEATURE))
            throw new IllegalArgumentException("The active generator does not support feature elements");

        String elementName = BridgeElementCreation.prepareNewElement(mcreator, input.elementName, ModElementType.FEATURE);
        ModElement modElement = new ModElement(workspace, elementName, ModElementType.FEATURE);
        Feature feature = new Feature(modElement);

        MItemBlock filling = BridgeDimension.requiredBlockOrAir(workspace, input.fillingBlock, "Blocks.AIR",
                "fillingBlock");
        MItemBlock innerLayer = BridgeDimension.requiredBlock(workspace, input.innerLayerBlock,
                "Blocks.AMETHYST_BLOCK", "innerLayerBlock");
        MItemBlock alternateInnerLayer = BridgeDimension.requiredBlock(workspace, input.alternateInnerLayerBlock,
                "Blocks.BUDDING_AMETHYST", "alternateInnerLayerBlock");
        MItemBlock middleLayer = BridgeDimension.requiredBlock(workspace, input.middleLayerBlock,
                "Blocks.CALCITE", "middleLayerBlock");
        MItemBlock outerLayer = BridgeDimension.requiredBlock(workspace, input.outerLayerBlock,
                "Blocks.SMOOTH_BASALT", "outerLayerBlock");
        List<MItemBlock> crystals = parseCrystals(workspace, input.crystalBlocks);
        double size = validateDouble("size", input.size, 1.0, 0.01, 1.0);
        int invalidBlocksThreshold = validateInt("invalidBlocksThreshold", input.invalidBlocksThreshold, 1, 0, 4096);
        int rarity = validateInt("rarity", input.rarity, 24, 1, 1024);
        int minY = validateInt("minY", input.minY, -58, -2032, 2031);
        int maxY = validateInt("maxY", input.maxY, 30, -2032, 2031);
        if (minY > maxY)
            throw new IllegalArgumentException("minY must be less than or equal to maxY");
        String generationStep = BridgeBlockFeature.normalizeGenerationStep(workspace,
                input.generationStep == null || input.generationStep.isBlank() ? "LOCAL_MODIFICATIONS" : input.generationStep);

        feature.generationStep = new GenerationStep(workspace, generationStep);
        feature.restrictionBiomes = BridgeDimension.parseBiomes(workspace, input.restrictionBiomes, "restrictionBiomes", false);
        feature.skipPlacement = false;
        feature.generateCondition = null;
        feature.featurexml = geodeFeatureXml(filling.getUnmappedValue(), innerLayer.getUnmappedValue(),
                alternateInnerLayer.getUnmappedValue(), middleLayer.getUnmappedValue(), outerLayer.getUnmappedValue(),
                crystals, size, invalidBlocksThreshold, rarity, minY, maxY);

        List<GeneratorFile> previewFiles = dryRunFeatureGeneration(mcreator, feature);
        validateGeodeFeatureOutputs(modElement, previewFiles, crystals.size(), size, invalidBlocksThreshold, rarity,
                minY, maxY);
        BridgeBlockFeature.validateGeneratedFeatureOutputs(mcreator, workspace, previewFiles);

        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("fillingBlock", filling.getUnmappedValue());
        extra.put("innerLayerBlock", innerLayer.getUnmappedValue());
        extra.put("alternateInnerLayerBlock", alternateInnerLayer.getUnmappedValue());
        extra.put("middleLayerBlock", middleLayer.getUnmappedValue());
        extra.put("outerLayerBlock", outerLayer.getUnmappedValue());
        extra.put("crystalBlocks", crystals.stream().map(MItemBlock::getUnmappedValue).toList());
        extra.put("size", size);
        extra.put("invalidBlocksThreshold", invalidBlocksThreshold);
        extra.put("rarity", rarity);
        extra.put("minY", minY);
        extra.put("maxY", maxY);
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

    private static List<MItemBlock> parseCrystals(Workspace workspace, @Nullable List<String> input) {
        if (input != null && input.isEmpty())
            throw new IllegalArgumentException("crystalBlocks must contain at least 1 entry");
        List<String> values = input == null ? DEFAULT_CRYSTALS : input;
        if (values.size() > 16)
            throw new IllegalArgumentException("crystalBlocks must contain at most 16 entries");
        List<MItemBlock> crystals = new ArrayList<>();
        for (int i = 0; i < values.size(); i++) {
            String value = values.get(i);
            if (value == null || value.isBlank())
                throw new IllegalArgumentException("crystalBlocks[" + i + "] must reference a block");
            crystals.add(BridgeDimension.requiredBlock(workspace, value, null, "crystalBlocks[" + i + "]"));
        }
        return crystals;
    }

    private static String geodeFeatureXml(String filling, String innerLayer, String alternateInnerLayer,
            String middleLayer, String outerLayer, List<MItemBlock> crystals, double size,
            int invalidBlocksThreshold, int rarity, int minY, int maxY) {
        StringBuilder xml = new StringBuilder();
        xml.append("<xml xmlns=\"https://developers.google.com/blockly/xml\">");
        xml.append("<block type=\"feature_container\" deletable=\"false\" x=\"40\" y=\"40\">");
        xml.append("<value name=\"feature\"><block type=\"feature_geode_simple\">");
        xml.append("<mutation inputs=\"").append(crystals.size()).append("\"/>");
        xml.append("<field name=\"size\">").append(numberText(size)).append("</field>");
        xml.append("<field name=\"cannot_replace_tag\">features_cannot_replace</field>");
        xml.append("<field name=\"invalid_blocks_count\">").append(invalidBlocksThreshold).append("</field>");
        xml.append("<field name=\"invalid_blocks_tag\">geode_invalid_blocks</field>");
        appendBlockStateInput(xml, "filling", filling);
        appendBlockStateInput(xml, "inner_layer", innerLayer);
        appendBlockStateInput(xml, "alternate_inner_layer", alternateInnerLayer);
        appendBlockStateInput(xml, "middle_layer", middleLayer);
        appendBlockStateInput(xml, "outer_layer", outerLayer);
        for (int i = 0; i < crystals.size(); i++)
            appendBlockStateInput(xml, "crystal" + i, crystals.get(i).getUnmappedValue());
        xml.append("</block></value>");
        xml.append("<next><block type=\"placement_rarity\"><field name=\"rarity\">").append(rarity).append("</field>");
        xml.append("<next><block type=\"placement_in_square\">");
        xml.append("<next><block type=\"placement_height_uniform\">");
        xml.append("<value name=\"min\"><block type=\"vertical_anchor_absolute\"><field name=\"value\">")
                .append(minY).append("</field></block></value>");
        xml.append("<value name=\"max\"><block type=\"vertical_anchor_absolute\"><field name=\"value\">")
                .append(maxY).append("</field></block></value>");
        xml.append("<next><block type=\"placement_biome_filter\"></block></next>");
        xml.append("</block></next></block></next></block></next>");
        xml.append("</block></xml>");
        return xml.toString();
    }

    private static void appendBlockStateInput(StringBuilder xml, String name, String block) {
        xml.append("<value name=\"").append(name).append("\"><block type=\"blockstate_selector\"><mutation inputs=\"0\"/><field name=\"block\">")
                .append(xmlEscape(block)).append("</field></block></value>");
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
            throw new IllegalArgumentException("Geode feature failed canonical generation preflight: " + e.getMessage(), e);
        }
    }

    private static void validateGeodeFeatureOutputs(ModElement modElement, List<GeneratorFile> previewFiles,
            int crystalCount, double size, int invalidBlocksThreshold, int rarity, int minY, int maxY) {
        boolean configured = false;
        boolean placed = false;
        boolean completePlacement = false;
        boolean biomeAttachment = false;
        JsonObject geodeConfig = null;
        for (GeneratorFile file : previewFiles) {
            String path = file.getFile().getPath().replace(File.separatorChar, '/');
            String contents = file.contents();
            if ((modElement.getRegistryName() + ".json").equals(file.getFile().getName())
                    && isConfiguredFeaturePath(path)) {
                configured = true;
                try {
                    geodeConfig = JsonParser.parseString(contents).getAsJsonObject();
                } catch (Exception ignored) {
                    geodeConfig = null;
                }
            }
            if ((modElement.getRegistryName() + ".json").equals(file.getFile().getName())
                    && path.contains("/placed_feature/")) {
                placed = true;
                completePlacement = validPlacedFeature(contents, rarity, minY, maxY,
                        workspaceFeatureId(modElement));
            }
            if ((path.contains("/biome_modifier/") || path.contains("/worldgen/biome/"))
                    && BridgeBlockFeature.referencesGeneratedFeature(contents, modElement.getRegistryName()))
                biomeAttachment = true;
        }
        if (!configured || !placed || !completePlacement)
            throw new IllegalArgumentException("The active generator does not emit complete canonical geode configured-feature, "
                    + "rarity/square/height-range placed-feature, and biome-filter output");
        if (!validGeodeConfig(geodeConfig, crystalCount, size, invalidBlocksThreshold))
            throw new IllegalArgumentException("The active generator does not emit valid canonical geode configuration output");
        if (!biomeAttachment)
            throw new IllegalArgumentException("The active generator does not attach feature elements to biomes; "
                    + "created geode feature would never generate naturally. Use a Java mod generator with biome-modifier output");
    }

    private static boolean isConfiguredFeaturePath(String path) {
        int slash = path.lastIndexOf('/');
        String parent = slash < 0 ? "" : path.substring(0, slash);
        return parent.endsWith("/worldgen/feature") || parent.endsWith("/worldgen/configured_feature")
                || parent.endsWith("/configured_feature");
    }

    private static String workspaceFeatureId(ModElement modElement) {
        return modElement.getWorkspace().getWorkspaceSettings().getModID() + ":" + modElement.getRegistryName();
    }

    private static boolean validPlacedFeature(String contents, int rarity, int minY, int maxY,
            String expectedFeature) {
        try {
            JsonObject placed = JsonParser.parseString(contents).getAsJsonObject();
            if (!expectedFeature.equals(stringOrNull(placed.get("feature")))
                    || !placed.has("placement") || !placed.get("placement").isJsonArray())
                return false;
            JsonArray placement = placed.getAsJsonArray("placement");
            if (placement.size() != 4)
                return false;
            List<String> types = new ArrayList<>();
            boolean rarityFilter = false;
            boolean height = false;
            for (JsonElement element : placement) {
                if (!element.isJsonObject())
                    return false;
                JsonObject object = element.getAsJsonObject();
                String type = typeOf(object);
                types.add(type);
                if ("minecraft:rarity_filter".equals(type) && object.has("chance")
                        && object.get("chance").getAsInt() == rarity)
                    rarityFilter = true;
                if ("minecraft:height_range".equals(type) && validUniformHeight(object.getAsJsonObject("height"), minY, maxY))
                    height = true;
            }
            return List.of("minecraft:rarity_filter", "minecraft:in_square", "minecraft:height_range",
                    "minecraft:biome").equals(types) && rarityFilter && height;
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean validUniformHeight(@Nullable JsonObject height, int minY, int maxY) {
        if (height == null || !"minecraft:uniform".equals(typeOf(height)))
            return false;
        JsonObject min = height.getAsJsonObject("min_inclusive");
        JsonObject max = height.getAsJsonObject("max_inclusive");
        return min != null && max != null && min.has("absolute") && max.has("absolute")
                && min.get("absolute").getAsInt() == minY && max.get("absolute").getAsInt() == maxY;
    }

    private static boolean validGeodeConfig(@Nullable JsonObject generatedConfig, int crystalCount, double size,
            int invalidBlocksThreshold) {
        if (generatedConfig == null || !generatedConfig.has("type") || !generatedConfig.get("type").isJsonPrimitive()
                || !"minecraft:geode".equals(generatedConfig.get("type").getAsString()))
            return false;
        JsonObject config = generatedConfig.has("config") && generatedConfig.get("config").isJsonObject()
                ? generatedConfig.getAsJsonObject("config") : generatedConfig;
        JsonObject blocks = config.getAsJsonObject("blocks");
        if (blocks == null)
            return false;
        if (!BridgeBlockFeature.validGeneratedBlockStateProvider(blocks.get("filling_provider"))
                || !BridgeBlockFeature.validGeneratedBlockStateProvider(blocks.get("inner_layer_provider"))
                || !BridgeBlockFeature.validGeneratedBlockStateProvider(blocks.get("alternate_inner_layer_provider"))
                || !BridgeBlockFeature.validGeneratedBlockStateProvider(blocks.get("middle_layer_provider"))
                || !BridgeBlockFeature.validGeneratedBlockStateProvider(blocks.get("outer_layer_provider")))
            return false;
        if (!validInnerPlacements(blocks.get("inner_placements"), crystalCount))
            return false;
        if (!"#features_cannot_replace".equals(stringOrNull(blocks.get("cannot_replace")))
                || !"#geode_invalid_blocks".equals(stringOrNull(blocks.get("invalid_blocks"))))
            return false;
        if (!validLayers(config.getAsJsonObject("layers"), size))
            return false;
        if (!config.has("crack") || !config.get("crack").isJsonObject())
            return false;
        if (!config.has("invalid_blocks_threshold")
                || config.get("invalid_blocks_threshold").getAsInt() != invalidBlocksThreshold)
            return false;
        return config.has("use_alternate_layer0_chance")
                && Math.abs(config.get("use_alternate_layer0_chance").getAsDouble() - 0.083) < 0.000001;
    }

    private static boolean validInnerPlacements(@Nullable JsonElement element, int crystalCount) {
        if (element == null || !element.isJsonArray() || element.getAsJsonArray().size() != crystalCount)
            return false;
        for (JsonElement crystal : element.getAsJsonArray()) {
            if (!validGeneratedBlockState(crystal))
                return false;
        }
        return true;
    }

    private static boolean validGeneratedBlockState(@Nullable JsonElement element) {
        if (element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()
                && !element.getAsString().isBlank())
            return true;
        return element != null && element.isJsonObject() && element.getAsJsonObject().has("Name")
                && element.getAsJsonObject().get("Name").isJsonPrimitive()
                && !element.getAsJsonObject().get("Name").getAsString().isBlank();
    }

    private static boolean validLayers(@Nullable JsonObject layers, double size) {
        if (layers == null)
            return false;
        if (size == 1.0)
            return layers.isEmpty();
        return close(layers, "filling", 1.7 * size) && close(layers, "inner_layer", 2.2 * size)
                && close(layers, "middle_layer", 3.2 * size) && close(layers, "outer_layer", 4.2 * size);
    }

    private static boolean close(JsonObject object, String key, double expected) {
        return object.has(key) && object.get(key).isJsonPrimitive()
                && Math.abs(object.get(key).getAsDouble() - expected) < 0.000001;
    }

    @Nullable private static String stringOrNull(@Nullable JsonElement element) {
        return element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()
                ? element.getAsString() : null;
    }

    @Nullable private static String typeOf(@Nullable JsonObject object) {
        return object != null && object.has("type") && object.get("type").isJsonPrimitive()
                ? object.get("type").getAsString() : null;
    }

    private static String numberText(double value) {
        return value == Math.rint(value) ? Integer.toString((int) value) : Double.toString(value);
    }

    private static int validateInt(String field, @Nullable Integer value, int defaultValue, int min, int max) {
        int result = value == null ? defaultValue : value;
        if (result < min || result > max)
            throw new IllegalArgumentException(field + " must be between " + min + " and " + max);
        return result;
    }

    private static double validateDouble(String field, @Nullable Double value, double defaultValue, double min,
            double max) {
        double result = value == null ? defaultValue : value;
        if (!Double.isFinite(result) || result < min || result > max)
            throw new IllegalArgumentException(field + " must be between " + min + " and " + max);
        return result;
    }

    private static String xmlEscape(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&apos;");
    }
}
