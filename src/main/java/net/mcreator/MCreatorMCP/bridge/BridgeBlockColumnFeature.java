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
import java.util.Locale;
import java.util.Map;

/**
 * Canonical schema-driven block-column feature creation helper exposed through MCreator's built-in MCP.
 * Serializes the vanilla {@code minecraft:block_column} shape (cave-vine/pointed-dripstone style vertical
 * columns): ordered base-to-tip layers with uniform height providers, configurable growth direction,
 * and the vanilla environment-scan placement chain anchored against the surface opposite column growth.
 */
final class BridgeBlockColumnFeature {

    private static final int MAX_LAYERS = 8;

    private BridgeBlockColumnFeature() {
    }

    static Map<String, Object> createBlockColumnFeature(MCreator mcreator, CreateBlockColumnFeatureTool.Args input)
            throws Exception {
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.FEATURE))
            throw new IllegalArgumentException("The active generator does not support feature elements");

        String elementName = BridgeElementCreation.prepareNewElement(mcreator, input.elementName, ModElementType.FEATURE);
        ModElement modElement = new ModElement(workspace, elementName, ModElementType.FEATURE);
        Feature feature = new Feature(modElement);

        boolean down = normalizeDirection(input.direction);
        boolean prioritizeTip = input.prioritizeTip == null || input.prioritizeTip;
        List<Layer> layers = parseLayers(workspace, input.layers);
        int count = validateInt("countPerChunk", input.countPerChunk, 1, 1, 16);
        String generationStep = BridgeBlockFeature.normalizeGenerationStep(workspace,
                input.generationStep == null || input.generationStep.isBlank() ? "VEGETAL_DECORATION" : input.generationStep);

        feature.generationStep = new GenerationStep(workspace, generationStep);
        feature.restrictionBiomes = BridgeDimension.parseBiomes(workspace, input.restrictionBiomes, "restrictionBiomes", false);
        feature.skipPlacement = false;
        feature.generateCondition = null;
        feature.featurexml = blockColumnXml(down, prioritizeTip, layers, count);

        List<GeneratorFile> previewFiles = dryRunFeatureGeneration(mcreator, feature);
        validateBlockColumnOutputs(modElement, previewFiles, workspace, down, prioritizeTip, layers, count);
        BridgeBlockFeature.validateGeneratedFeatureOutputs(mcreator, workspace, previewFiles);

        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("direction", down ? "down" : "up");
        extra.put("prioritizeTip", prioritizeTip);
        List<Map<String, Object>> layerInfo = new ArrayList<>();
        for (Layer layer : layers) {
            Map<String, Object> info = new LinkedHashMap<>();
            info.put("block", layer.block.getUnmappedValue());
            info.put("minHeight", layer.minHeight);
            info.put("maxHeight", layer.maxHeight);
            layerInfo.add(info);
        }
        extra.put("layers", layerInfo);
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

    private static boolean normalizeDirection(@Nullable String input) {
        String value = input == null || input.isBlank() ? "down" : input.trim().toLowerCase(Locale.ROOT);
        if ("down".equals(value))
            return true;
        if ("up".equals(value))
            return false;
        throw new IllegalArgumentException("direction must be up or down; got: " + input);
    }

    private static final class Layer {
        final MItemBlock block;
        final int minHeight;
        final int maxHeight;

        Layer(MItemBlock block, int minHeight, int maxHeight) {
            this.block = block;
            this.minHeight = minHeight;
            this.maxHeight = maxHeight;
        }
    }

    private static List<Layer> parseLayers(Workspace workspace, @Nullable List<String> input) {
        List<String> entries = input;
        if (entries == null)
            entries = List.of("minecraft:dripstone_block,1,4");
        if (entries.isEmpty())
            throw new IllegalArgumentException("layers must contain at least one entry; omit the parameter for the default dripstone column");
        if (entries.size() > MAX_LAYERS)
            throw new IllegalArgumentException("layers must contain at most " + MAX_LAYERS + " entries; got " + entries.size());
        List<Layer> layers = new ArrayList<>();
        for (int i = 0; i < entries.size(); i++) {
            String entry = entries.get(i) == null ? "" : entries.get(i).trim();
            if (entry.isBlank())
                throw new IllegalArgumentException("layers[" + i + "] must not be blank");
            String[] parts = entry.split(",", -1);
            if (parts.length != 1 && parts.length != 3)
                throw new IllegalArgumentException("layers[" + i + "] must be formatted '<block>' or "
                        + "'<block>,<minHeight>,<maxHeight>'; got: " + entry);
            MItemBlock block = BridgeDimension.requiredBlock(workspace, parts[0].trim(), null, "layers[" + i + "] block");
            int min = 1;
            int max = 3;
            if (parts.length == 3) {
                min = parseHeight("layers[" + i + "] minHeight", parts[1]);
                max = parseHeight("layers[" + i + "] maxHeight", parts[2]);
            }
            if (min > max)
                throw new IllegalArgumentException("layers[" + i + "] minHeight must not exceed maxHeight");
            layers.add(new Layer(block, min, max));
        }
        return layers;
    }

    private static int parseHeight(String field, String raw) {
        final int value;
        try {
            value = Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(field + " must be an integer; got: " + raw);
        }
        // Vanilla's layer codec is IntProviders.NON_NEGATIVE_CODEC: a zero minimum is valid and makes
        // the layer occasionally absent when the uniform height sample rolls zero.
        if (value < 0 || value > 64)
            throw new IllegalArgumentException(field + " must be between 0 and 64; got: " + value);
        return value;
    }

    private static String blockColumnXml(boolean down, boolean prioritizeTip, List<Layer> layers, int count) {
        StringBuilder xml = new StringBuilder();
        xml.append("<xml xmlns=\"https://developers.google.com/blockly/xml\">");
        xml.append("<block type=\"feature_container\" deletable=\"false\" x=\"40\" y=\"40\">");
        xml.append("<value name=\"feature\"><block type=\"feature_block_column\">");
        xml.append("<mutation inputs=\"").append(layers.size()).append("\"></mutation>");
        xml.append("<field name=\"direction\">").append(down ? "DOWN" : "UP").append("</field>");
        xml.append("<field name=\"prioritize_tip\">").append(prioritizeTip ? "TRUE" : "FALSE").append("</field>");
        // Vanilla cave vines and pointed dripstone allow placement through the #minecraft:air tag, which
        // covers cave and void air unlike the plain minecraft:air block match.
        xml.append("<value name=\"allowed_placement\"><block type=\"block_predicate_matching_blocks\">");
        xml.append("<field name=\"x\">0</field><field name=\"y\">0</field><field name=\"z\">0</field>");
        xml.append("<value name=\"blockSet\"><block type=\"block_holderset_tag\"><field name=\"tag\">minecraft:air</field></block></value>");
        xml.append("</block></value>");
        for (int i = 0; i < layers.size(); i++) {
            Layer layer = layers.get(i);
            xml.append("<value name=\"layer").append(i).append("\"><block type=\"block_column_layer\">");
            xml.append("<value name=\"height\"><block type=\"int_provider_uniform\">");
            xml.append("<field name=\"min\">").append(layer.minHeight).append("</field>");
            xml.append("<field name=\"max\">").append(layer.maxHeight).append("</field>");
            xml.append("</block></value>");
            xml.append("<value name=\"block\"><block type=\"blockstate_selector\"><mutation inputs=\"0\"/><field name=\"block\">")
                    .append(xmlEscape(layer.block.getUnmappedValue())).append("</field></block></value>");
            xml.append("</block></value>");
        }
        xml.append("</block></value>");
        // Vanilla column placements scan toward the anchoring surface opposite the growth direction:
        // hanging columns scan up to the ceiling then offset one down; standing columns scan down to
        // the floor then offset one up, matching vanilla pointed dripstone/speleothem placement.
        String scanDirection = down ? "up" : "down";
        int offsetY = down ? -1 : 1;
        xml.append("<next><block type=\"placement_count\">");
        xml.append("<value name=\"count\"><block type=\"int_provider_constant\"><field name=\"value\">")
                .append(count).append("</field></block></value>");
        xml.append("<next><block type=\"placement_in_square\">");
        xml.append("<next><block type=\"placement_height_range\">");
        xml.append("<value name=\"height\"><block type=\"height_provider_uniform\">");
        xml.append("<value name=\"min\"><block type=\"vertical_anchor_above_bottom\"><field name=\"value\">0</field></block></value>");
        xml.append("<value name=\"max\"><block type=\"vertical_anchor_absolute\"><field name=\"value\">256</field></block></value>");
        xml.append("</block></value>");
        xml.append("<next><block type=\"placement_environment_scan_advanced\">");
        xml.append("<field name=\"maxSteps\">12</field>");
        xml.append("<field name=\"direction\">").append(scanDirection.toUpperCase(Locale.ROOT)).append("</field>");
        xml.append("<value name=\"condition\"><block type=\"block_predicate_solid\">");
        xml.append("<field name=\"x\">0</field><field name=\"y\">0</field><field name=\"z\">0</field>");
        xml.append("</block></value>");
        xml.append("<value name=\"searchCondition\"><block type=\"block_predicate_matching_blocks\"><field name=\"x\">0</field><field name=\"y\">0</field><field name=\"z\">0</field><value name=\"blockSet\"><block type=\"block_holderset_tag\"><field name=\"tag\">minecraft:air</field></block></value></block></value>");
        xml.append("<next><block type=\"placement_offset\">");
        xml.append("<value name=\"xz\"><block type=\"int_provider_constant\"><field name=\"value\">0</field></block></value>");
        xml.append("<value name=\"y\"><block type=\"int_provider_constant\"><field name=\"value\">").append(offsetY).append("</field></block></value>");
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
            throw new IllegalArgumentException("Block-column feature failed canonical generation preflight: " + e.getMessage(), e);
        }
    }

    private static void validateBlockColumnOutputs(ModElement modElement, List<GeneratorFile> previewFiles,
            Workspace workspace, boolean down, boolean prioritizeTip, List<Layer> layers, int count) {
        boolean configured = false;
        boolean placed = false;
        boolean completePlacement = false;
        boolean biomeAttachment = false;
        JsonObject columnConfig = null;
        String placedOutput = null;
        String columnConfigOutput = null;
        for (GeneratorFile file : previewFiles) {
            String path = file.getFile().getPath().replace(File.separatorChar, '/');
            String output = file.contents();
            if ((modElement.getRegistryName() + ".json").equals(file.getFile().getName())
                    && isConfiguredFeaturePath(path)) {
                configured = true;
                try {
                    columnConfig = JsonParser.parseString(output).getAsJsonObject();
                    columnConfigOutput = output;
                } catch (Exception ignored) {
                    columnConfig = null;
                    columnConfigOutput = output;
                }
            }
            if ((modElement.getRegistryName() + ".json").equals(file.getFile().getName())
                    && path.contains("/placed_feature/")) {
                placed = true;
                completePlacement = validPlacedFeature(output, count, workspaceFeatureId(modElement), down);
                placedOutput = output;
            }
            if ((path.contains("/biome_modifier/") || path.contains("/worldgen/biome/"))
                    && BridgeBlockFeature.referencesGeneratedFeature(output, modElement.getRegistryName()))
                biomeAttachment = true;
        }
        if (!configured || !placed || !completePlacement)
            throw new IllegalArgumentException("The active generator does not emit complete canonical block-column "
                    + "configured-feature, environment-scan placed-feature, and biome-filter output (configured="
                    + configured + ", placed=" + placed + ", valid=" + completePlacement + "): " + abbreviate(placedOutput));
        if (!validBlockColumnConfig(columnConfig, workspace, down, prioritizeTip, layers))
            throw new IllegalArgumentException("The active generator does not emit valid canonical block-column "
                    + "configuration output: " + abbreviate(columnConfigOutput));
        if (!biomeAttachment)
            throw new IllegalArgumentException("The active generator does not attach feature elements to biomes; "
                    + "created block-column feature would never generate naturally. Use a Java mod generator with biome-modifier output");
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

    private static boolean validPlacedFeature(String contents, int count, String expectedFeature, boolean down) {
        try {
            JsonObject placed = JsonParser.parseString(contents).getAsJsonObject();
            if (!expectedFeature.equals(stringOrNull(placed.get("feature")))
                    || !placed.has("placement") || !placed.get("placement").isJsonArray())
                return false;
            JsonArray placement = placed.getAsJsonArray("placement");
            List<String> types = new ArrayList<>();
            boolean countOk = false;
            boolean uniformHeight = false;
            boolean scanOk = false;
            boolean offsetOk = false;
            String expectedScanDirection = down ? "up" : "down";
            int expectedOffsetY = down ? -1 : 1;
            for (JsonElement element : placement) {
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
                if ("minecraft:height_range".equals(type)) {
                    JsonElement height = object.get("height");
                    if (height != null && height.isJsonObject()) {
                        String heightType = stringOrNull(height.getAsJsonObject().get("type"));
                        if (heightType != null && heightType.endsWith("uniform"))
                            uniformHeight = true;
                    }
                }
                if ("minecraft:environment_scan".equals(type)) {
                    String direction = stringOrNull(object.get("direction_of_search"));
                    // The search condition must match the #minecraft:air tag so cave and void air also count,
                    // matching vanilla column scans; plain matching_blocks minecraft:air is insufficient.
                    boolean airTagSearch = object.toString().contains("#minecraft:air");
                    if (expectedScanDirection.equals(direction)
                            && object.has("max_steps") && object.get("max_steps").getAsInt() == 12
                            && airTagSearch)
                        scanOk = true;
                }
                if ("minecraft:offset".equals(type) || "minecraft:random_offset".equals(type)) {
                    // Legacy generators serialize the same modifier as random_offset with xz_spread/y_spread.
                    int x = object.has("x") ? object.get("x").getAsInt()
                            : object.has("xz_spread") ? object.get("xz_spread").getAsInt() : Integer.MIN_VALUE;
                    int y = object.has("y") ? object.get("y").getAsInt()
                            : object.has("y_spread") ? object.get("y_spread").getAsInt() : Integer.MIN_VALUE;
                    int z = object.has("z") ? object.get("z").getAsInt()
                            : object.has("xz_spread") ? object.get("xz_spread").getAsInt() : Integer.MIN_VALUE;
                    if (x == 0 && y == expectedOffsetY && z == 0)
                        offsetOk = true;
                }
            }
            List<String> expectedOffsets = List.of("minecraft:count", "minecraft:in_square", "minecraft:height_range",
                    "minecraft:environment_scan", "minecraft:offset", "minecraft:biome");
            List<String> legacyOffsets = List.of("minecraft:count", "minecraft:in_square", "minecraft:height_range",
                    "minecraft:environment_scan", "minecraft:random_offset", "minecraft:biome");
            return (expectedOffsets.equals(types) || legacyOffsets.equals(types))
                    && countOk && uniformHeight && scanOk && offsetOk;
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean validBlockColumnConfig(@Nullable JsonObject generatedConfig, Workspace workspace,
            boolean down, boolean prioritizeTip, List<Layer> layers) {
        if (generatedConfig == null || !generatedConfig.has("type") || !generatedConfig.get("type").isJsonPrimitive()
                || !generatedConfig.get("type").getAsString().endsWith("block_column"))
            return false;
        JsonObject config = generatedConfig.has("config") && generatedConfig.get("config").isJsonObject()
                ? generatedConfig.getAsJsonObject("config") : generatedConfig;
        String direction = stringOrNull(config.get("direction"));
        if (direction == null || !direction.equalsIgnoreCase(down ? "down" : "up"))
            return false;
        JsonElement tip = config.get("prioritize_tip");
        if (tip == null || !tip.isJsonPrimitive() || tip.getAsBoolean() != prioritizeTip)
            return false;
        JsonElement placement = config.get("allowed_placement");
        // Vanilla cave vines place through the #minecraft:air tag so carved cave air also counts.
        if (placement == null || !placement.toString().contains("air"))
            return false;
        JsonElement layersElement = config.get("layers");
        if (layersElement == null || !layersElement.isJsonArray())
            return false;
        JsonArray generatedLayers = layersElement.getAsJsonArray();
        if (generatedLayers.size() != layers.size())
            return false;
        for (int i = 0; i < layers.size(); i++) {
            if (!generatedLayers.get(i).isJsonObject())
                return false;
            JsonObject generatedLayer = generatedLayers.get(i).getAsJsonObject();
            JsonElement provider = generatedLayer.has("provider") ? generatedLayer.get("provider") : generatedLayer.get("block");
            if (!validExactBlockState(provider, workspace, layers.get(i).block))
                return false;
            if (!validUniformHeight(generatedLayer.get("height"), layers.get(i)))
                return false;
        }
        return true;
    }

    private static boolean validUniformHeight(@Nullable JsonElement height, Layer layer) {
        if (height == null)
            return false;
        // Vanilla serializes constant heights as a bare integer; uniform ranges as typed objects.
        if (height.isJsonPrimitive() && height.getAsJsonPrimitive().isNumber())
            return layer.minHeight == layer.maxHeight && height.getAsInt() == layer.minHeight;
        if (height.isJsonObject()) {
            JsonObject object = height.getAsJsonObject();
            String type = stringOrNull(object.get("type"));
            if (type == null || !type.endsWith("uniform"))
                return false;
            return intEquals(object.get("min_inclusive"), layer.minHeight)
                    && intEquals(object.get("max_inclusive"), layer.maxHeight);
        }
        return false;
    }

    // Modern flat codecs serialize a plain blockstate provider as a bare object carrying the registry id,
    // while the legacy config-wrapped codec nests it inside simple_state_provider state; require the exact
    // identity either way.
    private static boolean validExactBlockState(@Nullable JsonElement blockState, Workspace workspace,
            MItemBlock expectedBlock) {
        if (blockState == null)
            return false;
        String normalizedExpected = normalizeRegistryId(expectedRegistryId(workspace, expectedBlock.getUnmappedValue()));
        if (normalizedExpected == null)
            return false; // fail closed: unresolvable block identity can never be certified
        if (blockState.isJsonPrimitive() && blockState.getAsJsonPrimitive().isString())
            return registryIdsEqual(blockState.getAsString(), normalizedExpected);
        if (blockState.isJsonObject()) {
            String generatedId = extractProviderBlockId(blockState);
            return generatedId != null && registryIdsEqual(generatedId, normalizedExpected);
        }
        return false;
    }

    private static boolean intEquals(@Nullable JsonElement element, int expected) {
        return element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isNumber()
                && element.getAsInt() == expected;
    }

    // Resolves a datalist block reference to the registry identifier the generator emits, so
    // generated-output validation compares exact identities rather than unresolvable raw keys.
    // Custom elements resolve to modid:registryname; block-variant suffixes such as
    // CUSTOM:DimensionName.portal resolve to modid:registryname_suffix, matching the generator's
    // dimension templates. NameMapper cannot resolve these because the generator's blocksitems
    // mappings define no _mcreator_map_template.
    @Nullable private static String expectedRegistryId(Workspace workspace, String unmapped) {
        if (unmapped.regionMatches(true, 0, "CUSTOM:", 0, "CUSTOM:".length())) {
            String name = unmapped.substring("CUSTOM:".length());
            ModElement element = workspace.getModElementByName(name);
            String suffix = null;
            if (element == null) {
                int dot = name.lastIndexOf('.');
                if (dot > 0 && dot < name.length() - 1) {
                    element = workspace.getModElementByName(name.substring(0, dot));
                    if (element != null)
                        suffix = name.substring(dot + 1);
                }
            }
            if (element == null)
                return null;
            String registryName = element.getRegistryName();
            if (suffix != null)
                registryName = registryName + "_" + suffix.toLowerCase(Locale.ROOT);
            return workspace.getWorkspaceSettings().getModID() + ":" + registryName;
        }
        Map<?, ?> mapping = workspace.getGenerator().getMappings().getMapping("blocksitems");
        if (mapping == null)
            return null;
        Object value = mapping.get(unmapped);
        if (value instanceof List<?> values && values.size() > 1 && values.get(1) instanceof String listValue)
            return listValue;
        if (value instanceof String stringValue)
            return stringValue;
        return null;
    }

    @Nullable private static String extractProviderBlockId(@Nullable JsonElement provider) {
        if (provider == null || !provider.isJsonObject())
            return null;
        JsonObject object = provider.getAsJsonObject();
        if (object.has("id") && object.get("id").isJsonPrimitive())
            return object.get("id").getAsString();
        JsonObject state = object.getAsJsonObject("state");
        if (state != null && state.has("Name") && state.get("Name").isJsonPrimitive())
            return state.get("Name").getAsString();
        if (object.has("Name") && object.get("Name").isJsonPrimitive())
            return object.get("Name").getAsString();
        return null;
    }

    @Nullable private static String normalizeRegistryId(@Nullable String value) {
        if (value == null || value.isBlank() || value.startsWith("Blocks.") || value.startsWith("CUSTOM:"))
            return null;
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        int bracket = normalized.indexOf('[');
        if (bracket >= 0)
            normalized = normalized.substring(0, bracket);
        return normalized.isBlank() ? null : normalized;
    }

    private static boolean registryIdsEqual(String generated, String expected) {
        String left = generated.toLowerCase(Locale.ROOT);
        String right = expected.toLowerCase(Locale.ROOT);
        if (left.equals(right))
            return true;
        if (!left.contains(":") && right.endsWith(":" + left))
            return true;
        return !right.contains(":") && left.endsWith(":" + right);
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

    private static String xmlEscape(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&apos;");
    }
}
