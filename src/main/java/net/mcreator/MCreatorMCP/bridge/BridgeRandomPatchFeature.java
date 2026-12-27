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
 * Canonical schema-driven random-patch feature creation helper exposed through MCreator's built-in MCP.
 */
final class BridgeRandomPatchFeature {

    private static final Set<String> CONDITIONS = Set.of("air", "air_or_water", "replaceable", "solid",
            "would_survive", "true");

    private BridgeRandomPatchFeature() {
    }

    static Map<String, Object> createRandomPatchFeature(MCreator mcreator, CreateRandomPatchFeatureTool.Args input)
            throws Exception {
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.FEATURE))
            throw new IllegalArgumentException("The active generator does not support feature elements");

        String elementName = BridgeElementCreation.prepareNewElement(mcreator, input.elementName, ModElementType.FEATURE);
        ModElement modElement = new ModElement(workspace, elementName, ModElementType.FEATURE);
        Feature feature = new Feature(modElement);

        MItemBlock block = BridgeDimension.requiredBlock(workspace, input.block, "Blocks.RED_FLOWER#4", "block");
        int tries = validateInt("tries", input.tries, 128, 1, 4096);
        int xzSpread = validateInt("xzSpread", input.xzSpread, 7, 0, 16);
        int ySpread = validateInt("ySpread", input.ySpread, 3, 0, 16);
        String condition = normalizeCondition(input.condition);
        boolean scheduleTick = input.scheduleTick != null && input.scheduleTick;
        int count = validateInt("countPerChunk", input.countPerChunk, 1, 1, 16);
        String generationStep = BridgeBlockFeature.normalizeGenerationStep(workspace,
                input.generationStep == null || input.generationStep.isBlank() ? "VEGETAL_DECORATION" : input.generationStep);

        feature.generationStep = new GenerationStep(workspace, generationStep);
        feature.restrictionBiomes = BridgeDimension.parseBiomes(workspace, input.restrictionBiomes, "restrictionBiomes", false);
        feature.skipPlacement = false;
        feature.generateCondition = null;
        feature.featurexml = randomPatchFeatureXml(block.getUnmappedValue(), tries, xzSpread, ySpread, condition,
                scheduleTick, count);

        List<GeneratorFile> previewFiles = dryRunFeatureGeneration(mcreator, feature);
        validateRandomPatchFeatureOutputs(modElement, previewFiles, tries, xzSpread, ySpread, condition, scheduleTick);
        BridgeBlockFeature.validateGeneratedFeatureOutputs(mcreator, workspace, previewFiles);

        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("block", block.getUnmappedValue());
        extra.put("tries", tries);
        extra.put("xzSpread", xzSpread);
        extra.put("ySpread", ySpread);
        extra.put("condition", condition);
        extra.put("scheduleTick", scheduleTick);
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

    private static String normalizeCondition(@Nullable String input) {
        String value = input == null || input.isBlank() ? "air" : input.trim().toLowerCase(Locale.ROOT)
                .replace('-', '_').replace(' ', '_');
        if (!CONDITIONS.contains(value))
            throw new IllegalArgumentException("condition must be one of " + String.join(", ", CONDITIONS) + "; got: " + input);
        return value;
    }

    private static String randomPatchFeatureXml(String block, int tries, int xzSpread, int ySpread, String condition,
            boolean scheduleTick, int count) {
        StringBuilder xml = new StringBuilder();
        xml.append("<xml xmlns=\"https://developers.google.com/blockly/xml\">");
        xml.append("<block type=\"feature_container\" deletable=\"false\" x=\"40\" y=\"40\">");
        xml.append("<value name=\"feature\"><block type=\"feature_random_patch_simple\">");
        xml.append("<field name=\"tries\">").append(tries).append("</field>");
        xml.append("<field name=\"xzSpread\">").append(xzSpread).append("</field>");
        xml.append("<field name=\"ySpread\">").append(ySpread).append("</field>");
        appendBlockStateInput(xml, "block", block);
        xml.append("<value name=\"condition\">");
        appendCondition(xml, condition, block);
        xml.append("</value>");
        xml.append("<field name=\"schedule_tick\">").append(scheduleTick ? "TRUE" : "FALSE").append("</field>");
        xml.append("</block></value>");
        xml.append("<next><block type=\"placement_count\">");
        xml.append("<value name=\"count\"><block type=\"int_provider_constant\"><field name=\"value\">")
                .append(count).append("</field></block></value>");
        xml.append("<next><block type=\"placement_in_square\">");
        xml.append("<next><block type=\"placement_heightmap\"><field name=\"heightmap\">WORLD_SURFACE_WG</field>");
        xml.append("<next><block type=\"placement_biome_filter\"></block></next>");
        xml.append("</block></next></block></next></block></next>");
        xml.append("</block></xml>");
        return xml.toString();
    }

    private static void appendCondition(StringBuilder xml, String condition, String block) {
        switch (condition) {
            case "air_or_water" -> xml.append("<block type=\"block_predicate_is_air_or_water\"></block>");
            case "replaceable" -> {
                xml.append("<block type=\"block_predicate_replaceable\">");
                appendZeroOffsets(xml);
                xml.append("</block>");
            }
            case "solid" -> {
                xml.append("<block type=\"block_predicate_solid\">");
                appendZeroOffsets(xml);
                xml.append("</block>");
            }
            case "would_survive" -> {
                xml.append("<block type=\"block_predicate_would_survive\">");
                appendBlockStateInput(xml, "block", block);
                appendZeroOffsets(xml);
                xml.append("</block>");
            }
            case "true" -> xml.append("<block type=\"block_predicate_true\"></block>");
            default -> xml.append("<block type=\"block_predicate_is_air\"></block>");
        }
    }

    private static void appendZeroOffsets(StringBuilder xml) {
        xml.append("<field name=\"x\">0</field><field name=\"y\">0</field><field name=\"z\">0</field>");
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
            throw new IllegalArgumentException("Random-patch feature failed canonical generation preflight: " + e.getMessage(), e);
        }
    }

    private static void validateRandomPatchFeatureOutputs(ModElement modElement, List<GeneratorFile> previewFiles,
            int tries, int xzSpread, int ySpread, String condition, boolean scheduleTick) {
        boolean configured = false;
        boolean placed = false;
        boolean completePlacement = false;
        boolean biomeAttachment = false;
        JsonObject patchConfig = null;
        for (GeneratorFile file : previewFiles) {
            String path = file.getFile().getPath().replace(File.separatorChar, '/');
            String contents = file.contents();
            if ((modElement.getRegistryName() + ".json").equals(file.getFile().getName())
                    && isConfiguredFeaturePath(path)) {
                configured = true;
                try {
                    patchConfig = JsonParser.parseString(contents).getAsJsonObject();
                } catch (Exception ignored) {
                    patchConfig = null;
                }
            }
            if ((modElement.getRegistryName() + ".json").equals(file.getFile().getName()) && path.contains("placed_feature")) {
                placed = true;
                if (contents.contains("\"minecraft:count\"") && contents.contains("\"minecraft:in_square\"")
                        && contents.contains("\"minecraft:heightmap\"") && contents.contains("WORLD_SURFACE_WG")
                        && contents.contains("\"minecraft:biome\""))
                    completePlacement = true;
            }
            if ((path.contains("/biome_modifier/") || path.contains("/worldgen/biome/"))
                    && BridgeBlockFeature.referencesGeneratedFeature(contents, modElement.getRegistryName()))
                biomeAttachment = true;
        }
        if (!configured || !placed || !completePlacement)
            throw new IllegalArgumentException("The active generator does not emit complete canonical random-patch configured-feature, "
                    + "surface heightmap placed-feature, count, square, and biome-filter output");
        if (!validPatchConfig(patchConfig, tries, xzSpread, ySpread, condition, scheduleTick)) {
            if (scheduleTick && patchConfig != null && patchConfig.has("config"))
                throw new IllegalArgumentException("scheduleTick is not supported by the active generator: "
                        + "generated legacy random-patch output omits schedule_tick");
            throw new IllegalArgumentException("The active generator does not emit valid canonical random-patch configuration output");
        }
        if (!biomeAttachment)
            throw new IllegalArgumentException("The active generator does not attach feature elements to biomes; "
                    + "created random-patch feature would never generate naturally. Use a Java mod generator with biome-modifier output");
    }

    private static boolean isConfiguredFeaturePath(String path) {
        return path.contains("/worldgen/feature/") || path.contains("/configured_feature/");
    }

    private static boolean validPatchConfig(@Nullable JsonObject generatedConfig, int tries, int xzSpread, int ySpread,
            String condition, boolean scheduleTick) {
        if (generatedConfig == null || !generatedConfig.has("type") || !generatedConfig.get("type").isJsonPrimitive())
            return false;
        String type = generatedConfig.get("type").getAsString();
        if (generatedConfig.has("config") && generatedConfig.get("config").isJsonObject())
            return "minecraft:random_patch".equals(type)
                    && validLegacyPatchConfig(generatedConfig.getAsJsonObject("config"), tries, xzSpread, ySpread, condition,
                            scheduleTick);
        return "minecraft:simple_random_selector".equals(type)
                && validModernPatchConfig(generatedConfig, tries, xzSpread, ySpread, condition, scheduleTick);
    }

    private static boolean validLegacyPatchConfig(JsonObject config, int tries, int xzSpread, int ySpread,
            String condition, boolean scheduleTick) {
        if (scheduleTick)
            return false;
        if (intOrDefault(config, "tries", 128) != tries || intOrDefault(config, "xz_spread", 7) != xzSpread
                || intOrDefault(config, "y_spread", 3) != ySpread)
            return false;
        JsonObject patchFeature = config.getAsJsonObject("feature");
        if (patchFeature == null)
            return false;
        JsonObject simpleBlock = patchFeature.getAsJsonObject("feature");
        if (!validLegacySimpleBlock(simpleBlock))
            return false;
        JsonArray placement = patchFeature.has("placement") && patchFeature.get("placement").isJsonArray()
                ? patchFeature.getAsJsonArray("placement") : new JsonArray();
        return validConditionPlacement(placement, condition);
    }

    private static boolean validLegacySimpleBlock(@Nullable JsonObject simpleBlock) {
        if (simpleBlock == null || !simpleBlock.has("type")
                || !"minecraft:simple_block".equals(simpleBlock.get("type").getAsString()))
            return false;
        JsonObject config = simpleBlock.getAsJsonObject("config");
        return config != null && BridgeBlockFeature.validGeneratedBlockStateProvider(config.get("to_place"));
    }

    private static boolean validModernPatchConfig(JsonObject config, int tries, int xzSpread, int ySpread,
            String condition, boolean scheduleTick) {
        if (!config.has("features") || !config.get("features").isJsonArray())
            return false;
        JsonArray features = config.getAsJsonArray("features");
        if (features.size() != 1 || !features.get(0).isJsonObject())
            return false;
        JsonObject wrapped = features.get(0).getAsJsonObject();
        JsonObject simpleBlock = wrapped.getAsJsonObject("feature");
        if (simpleBlock == null || !simpleBlock.has("type")
                || !"minecraft:simple_block".equals(simpleBlock.get("type").getAsString())
                || !BridgeBlockFeature.validGeneratedBlockStateProvider(simpleBlock.get("to_place")))
            return false;
        boolean generatedScheduleTick = simpleBlock.has("schedule_tick") && simpleBlock.get("schedule_tick").getAsBoolean();
        if (generatedScheduleTick != scheduleTick)
            return false;
        if (!wrapped.has("placement") || !wrapped.get("placement").isJsonArray())
            return false;
        JsonArray placement = wrapped.getAsJsonArray("placement");
        return hasPatchCountAndOffset(placement, tries, xzSpread, ySpread) && validConditionPlacement(placement, condition);
    }

    private static boolean hasPatchCountAndOffset(JsonArray placement, int tries, int xzSpread, int ySpread) {
        boolean count = false;
        boolean offset = false;
        for (JsonElement element : placement) {
            if (!element.isJsonObject())
                continue;
            JsonObject object = element.getAsJsonObject();
            if ("minecraft:count".equals(typeOf(object)) && object.has("count") && object.get("count").getAsInt() == tries)
                count = true;
            if ("minecraft:offset".equals(typeOf(object)) && validSpread(object.getAsJsonObject("x"), xzSpread)
                    && validSpread(object.getAsJsonObject("y"), ySpread) && validSpread(object.getAsJsonObject("z"), xzSpread))
                offset = true;
        }
        return count && offset;
    }

    private static boolean validSpread(@Nullable JsonObject spread, int amount) {
        return spread != null && "minecraft:trapezoid".equals(typeOf(spread)) && spread.has("min") && spread.has("max")
                && spread.get("min").getAsInt() == -amount && spread.get("max").getAsInt() == amount;
    }

    private static boolean validConditionPlacement(JsonArray placement, String condition) {
        boolean foundFilter = false;
        boolean predicateMatches = false;
        for (JsonElement element : placement) {
            if (!element.isJsonObject())
                continue;
            JsonObject filter = element.getAsJsonObject();
            if (!"minecraft:block_predicate_filter".equals(typeOf(filter)))
                continue;
            foundFilter = true;
            JsonObject predicate = filter.getAsJsonObject("predicate");
            predicateMatches = predicateMatches(predicate, condition);
        }
        if ("true".equals(condition))
            return !foundFilter;
        return foundFilter && predicateMatches;
    }

    private static boolean predicateMatches(@Nullable JsonObject predicate, String condition) {
        if (predicate == null)
            return false;
        String type = typeOf(predicate);
        return switch (condition) {
            case "air" -> "minecraft:matching_blocks".equals(type) && predicate.has("blocks")
                    && predicate.get("blocks").isJsonPrimitive() && "minecraft:air".equals(predicate.get("blocks").getAsString());
            case "air_or_water" -> "minecraft:matching_blocks".equals(type)
                    && exactlyAirAndWater(predicate.get("blocks"));
            case "replaceable" -> "minecraft:replaceable".equals(type);
            case "solid" -> "minecraft:solid".equals(type);
            case "would_survive" -> "minecraft:would_survive".equals(type)
                    && validGeneratedBlockState(predicate.get("state"));
            default -> false;
        };
    }

    private static boolean validGeneratedBlockState(@Nullable JsonElement element) {
        if (element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()
                && !element.getAsString().isBlank())
            return true;
        if (element != null && element.isJsonObject() && element.getAsJsonObject().has("Name")
                && element.getAsJsonObject().get("Name").isJsonPrimitive()
                && !element.getAsJsonObject().get("Name").getAsString().isBlank())
            return true;
        return BridgeBlockFeature.validGeneratedBlockStateProvider(element);
    }

    private static boolean exactlyAirAndWater(@Nullable JsonElement element) {
        if (element == null || !element.isJsonArray() || element.getAsJsonArray().size() != 2)
            return false;
        boolean air = false;
        boolean water = false;
        for (JsonElement entry : element.getAsJsonArray()) {
            if (!entry.isJsonPrimitive() || !entry.getAsJsonPrimitive().isString())
                return false;
            air |= "minecraft:air".equals(entry.getAsString());
            water |= "minecraft:water".equals(entry.getAsString());
        }
        return air && water;
    }

    private static int intOrDefault(JsonObject object, String key, int defaultValue) {
        return object.has(key) && object.get(key).isJsonPrimitive() ? object.get(key).getAsInt() : defaultValue;
    }

    @Nullable private static String typeOf(@Nullable JsonObject object) {
        return object != null && object.has("type") && object.get("type").isJsonPrimitive()
                ? object.get("type").getAsString() : null;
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
