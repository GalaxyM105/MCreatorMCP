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
 * Canonical schema-driven replace-sphere (blob) feature creation helper exposed through MCreator's built-in MCP.
 * Serializes the vanilla {@code minecraft:replace_blobs} shape (nether blackstone/basalt blob behavior):
 * full-range uniform height placement, exact target/state blockstates, uniform radius 0-12.
 */
final class BridgeReplaceSphereFeature {

    private BridgeReplaceSphereFeature() {
    }

    static Map<String, Object> createReplaceSphereFeature(MCreator mcreator, CreateReplaceSphereFeatureTool.Args input)
            throws Exception {
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.FEATURE))
            throw new IllegalArgumentException("The active generator does not support feature elements");

        String elementName = BridgeElementCreation.prepareNewElement(mcreator, input.elementName, ModElementType.FEATURE);
        ModElement modElement = new ModElement(workspace, elementName, ModElementType.FEATURE);
        Feature feature = new Feature(modElement);

        MItemBlock targetBlock = BridgeDimension.requiredBlock(workspace, input.targetBlock, "minecraft:netherrack",
                "targetBlock");
        MItemBlock blobBlock = BridgeDimension.requiredBlock(workspace, input.blobBlock, "minecraft:basalt",
                "blobBlock");

        int radiusMin = validateInt("radiusMin", input.radiusMin, 3, 0, 12);
        int radiusMax = validateInt("radiusMax", input.radiusMax, 7, 0, 12);
        if (radiusMax < radiusMin)
            throw new IllegalArgumentException("radiusMax must not be smaller than radiusMin");
        int count = validateInt("countPerChunk", input.countPerChunk, 8, 1, 64);
        String generationStep = BridgeBlockFeature.normalizeGenerationStep(workspace,
                input.generationStep == null || input.generationStep.isBlank() ? "UNDERGROUND_DECORATION" : input.generationStep);

        feature.generationStep = new GenerationStep(workspace, generationStep);
        feature.restrictionBiomes = BridgeDimension.parseBiomes(workspace, input.restrictionBiomes, "restrictionBiomes", false);
        feature.skipPlacement = false;
        feature.generateCondition = null;
        feature.featurexml = replaceSphereXml(targetBlock.getUnmappedValue(), blobBlock.getUnmappedValue(),
                radiusMin, radiusMax, count);

        List<GeneratorFile> previewFiles = dryRunFeatureGeneration(mcreator, feature);
        validateReplaceSphereOutputs(modElement, previewFiles, workspace, targetBlock, blobBlock, radiusMin,
                radiusMax, count);
        BridgeBlockFeature.validateGeneratedFeatureOutputs(mcreator, workspace, previewFiles);

        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("targetBlock", targetBlock.getUnmappedValue());
        extra.put("blobBlock", blobBlock.getUnmappedValue());
        extra.put("radiusMin", radiusMin);
        extra.put("radiusMax", radiusMax);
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

    private static String replaceSphereXml(String targetBlock, String blobBlock, int radiusMin, int radiusMax,
            int count) {
        StringBuilder xml = new StringBuilder();
        xml.append("<xml xmlns=\"https://developers.google.com/blockly/xml\">");
        xml.append("<block type=\"feature_container\" deletable=\"false\" x=\"40\" y=\"40\">");
        xml.append("<value name=\"feature\"><block type=\"feature_replace_sphere\">");
        appendBlockStateInput(xml, "targetState", targetBlock);
        appendBlockStateInput(xml, "newState", blobBlock);
        xml.append("<value name=\"radius\"><block type=\"int_provider_uniform\">");
        xml.append("<field name=\"min\">").append(radiusMin).append("</field>");
        xml.append("<field name=\"max\">").append(radiusMax).append("</field>");
        xml.append("</block></value>");
        xml.append("</block></value>");
        xml.append("<next><block type=\"placement_count\">");
        xml.append("<value name=\"count\"><block type=\"int_provider_constant\"><field name=\"value\">")
                .append(count).append("</field></block></value>");
        xml.append("<next><block type=\"placement_in_square\">");
        // Vanilla basalt/blackstone blobs place with count/in_square/FULL_RANGE/biome: a uniform height
        // provider over the full world height (above_bottom 0 to below_top 0), never a heightmap.
        xml.append("<next><block type=\"placement_height_range\">");
        xml.append("<value name=\"height\"><block type=\"height_provider_uniform\">");
        xml.append("<value name=\"min\"><block type=\"vertical_anchor_above_bottom\"><field name=\"value\">0</field></block></value>");
        xml.append("<value name=\"max\"><block type=\"vertical_anchor_below_top\"><field name=\"value\">0</field></block></value>");
        xml.append("</block></value>");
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
            throw new IllegalArgumentException("Replace-sphere feature failed canonical generation preflight: " + e.getMessage(), e);
        }
    }

    private static void validateReplaceSphereOutputs(ModElement modElement, List<GeneratorFile> previewFiles,
            Workspace workspace, MItemBlock targetBlock, MItemBlock blobBlock, int radiusMin, int radiusMax,
            int count) {
        boolean configured = false;
        boolean placed = false;
        boolean completePlacement = false;
        boolean biomeAttachment = false;
        JsonObject sphereConfig = null;
        String placedOutput = null;
        String sphereConfigOutput = null;
        for (GeneratorFile file : previewFiles) {
            String path = file.getFile().getPath().replace(File.separatorChar, '/');
            String output = file.contents();
            if ((modElement.getRegistryName() + ".json").equals(file.getFile().getName())
                    && isConfiguredFeaturePath(path)) {
                configured = true;
                try {
                    sphereConfig = JsonParser.parseString(output).getAsJsonObject();
                    sphereConfigOutput = output;
                } catch (Exception ignored) {
                    sphereConfig = null;
                    sphereConfigOutput = output;
                }
            }
            if ((modElement.getRegistryName() + ".json").equals(file.getFile().getName())
                    && path.contains("/placed_feature/")) {
                placed = true;
                completePlacement = validPlacedFeature(output, count, workspaceFeatureId(modElement));
                placedOutput = output;
            }
            if ((path.contains("/biome_modifier/") || path.contains("/worldgen/biome/"))
                    && BridgeBlockFeature.referencesGeneratedFeature(output, modElement.getRegistryName()))
                biomeAttachment = true;
        }
        if (!configured || !placed || !completePlacement)
            throw new IllegalArgumentException("The active generator does not emit complete canonical replace-sphere "
                    + "configured-feature, full-range-height placed-feature, and biome-filter output (configured="
                    + configured + ", placed=" + placed + ", valid=" + completePlacement + "): " + abbreviate(placedOutput));
        if (!validSphereConfig(sphereConfig, workspace, targetBlock, blobBlock, radiusMin, radiusMax))
            throw new IllegalArgumentException("The active generator does not emit valid canonical replace-sphere "
                    + "configuration output (failed check: " + sphereConfigFailureDetail(sphereConfig, workspace,
                    targetBlock, blobBlock, radiusMin, radiusMax) + "): " + abbreviate(sphereConfigOutput));
        if (!biomeAttachment)
            throw new IllegalArgumentException("The active generator does not attach feature elements to biomes; "
                    + "created replace-sphere feature would never generate naturally. Use a Java mod generator with biome-modifier output");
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

    private static boolean validPlacedFeature(String contents, int count, String expectedFeature) {
        try {
            JsonObject placed = JsonParser.parseString(contents).getAsJsonObject();
            if (!expectedFeature.equals(stringOrNull(placed.get("feature")))
                    || !placed.has("placement") || !placed.get("placement").isJsonArray())
                return false;
            JsonArray placement = placed.getAsJsonArray("placement");
            List<String> types = new ArrayList<>();
            boolean countOk = false;
            boolean fullRangeHeight = false;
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
                            fullRangeHeight = true;
                    }
                }
            }
            return List.of("minecraft:count", "minecraft:in_square", "minecraft:height_range", "minecraft:biome").equals(types)
                    && countOk && fullRangeHeight;
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean validSphereConfig(@Nullable JsonObject generatedConfig, Workspace workspace,
            MItemBlock targetBlock, MItemBlock blobBlock, int radiusMin, int radiusMax) {
        // Vanilla registers blob feature types per target; both generator mappings emit
        // minecraft:netherrack_replace_blobs rather than a bare replace_blobs type.
        if (generatedConfig == null || !generatedConfig.has("type") || !generatedConfig.get("type").isJsonPrimitive()
                || !generatedConfig.get("type").getAsString().endsWith("replace_blobs"))
            return false;
        JsonObject config = generatedConfig.has("config") && generatedConfig.get("config").isJsonObject()
                ? generatedConfig.getAsJsonObject("config") : generatedConfig;
        if (!validExactBlockState(firstPresent(config, "target"), workspace, targetBlock))
            return false;
        if (!validExactBlockState(firstPresent(config, "state"), workspace, blobBlock))
            return false;
        return validRadius(firstPresent(config, "radius"), radiusMin, radiusMax);
    }

    static String sphereConfigFailureDetail(@Nullable JsonObject generatedConfig, Workspace workspace,
            MItemBlock targetBlock, MItemBlock blobBlock, int radiusMin, int radiusMax) {
        if (generatedConfig == null)
            return "config-unparseable";
        JsonObject config = generatedConfig.has("config") && generatedConfig.get("config").isJsonObject()
                ? generatedConfig.getAsJsonObject("config") : generatedConfig;
        if (!validExactBlockState(firstPresent(config, "target"), workspace, targetBlock))
            return "target";
        if (!validExactBlockState(firstPresent(config, "state"), workspace, blobBlock))
            return "state";
        if (!validRadius(firstPresent(config, "radius"), radiusMin, radiusMax))
            return "radius";
        return "type";
    }

    // Modern flat codecs serialize a plain blockstate as a bare registry string, while the legacy
    // config-wrapped codec serializes it as a {"Name": "..."} object; require the exact identity either way.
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

    private static boolean validRadius(@Nullable JsonElement radius, int radiusMin, int radiusMax) {
        if (radius == null)
            return false;
        if (radius.isJsonPrimitive() && radius.getAsJsonPrimitive().isNumber())
            return radiusMin == radiusMax && radius.getAsInt() == radiusMin;
        if (!radius.isJsonObject())
            return false;
        JsonObject object = radius.getAsJsonObject();
        JsonElement min = firstPresent(object, "min_inclusive", "min", "value");
        JsonElement max = firstPresent(object, "max_inclusive", "max");
        if (min == null || max == null) {
            // Constant provider serialized as a single value field.
            return radiusMin == radiusMax && min != null && min.getAsInt() == radiusMin;
        }
        return min.getAsInt() == radiusMin && max.getAsInt() == radiusMax;
    }

    @Nullable private static JsonElement firstPresent(JsonObject object, String... keys) {
        for (String key : keys) {
            if (object.has(key))
                return object.get(key);
        }
        return null;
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
