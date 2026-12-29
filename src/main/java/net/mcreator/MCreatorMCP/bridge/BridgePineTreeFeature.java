package net.mcreator.MCreatorMCP.bridge;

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
 * Canonical schema-driven pine tree feature creation helper exposed through MCreator's built-in MCP.
 * Validates generator support, exact soil/trunk/foliage block identities, pine foliage placer height uniform ranges
 * (codec-bounded), straight/giant trunk placer heights, generation step, biome restrictions, and the vanilla
 * count/in-square/water-depth/heightmap/biome taiga tree placement chain.
 */
final class BridgePineTreeFeature {

    private BridgePineTreeFeature() {
    }

    static Map<String, Object> createPineTreeFeature(MCreator mcreator, CreatePineTreeFeatureTool.Args input)
            throws Exception {
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.FEATURE))
            throw new IllegalArgumentException("The active generator does not support feature elements");

        String elementName = BridgeElementCreation.prepareNewElement(mcreator, input.elementName, ModElementType.FEATURE);
        ModElement modElement = new ModElement(workspace, elementName, ModElementType.FEATURE);
        Feature feature = new Feature(modElement);

        MItemBlock dirtBlock = BridgeDimension.requiredBlock(workspace, input.dirtBlock, "Blocks.DIRT#0", "dirtBlock");
        MItemBlock trunkBlock = BridgeDimension.requiredBlock(workspace,
                input.trunkBlock == null || input.trunkBlock.isBlank() ? "minecraft:spruce_log" : input.trunkBlock,
                null, "trunkBlock");
        MItemBlock foliageBlock = BridgeDimension.requiredBlock(workspace,
                input.foliageBlock == null || input.foliageBlock.isBlank() ? "minecraft:spruce_leaves" : input.foliageBlock,
                null, "foliageBlock");
        String variant = input.variant == null || input.variant.isBlank() ? "pine" : input.variant.trim();
        if (!"pine".equals(variant) && !"mega pine".equals(variant))
            throw new IllegalArgumentException("variant must be 'pine' or 'mega pine'");
        boolean mega = "mega pine".equals(variant);
        int foliageHeightMin = validateInt("foliageHeightMin", input.foliageHeightMin, 3, 0, 24);
        int foliageHeightMax = validateInt("foliageHeightMax", input.foliageHeightMax, 4, 0, 24);
        if (foliageHeightMin > foliageHeightMax)
            throw new IllegalArgumentException("foliageHeightMin must not exceed foliageHeightMax");
        int baseHeight = validateInt("baseHeight", input.baseHeight, 6, 0, 32);
        int heightVariationA = validateInt("heightVariationA", input.heightVariationA, 4, 0, 24);
        int heightVariationB = validateInt("heightVariationB", input.heightVariationB, 0, 0, 24);
        double beehiveChance = validateChance("beehiveChance", input.beehiveChance, 0.0);
        boolean forceDirt = input.forceDirt != null && input.forceDirt;
        boolean ignoreVines = input.ignoreVines == null || input.ignoreVines;
        int count = validateInt("countPerChunk", input.countPerChunk, 1, 1, 16);
        String generationStep = BridgeBlockFeature.normalizeGenerationStep(workspace,
                input.generationStep == null || input.generationStep.isBlank() ? "VEGETAL_DECORATION" : input.generationStep);

        feature.generationStep = new GenerationStep(workspace, generationStep);
        feature.restrictionBiomes = BridgeDimension.parseBiomes(workspace, input.restrictionBiomes, "restrictionBiomes", false);
        feature.skipPlacement = false;
        feature.generateCondition = null;
        feature.featurexml = pineTreeXml(dirtBlock.getUnmappedValue(), trunkBlock.getUnmappedValue(),
                foliageBlock.getUnmappedValue(), variant, foliageHeightMin, foliageHeightMax,
                baseHeight, heightVariationA, heightVariationB, beehiveChance, forceDirt, ignoreVines, count);

        List<GeneratorFile> previewFiles = dryRunFeatureGeneration(mcreator, feature);
        validatePineTreeOutputs(modElement, previewFiles, workspace, dirtBlock, trunkBlock, foliageBlock,
                variant, foliageHeightMin, foliageHeightMax, baseHeight, heightVariationA,
                heightVariationB, beehiveChance, forceDirt, ignoreVines, count);
        BridgeBlockFeature.validateGeneratedFeatureOutputs(mcreator, workspace, previewFiles);

        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("dirtBlock", dirtBlock.getUnmappedValue());
        extra.put("trunkBlock", trunkBlock.getUnmappedValue());
        extra.put("foliageBlock", foliageBlock.getUnmappedValue());
        extra.put("variant", variant);
        extra.put("foliageHeightMin", foliageHeightMin);
        extra.put("foliageHeightMax", foliageHeightMax);
        extra.put("baseHeight", baseHeight);
        extra.put("heightVariationA", heightVariationA);
        extra.put("heightVariationB", heightVariationB);
        extra.put("beehiveChance", beehiveChance);
        extra.put("forceDirt", forceDirt);
        extra.put("ignoreVines", ignoreVines);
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

    private static String pineTreeXml(String dirtBlock, String trunkBlock, String foliageBlock, String variant,
            int foliageHeightMin, int foliageHeightMax, int baseHeight, int heightVariationA,
            int heightVariationB, double beehiveChance, boolean forceDirt, boolean ignoreVines, int count) {
        boolean beehive = beehiveChance > 0.0;
        StringBuilder xml = new StringBuilder();
        xml.append("<xml xmlns=\"https://developers.google.com/blockly/xml\">");
        xml.append("<block type=\"feature_container\" deletable=\"false\" x=\"40\" y=\"40\">");
        xml.append("<value name=\"feature\"><block type=\"feature_tree_pine\">");
        xml.append("<mutation inputs=\"").append(beehive ? 1 : 0).append("\"/>");
        xml.append("<field name=\"type\">").append(variant).append("</field>");
        xml.append("<field name=\"base_height\">").append(baseHeight).append("</field>");
        xml.append("<field name=\"height_variation_a\">").append(heightVariationA).append("</field>");
        xml.append("<field name=\"height_variation_b\">").append(heightVariationB).append("</field>");
        xml.append("<field name=\"force_dirt\">").append(forceDirt ? "TRUE" : "FALSE").append("</field>");
        xml.append("<field name=\"ignore_vines\">").append(ignoreVines ? "TRUE" : "FALSE").append("</field>");
        appendBlockStateInput(xml, "dirt", dirtBlock);
        appendBlockStateInput(xml, "trunk", trunkBlock);
        appendBlockStateInput(xml, "foliage", foliageBlock);
        xml.append("<value name=\"foliage_height\"><block type=\"int_provider_uniform\"><field name=\"min\">")
                .append(foliageHeightMin).append("</field><field name=\"max\">").append(foliageHeightMax)
                .append("</field></block></value>");
        xml.append("<value name=\"root_placer\"><block type=\"root_placer_none\"></block></value>");
        if (beehive)
            xml.append("<value name=\"decorator0\"><block type=\"tree_decorator_beehive\"><field name=\"probability\">")
                    .append(fmtChance(beehiveChance)).append("</field></block></value>");
        xml.append("</block></value>");
        // Vanilla taiga tree placement: count/in_square/surface_water_depth_filter(0)/heightmap(OCEAN_FLOOR)/biome.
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
            throw new IllegalArgumentException("Pine tree feature failed canonical generation preflight: " + e.getMessage(), e);
        }
    }

    private static void validatePineTreeOutputs(ModElement modElement, List<GeneratorFile> previewFiles,
            Workspace workspace, MItemBlock dirtBlock, MItemBlock trunkBlock, MItemBlock foliageBlock, String variant,
            int foliageHeightMin, int foliageHeightMax, int baseHeight, int heightVariationA,
            int heightVariationB, double beehiveChance, boolean forceDirt, boolean ignoreVines, int count) {
        boolean configured = false;
        boolean placed = false;
        boolean completePlacement = false;
        boolean biomeAttachment = false;
        JsonObject treeConfig = null;
        for (GeneratorFile file : previewFiles) {
            String path = file.getFile().getPath().replace(File.separatorChar, '/');
            String contents = file.contents();
            if ((modElement.getRegistryName() + ".json").equals(file.getFile().getName())
                    && (path.contains("configured_feature") || path.contains("worldgen/feature"))) {
                configured = true;
                try {
                    treeConfig = JsonParser.parseString(contents).getAsJsonObject();
                } catch (Exception ignored) {
                    treeConfig = null;
                }
            }
            if ((modElement.getRegistryName() + ".json").equals(file.getFile().getName()) && path.contains("placed_feature")) {
                placed = true;
                completePlacement = validPlacedFeature(contents, count, workspaceFeatureId(modElement));
            }
            if ((path.contains("/biome_modifier/") || path.contains("/worldgen/biome/"))
                    && BridgeBlockFeature.referencesGeneratedFeature(contents, modElement.getRegistryName()))
                biomeAttachment = true;
        }
        if (!configured || !placed || !completePlacement)
            throw new IllegalArgumentException("The active generator does not emit complete canonical pine tree "
                    + "configured-feature, water-depth/heightmap placed-feature, and biome-filter output (configured="
                    + configured + ", placed=" + placed + ", completePlacement=" + completePlacement + ")");
        if (!validPineTreeConfig(treeConfig, workspace, dirtBlock, trunkBlock, foliageBlock, variant,
                foliageHeightMin, foliageHeightMax, baseHeight, heightVariationA, heightVariationB,
                beehiveChance, forceDirt, ignoreVines))
            throw new IllegalArgumentException("The active generator does not emit valid canonical pine tree configuration output: "
                    + abbreviate(treeConfig == null ? null : treeConfig.toString()));
        if (!biomeAttachment)
            throw new IllegalArgumentException("The active generator does not attach feature elements to biomes; "
                    + "created pine tree feature would never generate naturally. Use a Java mod generator with biome-modifier output");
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

    private static boolean validPineTreeConfig(@Nullable JsonObject generatedConfig, Workspace workspace,
            MItemBlock dirtBlock, MItemBlock trunkBlock, MItemBlock foliageBlock, String variant,
            int foliageHeightMin, int foliageHeightMax, int baseHeight, int heightVariationA,
            int heightVariationB, double beehiveChance, boolean forceDirt, boolean ignoreVines) {
        boolean mega = "mega pine".equals(variant);
        if (generatedConfig == null || !generatedConfig.has("type")
                || !"minecraft:tree".equals(generatedConfig.get("type").getAsString()))
            return false;
        JsonObject config = generatedConfig.has("config") && generatedConfig.get("config").isJsonObject()
                ? generatedConfig.getAsJsonObject("config") : generatedConfig;
        if (!config.has("trunk_provider") || !config.has("foliage_provider") || !config.has("trunk_placer")
                || !config.has("foliage_placer") || !config.has("minimum_size") || !config.has("decorators"))
            return false;
        if (!config.has("ignore_vines") || config.get("ignore_vines").getAsBoolean() != ignoreVines)
            return false;
        JsonObject trunkPlacer = config.getAsJsonObject("trunk_placer");
        String expectedTrunkPlacer = mega ? "minecraft:giant_trunk_placer" : "minecraft:straight_trunk_placer";
        if (trunkPlacer == null || !expectedTrunkPlacer.equals(stringOrNull(trunkPlacer.get("type"))))
            return false;
        if (!intEquals(trunkPlacer.get("base_height"), baseHeight)
                || !intEquals(trunkPlacer.get("height_rand_a"), heightVariationA)
                || !intEquals(trunkPlacer.get("height_rand_b"), heightVariationB))
            return false;
        JsonObject foliagePlacer = config.getAsJsonObject("foliage_placer");
        String expectedFoliagePlacer = mega ? "minecraft:mega_pine_foliage_placer" : "minecraft:pine_foliage_placer";
        if (foliagePlacer == null || !expectedFoliagePlacer.equals(stringOrNull(foliagePlacer.get("type"))))
            return false;
        String heightKey = mega ? "crown_height" : "height";
        if (!validUniformRange(foliagePlacer.get(heightKey), foliageHeightMin, foliageHeightMax))
            return false;
        int expectedOffset = mega ? 0 : 1;
        int expectedRadius = mega ? 0 : 1;
        if (!intEquals(foliagePlacer.get("offset"), expectedOffset) || !intEquals(foliagePlacer.get("radius"), expectedRadius))
            return false;
        JsonObject minimumSize = config.getAsJsonObject("minimum_size");
        if (minimumSize == null || !"minecraft:two_layers_feature_size".equals(stringOrNull(minimumSize.get("type"))))
            return false;
        int expectedLimit = mega ? 1 : 2;
        int expectedLower = mega ? 1 : 0;
        if (!intEquals(minimumSize.get("limit"), expectedLimit) || !intEquals(minimumSize.get("lower_size"), expectedLower)
                || !intEquals(minimumSize.get("upper_size"), 2))
            return false;
        if (!validExactBlockState(config.get("trunk_provider"), workspace, trunkBlock)
                || !validExactBlockState(config.get("foliage_provider"), workspace, foliageBlock))
            return false;
        if (config.has("below_trunk_provider")) {
            if (!validDirtProvider(config, workspace, dirtBlock, forceDirt))
                return false;
        } else if (config.has("dirt_provider")) {
            if (!validExactBlockState(config.get("dirt_provider"), workspace, dirtBlock))
                return false;
        } else {
            return false;
        }
        return validBeehiveDecorators(config.get("decorators"), beehiveChance);
    }

    private static boolean validBeehiveDecorators(@Nullable JsonElement decorators, double beehiveChance) {
        if (decorators == null || !decorators.isJsonArray())
            return false;
        var array = decorators.getAsJsonArray();
        if (beehiveChance <= 0.0)
            return array.size() == 0;
        if (array.size() != 1 || !array.get(0).isJsonObject())
            return false;
        JsonObject decorator = array.get(0).getAsJsonObject();
        return "minecraft:beehive".equals(stringOrNull(decorator.get("type")))
                && doubleEquals(decorator.get("probability"), beehiveChance);
    }

    private static boolean validDirtProvider(JsonObject config, Workspace workspace, MItemBlock dirtBlock,
            boolean forceDirt) {
        if (!config.has("below_trunk_provider"))
            return false;
        JsonElement belowTrunk = config.get("below_trunk_provider");
        if (!belowTrunk.isJsonObject())
            return false;
        JsonObject object = belowTrunk.getAsJsonObject();
        boolean ruleBased = object.has("type") && "minecraft:rule_based".equals(object.get("type").getAsString());
        if (ruleBased == forceDirt)
            return false;
        if (forceDirt)
            return validExactBlockState(belowTrunk, workspace, dirtBlock);
        var rules = object.has("rules") && object.get("rules").isJsonArray() ? object.getAsJsonArray("rules") : null;
        if (rules == null || rules.isEmpty())
            return false;
        JsonObject rule = rules.get(0).isJsonObject() ? rules.get(0).getAsJsonObject() : null;
        if (rule == null || !rule.has("then"))
            return false;
        if (!rule.toString().contains("cannot_replace_below_tree_trunk"))
            return false;
        return validExactBlockState(rule.get("then"), workspace, dirtBlock);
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

    private static boolean validExactBlockState(@Nullable JsonElement blockState, Workspace workspace,
            MItemBlock expectedBlock) {
        if (blockState == null)
            return false;
        String normalizedExpected = normalizeRegistryId(expectedRegistryId(workspace, expectedBlock.getUnmappedValue()));
        if (normalizedExpected == null)
            return false;
        if (blockState.isJsonPrimitive() && blockState.getAsJsonPrimitive().isString())
            return registryIdsEqual(blockState.getAsString(), normalizedExpected);
        if (blockState.isJsonObject()) {
            String generatedId = extractProviderBlockId(blockState);
            return generatedId != null && registryIdsEqual(generatedId, normalizedExpected);
        }
        return false;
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
    // so integral chance fields must render without a trailing fraction for byte-identical generation output.
    private static String fmtChance(double value) {
        if (value == Math.floor(value) && !Double.isInfinite(value))
            return Long.toString((long) value);
        return Double.toString(value);
    }

    private static String xmlEscape(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&apos;");
    }
}
