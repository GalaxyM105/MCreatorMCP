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
 * Canonical schema-driven mangrove tree feature creation helper exposed through MCreator's built-in MCP.
 * Validates generator support, exact soil/trunk/foliage/root/muddy-root/above-root/propagule block identities,
 * upwards-branching trunk placer parameters, mangrove root placer parameters, optional propagule/leave-vine/beehive
 * decorators, generation step, biome restrictions, and the vanilla count/in-square/water-depth/heightmap/biome
 * mangrove placement chain.
 */
final class BridgeMangroveTreeFeature {

    private BridgeMangroveTreeFeature() {
    }

    static Map<String, Object> createMangroveTreeFeature(MCreator mcreator, CreateMangroveTreeFeatureTool.Args input)
            throws Exception {
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.FEATURE))
            throw new IllegalArgumentException("The active generator does not support feature elements");

        String elementName = BridgeElementCreation.prepareNewElement(mcreator, input.elementName, ModElementType.FEATURE);
        ModElement modElement = new ModElement(workspace, elementName, ModElementType.FEATURE);
        Feature feature = new Feature(modElement);

        MItemBlock dirtBlock = BridgeDimension.requiredBlock(workspace, input.dirtBlock, "Blocks.DIRT#0", "dirtBlock");
        MItemBlock trunkBlock = BridgeDimension.requiredBlock(workspace,
                input.trunkBlock == null || input.trunkBlock.isBlank() ? "minecraft:mangrove_log" : input.trunkBlock,
                null, "trunkBlock");
        MItemBlock foliageBlock = BridgeDimension.requiredBlock(workspace,
                input.foliageBlock == null || input.foliageBlock.isBlank() ? "minecraft:mangrove_leaves" : input.foliageBlock,
                null, "foliageBlock");
        MItemBlock rootBlock = BridgeDimension.requiredBlock(workspace,
                input.rootBlock == null || input.rootBlock.isBlank() ? "minecraft:mangrove_roots" : input.rootBlock,
                null, "rootBlock");
        MItemBlock muddyRootsBlock = BridgeDimension.requiredBlock(workspace,
                input.muddyRootsBlock == null || input.muddyRootsBlock.isBlank() ? "minecraft:muddy_mangrove_roots" : input.muddyRootsBlock,
                null, "muddyRootsBlock");
        MItemBlock aboveRootBlock = BridgeDimension.requiredBlock(workspace,
                input.aboveRootBlock == null || input.aboveRootBlock.isBlank() ? "minecraft:moss_carpet" : input.aboveRootBlock,
                null, "aboveRootBlock");
        MItemBlock propaguleBlock = BridgeDimension.requiredBlock(workspace,
                input.propaguleBlock == null || input.propaguleBlock.isBlank() ? "minecraft:mangrove_propagule" : input.propaguleBlock,
                null, "propaguleBlock");
        boolean tallVariant = input.tallVariant != null && input.tallVariant;
        int foliageDensity = validateInt("foliageDensity", input.foliageDensity, 70, 1, 256);
        int baseHeight = validateInt("baseHeight", input.baseHeight, 2, 0, 32);
        int heightVariationA = validateInt("heightVariationA", input.heightVariationA, 1, 0, 24);
        int heightVariationB = validateInt("heightVariationB", input.heightVariationB, 4, 0, 24);
        double branchPerLogProbability = validateChance("branchPerLogProbability", input.branchPerLogProbability, 0.5);
        int trunkOffsetYMin = validateInt("trunkOffsetYMin", input.trunkOffsetYMin, 1, 0, 8);
        int trunkOffsetYMax = validateInt("trunkOffsetYMax", input.trunkOffsetYMax, 3, 0, 8);
        if (trunkOffsetYMin > trunkOffsetYMax)
            throw new IllegalArgumentException("trunkOffsetYMin must not exceed trunkOffsetYMax");
        int maxRootLength = validateInt("maxRootLength", input.maxRootLength, 15, 1, 64);
        // Root width is the horizontal spread of the root system; widths above 8 can extend past
        // the 16-block worldgen write reach combined with the trunk/canopy extent and silently
        // drop root blocks in natural generation.
        int maxRootWidth = validateInt("maxRootWidth", input.maxRootWidth, 8, 1, 8);
        double randomSkewChance = validateChance("randomSkewChance", input.randomSkewChance, 0.2);
        double aboveRootPlacementChance = validateChance("aboveRootPlacementChance", input.aboveRootPlacementChance, 0.5);
        double propaguleChance = validateChance("propaguleChance", input.propaguleChance, 0.14);
        double leaveVineChance = validateChance("leaveVineChance", input.leaveVineChance, 0.125);
        double beehiveChance = validateChance("beehiveChance", input.beehiveChance, 0.01);
        boolean forceDirt = input.forceDirt != null && input.forceDirt;
        boolean ignoreVines = input.ignoreVines == null || input.ignoreVines;
        int count = validateInt("countPerChunk", input.countPerChunk, 1, 1, 16);
        String generationStep = BridgeBlockFeature.normalizeGenerationStep(workspace,
                input.generationStep == null || input.generationStep.isBlank() ? "VEGETAL_DECORATION" : input.generationStep);

        feature.generationStep = new GenerationStep(workspace, generationStep);
        feature.restrictionBiomes = BridgeDimension.parseBiomes(workspace, input.restrictionBiomes, "restrictionBiomes", false);
        feature.skipPlacement = false;
        feature.generateCondition = null;
        feature.featurexml = mangroveTreeXml(dirtBlock.getUnmappedValue(), trunkBlock.getUnmappedValue(),
                foliageBlock.getUnmappedValue(), rootBlock.getUnmappedValue(), muddyRootsBlock.getUnmappedValue(),
                aboveRootBlock.getUnmappedValue(), propaguleBlock.getUnmappedValue(), tallVariant, foliageDensity,
                baseHeight, heightVariationA, heightVariationB, branchPerLogProbability, trunkOffsetYMin,
                trunkOffsetYMax, maxRootLength, maxRootWidth, randomSkewChance, aboveRootPlacementChance,
                propaguleChance, leaveVineChance, beehiveChance, forceDirt, ignoreVines, count);

        List<GeneratorFile> previewFiles = dryRunFeatureGeneration(mcreator, feature);
        validateMangroveTreeOutputs(modElement, previewFiles, workspace, dirtBlock, trunkBlock, foliageBlock,
                rootBlock, muddyRootsBlock, aboveRootBlock, propaguleBlock, tallVariant, foliageDensity, baseHeight,
                heightVariationA, heightVariationB, branchPerLogProbability, trunkOffsetYMin, trunkOffsetYMax,
                maxRootLength, maxRootWidth, randomSkewChance, aboveRootPlacementChance, propaguleChance,
                leaveVineChance, beehiveChance, forceDirt, ignoreVines, count);
        BridgeBlockFeature.validateGeneratedFeatureOutputs(mcreator, workspace, previewFiles);

        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("dirtBlock", dirtBlock.getUnmappedValue());
        extra.put("trunkBlock", trunkBlock.getUnmappedValue());
        extra.put("foliageBlock", foliageBlock.getUnmappedValue());
        extra.put("rootBlock", rootBlock.getUnmappedValue());
        extra.put("muddyRootsBlock", muddyRootsBlock.getUnmappedValue());
        extra.put("aboveRootBlock", aboveRootBlock.getUnmappedValue());
        extra.put("propaguleBlock", propaguleBlock.getUnmappedValue());
        extra.put("tallVariant", tallVariant);
        extra.put("foliageDensity", foliageDensity);
        extra.put("baseHeight", baseHeight);
        extra.put("heightVariationA", heightVariationA);
        extra.put("heightVariationB", heightVariationB);
        extra.put("branchPerLogProbability", branchPerLogProbability);
        extra.put("trunkOffsetYMin", trunkOffsetYMin);
        extra.put("trunkOffsetYMax", trunkOffsetYMax);
        extra.put("maxRootLength", maxRootLength);
        extra.put("maxRootWidth", maxRootWidth);
        extra.put("randomSkewChance", randomSkewChance);
        extra.put("aboveRootPlacementChance", aboveRootPlacementChance);
        extra.put("propaguleChance", propaguleChance);
        extra.put("leaveVineChance", leaveVineChance);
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

    private static String mangroveTreeXml(String dirtBlock, String trunkBlock, String foliageBlock, String rootBlock,
            String muddyRootsBlock, String aboveRootBlock, String propaguleBlock, boolean tallVariant,
            int foliageDensity, int baseHeight, int heightVariationA, int heightVariationB,
            double branchPerLogProbability, int trunkOffsetYMin, int trunkOffsetYMax, int maxRootLength,
            int maxRootWidth, double randomSkewChance, double aboveRootPlacementChance, double propaguleChance,
            double leaveVineChance, double beehiveChance, boolean forceDirt, boolean ignoreVines, int count) {
        List<String> decorators = new ArrayList<>();
        if (propaguleChance > 0.0) {
            decorators.add("<block type=\"tree_decorator_attached_to_leaves\"><mutation inputs=\"1\"/>"
                    + "<field name=\"probability\">" + fmtChance(propaguleChance) + "</field>"
                    + "<field name=\"exclusion_radius_xz\">1</field><field name=\"exclusion_radius_y\">0</field>"
                    + "<field name=\"required_empty_blocks\">2</field><field name=\"direction0\">down</field>"
                    + "<value name=\"provider\"><block type=\"blockstate_selector\"><mutation inputs=\"0\"/><field name=\"block\">"
                    + xmlEscape(propaguleBlock) + "</field></block></value></block>");
        }
        if (leaveVineChance > 0.0)
            decorators.add("<block type=\"tree_decorator_leave_vine\"><field name=\"probability\">" + fmtChance(leaveVineChance)
                    + "</field></block>");
        if (beehiveChance > 0.0)
            decorators.add("<block type=\"tree_decorator_beehive\"><field name=\"probability\">" + fmtChance(beehiveChance)
                    + "</field></block>");
        StringBuilder xml = new StringBuilder();
        xml.append("<xml xmlns=\"https://developers.google.com/blockly/xml\">");
        xml.append("<block type=\"feature_container\" deletable=\"false\" x=\"40\" y=\"40\">");
        xml.append("<value name=\"feature\"><block type=\"feature_tree_mangrove\">");
        xml.append("<mutation inputs=\"").append(decorators.size()).append("\"/>");
        xml.append("<field name=\"type\">").append(tallVariant ? "tall mangrove" : "mangrove").append("</field>");
        xml.append("<field name=\"foliage_density\">").append(foliageDensity).append("</field>");
        xml.append("<field name=\"base_height\">").append(baseHeight).append("</field>");
        xml.append("<field name=\"height_variation_a\">").append(heightVariationA).append("</field>");
        xml.append("<field name=\"height_variation_b\">").append(heightVariationB).append("</field>");
        xml.append("<field name=\"branch_per_log_probability\">").append(fmtChance(branchPerLogProbability)).append("</field>");
        xml.append("<field name=\"force_dirt\">").append(forceDirt ? "TRUE" : "FALSE").append("</field>");
        xml.append("<field name=\"ignore_vines\">").append(ignoreVines ? "TRUE" : "FALSE").append("</field>");
        appendBlockStateInput(xml, "dirt", dirtBlock);
        appendBlockStateInput(xml, "trunk", trunkBlock);
        appendBlockStateInput(xml, "foliage", foliageBlock);
        xml.append("<value name=\"can_grow_through\"><block type=\"block_holderset_tag\"><field name=\"tag\">minecraft:mangrove_logs_can_grow_through</field></block></value>");
        xml.append("<value name=\"root_placer\"><block type=\"root_placer_mangrove\">");
        xml.append("<field name=\"above_root_placement_chance\">").append(fmtChance(aboveRootPlacementChance)).append("</field>");
        xml.append("<field name=\"max_root_length\">").append(maxRootLength).append("</field>");
        xml.append("<field name=\"max_root_width\">").append(maxRootWidth).append("</field>");
        xml.append("<field name=\"random_skew_chance\">").append(fmtChance(randomSkewChance)).append("</field>");
        appendBlockStateInput(xml, "root_provider", rootBlock);
        xml.append("<value name=\"can_grow_through\"><block type=\"block_holderset_tag\"><field name=\"tag\">minecraft:mangrove_roots_can_grow_through</field></block></value>");
        appendBlockStateInput(xml, "muddy_roots_provider", muddyRootsBlock);
        xml.append("<value name=\"muddy_roots_in\"><block type=\"block_holderset_tag\"><field name=\"tag\">minecraft:dirt</field></block></value>");
        appendBlockStateInput(xml, "above_root_provider", aboveRootBlock);
        xml.append("<value name=\"trunk_offset_y\"><block type=\"int_provider_uniform\"><field name=\"min\">")
                .append(trunkOffsetYMin).append("</field><field name=\"max\">").append(trunkOffsetYMax)
                .append("</field></block></value>");
        xml.append("</block></value>");
        for (int i = 0; i < decorators.size(); i++)
            xml.append("<value name=\"decorator").append(i).append("\">").append(decorators.get(i)).append("</value>");
        xml.append("</block></value>");
        // Vanilla mangrove placement: count/in_square/surface_water_depth_filter(5)/heightmap(OCEAN_FLOOR)/biome;
        // depth 5 is the mangrove-defining shallow-water tolerance.
        xml.append("<next><block type=\"placement_count\">");
        xml.append("<value name=\"count\"><block type=\"int_provider_constant\"><field name=\"value\">")
                .append(count).append("</field></block></value>");
        xml.append("<next><block type=\"placement_in_square\">");
        xml.append("<next><block type=\"placement_surface_water_depth\"><field name=\"depth\">5</field>");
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
            throw new IllegalArgumentException("Mangrove tree feature failed canonical generation preflight: " + e.getMessage(), e);
        }
    }

    private static void validateMangroveTreeOutputs(ModElement modElement, List<GeneratorFile> previewFiles,
            Workspace workspace, MItemBlock dirtBlock, MItemBlock trunkBlock, MItemBlock foliageBlock,
            MItemBlock rootBlock, MItemBlock muddyRootsBlock, MItemBlock aboveRootBlock, MItemBlock propaguleBlock,
            boolean tallVariant, int foliageDensity, int baseHeight, int heightVariationA, int heightVariationB,
            double branchPerLogProbability, int trunkOffsetYMin, int trunkOffsetYMax, int maxRootLength,
            int maxRootWidth, double randomSkewChance, double aboveRootPlacementChance, double propaguleChance,
            double leaveVineChance, double beehiveChance, boolean forceDirt, boolean ignoreVines, int count) {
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
            throw new IllegalArgumentException("The active generator does not emit complete canonical mangrove tree "
                    + "configured-feature, water-depth/heightmap placed-feature, and biome-filter output (configured="
                    + configured + ", placed=" + placed + ", completePlacement=" + completePlacement + ")");
        if (!validMangroveTreeConfig(treeConfig, workspace, dirtBlock, trunkBlock, foliageBlock, rootBlock,
                muddyRootsBlock, aboveRootBlock, propaguleBlock, tallVariant, foliageDensity, baseHeight,
                heightVariationA, heightVariationB, branchPerLogProbability, trunkOffsetYMin, trunkOffsetYMax,
                maxRootLength, maxRootWidth, randomSkewChance, aboveRootPlacementChance, propaguleChance,
                leaveVineChance, beehiveChance, forceDirt, ignoreVines))
            throw new IllegalArgumentException("The active generator does not emit valid canonical mangrove tree configuration output: "
                    + abbreviate(treeConfig == null ? null : treeConfig.toString()));
        if (!biomeAttachment)
            throw new IllegalArgumentException("The active generator does not attach feature elements to biomes; "
                    + "created mangrove tree feature would never generate naturally. Use a Java mod generator with biome-modifier output");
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
                        && object.has("max_water_depth") && object.get("max_water_depth").getAsInt() == 5)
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

    private static boolean validMangroveTreeConfig(@Nullable JsonObject generatedConfig, Workspace workspace,
            MItemBlock dirtBlock, MItemBlock trunkBlock, MItemBlock foliageBlock, MItemBlock rootBlock,
            MItemBlock muddyRootsBlock, MItemBlock aboveRootBlock, MItemBlock propaguleBlock, boolean tallVariant,
            int foliageDensity, int baseHeight, int heightVariationA, int heightVariationB,
            double branchPerLogProbability, int trunkOffsetYMin, int trunkOffsetYMax, int maxRootLength,
            int maxRootWidth, double randomSkewChance, double aboveRootPlacementChance, double propaguleChance,
            double leaveVineChance, double beehiveChance, boolean forceDirt, boolean ignoreVines) {
        if (generatedConfig == null || !generatedConfig.has("type")
                || !"minecraft:tree".equals(generatedConfig.get("type").getAsString()))
            return false;
        JsonObject config = generatedConfig.has("config") && generatedConfig.get("config").isJsonObject()
                ? generatedConfig.getAsJsonObject("config") : generatedConfig;
        if (!config.has("trunk_provider") || !config.has("foliage_provider") || !config.has("trunk_placer")
                || !config.has("foliage_placer") || !config.has("minimum_size") || !config.has("decorators")
                || !config.has("root_placer"))
            return false;
        if (!config.has("ignore_vines") || config.get("ignore_vines").getAsBoolean() != ignoreVines)
            return false;
        JsonObject trunkPlacer = config.getAsJsonObject("trunk_placer");
        if (trunkPlacer == null || !"minecraft:upwards_branching_trunk_placer".equals(stringOrNull(trunkPlacer.get("type"))))
            return false;
        if (!intEquals(trunkPlacer.get("base_height"), baseHeight)
                || !intEquals(trunkPlacer.get("height_rand_a"), heightVariationA)
                || !intEquals(trunkPlacer.get("height_rand_b"), heightVariationB))
            return false;
        if (!doubleEquals(trunkPlacer.get("place_branch_per_log_probability"), branchPerLogProbability))
            return false;
        JsonObject steps = trunkPlacer.getAsJsonObject("extra_branch_steps");
        if (steps == null || !intEquals(steps.get("max_inclusive"), tallVariant ? 6 : 4))
            return false;
        if (!trunkPlacer.toString().contains("can_grow_through"))
            return false;
        JsonObject foliagePlacer = config.getAsJsonObject("foliage_placer");
        if (foliagePlacer == null || !"minecraft:random_spread_foliage_placer".equals(stringOrNull(foliagePlacer.get("type"))))
            return false;
        if (!intEquals(foliagePlacer.get("leaf_placement_attempts"), foliageDensity))
            return false;
        if (!validExactBlockState(config.get("trunk_provider"), workspace, trunkBlock)
                || !validExactBlockState(config.get("foliage_provider"), workspace, foliageBlock))
            return false;
        // Modern generators serialize below_trunk_provider with the cannot-replace rule or a plain
        // provider under force_dirt; legacy generators serialize the pre-26.1 dirt_provider schema
        // with force_dirt as a plain boolean field. Accept each exact shape.
        if (config.has("below_trunk_provider")) {
            if (!validDirtProvider(config, workspace, dirtBlock, forceDirt))
                return false;
        } else if (config.has("dirt_provider")) {
            if (!validExactBlockState(config.get("dirt_provider"), workspace, dirtBlock))
                return false;
        } else {
            return false;
        }
        JsonObject rootPlacer = config.getAsJsonObject("root_placer");
        if (!"minecraft:mangrove_root_placer".equals(stringOrNull(rootPlacer.get("type"))))
            return false;
        if (!validExactBlockState(rootPlacer.get("root_provider"), workspace, rootBlock))
            return false;
        if (!validUniformRange(rootPlacer.get("trunk_offset_y"), trunkOffsetYMin, trunkOffsetYMax))
            return false;
        JsonObject mangroveRootPlacement = rootPlacer.getAsJsonObject("mangrove_root_placement");
        if (mangroveRootPlacement == null)
            return false;
        if (!intEquals(mangroveRootPlacement.get("max_root_length"), maxRootLength)
                || !intEquals(mangroveRootPlacement.get("max_root_width"), maxRootWidth)
                || !doubleEquals(mangroveRootPlacement.get("random_skew_chance"), randomSkewChance))
            return false;
        if (!validExactBlockState(mangroveRootPlacement.get("muddy_roots_provider"), workspace, muddyRootsBlock))
            return false;
        JsonObject aboveRoot = rootPlacer.getAsJsonObject("above_root_placement");
        if (aboveRootPlacementChance > 0.0) {
            if (aboveRoot == null
                    || !doubleEquals(aboveRoot.get("above_root_placement_chance"), aboveRootPlacementChance)
                    || !validExactBlockState(aboveRoot.get("above_root_provider"), workspace, aboveRootBlock))
                return false;
        }
        if (!validDecorators(config.get("decorators"), workspace, propaguleBlock, propaguleChance, leaveVineChance,
                beehiveChance))
            return false;
        return true;
    }

    private static boolean validDecorators(@Nullable JsonElement decorators, Workspace workspace,
            MItemBlock propaguleBlock, double propaguleChance, double leaveVineChance, double beehiveChance) {
        if (decorators == null || !decorators.isJsonArray())
            return false;
        JsonArray array = decorators.getAsJsonArray();
        int expected = (propaguleChance > 0.0 ? 1 : 0) + (leaveVineChance > 0.0 ? 1 : 0) + (beehiveChance > 0.0 ? 1 : 0);
        if (array.size() != expected)
            return false;
        int index = 0;
        if (propaguleChance > 0.0) {
            JsonObject decorator = array.get(index).isJsonObject() ? array.get(index).getAsJsonObject() : null;
            if (decorator == null || !"minecraft:attached_to_leaves".equals(stringOrNull(decorator.get("type")))
                    || !doubleEquals(decorator.get("probability"), propaguleChance)
                    || !decorator.toString().contains("down")
                    || !validExactBlockState(decorator.get("block_provider"), workspace, propaguleBlock))
                return false;
            index++;
        }
        if (leaveVineChance > 0.0) {
            JsonObject decorator = array.get(index).isJsonObject() ? array.get(index).getAsJsonObject() : null;
            if (decorator == null || !"minecraft:leave_vine".equals(stringOrNull(decorator.get("type")))
                    || !doubleEquals(decorator.get("probability"), leaveVineChance))
                return false;
            index++;
        }
        if (beehiveChance > 0.0) {
            JsonObject decorator = array.get(index).isJsonObject() ? array.get(index).getAsJsonObject() : null;
            if (decorator == null || !"minecraft:beehive".equals(stringOrNull(decorator.get("type")))
                    || !doubleEquals(decorator.get("probability"), beehiveChance))
                return false;
        }
        return true;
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
        JsonArray rules = object.has("rules") && object.get("rules").isJsonArray() ? object.getAsJsonArray("rules") : null;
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
        // Vanilla serializes constant ranges as a bare integer; uniform ranges as typed objects.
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
    // and feature templates key behavior on exact numeric strings (e.g. omitting above-root placement only
    // for literal "0"), so integral doubles must render without a trailing fraction for byte-identical output.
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
