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
import java.util.Set;

/**
 * Canonical schema-driven delta feature creation helper exposed through MCreator's built-in MCP.
 */
final class BridgeDeltaFeature {

    private static final Set<String> HEIGHTMAPS = Set.of("OCEAN_FLOOR_WG", "OCEAN_FLOOR", "WORLD_SURFACE_WG",
            "WORLD_SURFACE", "MOTION_BLOCKING", "MOTION_BLOCKING_NO_LEAVES");

    private BridgeDeltaFeature() {
    }

    static Map<String, Object> createDeltaFeature(MCreator mcreator, CreateDeltaFeatureTool.Args input) throws Exception {
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.FEATURE))
            throw new IllegalArgumentException("The active generator does not support feature elements");

        String elementName = BridgeElementCreation.prepareNewElement(mcreator, input.elementName, ModElementType.FEATURE);
        ModElement modElement = new ModElement(workspace, elementName, ModElementType.FEATURE);
        Feature feature = new Feature(modElement);

        MItemBlock contents = BridgeDimension.requiredBlock(workspace, input.contentsBlock, "Blocks.LAVA", "contentsBlock");
        MItemBlock rim = BridgeDimension.requiredBlock(workspace, input.rimBlock, "Blocks.MAGMA", "rimBlock");
        int size = validateInt("size", input.size, 5, 1, 16);
        int rimSize = validateInt("rimSize", input.rimSize, 1, 1, 16);
        int rarity = validateInt("rarity", input.rarity, 8, 1, 1024);
        String heightmap = normalizeHeightmap(input.heightmap);
        String generationStep = BridgeBlockFeature.normalizeGenerationStep(workspace,
                input.generationStep == null || input.generationStep.isBlank() ? "SURFACE_STRUCTURES" : input.generationStep);

        feature.generationStep = new GenerationStep(workspace, generationStep);
        feature.restrictionBiomes = BridgeDimension.parseBiomes(workspace, input.restrictionBiomes, "restrictionBiomes", false);
        feature.skipPlacement = false;
        feature.generateCondition = null;
        feature.featurexml = deltaFeatureXml(contents.getUnmappedValue(), rim.getUnmappedValue(), size, rimSize, rarity,
                heightmap);

        List<GeneratorFile> previewFiles = dryRunFeatureGeneration(mcreator, feature);
        validateDeltaFeatureOutputs(modElement, previewFiles, contents, rim, size, rimSize, rarity, heightmap);
        BridgeBlockFeature.validateGeneratedFeatureOutputs(mcreator, workspace, previewFiles);

        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("contentsBlock", contents.getUnmappedValue());
        extra.put("rimBlock", rim.getUnmappedValue());
        extra.put("size", size);
        extra.put("rimSize", rimSize);
        extra.put("rarity", rarity);
        extra.put("heightmap", heightmap);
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

    private static String deltaFeatureXml(String contents, String rim, int size, int rimSize, int rarity,
            String heightmap) {
        StringBuilder xml = new StringBuilder();
        xml.append("<xml xmlns=\"https://developers.google.com/blockly/xml\">");
        xml.append("<block type=\"feature_container\" deletable=\"false\" x=\"40\" y=\"40\">");
        xml.append("<value name=\"feature\"><block type=\"feature_delta\">");
        appendBlockStateInput(xml, "contents", contents);
        appendBlockStateInput(xml, "rim", rim);
        appendConstantIntInput(xml, "size", size);
        appendConstantIntInput(xml, "rimSize", rimSize);
        xml.append("</block></value>");
        xml.append("<next><block type=\"placement_rarity\"><field name=\"rarity\">").append(rarity).append("</field>");
        xml.append("<next><block type=\"placement_in_square\">");
        xml.append("<next><block type=\"placement_heightmap\"><field name=\"heightmap\">").append(heightmap).append("</field>");
        xml.append("<next><block type=\"placement_environment_scan\"><field name=\"maxSteps\">1</field><field name=\"direction\">DOWN</field>");
        xml.append("<value name=\"condition\"><block type=\"block_predicate_solid\"><field name=\"x\">0</field><field name=\"y\">0</field><field name=\"z\">0</field></block></value>");
        xml.append("<next><block type=\"placement_biome_filter\"></block></next>");
        xml.append("</block></next></block></next></block></next></block></next>");
        xml.append("</block></xml>");
        return xml.toString();
    }

    private static void appendBlockStateInput(StringBuilder xml, String name, String block) {
        xml.append("<value name=\"").append(name).append("\"><block type=\"blockstate_selector\"><mutation inputs=\"0\"/><field name=\"block\">")
                .append(xmlEscape(block)).append("</field></block></value>");
    }

    private static void appendConstantIntInput(StringBuilder xml, String name, int value) {
        xml.append("<value name=\"").append(name).append("\"><block type=\"int_provider_constant\"><field name=\"value\">")
                .append(value).append("</field></block></value>");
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
            throw new IllegalArgumentException("Delta feature failed canonical generation preflight: " + e.getMessage(), e);
        }
    }

    private static void validateDeltaFeatureOutputs(ModElement modElement, List<GeneratorFile> previewFiles,
            MItemBlock contents, MItemBlock rim, int size, int rimSize, int rarity, String heightmap) {
        boolean configured = false;
        boolean placed = false;
        boolean completePlacement = false;
        boolean biomeAttachment = false;
        JsonObject deltaConfig = null;
        String deltaConfigOutput = null;
        for (GeneratorFile file : previewFiles) {
            String path = file.getFile().getPath().replace(File.separatorChar, '/');
            String output = file.contents();
            if ((modElement.getRegistryName() + ".json").equals(file.getFile().getName())
                    && isConfiguredFeaturePath(path)) {
                configured = true;
                try {
                    deltaConfig = JsonParser.parseString(output).getAsJsonObject();
                    deltaConfigOutput = output;
                } catch (Exception ignored) {
                    deltaConfig = null;
                    deltaConfigOutput = output;
                }
            }
            if ((modElement.getRegistryName() + ".json").equals(file.getFile().getName())
                    && path.contains("/placed_feature/")) {
                placed = true;
                completePlacement = validPlacedFeature(output, rarity, heightmap, workspaceFeatureId(modElement));
            }
            if ((path.contains("/biome_modifier/") || path.contains("/worldgen/biome/"))
                    && BridgeBlockFeature.referencesGeneratedFeature(output, modElement.getRegistryName()))
                biomeAttachment = true;
        }
        if (!configured || !placed || !completePlacement)
            throw new IllegalArgumentException("The active generator does not emit complete canonical delta configured-feature, "
                    + "rarity/square/surface-heightmap placed-feature, and biome-filter output");
        if (!validDeltaConfig(deltaConfig, contents, rim, size, rimSize))
            throw new IllegalArgumentException("The active generator does not emit valid canonical delta configuration output: "
                    + abbreviate(deltaConfigOutput));
        if (!biomeAttachment)
            throw new IllegalArgumentException("The active generator does not attach feature elements to biomes; "
                    + "created delta feature would never generate naturally. Use a Java mod generator with biome-modifier output");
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

    private static boolean validPlacedFeature(String contents, int rarity, String heightmap, String expectedFeature) {
        try {
            JsonObject placed = JsonParser.parseString(contents).getAsJsonObject();
            if (!expectedFeature.equals(stringOrNull(placed.get("feature")))
                    || !placed.has("placement") || !placed.get("placement").isJsonArray())
                return false;
            JsonArray placement = placed.getAsJsonArray("placement");
            if (placement.size() != 5)
                return false;
            List<String> types = new ArrayList<>();
            boolean rarityFilter = false;
            boolean heightmapPlacement = false;
            boolean solidSurfaceScan = false;
            for (JsonElement element : placement) {
                if (!element.isJsonObject())
                    return false;
                JsonObject object = element.getAsJsonObject();
                String type = typeOf(object);
                types.add(type);
                if ("minecraft:rarity_filter".equals(type) && object.has("chance")
                        && object.get("chance").getAsInt() == rarity)
                    rarityFilter = true;
                if ("minecraft:heightmap".equals(type) && heightmap.equals(stringOrNull(object.get("heightmap"))))
                    heightmapPlacement = true;
                if ("minecraft:environment_scan".equals(type))
                    solidSurfaceScan = validSolidSurfaceScan(object);
            }
            return List.of("minecraft:rarity_filter", "minecraft:in_square", "minecraft:heightmap",
                    "minecraft:environment_scan", "minecraft:biome").equals(types) && rarityFilter && heightmapPlacement
                    && solidSurfaceScan;
        } catch (Exception e) {
            return false;
        }
    }


    private static boolean validSolidSurfaceScan(JsonObject object) {
        if (!"down".equalsIgnoreCase(stringOrNull(object.get("direction_of_search")))
                || !object.has("max_steps") || object.get("max_steps").getAsInt() != 1
                || !object.has("target_condition") || !object.get("target_condition").isJsonObject())
            return false;
        JsonObject target = object.getAsJsonObject("target_condition");
        if (!"minecraft:solid".equals(typeOf(target)))
            return false;
        if (!target.has("offset"))
            return true;
        if (!target.get("offset").isJsonArray())
            return false;
        JsonArray offset = target.getAsJsonArray("offset");
        return offset.size() == 3 && offset.get(0).getAsInt() == 0 && offset.get(1).getAsInt() == 0
                && offset.get(2).getAsInt() == 0;
    }

    private static boolean validDeltaConfig(@Nullable JsonObject generatedConfig, MItemBlock contents, MItemBlock rim,
            int size, int rimSize) {
        if (generatedConfig == null || !generatedConfig.has("type") || !generatedConfig.get("type").isJsonPrimitive()
                || !"minecraft:delta_feature".equals(generatedConfig.get("type").getAsString()))
            return false;
        JsonObject config = generatedConfig.has("config") && generatedConfig.get("config").isJsonObject()
                ? generatedConfig.getAsJsonObject("config") : generatedConfig;
        JsonElement contentsProvider = firstPresent(config, "contents", "contents_provider");
        JsonElement rimProvider = firstPresent(config, "rim", "rim_provider");
        return validBlockStateProvider(contentsProvider, contents) && validBlockStateProvider(rimProvider, rim)
                && intProviderMatches(firstPresent(config, "size"), size)
                && intProviderMatches(firstPresent(config, "rim_size", "rimSize"), rimSize);
    }

    @Nullable private static JsonElement firstPresent(JsonObject object, String... keys) {
        for (String key : keys) {
            if (object.has(key))
                return object.get(key);
        }
        return null;
    }

    private static boolean validBlockStateProvider(@Nullable JsonElement provider, MItemBlock expectedBlock) {
        if (provider == null)
            return false;
        if (provider.isJsonPrimitive() && provider.getAsJsonPrimitive().isString()) {
            return blockIdMatches(provider.getAsString(), expectedBlock);
        }
        boolean validObjectProvider = BridgeBlockFeature.validGeneratedBlockStateProvider(provider)
                || (provider.isJsonObject() && provider.getAsJsonObject().has("Name"));
        if (!validObjectProvider)
            return false;
        String generatedId = extractProviderBlockId(provider);
        if (generatedId == null)
            return false;
        return blockIdMatches(generatedId, expectedBlock);
    }

    private static boolean blockIdMatches(String generatedId, MItemBlock expectedBlock) {
        boolean comparable = false;
        boolean matched = false;
        for (int index = 0; index <= 1; index++) {
            String expected = normalizeRegistryId(expectedBlock.getMappedValue(index));
            if (expected == null)
                continue;
            comparable = true;
            if (registryIdsEqual(generatedId, expected))
                matched = true;
        }
        String expectedDefault = normalizeRegistryId(expectedBlock.getMappedValue());
        if (expectedDefault != null) {
            comparable = true;
            if (registryIdsEqual(generatedId, expectedDefault))
                matched = true;
        }
        return !comparable || matched;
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

    private static boolean intProviderMatches(@Nullable JsonElement provider, int expected) {
        if (provider == null)
            return false;
        if (provider.isJsonPrimitive() && provider.getAsJsonPrimitive().isNumber())
            return provider.getAsInt() == expected;
        if (!provider.isJsonObject())
            return false;
        JsonObject object = provider.getAsJsonObject();
        if (!object.has("value") || !object.get("value").isJsonPrimitive()
                || !object.getAsJsonPrimitive("value").isNumber())
            return false;
        if (object.getAsJsonPrimitive("value").getAsInt() != expected)
            return false;
        String type = stringOrNull(object.get("type"));
        return type == null || type.endsWith("constant");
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

    private static String normalizeHeightmap(@Nullable String input) {
        String value = input == null || input.isBlank() ? "WORLD_SURFACE_WG" : input.trim().toUpperCase(Locale.ROOT)
                .replace('-', '_').replace(' ', '_');
        if (!HEIGHTMAPS.contains(value))
            throw new IllegalArgumentException("heightmap must be one of " + String.join(", ", HEIGHTMAPS) + "; got: " + input);
        return value;
    }

    @Nullable private static String stringOrNull(@Nullable JsonElement element) {
        return element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()
                ? element.getAsString() : null;
    }

    @Nullable private static String typeOf(@Nullable JsonObject object) {
        if (object == null || !object.has("type") || !object.get("type").isJsonPrimitive())
            return null;
        String type = object.get("type").getAsString();
        return "environment_scan".equals(type) ? "minecraft:environment_scan" : type;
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
