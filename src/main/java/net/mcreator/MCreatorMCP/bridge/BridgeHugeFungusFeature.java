package net.mcreator.MCreatorMCP.bridge;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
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
 * Canonical schema-driven huge fungus feature creation helper exposed through MCreator's built-in MCP.
 */
final class BridgeHugeFungusFeature {

    private BridgeHugeFungusFeature() {
    }

    static Map<String, Object> createHugeFungusFeature(MCreator mcreator, CreateHugeFungusFeatureTool.Args input)
            throws Exception {
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.FEATURE))
            throw new IllegalArgumentException("The active generator does not support feature elements");

        String elementName = BridgeElementCreation.prepareNewElement(mcreator, input.elementName, ModElementType.FEATURE);
        ModElement modElement = new ModElement(workspace, elementName, ModElementType.FEATURE);
        Feature feature = new Feature(modElement);

        MItemBlock ground = BridgeDimension.requiredBlock(workspace, input.groundBlock, "Blocks.CRIMSON_NYLIUM", "groundBlock");
        MItemBlock stem = BridgeDimension.requiredBlock(workspace, input.stemBlock, "Blocks.CRIMSON_STEM", "stemBlock");
        MItemBlock hat = BridgeDimension.requiredBlock(workspace, input.hatBlock, "Blocks.NETHER_WART_BLOCK", "hatBlock");
        MItemBlock decor = BridgeDimension.requiredBlock(workspace, input.decorBlock, "Blocks.SHROOMLIGHT", "decorBlock");
        if ("Blocks.BEDROCK".equalsIgnoreCase(ground.getUnmappedValue()))
            throw new IllegalArgumentException("groundBlock cannot be bedrock: vanilla count-on-every-layer placement "
                    + "skips positions directly above bedrock, so the feature would never generate naturally");
        boolean planted = input.planted != null && input.planted;
        int count = validateInt("countPerChunk", input.countPerChunk, 1, 1, 16);
        String generationStep = BridgeBlockFeature.normalizeGenerationStep(workspace,
                input.generationStep == null || input.generationStep.isBlank() ? "VEGETAL_DECORATION" : input.generationStep);

        feature.generationStep = new GenerationStep(workspace, generationStep);
        feature.restrictionBiomes = BridgeDimension.parseBiomes(workspace, input.restrictionBiomes, "restrictionBiomes", false);
        feature.skipPlacement = false;
        feature.generateCondition = null;
        feature.featurexml = hugeFungusFeatureXml(ground.getUnmappedValue(), stem.getUnmappedValue(),
                hat.getUnmappedValue(), decor.getUnmappedValue(), planted, count);

        List<GeneratorFile> previewFiles = dryRunFeatureGeneration(mcreator, feature);
        validateHugeFungusFeatureOutputs(modElement, previewFiles, ground, stem, hat, decor, planted, count);
        BridgeBlockFeature.validateGeneratedFeatureOutputs(mcreator, workspace, previewFiles);

        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("groundBlock", ground.getUnmappedValue());
        extra.put("stemBlock", stem.getUnmappedValue());
        extra.put("hatBlock", hat.getUnmappedValue());
        extra.put("decorBlock", decor.getUnmappedValue());
        extra.put("planted", planted);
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

    private static String hugeFungusFeatureXml(String ground, String stem, String hat, String decor, boolean planted,
            int count) {
        StringBuilder xml = new StringBuilder();
        xml.append("<xml xmlns=\"https://developers.google.com/blockly/xml\">");
        xml.append("<block type=\"feature_container\" deletable=\"false\" x=\"40\" y=\"40\">");
        xml.append("<value name=\"feature\"><block type=\"feature_huge_fungus\">");
        appendBlockStateInput(xml, "ground", ground);
        appendBlockStateInput(xml, "stem", stem);
        appendBlockStateInput(xml, "hat", hat);
        appendBlockStateInput(xml, "decor", decor);
        xml.append("<field name=\"planted\">").append(planted ? "TRUE" : "FALSE").append("</field>");
        xml.append("<value name=\"replaceable_blocks\"><block type=\"block_predicate_matching_blocks\">");
        xml.append("<field name=\"x\">0</field><field name=\"y\">0</field><field name=\"z\">0</field>");
        xml.append("<value name=\"blockSet\"><block type=\"block_holderset_tag\"><field name=\"tag\">replaceable_by_trees</field></block></value>");
        xml.append("</block></value>");
        xml.append("</block></value>");
        xml.append("<next><block type=\"placement_count_on_every_layer\">");
        xml.append("<value name=\"count\"><block type=\"int_provider_constant\"><field name=\"value\">")
                .append(count).append("</field></block></value>");
        xml.append("<next><block type=\"placement_biome_filter\"></block></next>");
        xml.append("</block></next>");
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
            throw new IllegalArgumentException("Huge fungus feature failed canonical generation preflight: " + e.getMessage(), e);
        }
    }

    private static void validateHugeFungusFeatureOutputs(ModElement modElement, List<GeneratorFile> previewFiles,
            MItemBlock ground, MItemBlock stem, MItemBlock hat, MItemBlock decor, boolean planted, int count) {
        boolean configured = false;
        boolean placed = false;
        boolean completePlacement = false;
        boolean biomeAttachment = false;
        JsonObject fungusConfig = null;
        String placedOutput = null;
        String fungusConfigOutput = null;
        for (GeneratorFile file : previewFiles) {
            String path = file.getFile().getPath().replace(File.separatorChar, '/');
            String output = file.contents();
            if ((modElement.getRegistryName() + ".json").equals(file.getFile().getName())
                    && isConfiguredFeaturePath(path)) {
                configured = true;
                try {
                    fungusConfig = JsonParser.parseString(output).getAsJsonObject();
                    fungusConfigOutput = output;
                } catch (Exception ignored) {
                    fungusConfig = null;
                    fungusConfigOutput = output;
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
            throw new IllegalArgumentException("The active generator does not emit complete canonical huge fungus "
                    + "configured-feature, count-on-every-layer placed-feature, and biome-filter output (configured="
                    + configured + ", placed=" + placed + ", valid=" + completePlacement + "): " + abbreviate(placedOutput));
        if (!validHugeFungusConfig(fungusConfig, ground, stem, hat, decor, planted))
            throw new IllegalArgumentException("The active generator does not emit valid canonical huge fungus "
                    + "configuration output: " + abbreviate(fungusConfigOutput));
        if (!biomeAttachment)
            throw new IllegalArgumentException("The active generator does not attach feature elements to biomes; "
                    + "created huge fungus feature would never generate naturally. Use a Java mod generator with biome-modifier output");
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
            if (placement.size() != 2)
                return false;
            List<String> types = new ArrayList<>();
            boolean layerPlacement = false;
            for (JsonElement element : placement) {
                if (!element.isJsonObject())
                    return false;
                JsonObject object = element.getAsJsonObject();
                String type = typeOf(object);
                types.add(type);
                if ("minecraft:count_on_every_layer".equals(type) && object.has("count")
                        && object.get("count").isJsonObject() && object.getAsJsonObject("count").has("value")
                        && object.getAsJsonObject("count").get("value").getAsInt() == count)
                    layerPlacement = true;
                if ("minecraft:count_on_every_layer".equals(type) && object.has("count")
                        && object.get("count").isJsonPrimitive() && object.get("count").getAsInt() == count)
                    layerPlacement = true;
            }
            return List.of("minecraft:count_on_every_layer", "minecraft:biome").equals(types) && layerPlacement;
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean validHugeFungusConfig(@Nullable JsonObject generatedConfig, MItemBlock ground,
            MItemBlock stem, MItemBlock hat, MItemBlock decor, boolean planted) {
        if (generatedConfig == null || !generatedConfig.has("type") || !generatedConfig.get("type").isJsonPrimitive()
                || !"minecraft:huge_fungus".equals(generatedConfig.get("type").getAsString()))
            return false;
        JsonObject config = generatedConfig.has("config") && generatedConfig.get("config").isJsonObject()
                ? generatedConfig.getAsJsonObject("config") : generatedConfig;
        if (!validBlockStateProvider(firstPresent(config, "valid_base_block", "ground"), ground)
                || !validBlockStateProvider(firstPresent(config, "stem_state", "stem"), stem)
                || !validBlockStateProvider(firstPresent(config, "hat_state", "hat"), hat)
                || !validBlockStateProvider(firstPresent(config, "decor_state", "decor"), decor))
            return false;
        if (!config.has("replaceable_blocks") || !config.get("replaceable_blocks").isJsonObject())
            return false;
        if (!config.has("planted"))
            return !planted;
        JsonElement plantedElement = config.get("planted");
        if (!plantedElement.isJsonPrimitive())
            return false;
        JsonPrimitive plantedPrimitive = plantedElement.getAsJsonPrimitive();
        if (plantedPrimitive.isBoolean())
            return plantedPrimitive.getAsBoolean() == planted;
        return !planted && plantedPrimitive.isString() && "false".equalsIgnoreCase(plantedPrimitive.getAsString());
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
        if (provider.isJsonPrimitive() && provider.getAsJsonPrimitive().isString())
            return blockIdMatches(provider.getAsString(), expectedBlock);
        boolean validObjectProvider = BridgeBlockFeature.validGeneratedBlockStateProvider(provider)
                || (provider.isJsonObject() && provider.getAsJsonObject().has("Name"));
        if (!validObjectProvider)
            return false;
        String generatedId = extractProviderBlockId(provider);
        return generatedId != null && blockIdMatches(generatedId, expectedBlock);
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
